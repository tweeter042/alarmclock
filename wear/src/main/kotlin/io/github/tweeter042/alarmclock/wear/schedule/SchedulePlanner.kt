package io.github.tweeter042.alarmclock.wear.schedule

import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.shared.wear.WearAlarm
import io.github.tweeter042.alarmclock.wear.clock.TimerStatus
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ring.RingKey
import io.github.tweeter042.alarmclock.wear.ring.RingPhase
import kotlinx.serialization.Serializable

@Serializable
enum class TriggerType {
    /** An alarm occurrence the watch rings itself (watch mode is not PHONE_ONLY). */
    ALARM,

    /** End of a snooze on the watch ([WatchTrigger.id] = ring seq). */
    SNOOZE,

    /** The watch's own nap. */
    NAP,

    /** A watch timer reaching zero ([WatchTrigger.id] = timer id). */
    TIMER,

    /** Start of a smart-wake window (begins sensor monitoring). */
    SMART_WAKE,
}

/** One AlarmManager registration of the watch. */
@Serializable
data class WatchTrigger(val type: TriggerType, val id: Long, val at: Long, val occurrenceAt: Long = at) {
    /** Rings use setAlarmClock (exact, wakes the watch, shown as "next alarm"); smart wake an exact idle alarm. */
    val isRing: Boolean get() = type != TriggerType.SMART_WAKE

    /** Identity of the registration (a new time for the same identity replaces it). */
    val identity: String get() = "${type.name.lowercase()}/$id"
}

/** A smart-wake window to monitor now. */
data class SmartWakeTarget(val alarmId: Long, val occurrenceAt: Long, val windowStartAt: Long)

data class SchedulePlan(
    /** Future registrations. */
    val triggers: List<WatchTrigger>,
    /** Rings that are due already (missed while off, or late data): ring them now. */
    val dueNow: List<WatchTrigger>,
    /** A smart-wake window that is open and not monitored. */
    val smartWakeNow: SmartWakeTarget?,
)

/**
 * What the watch registers with AlarmManager (pure, unit tested). The phone computed every
 * occurrence; the watch rings the ones it owns so it rings even with the phone out of reach.
 */
object SchedulePlanner {
    /** An owned occurrence up to this late still rings (watch was off, data arrived late). */
    const val MISSED_GRACE_MILLIS = 10 * 60_000L

    /** Smart wake is not started with less than this left before the alarm. */
    const val SMART_WAKE_MIN_LEFT_MILLIS = 2 * 60_000L

    fun owns(alarm: WearAlarm): Boolean = alarm.enabled && alarm.watchMode != WatchRingMode.PHONE_ONLY && alarm.nextOccurrenceAt != null

    fun plan(state: WatchState, now: Long): SchedulePlan {
        val triggers = ArrayList<WatchTrigger>()
        val due = ArrayList<WatchTrigger>()
        val book = state.rings

        fun ring(trigger: WatchTrigger, key: RingKey?, lateOk: Long) {
            if (key != null && book.isKnown(key)) return
            when {
                trigger.at > now -> triggers += trigger
                now - trigger.at <= lateOk -> due += trigger
            }
        }

        state.alarms?.alarms.orEmpty().filter(::owns).forEach { alarm ->
            val at = alarm.nextOccurrenceAt ?: return@forEach
            ring(WatchTrigger(TriggerType.ALARM, alarm.id, at, at), RingKey.alarm(alarm.id, at), MISSED_GRACE_MILLIS)
        }
        book.active.filter { it.phase == RingPhase.SNOOZED && it.snoozedUntil != null }.forEach { snoozed ->
            ring(WatchTrigger(TriggerType.SNOOZE, snoozed.seq, snoozed.snoozedUntil!!, snoozed.occurrenceAt), null, Long.MAX_VALUE)
        }
        state.nap?.let { nap ->
            ring(WatchTrigger(TriggerType.NAP, RingKey.LOCAL_NAP_ID, nap.until), RingKey.localNap(nap.until), Long.MAX_VALUE)
        }
        state.timers.filter { it.status == TimerStatus.RUNNING && it.endAt != null }.forEach { timer ->
            ring(WatchTrigger(TriggerType.TIMER, timer.id, timer.endAt!!), RingKey.localTimer(timer.id, timer.endAt), Long.MAX_VALUE)
        }

        var smartWakeNow: SmartWakeTarget? = null
        state.alarms?.alarms.orEmpty()
            .filter { it.enabled && it.smartWake && it.smartWakeWindowMinutes > 0 && it.nextOccurrenceAt != null }
            .sortedBy { it.nextOccurrenceAt }
            .forEach { alarm ->
                val occurrence = alarm.nextOccurrenceAt!!
                if (book.isKnown(RingKey.alarm(alarm.id, occurrence))) return@forEach
                val windowStart = occurrence - alarm.smartWakeWindowMinutes * 60_000L
                when {
                    windowStart > now -> triggers += WatchTrigger(TriggerType.SMART_WAKE, alarm.id, windowStart, occurrence)
                    now < occurrence - SMART_WAKE_MIN_LEFT_MILLIS && smartWakeNow == null -> {
                        val session = state.smartWake
                        val monitored = session != null && session.matches(alarm.id, occurrence) && session.isAlive(now)
                        val finished = state.lastSmartWake?.let { it.alarmId == alarm.id && it.occurrenceAt == occurrence } == true
                        if (!monitored && !finished) smartWakeNow = SmartWakeTarget(alarm.id, occurrence, windowStart)
                    }
                }
            }
        return SchedulePlan(triggers.sortedBy { it.at }, due.sortedBy { it.at }, smartWakeNow)
    }
}
