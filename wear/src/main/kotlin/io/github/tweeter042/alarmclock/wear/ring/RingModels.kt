package io.github.tweeter042.alarmclock.wear.ring

import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.shared.wear.WearAlarm
import kotlinx.serialization.Serializable

/**
 * Identifies one ring occurrence. Phone rings are correlated by (kind, alarm id, occurrence) exactly
 * like the phone does; naps and timers set on the watch itself are [local].
 */
@Serializable
data class RingKey(val kind: RingKind, val sourceId: Long, val occurrenceAt: Long, val local: Boolean = false) {
    companion object {
        /** Source id of the nap the watch schedules itself (there is at most one). */
        const val LOCAL_NAP_ID = 0L

        fun alarm(alarmId: Long, occurrenceAt: Long) = RingKey(RingKind.ALARM, alarmId, occurrenceAt)

        fun localNap(until: Long) = RingKey(RingKind.NAP, LOCAL_NAP_ID, until, local = true)

        fun localTimer(timerId: Long, endAt: Long) = RingKey(RingKind.TIMER, timerId, endAt, local = true)
    }
}

/** Why the watch rings. */
@Serializable
enum class RingOrigin {
    /** The watch's own AlarmManager alarm for an occurrence the phone computed. */
    SCHEDULE,

    /** RING_STARTED from the phone. */
    PHONE,

    /** Light sleep detected in the smart-wake window. */
    SMART_WAKE,

    /** Nap set on the watch while the phone was out of reach. */
    LOCAL_NAP,

    /** Countdown timer on the watch. */
    LOCAL_TIMER,

    /** "Test vibration" from the phone's watch screen. */
    TEST,
}

@Serializable
enum class RingPhase { RINGING, SNOOZED }

/** Who snoozed a ring (decides how a RING_STARTED from the phone during the snooze is read). */
@Serializable
enum class SnoozedBy { WATCH, PHONE, AUTO }

/** How a ring behaves; from the phone's ring payload or the synced alarm. */
data class RingSpec(
    val label: String,
    val missions: List<MissionType> = emptyList(),
    val vibration: VibrationPattern = VibrationPattern.BASIC,
    val sound: Boolean = false,
    val snoozeAllowed: Boolean = true,
    val snoozeMinutes: Int = DEFAULT_SNOOZE_MINUTES,
    val ringMinutes: Int = DEFAULT_RING_MINUTES,
) {
    companion object {
        const val DEFAULT_SNOOZE_MINUTES = 5
        const val DEFAULT_RING_MINUTES = 10

        fun of(alarm: WearAlarm) = RingSpec(
            label = alarm.label,
            missions = alarm.missions,
            vibration = alarm.vibration,
            sound = alarm.watchSound,
            snoozeAllowed = alarm.snoozeAllowed,
            snoozeMinutes = alarm.snoozeMinutes.coerceAtLeast(1),
            ringMinutes = alarm.ringDurationMinutes.coerceAtLeast(1),
        )
    }
}

/** A ring on the watch: ringing now, or snoozed until [snoozedUntil]. */
@Serializable
data class WatchRing(
    /** Watch-local sequence number (stable id for notifications and AlarmManager). */
    val seq: Long,
    val key: RingKey,
    /** The phone's ring id once known (null while the watch rings on its own). */
    val ringId: String? = null,
    val origin: RingOrigin,
    val label: String = "",
    val missions: List<MissionType> = emptyList(),
    val vibration: VibrationPattern = VibrationPattern.BASIC,
    val sound: Boolean = false,
    val snoozeAllowed: Boolean = true,
    val snoozeMinutes: Int = RingSpec.DEFAULT_SNOOZE_MINUTES,
    val ringMinutes: Int = RingSpec.DEFAULT_RING_MINUTES,
    /** When ringing (re)started. */
    val startedAt: Long,
    val phase: RingPhase = RingPhase.RINGING,
    val snoozedUntil: Long? = null,
    val snoozedAt: Long? = null,
    val snoozedBy: SnoozedBy? = null,
    val snoozeCount: Int = 0,
    /** Snoozes the watch did by itself because nobody answered. */
    val autoSnoozes: Int = 0,
) {
    val ringing: Boolean get() = phase == RingPhase.RINGING
    val alarmId: Long get() = key.sourceId
    val occurrenceAt: Long get() = key.occurrenceAt
}

@Serializable
enum class HandledBy {
    /** Dismissed on the watch. */
    WATCH_DISMISS,

    /** The phone reported the ring stopped (dismissed there, missions done, cancelled). */
    PHONE_STOP,

    /** Nobody answered; the watch went quiet by itself. */
    AUTO_SILENCE,
}

/** An occurrence that is over on the watch; it must not ring again from the local schedule. */
@Serializable
data class HandledRing(val key: RingKey, val by: HandledBy, val at: Long, val ringId: String? = null)

/** All rings the watch knows about. */
@Serializable
data class RingBook(
    val active: List<WatchRing> = emptyList(),
    val handled: List<HandledRing> = emptyList(),
    val nextSeq: Long = 1L,
) {
    /** The ring the screen shows and the wrist feels: the oldest ringing one (later ones queue). */
    val sounding: WatchRing? get() = active.filter { it.ringing }.minWithOrNull(compareBy({ it.startedAt }, { it.seq }))

    val anyRinging: Boolean get() = active.any { it.ringing }

    fun bySeq(seq: Long): WatchRing? = active.firstOrNull { it.seq == seq }

    fun isHandled(key: RingKey): Boolean = handled.any { it.key == key }

    fun isKnown(key: RingKey): Boolean = isHandled(key) || active.any { it.key == key }
}
