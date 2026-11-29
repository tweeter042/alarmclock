package io.github.tweeter042.alarmclock.wear.ring

import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.shared.wear.WearAlarm
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingAction
import io.github.tweeter042.alarmclock.shared.wear.WearRingPayload
import io.github.tweeter042.alarmclock.shared.wear.WearRingSnoozed
import io.github.tweeter042.alarmclock.shared.wear.WearRingStopped

/** Something the controller does after a decision. */
sealed interface RingEffect {
    /** A watch → phone message ([WearPaths.MSG_WATCH_RINGING], SNOOZE or DISMISS). */
    data class Tell(val path: String, val action: WearRingAction) : RingEffect

    /** A watch timer finished ringing: back to idle. */
    data class ResetTimer(val timerId: Long) : RingEffect

    /** "+1 minute" on a watch timer. */
    data class ExtendTimer(val timerId: Long, val millis: Long) : RingEffect

    /** The watch's own nap is over. */
    data object ClearNap : RingEffect
}

data class RingResult(val book: RingBook, val effects: List<RingEffect> = emptyList())

/**
 * Every ring decision of the watch (pure, unit tested). The same occurrence can reach the watch
 * twice — from its own schedule and from the phone's RING_STARTED — and must ring once:
 * rings are matched by the phone's ring id when known, otherwise by (kind, alarm id, occurrence).
 *
 * The phone is the authority once it speaks: RING_SNOOZED / RING_STOPPED end the watch's ring,
 * and a RING_STARTED for an occurrence the watch already finished rings again — except right after
 * the watch itself snoozed or dismissed it (the phone had not heard yet): then the watch repeats
 * its answer, now with the phone's ring id.
 *
 * Whenever a ring starts sounding on the watch — its own or the phone's — the watch tells the
 * phone (MSG_WATCH_RINGING), and only then: the phone keeps a WATCH_ONLY alarm silent on that
 * confirmation alone.
 */
object RingDecisions {
    /** A RING_STARTED this soon after the watch's own snooze/dismiss is the phone catching up. */
    const val RACE_WINDOW_MILLIS = 90_000L

    /** The phone's own automatic action normally arrives first; the watch waits this much longer. */
    const val AUTO_GRACE_MILLIS = 60_000L

    /** Rings stored by older versions (no [WatchRing.policy]) snooze themselves this often, then go quiet. */
    const val LEGACY_MAX_AUTO_SNOOZES = WearAlarm.LEGACY_SNOOZE_MAX_COUNT

    const val TIMER_EXTEND_MILLIS = 60_000L

    /** Handled occurrences are remembered this long (enough for late messages and clock skew). */
    const val HANDLED_KEEP_MILLIS = 24L * 60 * 60_000

    private const val MAX_HANDLED = 64

    /** A ring nobody touched for this long is dropped (the process died without its timeout). */
    private const val STALE_MILLIS = 3L * 60 * 60_000

    /** The watch rings by itself: its schedule, a snooze, smart wake, a local nap or timer. */
    fun startLocal(book: RingBook, key: RingKey, origin: RingOrigin, spec: RingSpec, now: Long): RingResult {
        if (book.isKnown(key)) return RingResult(book)
        val (ring, next) = newRing(book, key, null, origin, spec, now)
        val effects = if (key.local) emptyList() else listOf(ringing(ring, now))
        return RingResult(next.copy(active = next.active + ring), effects)
    }

    /**
     * RING_STARTED from the phone. [alarm] is the synced alarm of an ALARM ring (its ring duration,
     * automatic action and snooze rules), null when the watch does not have it.
     *
     * A phone timer only rings here when the phone relies on the watch for it
     * ([WearRingPayload.ringsOnWatch]: WATCH_ONLY, or an older phone that publishes no timers);
     * otherwise the phone rings it and the watch shows it ringing under "On phone" with one
     * vibration (OngoingNotifier), so one timer never rings on both.
     */
    fun phoneStarted(book: RingBook, payload: WearRingPayload, alarm: WearAlarm?, now: Long): RingResult {
        if (!payload.ringsOnWatch()) return RingResult(book)
        return phoneRingStarted(if (payload.kind == RingKind.TIMER) withoutEarlierTimerRings(book, payload) else book, payload, alarm, now)
    }

    /**
     * A phone timer that is up again (after +1 min) is a new ring of the same timer, with a new ring
     * id and end: whatever is left here of its earlier ring (a +1 min whose RING_STOPPED never
     * arrived) gives way, so one timer never rings twice on the watch.
     */
    private fun withoutEarlierTimerRings(book: RingBook, payload: WearRingPayload): RingBook {
        val earlier = book.active.filter {
            !it.key.local && it.key.kind == RingKind.TIMER && it.key.sourceId == payload.alarmId && it.key.occurrenceAt != payload.occurrenceAt
        }
        return if (earlier.isEmpty()) book else book.copy(active = book.active - earlier.toSet())
    }

