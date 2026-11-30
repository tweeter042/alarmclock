package io.github.tweeter042.alarmclock.feature.widgets.intent

import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.widgets.common.Extras
import io.github.tweeter042.alarmclock.feature.widgets.common.boolean
import io.github.tweeter042.alarmclock.feature.widgets.common.int
import io.github.tweeter042.alarmclock.feature.widgets.common.intList
import io.github.tweeter042.alarmclock.feature.widgets.common.string

/** The `android.provider.AlarmClock` action and extra names (same values as the platform constants). */
object AlarmClockApi {
    const val ACTION_SET_ALARM = "android.intent.action.SET_ALARM"
    const val ACTION_SET_TIMER = "android.intent.action.SET_TIMER"
    const val ACTION_SHOW_ALARMS = "android.intent.action.SHOW_ALARMS"
    const val ACTION_SHOW_TIMERS = "android.intent.action.SHOW_TIMERS"
    const val ACTION_DISMISS_ALARM = "android.intent.action.DISMISS_ALARM"
    const val ACTION_SNOOZE_ALARM = "android.intent.action.SNOOZE_ALARM"
    const val ACTION_DISMISS_TIMER = "android.intent.action.DISMISS_TIMER"

    const val EXTRA_HOUR = "android.intent.extra.alarm.HOUR"
    const val EXTRA_MINUTES = "android.intent.extra.alarm.MINUTES"
    const val EXTRA_MESSAGE = "android.intent.extra.alarm.MESSAGE"
    const val EXTRA_DAYS = "android.intent.extra.alarm.DAYS"
    const val EXTRA_RINGTONE = "android.intent.extra.alarm.RINGTONE"
    const val EXTRA_VIBRATE = "android.intent.extra.alarm.VIBRATE"
    const val EXTRA_SKIP_UI = "android.intent.extra.alarm.SKIP_UI"
    const val EXTRA_LENGTH = "android.intent.extra.alarm.LENGTH"
    const val EXTRA_ALARM_SEARCH_MODE = "android.intent.extra.alarm.SEARCH_MODE"
    const val EXTRA_IS_PM = "android.intent.extra.alarm.IS_PM"
    const val EXTRA_ALARM_SNOOZE_DURATION = "android.intent.extra.alarm.SNOOZE_DURATION"

    const val VALUE_RINGTONE_SILENT = "silent"
    const val ALARM_SEARCH_MODE_TIME = "android.time"
    const val ALARM_SEARCH_MODE_NEXT = "android.next"
    const val ALARM_SEARCH_MODE_ALL = "android.all"
    const val ALARM_SEARCH_MODE_LABEL = "android.label"

    /**
     * Actions that change alarms or timers: the caller must hold
     * `com.android.alarm.permission.SET_ALARM`. Only [AlarmClockIntentActivity] handles them, and
     * its manifest entry requires that permission; SHOW_ALARMS and SHOW_TIMERS need none
     * ([ShowAlarmClockScreens]).
     */
    val PROTECTED_ACTIONS: Set<String> = setOf(
        ACTION_SET_ALARM, ACTION_SET_TIMER, ACTION_DISMISS_ALARM, ACTION_SNOOZE_ALARM, ACTION_DISMISS_TIMER,
    )
}

/**
 * Turns an AlarmClock intent (action + extras) into an [AlarmClockCommand]. Pure and unit tested;
 * it never throws, whatever the extras hold.
 *
 * - EXTRA_DAYS holds `java.util.Calendar` days (SUNDAY = 1 … SATURDAY = 7); they become ISO days.
 * - EXTRA_MINUTES defaults to 0 when only an hour is given.
 * - EXTRA_RINGTONE: "silent", or a content:// / android.resource:// URI; anything else (file paths,
 *   web links) is ignored for safety and the default sound is used.
 * - Labels are trimmed and limited to [MAX_LABEL_LENGTH] characters.
 */
object AlarmClockIntentParser {
    const val MAX_LABEL_LENGTH = 60
    const val MAX_TIMER_SECONDS = 86_400
    const val MAX_SNOOZE_MINUTES = 60

    fun parse(action: String?, extras: Extras): AlarmClockCommand = when (action) {
        AlarmClockApi.ACTION_SET_ALARM -> setAlarm(extras)
        AlarmClockApi.ACTION_SET_TIMER -> setTimer(extras)
        AlarmClockApi.ACTION_SHOW_ALARMS -> AlarmClockCommand.ShowAlarms
        AlarmClockApi.ACTION_SHOW_TIMERS -> AlarmClockCommand.ShowTimers
        AlarmClockApi.ACTION_DISMISS_ALARM -> dismissAlarm(extras)
        AlarmClockApi.ACTION_SNOOZE_ALARM -> snoozeAlarm(extras)
        AlarmClockApi.ACTION_DISMISS_TIMER -> AlarmClockCommand.DismissTimers
        else -> AlarmClockCommand.Invalid(InvalidReason.UNKNOWN_ACTION)
    }

