package io.github.tweeter042.alarmclock.feature.widgets.glance

import android.content.Context
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.model.NextAlarmDisplay
import io.github.tweeter042.alarmclock.feature.widgets.model.SkipAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId

/**
 * Sample content for the widget picker's generated previews (in the user's theme and language)
 * and the screenshot tests: a weekday 7:00 alarm and a few presets.
 */
internal object WidgetSamples {

    /** The user's settings if they can be read quickly, else the defaults. */
    suspend fun settings(context: Context): AppSettings = try {
        withTimeoutOrNull(1_500L) { context.appGraph().settings.current() } ?: AppSettings()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppSettings()
    }

    /** Tomorrow at 7:00. */
    fun nextTriggerAt(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atTime(7, 0).atZone(zone).toInstant().toEpochMilli()

    fun next(context: Context, now: Long): NextAlarm =
        NextAlarm(RingKind.ALARM, sourceId = 1L, triggerAt = nextTriggerAt(now), label = context.getString(R.string.widget_sample_work))

    fun nextAlarm(context: Context, now: Long, zone: ZoneId = ZoneId.systemDefault()): NextAlarmDisplay.Upcoming {
        val at = nextTriggerAt(now, zone)
        return NextAlarmDisplay.Upcoming(
            kind = RingKind.ALARM,
            sourceId = 1L,
            triggerAt = at,
            time = AlarmTime(7, 0),
            label = context.getString(R.string.widget_sample_work),
            skip = SkipAction.SKIP,
            snoozed = false,
            skippedEarlier = null,
            remainingMillis = (at - now).coerceAtLeast(0L),
        )
    }

    fun alarms(context: Context): List<Alarm> = listOf(
        Alarm(id = 1, enabled = true, time = AlarmTime(6, 30), label = context.getString(R.string.widget_sample_gym), repeat = RepeatRule.Weekly(setOf(1, 3, 5))),
        Alarm(id = 2, enabled = true, time = AlarmTime(7, 0), label = context.getString(R.string.widget_sample_work), repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS)),
        Alarm(id = 3, enabled = false, time = AlarmTime(9, 0), repeat = RepeatRule.Weekly(IsoDays.WEEKEND)),
    )

    fun presets(context: Context): List<TimerPreset> = listOf(
        TimerPreset(id = 1, label = context.getString(R.string.widget_sample_tea), durationMs = 3 * 60_000L, sortOrder = 0),
        TimerPreset(id = 2, label = "", durationMs = 5 * 60_000L, sortOrder = 1),
        TimerPreset(id = 3, label = "", durationMs = 10 * 60_000L, sortOrder = 2),
        TimerPreset(id = 4, label = "", durationMs = 15 * 60_000L, sortOrder = 3),
        TimerPreset(id = 5, label = "", durationMs = 30 * 60_000L, sortOrder = 4),
        TimerPreset(id = 6, label = "", durationMs = 60 * 60_000L, sortOrder = 5),
    )
}