    private fun phoneRingStarted(book: RingBook, payload: WearRingPayload, alarm: WearAlarm?, now: Long): RingResult {
        val synced = alarm?.takeIf { payload.kind == RingKind.ALARM && it.id == payload.alarmId }
        val spec = RingSpec(
            label = payload.label,
            missions = payload.missions,
            vibration = payload.vibration,
            sound = payload.watchSound,
            snoozeAllowed = payload.snoozeAllowed,
            snoozeMinutes = payload.snoozeMinutes.coerceAtLeast(1),
            ringMinutes = (synced?.ringDurationMinutes ?: RingSpec.DEFAULT_RING_MINUTES).coerceAtLeast(1),
            // Already raised for the phone's snoozes so far (SnoozeMode.HARDER_EACH_TIME).
            missionSettings = payload.missionConfigs,
            missionSnoozes = payload.snoozeCount,
            snoozeCount = payload.snoozeCount,
            policy = when {
                synced != null -> RingPolicy.of(synced)
                payload.kind == RingKind.TIMER -> RingPolicy.TIMER
                else -> RingPolicy.unknown(payload.snoozeAllowed, payload.snoozeMinutes)
            },
        )
        val key = RingKey(payload.kind, payload.alarmId, payload.occurrenceAt)

        val existing = find(book, payload.ringId, payload.alarmId, payload.occurrenceAt)
        if (existing != null) {
            val updated = existing.copy(
                ringId = payload.ringId,
                label = payload.label.ifBlank { existing.label },
                missions = payload.missions,
                snoozeAllowed = payload.snoozeAllowed,
                snoozeMinutes = spec.snoozeMinutes,
                ringMinutes = spec.ringMinutes,
                missionSettings = spec.missionSettings,
                missionSnoozes = spec.missionSnoozes,
                snoozeCount = maxOf(existing.snoozeCount, payload.snoozeCount),
                policy = spec.policy,
            )
            return when {
                // Already ringing here (the watch's own alarm or an earlier message): ring once.
                existing.ringing -> RingResult(replace(book, updated), listOf(ringing(updated, now)))
                // The watch snoozed a moment ago and the phone had not heard: say it again.
                existing.snoozedBy == SnoozedBy.WATCH && existing.snoozedAt != null && now - existing.snoozedAt <= RACE_WINDOW_MILLIS ->
                    RingResult(replace(book, updated), listOf(RingEffect.Tell(WearPaths.MSG_WATCH_SNOOZE, action(updated, now))))
                // The phone rings again after a snooze: ring with it.
                else -> updated.ringingAgain(now).let { again -> RingResult(replace(book, again), listOf(ringing(again, now))) }
            }
        }

        var current = book
        val handled = book.handled.firstOrNull { it.key == key || (it.ringId != null && it.ringId == payload.ringId) }
        if (handled != null) {
            if (handled.by == HandledBy.WATCH_DISMISS && now - handled.at <= RACE_WINDOW_MILLIS) {
                val again = WearRingAction(payload.ringId, payload.alarmId, payload.occurrenceAt, now)
                val remembered = book.copy(handled = book.handled.map { if (it == handled) it.copy(ringId = payload.ringId) else it })
                return RingResult(remembered, listOf(RingEffect.Tell(WearPaths.MSG_WATCH_DISMISS, again)))
            }
            // The phone rings this occurrence again (awake check, its own snooze): it is in charge.
            current = book.copy(handled = book.handled - handled)
        }
        val (ring, next) = newRing(current, key, payload.ringId, RingOrigin.PHONE, spec, now)
        return RingResult(next.copy(active = next.active + ring), listOf(ringing(ring, now)))
    }

    /** RING_SNOOZED from the phone: stop ringing until [WearRingSnoozed.until]. */
    fun phoneSnoozed(book: RingBook, message: WearRingSnoozed, now: Long): RingResult {
        val ring = find(book, message.ringId, message.alarmId, message.occurrenceAt) ?: return RingResult(book)
        val snoozed = ring.copy(
            ringId = message.ringId,
            phase = RingPhase.SNOOZED,
            snoozedUntil = message.until,
            snoozedAt = now,
            snoozedBy = SnoozedBy.PHONE,
            snoozeCount = ring.snoozeCount + if (ring.ringing) 1 else 0,
        )
        return RingResult(replace(book, snoozed))
    }

