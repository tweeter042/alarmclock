package io.github.tweeter042.alarmclock.feature.sleep.bedtime

import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.entity.SleepLog
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeSchedule.HOUR_MILLIS
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeSchedule.MINUTE_MILLIS
import kotlin.math.abs

/** The system's interruption filter (NotificationManager.INTERRUPTION_FILTER_*), as a pure value. */
enum class InterruptionMode {
    /** Do Not Disturb is off. */
    ALL,

    /** Priority only: the user's exceptions (alarms, starred contacts, …) get through. */
    PRIORITY,

    /** Alarms only. */
    ALARMS,

    /** Total silence (alarms are muted too). */
    NONE,

    UNKNOWN,
}

/** What to do with Do Not Disturb at bedtime. */
sealed interface BedtimeDndDecision {
    /** Turn Do Not Disturb on with [mode] and remember that we did. */
    data class Enable(val mode: InterruptionMode) : BedtimeDndDecision

    /** The user did not ask for it. */
    data object NotRequested : BedtimeDndDecision

    /** The user asked for it but has not granted notification-policy access. */
    data object NoAccess : BedtimeDndDecision

    /** Do Not Disturb (or another mode) is already on: leave the user's choice alone. */
    data object AlreadyActive : BedtimeDndDecision
}

/** What to do with Do Not Disturb when the night is over. */
enum class WakeDndDecision {
    /** We turned it on and nothing changed since: turn it off again. */
    RESTORE,

    /** The user changed Do Not Disturb in the meantime: keep their choice, forget ours. */
    FORGET,

    /** Nothing of ours to undo (or the user wants it to stay on). */
    NOTHING,
}

/**
 * Do Not Disturb at bedtime (pure; JVM tested). Alarms must keep ringing: when the user's
 * priority policy lets alarms through we use "priority only" (their exceptions still work),
 * otherwise "alarms only", which never mutes alarms. We never override a mode that is already
 * on, and only undo what we switched on ourselves.
 */
object DndDecisions {

    fun atBedtime(
        requested: Boolean,
        accessGranted: Boolean,
        current: InterruptionMode,
        alarmsAllowedInPriority: Boolean,
    ): BedtimeDndDecision = when {
        !requested -> BedtimeDndDecision.NotRequested
        !accessGranted -> BedtimeDndDecision.NoAccess
        current != InterruptionMode.ALL -> BedtimeDndDecision.AlreadyActive
        alarmsAllowedInPriority -> BedtimeDndDecision.Enable(InterruptionMode.PRIORITY)
        else -> BedtimeDndDecision.Enable(InterruptionMode.ALARMS)
    }

    /**
     * @param ownedMode the mode we switched on at bedtime (null = we did not).
     * @param restoreRequested `BedtimeSettings.disableDndAtAlarm`.
     */
    fun atWake(restoreRequested: Boolean, ownedMode: InterruptionMode?, current: InterruptionMode, accessGranted: Boolean): WakeDndDecision = when {
        ownedMode == null -> WakeDndDecision.NOTHING
        current == InterruptionMode.ALL -> WakeDndDecision.FORGET
        current != ownedMode -> WakeDndDecision.FORGET
        !restoreRequested -> WakeDndDecision.NOTHING
        !accessGranted -> WakeDndDecision.FORGET
        else -> WakeDndDecision.RESTORE
    }

    /** Rings that end the night: real wake-up alarms, not timers, tests or naps. */
    fun endsTheNight(kind: RingKind, outcome: RingOutcome): Boolean =
        kind in NIGHT_ENDING_KINDS && outcome in NIGHT_ENDING_OUTCOMES

    private val NIGHT_ENDING_KINDS = setOf(RingKind.ALARM, RingKind.CALENDAR)
    private val NIGHT_ENDING_OUTCOMES = setOf(
        RingOutcome.DISMISSED,
        RingOutcome.DISMISSED_ON_WATCH,
        RingOutcome.AUTO_DISMISSED,
        RingOutcome.DISMISSED_IN_ADVANCE,
    )
}

/** Battery check at bedtime (pure). */
object BatteryDecisions {
    /** Sane bounds for the threshold (settings.reliability.lowBatteryPercent), so it never warns every night. */
    val THRESHOLD_RANGE = 5..50

    /** Warn when the check is on, the level is known, below [thresholdPercent] and the phone is not charging. */
    fun shouldWarn(enabled: Boolean, levelPercent: Int?, charging: Boolean, thresholdPercent: Int): Boolean =
        enabled && levelPercent != null && !charging && levelPercent < thresholdPercent.coerceIn(THRESHOLD_RANGE)
}

/** The night that starts at a bedtime (pure). */
object NightPlan {
    /** An alarm counts as "the morning alarm" when it rings at most this long after bedtime. */
    const val MAX_NIGHT_MILLIS = 18 * HOUR_MILLIS

    /** Our Do Not Disturb is switched off this long after the morning alarm if that alarm never finishes. */
    const val DND_SAFETY_MARGIN_MILLIS = 3 * HOUR_MILLIS

    /** The morning alarm after [bedtimeAt], if [next] rings within the night. */
    fun morningAlarmAt(bedtimeAt: Long, next: NextAlarm?): Long? {
        val at = next?.takeIf { it.kind != RingKind.TIMER }?.triggerAt ?: return null
        return at.takeIf { it > bedtimeAt && it - bedtimeAt <= MAX_NIGHT_MILLIS }
    }

    /** When the user is expected to get up: the morning alarm, else bedtime + sleep goal. */
    fun expectedWake(bedtimeAt: Long, next: NextAlarm?, goalMinutes: Int): Long =
        morningAlarmAt(bedtimeAt, next) ?: (bedtimeAt + goalMinutes.coerceIn(60, 16 * 60) * MINUTE_MILLIS)

    /**
     * When our Do Not Disturb is switched off at the latest: a few hours after the morning alarm
     * (the alarm's dismissal normally does it first), or at the end of the sleep goal without one.
     */
    fun dndRestoreAt(bedtimeAt: Long, next: NextAlarm?, goalMinutes: Int): Long {
        val alarm = morningAlarmAt(bedtimeAt, next)
        return if (alarm != null) alarm + DND_SAFETY_MARGIN_MILLIS else expectedWake(bedtimeAt, null, goalMinutes)
    }

    /** True if [logs] already hold the sleep log for the bedtime at [bedtimeAt] (a trigger may fire twice). */
    fun alreadyLogged(logs: List<SleepLog>, bedtimeAt: Long): Boolean =
        logs.any { log -> log.bedtimeAt != null && abs(log.bedtimeAt!! - bedtimeAt) < MINUTE_MILLIS }
}
