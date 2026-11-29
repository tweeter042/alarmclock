package io.github.tweeter042.alarmclock.feature.widgets.intent

import io.github.tweeter042.alarmclock.core.model.time.AlarmTime

/**
 * A request made through the platform's `android.provider.AlarmClock` intents (Google Assistant,
 * other apps, `adb shell am start`), after [AlarmClockIntentParser] has validated it.
 */
sealed interface AlarmClockCommand {

    /**
     * ACTION_SET_ALARM. [time] null = no hour was given: open the editor of a new alarm
     * (EXTRA_SKIP_UI is ignored then, as the platform documents).
     */
    data class SetAlarm(
        val time: AlarmTime?,
        val label: String,
        /** ISO days (Monday = 1 … Sunday = 7); empty = rings once. */
        val days: Set<Int>,
        val ringtone: RingtoneRequest,
        /** EXTRA_VIBRATE; null = the alarm defaults decide. */
        val vibrate: Boolean?,
        val skipUi: Boolean,
    ) : AlarmClockCommand

    /** ACTION_SET_TIMER. [lengthSeconds] null = open the timer screen to set one. */
    data class SetTimer(val lengthSeconds: Int?, val label: String, val skipUi: Boolean) : AlarmClockCommand

    /** ACTION_SHOW_ALARMS. */
    data object ShowAlarms : AlarmClockCommand

    /** ACTION_SHOW_TIMERS. */
    data object ShowTimers : AlarmClockCommand

    /** ACTION_DISMISS_ALARM. */
    data class DismissAlarm(val search: AlarmSearch) : AlarmClockCommand

    /** ACTION_SNOOZE_ALARM. [minutes] = EXTRA_ALARM_SNOOZE_DURATION (null = the alarm's own snooze length). */
    data class SnoozeAlarm(val minutes: Int?) : AlarmClockCommand

    /** ACTION_DISMISS_TIMER: stops every timer that is ringing. */
    data object DismissTimers : AlarmClockCommand

    /** The request cannot be carried out as given. */
    data class Invalid(val reason: InvalidReason) : AlarmClockCommand
}

enum class InvalidReason {
    /** Not one of the AlarmClock actions. */
    UNKNOWN_ACTION,
    /** EXTRA_HOUR / EXTRA_MINUTES out of range. */
    INVALID_TIME,
    /** EXTRA_LENGTH outside 1…86400 seconds. */
    INVALID_LENGTH,
    /** EXTRA_ALARM_SNOOZE_DURATION outside 1…60 minutes. */
    INVALID_SNOOZE,
    /** An unknown EXTRA_ALARM_SEARCH_MODE, or the extras that search mode needs are missing. */
    INVALID_SEARCH,
}

/** What EXTRA_RINGTONE asked for. */
sealed interface RingtoneRequest {
    /** Not given (or not usable): the alarm defaults' sound. */
    data object Default : RingtoneRequest

    /** VALUE_RINGTONE_SILENT: no sound (vibration only, unless EXTRA_VIBRATE is false). */
    data object Silent : RingtoneRequest

    /** A content:// (or android.resource://) URI of a sound. */
    data class Uri(val uri: String) : RingtoneRequest
}

/** How ACTION_DISMISS_ALARM picks its alarm (EXTRA_ALARM_SEARCH_MODE). */
sealed interface AlarmSearch {
    /** No search mode: the ringing alarm, else the only upcoming one (several = let the user choose). */
    data object Unspecified : AlarmSearch

    /** ALARM_SEARCH_MODE_NEXT: the ringing alarm, else the one that rings next. */
    data object Next : AlarmSearch

    /** ALARM_SEARCH_MODE_ALL. */
    data object All : AlarmSearch

    /** ALARM_SEARCH_MODE_LABEL: labels that contain [text] (case-insensitive). */
    data class Label(val text: String) : AlarmSearch

    /**
     * ALARM_SEARCH_MODE_TIME. An [hour] of 0 or 13–23 is a 24-hour time; 1–12 is read with [isPm]
     * (false = AM, true = PM). Without [isPm] an hour of 1–12 is ambiguous (the platform asks the
     * app to let the user clarify), so both the AM and the PM time match.
     */
    data class Time(val hour: Int?, val minute: Int?, val isPm: Boolean?) : AlarmSearch {
        /** Hours (0–23) this search accepts; null = any hour. */
        fun hours(): Set<Int>? {
            val h = hour ?: return when (isPm) {
                null -> null
                false -> (0..11).toSet()
                true -> (12..23).toSet()
            }
            if (h == 0 || h > 12) return setOf(h)
            return when (isPm) {
                null -> setOf(h % 12, h % 12 + 12)
                false -> setOf(h % 12)
                true -> setOf(h % 12 + 12)
            }
        }

        fun matches(time: AlarmTime): Boolean {
            val hours = hours()
            return (hours == null || time.hour in hours) && (minute == null || time.minute == minute)
        }
    }
}