    /** RING_STOPPED from the phone: the occurrence is over. */
    fun phoneStopped(book: RingBook, message: WearRingStopped, now: Long): RingResult {
        val ring = find(book, message.ringId, message.alarmId, message.occurrenceAt)
        if (ring == null) {
            if (message.alarmId == 0L || message.occurrenceAt == 0L) return RingResult(book)
            // Not ringing here (the start never arrived): keep the local alarm from ringing it.
            val key = RingKey.alarm(message.alarmId, message.occurrenceAt)
            if (book.isHandled(key)) return RingResult(book)
            return RingResult(withHandled(book, HandledRing(key, HandledBy.PHONE_STOP, now, message.ringId), now))
        }
        val rest = remove(book, ring)
        return RingResult(withHandled(rest, HandledRing(ring.key, HandledBy.PHONE_STOP, now, message.ringId), now))
    }

    /** The local snooze alarm of ring [seq] fired. */
    fun snoozeDue(book: RingBook, seq: Long, now: Long): RingResult {
        val ring = book.bySeq(seq) ?: return RingResult(book)
        if (ring.ringing) return RingResult(book)
        val again = ring.ringingAgain(now)
        val effects = if (ring.key.local) emptyList() else listOf(ringing(again, now))
        return RingResult(replace(book, again), effects)
    }

    /** Snooze pressed on the watch (or "+1 minute" on a timer). */
    fun userSnooze(book: RingBook, seq: Long, now: Long): RingResult {
        val ring = book.bySeq(seq) ?: return RingResult(book)
        if (!ring.ringing) return RingResult(book)
        return when (ring.origin) {
            RingOrigin.LOCAL_TIMER -> RingResult(
                withHandled(remove(book, ring), HandledRing(ring.key, HandledBy.WATCH_DISMISS, now), now),
                listOf(RingEffect.ExtendTimer(ring.alarmId, TIMER_EXTEND_MILLIS)),
            )
            else -> {
                if (!RingRules.canSnooze(ring)) return RingResult(book)
                val snoozed = ring.copy(
                    phase = RingPhase.SNOOZED,
                    snoozedUntil = now + RingRules.snoozeMinutes(ring) * 60_000L,
                    snoozedAt = now,
                    snoozedBy = SnoozedBy.WATCH,
                    snoozeCount = ring.snoozeCount + 1,
                )
                val effects = if (ring.key.local) emptyList() else listOf(RingEffect.Tell(WearPaths.MSG_WATCH_SNOOZE, action(ring, now)))
                RingResult(replace(book, snoozed), effects)
            }
        }
    }

    /**
     * Dismissed on the watch. Works on snoozed rings, too. A ring with missions ends only when they
     * were done ([missionsDone]: the ring screen after the watch missions); any other dismiss of it
     * (a notification button) is refused, so a mission can never be skipped on the watch.
     */
    fun userDismiss(book: RingBook, seq: Long, now: Long, missionsDone: Boolean = false): RingResult {
        val ring = book.bySeq(seq) ?: return RingResult(book)
        if (!missionsDone && RingRules.missions(ring).isNotEmpty()) return RingResult(book)
        val rest = remove(book, ring)
        return when (ring.origin) {
            RingOrigin.LOCAL_TIMER -> RingResult(
                withHandled(rest, HandledRing(ring.key, HandledBy.WATCH_DISMISS, now), now),
                listOf(RingEffect.ResetTimer(ring.alarmId)),
            )
            RingOrigin.LOCAL_NAP -> RingResult(withHandled(rest, HandledRing(ring.key, HandledBy.WATCH_DISMISS, now), now), listOf(RingEffect.ClearNap))
            else -> RingResult(
                withHandled(rest, HandledRing(ring.key, HandledBy.WATCH_DISMISS, now, ring.ringId), now),
                listOf(RingEffect.Tell(WearPaths.MSG_WATCH_DISMISS, action(ring, now))),
            )
        }
    }

    /** When an unanswered ring snoozes or silences itself. */
    fun autoTimeoutAt(ring: WatchRing): Long = ring.startedAt + ring.ringMinutes.coerceIn(1, 60) * 60_000L + AUTO_GRACE_MILLIS

    /**
     * What an unanswered ring does after its ring duration: the snooze length, or null to go quiet.
     * Like the phone (DismissConfig.autoAction, SnoozeConfig.maxCount over every snooze of the
     * ring); a watch timer goes quiet; rings stored by older versions keep the former rule.
     */
    fun autoSnoozeMinutes(ring: WatchRing): Int? {
        if (ring.origin == RingOrigin.LOCAL_TIMER) return null
        ring.policy?.let { return it.autoSnoozeMinutes(ring.snoozeCount) }
        return ring.snoozeMinutes.coerceAtLeast(1).takeIf { ring.snoozeAllowed && ring.autoSnoozes < LEGACY_MAX_AUTO_SNOOZES }
    }

