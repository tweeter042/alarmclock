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
    /** An alarm occurrence the watch rings itself (watch mode is not PHONE_ONLY); one per occurrence. */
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

    /**
     * Identity of the registration (a new time for the same identity replaces it). Every alarm
     * occurrence is its own registration; the others are one per id (snooze, timer, window).
     */
    val identity: String get() = if (type == TriggerType.ALARM) "alarm/$id/$occurrenceAt" else "${type.name.lowercase()}/$id"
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
 * occurrence; the watch rings the ones it owns so it rings even with the phone out of reach — all
 * the upcoming ones the phone sent (about a week), so a repeating alarm keeps ringing while the
 * phone is away. Past occurrences are dropped, a new ALARMS item replaces them all. An occurrence
 * the watch already rang or the phone already handled (RING_STARTED / RING_STOPPED: the ring book
 * knows it) is not registered again, so it never rings twice.
 */
object SchedulePlanner {
    /** An owned occurrence up to this late still rings (watch was off, data arrived late). */
    const val MISSED_GRACE_MILLIS = 10 * 60_000L

    /** Smart wake is not started with less than this left before the alarm. */
    const val SMART_WAKE_MIN_LEFT_MILLIS = 2 * 60_000L

    /**
     * At most this many alarm occurrences are registered at a time, the soonest first (Android
     * limits an app to 500 alarms; later ones are registered as earlier ones pass).
     */
    const val MAX_ALARM_TRIGGERS = 150

    fun owns(alarm: WearAlarm): Boolean = alarm.enabled && alarm.watchMode != WatchRingMode.PHONE_ONLY && alarm.occurrences().isNotEmpty()

    /**
     * [state] without the backup of a phone's nap ([LocalNap.phoneNap]) that is more than
     * [MISSED_GRACE_MILLIS] past its time and never rang here: the phone rang that nap, the watch
     * was off or restarting when the phone's news of it came, so the backup is over (and the Nap
     * screen must not show it). A backup that rings or rang keeps its entry, so that the phone's
     * late ring can still take it over; the watch's own nap always stays.
     */
    fun withoutStaleNapBackup(state: WatchState, now: Long): WatchState {
        val nap = state.nap ?: return state
        if (!nap.phoneNap || now - nap.ringsAt <= MISSED_GRACE_MILLIS || state.rings.isKnown(RingKey.localNap(nap.until))) return state
        return state.copy(nap = null)
    }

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

        state.alarms?.alarms.orEmpty().filter(::owns)
            .flatMap { alarm -> alarm.occurrences().map { at -> WatchTrigger(TriggerType.ALARM, alarm.id, at, at) } }
            .filter { it.at > now - MISSED_GRACE_MILLIS }
            .sortedBy { it.at }
            .take(MAX_ALARM_TRIGGERS)
            .forEach { trigger -> ring(trigger, RingKey.alarm(trigger.id, trigger.occurrenceAt), MISSED_GRACE_MILLIS) }
        book.active.filter { it.phase == RingPhase.SNOOZED && it.snoozedUntil != null }.forEach { snoozed ->
            ring(WatchTrigger(TriggerType.SNOOZE, snoozed.seq, snoozed.snoozedUntil!!, snoozed.occurrenceAt), null, Long.MAX_VALUE)
        }
        // The watch's own nap at its end, however late (it is the watch's alone); the backup of a
        // phone's nap a little later (LocalNap.ringsAt) and, like an owned alarm occurrence, at most
        // MISSED_GRACE_MILLIS late: the phone rang that nap, a watch that was off just missed the news.
        state.nap?.let { nap ->
            val lateOk = if (nap.phoneNap) MISSED_GRACE_MILLIS else Long.MAX_VALUE
            ring(WatchTrigger(TriggerType.NAP, RingKey.LOCAL_NAP_ID, nap.ringsAt, nap.until), RingKey.localNap(nap.until), lateOk)
        }
        state.timers.filter { it.status == TimerStatus.RUNNING && it.endAt != null }.forEach { timer ->
            ring(WatchTrigger(TriggerType.TIMER, timer.id, timer.endAt!!), RingKey.localTimer(timer.id, timer.endAt), Long.MAX_VALUE)
        }

        // The window of each smart-wake alarm's next occurrence that has not rung yet.
        var smartWakeNow: SmartWakeTarget? = null
        state.alarms?.alarms.orEmpty()
            .filter { it.enabled && it.smartWake && it.smartWakeWindowMinutes > 0 }
            .mapNotNull { alarm -> alarm.nextOccurrenceAfter(now) { book.isKnown(RingKey.alarm(alarm.id, it)) }?.let { alarm to it } }
            .sortedBy { (_, occurrence) -> occurrence }
            .forEach { (alarm, occurrence) ->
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