    private fun setAlarm(extras: Extras): AlarmClockCommand {
        val label = label(extras)
        val days = extras.intList(AlarmClockApi.EXTRA_DAYS).orEmpty().mapNotNull(::calendarDayToIso).toSet()
        val ringtone = ringtone(extras.string(AlarmClockApi.EXTRA_RINGTONE))
        val vibrate = extras.boolean(AlarmClockApi.EXTRA_VIBRATE)
        val skipUi = extras.boolean(AlarmClockApi.EXTRA_SKIP_UI) ?: false
        val time = if (AlarmClockApi.EXTRA_HOUR in extras) {
            val hour = extras.int(AlarmClockApi.EXTRA_HOUR)
            val minute = if (AlarmClockApi.EXTRA_MINUTES in extras) extras.int(AlarmClockApi.EXTRA_MINUTES) else 0
            if (hour == null || hour !in 0..23 || minute == null || minute !in 0..59) {
                return AlarmClockCommand.Invalid(InvalidReason.INVALID_TIME)
            }
            AlarmTime(hour, minute)
        } else {
            null
        }
        return AlarmClockCommand.SetAlarm(time, label, days, ringtone, vibrate, skipUi)
    }

    private fun setTimer(extras: Extras): AlarmClockCommand {
        val skipUi = extras.boolean(AlarmClockApi.EXTRA_SKIP_UI) ?: false
        val length = if (AlarmClockApi.EXTRA_LENGTH in extras) {
            extras.int(AlarmClockApi.EXTRA_LENGTH)?.takeIf { it in 1..MAX_TIMER_SECONDS }
                ?: return AlarmClockCommand.Invalid(InvalidReason.INVALID_LENGTH)
        } else {
            null
        }
        return AlarmClockCommand.SetTimer(length, label(extras), skipUi)
    }

    private fun dismissAlarm(extras: Extras): AlarmClockCommand {
        val mode = extras.string(AlarmClockApi.EXTRA_ALARM_SEARCH_MODE)?.trim()
        val search = when (mode) {
            null, "" -> AlarmSearch.Unspecified
            AlarmClockApi.ALARM_SEARCH_MODE_NEXT -> AlarmSearch.Next
            AlarmClockApi.ALARM_SEARCH_MODE_ALL -> AlarmSearch.All
            AlarmClockApi.ALARM_SEARCH_MODE_LABEL -> {
                val text = extras.string(AlarmClockApi.EXTRA_MESSAGE)?.trim().orEmpty()
                if (text.isEmpty()) return AlarmClockCommand.Invalid(InvalidReason.INVALID_SEARCH)
                AlarmSearch.Label(text)
            }
            AlarmClockApi.ALARM_SEARCH_MODE_TIME -> {
                val hasHour = AlarmClockApi.EXTRA_HOUR in extras
                val hasMinutes = AlarmClockApi.EXTRA_MINUTES in extras
                val isPm = extras.boolean(AlarmClockApi.EXTRA_IS_PM)
                val hour = if (hasHour) extras.int(AlarmClockApi.EXTRA_HOUR) ?: return invalidSearch() else null
                val minute = if (hasMinutes) extras.int(AlarmClockApi.EXTRA_MINUTES) ?: return invalidSearch() else null
                if (hour != null && hour !in 0..23) return invalidSearch()
                if (minute != null && minute !in 0..59) return invalidSearch()
                // The platform requires at least one of hour, minutes and AM/PM in this mode.
                if (hour == null && minute == null && isPm == null) return invalidSearch()
                AlarmSearch.Time(hour, minute, isPm)
            }
            else -> return invalidSearch()
        }
        return AlarmClockCommand.DismissAlarm(search)
    }

    private fun snoozeAlarm(extras: Extras): AlarmClockCommand {
        if (AlarmClockApi.EXTRA_ALARM_SNOOZE_DURATION !in extras) return AlarmClockCommand.SnoozeAlarm(null)
        val minutes = extras.int(AlarmClockApi.EXTRA_ALARM_SNOOZE_DURATION)?.takeIf { it in 1..MAX_SNOOZE_MINUTES }
            ?: return AlarmClockCommand.Invalid(InvalidReason.INVALID_SNOOZE)
        return AlarmClockCommand.SnoozeAlarm(minutes)
    }

    private fun invalidSearch() = AlarmClockCommand.Invalid(InvalidReason.INVALID_SEARCH)

    private fun label(extras: Extras): String =
        extras.string(AlarmClockApi.EXTRA_MESSAGE)
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.take(MAX_LABEL_LENGTH)
            ?.trim()
            .orEmpty()

    private fun ringtone(value: String?): RingtoneRequest {
        val text = value?.trim().orEmpty()
        return when {
            text.isEmpty() -> RingtoneRequest.Default
            text.equals(AlarmClockApi.VALUE_RINGTONE_SILENT, ignoreCase = true) -> RingtoneRequest.Silent
            text.startsWith("content://", ignoreCase = true) || text.startsWith("android.resource://", ignoreCase = true) ->
                RingtoneRequest.Uri(text)
            else -> RingtoneRequest.Default
        }
    }

    /** java.util.Calendar day (SUNDAY = 1 … SATURDAY = 7) → ISO day (MONDAY = 1 … SUNDAY = 7). */
    fun calendarDayToIso(day: Int): Int? = when (day) {
        1 -> 7
        in 2..7 -> day - 1
        else -> null
    }
}