    /** Nobody answered ring [seq]: snooze it ([autoSnoozeMinutes]) or go quiet. */
    fun autoTimeout(book: RingBook, seq: Long, now: Long): RingResult {
        val ring = book.bySeq(seq) ?: return RingResult(book)
        if (!ring.ringing || now < autoTimeoutAt(ring)) return RingResult(book)
        val minutes = autoSnoozeMinutes(ring)
        if (minutes != null) {
            val snoozed = ring.copy(
                phase = RingPhase.SNOOZED,
                snoozedUntil = now + minutes * 60_000L,
                snoozedAt = now,
                snoozedBy = SnoozedBy.AUTO,
                snoozeCount = ring.snoozeCount + 1,
                autoSnoozes = ring.autoSnoozes + 1,
            )
            return RingResult(replace(book, snoozed))
        }
        val rest = withHandled(remove(book, ring), HandledRing(ring.key, HandledBy.AUTO_SILENCE, now, ring.ringId), now)
        val effects = when (ring.origin) {
            RingOrigin.LOCAL_TIMER -> listOf(RingEffect.ResetTimer(ring.alarmId))
            RingOrigin.LOCAL_NAP -> listOf(RingEffect.ClearNap)
            else -> emptyList()
        }
        return RingResult(rest, effects)
    }

    /** Drops old handled occurrences and rings that can no longer be live. */
    fun prune(book: RingBook, now: Long): RingBook {
        val active = book.active.filter { ring ->
            // The former test-vibration ring (older versions): never a real alarm.
            if (ring.origin == RingOrigin.TEST) return@filter false
            when (ring.phase) {
                RingPhase.RINGING -> now - ring.startedAt <= STALE_MILLIS
                RingPhase.SNOOZED -> (ring.snoozedUntil ?: ring.startedAt) + STALE_MILLIS >= now
            }
        }
        val handled = book.handled.filter { now - it.at <= HANDLED_KEEP_MILLIS }.takeLast(MAX_HANDLED)
        return if (active.size == book.active.size && handled.size == book.handled.size) book else book.copy(active = active, handled = handled)
    }

    /** The action message for [ring] (ring id null while the phone's id is unknown). */
    fun action(ring: WatchRing, now: Long): WearRingAction = WearRingAction(ring.ringId, ring.alarmId, ring.occurrenceAt, now)

    /** "The watch rings [ring] now" for the phone (WATCH_ONLY alarms stay silent there on it). */
    private fun ringing(ring: WatchRing, now: Long) = RingEffect.Tell(WearPaths.MSG_WATCH_RINGING, action(ring, now))

    // --- helpers -------------------------------------------------------------------------------------

    /** Matches a phone message: by ring id, else by (alarm id, occurrence) among phone-correlated rings. */
    private fun find(book: RingBook, ringId: String?, alarmId: Long, occurrenceAt: Long): WatchRing? {
        if (ringId != null) book.active.firstOrNull { it.ringId == ringId }?.let { return it }
        if (alarmId == 0L && occurrenceAt == 0L) return null
        return book.active.firstOrNull {
            !it.key.local && it.key.sourceId == alarmId && it.key.occurrenceAt == occurrenceAt &&
                (it.ringId == null || ringId == null || it.ringId == ringId)
        }
    }

    private fun newRing(book: RingBook, key: RingKey, ringId: String?, origin: RingOrigin, spec: RingSpec, now: Long): Pair<WatchRing, RingBook> {
        val ring = WatchRing(
            seq = book.nextSeq,
            key = key,
            ringId = ringId,
            origin = origin,
            label = spec.label,
            missions = spec.missions,
            vibration = spec.vibration,
            sound = spec.sound,
            snoozeAllowed = spec.snoozeAllowed,
            snoozeMinutes = spec.snoozeMinutes.coerceAtLeast(1),
            ringMinutes = spec.ringMinutes.coerceAtLeast(1),
            startedAt = now,
            snoozeCount = spec.snoozeCount.coerceAtLeast(0),
            missionSettings = spec.missionSettings,
            missionSnoozes = spec.missionSnoozes.coerceAtLeast(0),
            policy = spec.policy,
        )
        return ring to book.copy(nextSeq = book.nextSeq + 1)
    }

    private fun WatchRing.ringingAgain(now: Long) =
        copy(phase = RingPhase.RINGING, snoozedUntil = null, snoozedAt = null, snoozedBy = null, startedAt = now)

    private fun replace(book: RingBook, ring: WatchRing) = book.copy(active = book.active.map { if (it.seq == ring.seq) ring else it })

    private fun remove(book: RingBook, ring: WatchRing) = book.copy(active = book.active.filterNot { it.seq == ring.seq })

    private fun withHandled(book: RingBook, entry: HandledRing, now: Long): RingBook {
        val kept = book.handled.filterNot { it.key == entry.key } + entry
        return prune(book.copy(handled = kept), now)
    }
}
