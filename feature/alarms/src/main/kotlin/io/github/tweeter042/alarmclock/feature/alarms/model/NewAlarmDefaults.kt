package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import java.time.LocalTime

/** How a new alarm starts out (pure; unit tested). */
object NewAlarmDefaults {

    /** The next full or half hour strictly after [now]: 07:10 → 07:30, 07:30 → 08:00, 23:45 → 00:00. */
    fun nextRoundHalfHour(now: LocalTime): AlarmTime {
        val minuteOfDay = now.hour * 60 + now.minute
        val next = (minuteOfDay / 30 + 1) * 30
        return AlarmTime.fromMinuteOfDay(next)
    }

    /** The preset time from a route or intent (-1 = none), if both parts are valid. */
    fun presetTime(presetHour: Int, presetMinute: Int): AlarmTime? =
        if (presetHour in 0..23 && presetMinute in 0..59) AlarmTime(presetHour, presetMinute) else null

    /**
     * A new, unsaved alarm built from the user's defaults (Settings › Alarm defaults): sound,
     * vibration, snooze, missions and everything else come from [defaults]; the id, label, skip and
     * timestamps are reset, the alarm is on, and the time is [preset] or the next round half hour.
     * A one-time default with a fixed date would be stale, so it rings at the next occurrence.
     * Templates never delete themselves after use, and neither does a new alarm made from one.
     */
    fun newAlarm(defaults: Alarm, preset: AlarmTime?, now: LocalTime): Alarm {
        val repeat = when (val rule = RepeatPresets.normalize(defaults.repeat)) {
            is RepeatRule.Once -> RepeatRule.Once()
            is RepeatRule.SpecificDates -> RepeatRule.Once()
            else -> rule
        }
        return defaults.copy(
            id = 0L,
            enabled = true,
            time = preset ?: nextRoundHalfHour(now),
            label = "",
            repeat = repeat,
            skippedOccurrenceAt = null,
            createdAt = 0L,
            updatedAt = 0L,
            deleteAfterDismiss = false,
        )
    }
}
