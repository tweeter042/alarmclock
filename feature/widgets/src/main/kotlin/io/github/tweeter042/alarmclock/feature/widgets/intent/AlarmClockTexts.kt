package io.github.tweeter042.alarmclock.feature.widgets.intent

import android.content.Context
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.feature.widgets.R
import java.time.ZoneId

/** The user-facing text of an [AlarmClockMessage] (toast or voice reply), in the app language. */
internal class AlarmClockTexts(
    private val context: Context,
    private val formatters: UiFormatters,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: Long = System.currentTimeMillis(),
) {
    fun text(message: AlarmClockMessage?): String? = when (message) {
        null -> null
        is AlarmClockMessage.AlarmSet -> {
            val at = message.ringsAt?.let { formatters.time.dayAndTime(it, zone, now) } ?: formatters.time.time(message.time)
            context.getString(R.string.widget_msg_alarm_set, at)
        }
        is AlarmClockMessage.TimerStarted -> {
            val length = formatters.duration.durationWithSeconds(message.durationMs)
            if (message.label.isBlank()) {
                context.getString(R.string.widget_msg_timer_started, length)
            } else {
                context.getString(R.string.widget_msg_timer_started_named, message.label, length)
            }
        }
        is AlarmClockMessage.AlarmsDismissed -> when {
            message.count == 1 && message.time != null ->
                context.getString(R.string.widget_msg_alarm_dismissed, formatters.time.time(message.time))
            // Counts in the user's numerals, like the times in the other messages.
            else -> formatters.time.localize(context.resources.getQuantityString(R.plurals.widget_msg_alarms_dismissed, message.count, message.count))
        }
        AlarmClockMessage.NothingToDismiss -> context.getString(R.string.widget_msg_nothing_to_dismiss)
        is AlarmClockMessage.ChooseAlarm -> context.getString(R.string.widget_msg_choose_alarm)
        is AlarmClockMessage.TooFarAhead -> context.getString(R.string.widget_msg_too_far_ahead, formatters.time.time(message.time))
        AlarmClockMessage.MissionRequired -> context.getString(R.string.widget_msg_mission_required)
        is AlarmClockMessage.Snoozed -> message.until
            ?.let { context.getString(R.string.widget_msg_snoozed_until, formatters.time.time(it, zone)) }
            ?: context.getString(R.string.widget_msg_snoozed)
        AlarmClockMessage.NothingToSnooze -> context.getString(R.string.widget_msg_nothing_ringing)
        AlarmClockMessage.SnoozeNotAllowed -> context.getString(R.string.widget_msg_snooze_not_allowed)
        is AlarmClockMessage.TimersDismissed ->
            formatters.time.localize(context.resources.getQuantityString(R.plurals.widget_msg_timers_stopped, message.count, message.count))
        AlarmClockMessage.NoTimerRinging -> context.getString(R.string.widget_msg_no_timer_ringing)
        is AlarmClockMessage.Invalid -> context.getString(
            when (message.reason) {
                InvalidReason.UNKNOWN_ACTION -> R.string.widget_msg_unsupported
                InvalidReason.INVALID_TIME -> R.string.widget_msg_invalid_time
                InvalidReason.INVALID_LENGTH -> R.string.widget_msg_invalid_length
                InvalidReason.INVALID_SNOOZE -> R.string.widget_msg_invalid_snooze
                InvalidReason.INVALID_SEARCH -> R.string.widget_msg_invalid_search
            },
        )
        AlarmClockMessage.Failed -> context.getString(R.string.widget_msg_failed)
    }
}
