package io.github.tweeter042.alarmclock.feature.alarms.details

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import io.github.tweeter042.alarmclock.core.designsystem.component.AppHoverCard
import io.github.tweeter042.alarmclock.core.designsystem.component.HoverCardLine
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.ui.LocalAppSettings
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsTestTags

/** The S Pen / mouse hover card of [details], in the current theme. */
@Composable
internal fun AlarmHoverCard(details: AlarmDetails, modifier: Modifier = Modifier) {
    AppHoverCard(
        title = details.title,
        subtitle = details.subtitle,
        lines = details.lines.map { HoverCardLine(it.text, it.icon(), it.emphasized) },
        numerals = LocalRegionSettings.current.numerals,
        modifier = modifier.testTag(AlarmsTestTags.HOVER_CARD),
    )
}

/** [AlarmDetailsFormatter] in the current language and region settings. */
@Composable
internal fun rememberAlarmDetailsFormatter(): AlarmDetailsFormatter {
    val formatters = rememberUiFormatters()
    return remember(formatters) { AlarmDetailsFormatter(formatters) }
}

/** The hover card of a row of the alarm list (see [AlarmDetailsFormatter.alarm]). */
@Composable
internal fun AlarmRowHoverCard(alarm: Alarm, nextRingAt: Long?, snoozedUntil: Long?, list: AlarmListContext, nowMillis: Long) {
    val formatter = rememberAlarmDetailsFormatter()
    val zone = rememberZone()
    val settings = LocalAppSettings.current
    val details = remember(formatter, alarm, nextRingAt, snoozedUntil, list, nowMillis, zone, settings) {
        formatter.alarm(alarm, nextRingAt, settings, nowMillis, zone, list, snoozedUntil)
    }
    AlarmHoverCard(details)
}

/**
 * The hover card of the next ring the list's header names: an alarm of [list] (also the end of
 * its snooze, [snoozedUntil]) or one that a rule of [calendarRules] set (see
 * [AlarmDetailsFormatter.next]).
 */
@Composable
internal fun NextAlarmHoverCard(
    next: NextAlarm,
    list: AlarmListContext,
    calendarRules: List<CalendarAlarmRule>,
    snoozedUntil: Long?,
    nowMillis: Long,
) {
    val formatter = rememberAlarmDetailsFormatter()
    val zone = rememberZone()
    val settings = LocalAppSettings.current
    val details = remember(formatter, next, list, calendarRules, snoozedUntil, nowMillis, zone, settings) {
        formatter.next(next, settings, nowMillis, zone, list, calendarRules, snoozedUntil)
    }
    AlarmHoverCard(details)
}

@Composable
private fun DetailLine.icon(): ImageVector = when (kind) {
    DetailKind.NEXT_RING -> AppIcons.AlarmOn
    DetailKind.SNOOZED -> AppIcons.Snooze
    DetailKind.SKIPPED, DetailKind.NOT_RINGING -> AppIcons.AlarmOff
    DetailKind.REPEAT -> AppIcons.Repeat
    DetailKind.CALENDAR -> AppIcons.Calendar
    DetailKind.NAP -> AppIcons.Nap
    DetailKind.SOUND -> AppIcons.Music
    DetailKind.VIBRATION -> AppIcons.Vibration
    DetailKind.SNOOZE -> AppIcons.Snooze
    DetailKind.MISSION -> mission?.icon() ?: AppIcons.Mission
    DetailKind.DELETES_ITSELF -> AppIcons.Delete
    DetailKind.SMART_WAKE -> AppIcons.Sensors
    DetailKind.SUNRISE -> AppIcons.Sunrise
    DetailKind.WATCH -> AppIcons.Watch
    DetailKind.WEATHER -> AppIcons.Rain
    DetailKind.BEDTIME -> AppIcons.Bedtime
    DetailKind.AWAKE_CHECK -> AppIcons.CheckCircle
    DetailKind.BRIEFING -> AppIcons.Speaker
    DetailKind.SCENE -> AppIcons.Home
    DetailKind.AFTER_DISMISS -> AppIcons.Coffee
    DetailKind.ANTI_CHEAT -> AppIcons.Shield
    DetailKind.MORE -> AppIcons.More
}

/** The same symbols as the missions editor. */
@Composable
private fun MissionType.icon(): ImageVector = when (this) {
    MissionType.MATH -> AppIcons.Math
    MissionType.SHAKE -> AppIcons.Shake
    MissionType.BARCODE -> AppIcons.QrCode
    MissionType.PHOTO -> AppIcons.Camera
    MissionType.STEPS -> AppIcons.Steps
    MissionType.TYPING -> AppIcons.Keyboard
    MissionType.MEMORY -> AppIcons.Memory
    MissionType.HANDWRITING -> AppIcons.Handwriting
}
