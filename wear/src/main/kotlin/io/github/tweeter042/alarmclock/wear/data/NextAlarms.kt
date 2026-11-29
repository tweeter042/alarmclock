package io.github.tweeter042.alarmclock.wear.data

import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.shared.wear.WearAlarm
import io.github.tweeter042.alarmclock.wear.ring.RingKey
import io.github.tweeter042.alarmclock.wear.schedule.nextOccurrenceAfter
import io.github.tweeter042.alarmclock.wear.sync.PayloadReducer

/** The next thing that rings, as the watch shows it. */
data class NextUp(
    val at: Long,
    val kind: RingKind,
    val label: String,
    /** Set for user alarms (can be switched from the tile). */
    val alarm: WearAlarm? = null,
)

/** The alarm the tile shows and switches. */
data class TileSubject(val alarm: WearAlarm, val enabled: Boolean, val pending: Boolean)

/**
 * "What rings next" for the home screen, the tile and the complication (pure). An alarm's next
 * ring is its first upcoming occurrence that has not rung yet (so the watch keeps showing the
 * right one while the phone is away for days).
 */
object NextAlarms {
    /** The tile keeps showing an alarm it switched for this long, so it can be switched back. */
    const val TILE_FOCUS_MILLIS = 15 * 60_000L

    /**
     * The earliest of: enabled alarms (switches flipped on the watch applied), the phone's next
     * ring of another kind (nap, timer, calendar, location alarm) and the watch's own nap.
     */
    fun next(state: WatchState, now: Long): NextUp? {
        val candidates = ArrayList<NextUp>()
        PayloadReducer.shownAlarms(state, now)
            .filter { it.enabled && !it.pending }
            .forEach { shown ->
                val at = nextRing(state, shown.alarm, now) ?: return@forEach
                candidates += NextUp(at, RingKind.ALARM, shown.alarm.label, shown.alarm)
            }
        state.alarms?.next?.takeIf { it.kind != RingKind.ALARM && it.triggerAt > now }?.let { next ->
            candidates += NextUp(next.triggerAt, next.kind, next.label)
        }
        state.nap?.takeIf { it.until > now }?.let { nap -> candidates += NextUp(nap.until, RingKind.NAP, "") }
        return candidates.minByOrNull { it.at }
    }

    /** The next user alarm only (complication "next alarm"). */
    fun nextAlarm(state: WatchState, now: Long): NextUp? {
        val fromAlarms = PayloadReducer.shownAlarms(state, now)
            .filter { it.enabled && !it.pending }
            .mapNotNull { shown -> nextRing(state, shown.alarm, now)?.let { NextUp(it, RingKind.ALARM, shown.alarm.label, shown.alarm) } }
            .minByOrNull { it.at }
        val calendar = state.alarms?.next?.takeIf { it.kind == RingKind.CALENDAR && it.triggerAt > now }
            ?.let { NextUp(it.triggerAt, it.kind, it.label) }
        return listOfNotNull(fromAlarms, calendar).minByOrNull { it.at }
    }

    /** The tile's alarm: the one it just switched (for a while), otherwise the next enabled alarm. */
    fun tileSubject(state: WatchState, now: Long): TileSubject? {
        val shown = PayloadReducer.shownAlarms(state, now)
        val focus = state.tileFocus?.takeIf { now - it.at < TILE_FOCUS_MILLIS }
        val focused = focus?.let { f -> shown.firstOrNull { it.alarm.id == f.alarmId } }
        val subject = focused ?: shown
            .filter { it.enabled }
            .mapNotNull { s -> nextRing(state, s.alarm, now)?.let { s to it } }
            .minByOrNull { (_, at) -> at }
            ?.first
        return subject?.let { TileSubject(it.alarm, it.enabled, it.pending) }
    }

    /** When [alarm] rings next: its first occurrence after [now] the watch has not rung or seen handled. */
    fun nextRing(state: WatchState, alarm: WearAlarm, now: Long): Long? =
        alarm.nextOccurrenceAfter(now) { state.rings.isKnown(RingKey.alarm(alarm.id, it)) }
}
