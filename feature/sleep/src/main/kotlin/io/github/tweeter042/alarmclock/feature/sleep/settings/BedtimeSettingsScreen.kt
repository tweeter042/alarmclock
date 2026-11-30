package io.github.tweeter042.alarmclock.feature.sleep.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSlider
import io.github.tweeter042.alarmclock.core.designsystem.component.DayOfWeekSelector
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.permission.NotificationPermissionCard
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.sleep.R
import io.github.tweeter042.alarmclock.feature.sleep.SleepTestTags
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeController
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeSchedule
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeTriggerKind
import io.github.tweeter042.alarmclock.feature.sleep.ui.FieldLabel
import io.github.tweeter042.alarmclock.feature.sleep.ui.Group
import io.github.tweeter042.alarmclock.feature.sleep.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.sleep.ui.HelpText
import io.github.tweeter042.alarmclock.feature.sleep.ui.InfoCard
import io.github.tweeter042.alarmclock.feature.sleep.ui.SleepScaffold
import io.github.tweeter042.alarmclock.feature.sleep.ui.thaiSafe
import kotlin.math.roundToInt

internal class BedtimeActions(
    val onBack: () -> Unit = {},
    val onUpdate: ((BedtimeSettings) -> BedtimeSettings) -> Unit = {},
    val onEditTime: () -> Unit = {},
    val onEditGoal: () -> Unit = {},
    val onEditReminder: () -> Unit = {},
    val onOpenDndAccess: () -> Unit = {},
)

/**
 * Settings › Bedtime: the reminder (time, days, goal, how long before) and what happens at
 * bedtime (Do Not Disturb, battery check, dimming SmartThings lights). [lightsPicker] is the
 * SmartThings device picker of feature:connected (a slot, so screenshots can show a stand-in).
 */
@Composable
internal fun BedtimeSettingsScreen(
    state: BedtimeUiState,
    actions: BedtimeActions,
    lightsPicker: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val f = rememberUiFormatters()
    val bedtime = state.bedtime
    val update = actions.onUpdate
    SleepScaffold(
        title = stringResource(R.string.sleep_bedtime_title),
        subtitle = nextNotice(bedtime, f),
        onBack = actions.onBack,
        modifier = modifier,
        testTag = SleepTestTags.BEDTIME,
    ) {
        if (bedtime.enabled) item(key = "notifications") { NotificationPermissionCard() }
        item(key = "enable") {
            Group(title = null) {
                SettingsSwitchRow(
                    title = stringResource(R.string.sleep_bedtime_enable),
                    checked = bedtime.enabled,
                    onCheckedChange = { on -> update { it.copy(enabled = on) } },
                    summary = stringResource(R.string.sleep_bedtime_enable_summary),
                    icon = AppIcons.Bedtime,
                )
            }
        }
        item(key = "schedule") {
            Group(title = stringResource(R.string.sleep_bedtime_section_schedule)) {
                SettingsValueRow(
                    title = stringResource(R.string.sleep_bedtime_time),
                    value = f.time.time(bedtime.time),
                    onClick = actions.onEditTime,
                    icon = AppIcons.Schedule,
                )
                GroupDivider()
                FieldLabel(stringResource(R.string.sleep_bedtime_days))
                DayOfWeekSelector(
                    selectedDays = bedtime.days,
                    onSelectedDaysChange = { days -> update { it.copy(days = days) } },
                    firstDayOfWeek = LocalRegionSettings.current.firstDayOfWeek,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.xs),
                )
                if (bedtime.days.isEmpty()) {
                    HelpText(stringResource(R.string.sleep_bedtime_days_none), color = AppTheme.colors.error)
                }
                Spacer(Modifier.height(AppTheme.spacing.sm))
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.sleep_bedtime_goal),
                    value = f.duration.duration(bedtime.sleepGoalMinutes * MINUTE),
                    onClick = actions.onEditGoal,
                    icon = AppIcons.Star,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.sleep_bedtime_reminder),
                    value = reminderLabel(BedtimeSchedule.reminderLeadMinutes(bedtime), f),
                    onClick = actions.onEditReminder,
                    icon = AppIcons.Notifications,
                )
            }
        }
        item(key = "at_bedtime") {
            Group(title = stringResource(R.string.sleep_bedtime_section_at_bedtime), footer = stringResource(R.string.sleep_bedtime_footer)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.sleep_bedtime_dnd),
                    checked = bedtime.enableDnd,
                    onCheckedChange = { on -> update { it.copy(enableDnd = on) } },
                    summary = stringResource(R.string.sleep_bedtime_dnd_summary),
                    icon = AppIcons.DoNotDisturb,
                )
                if (bedtime.enableDnd && !state.dndAccess) {
                    InfoCard(
                        title = stringResource(R.string.sleep_bedtime_dnd_access_title),
                        body = stringResource(R.string.sleep_bedtime_dnd_access_body),
                        icon = AppIcons.Warning,
                        variant = AppCardVariant.Emphasis,
                        modifier = Modifier.padding(horizontal = AppTheme.spacing.md, vertical = AppTheme.spacing.xs),
                    ) {
                        AppButton(
                            text = stringResource(R.string.sleep_bedtime_dnd_access_action),
                            onClick = actions.onOpenDndAccess,
                            size = AppButtonSize.Small,
                            leadingIcon = AppIcons.Settings,
                        )
                    }
                }
                SettingsSwitchRow(
                    title = stringResource(R.string.sleep_bedtime_dnd_off_at_alarm),
                    checked = bedtime.disableDndAtAlarm,
                    onCheckedChange = { on -> update { it.copy(disableDndAtAlarm = on) } },
                    summary = stringResource(R.string.sleep_bedtime_dnd_off_summary),
                    icon = AppIcons.AlarmOff,
                    enabled = bedtime.enableDnd,
                )
                GroupDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.sleep_bedtime_battery),
                    checked = bedtime.batteryCheck,
                    onCheckedChange = { on -> update { it.copy(batteryCheck = on) } },
                    summary = stringResource(R.string.sleep_bedtime_battery_summary, percent(state.lowBatteryPercent, f)),
                    icon = AppIcons.Battery,
                )
                GroupDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.sleep_bedtime_lights),
                    checked = bedtime.dimLights,
                    onCheckedChange = { on -> update { it.copy(dimLights = on) } },
                    summary = stringResource(
                        R.string.sleep_bedtime_lights_summary,
                        percent(BedtimeController.DIM_LEVEL_PERCENT, f),
                        f.duration.duration(BedtimeController.DIM_MINUTES * 60_000L),
                    ),
                    icon = AppIcons.Lightbulb,
                )
                if (bedtime.dimLights) {
                    androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm)) {
                        lightsPicker()
                    }
                }
            }
        }
    }
}

@Composable
private fun nextNotice(bedtime: BedtimeSettings, f: UiFormatters): String {
    val now = rememberNow(60_000L)
    val zone = rememberZone()
    if (!bedtime.enabled) return stringResource(R.string.sleep_bedtime_off_subtitle)
    if (bedtime.days.isEmpty()) return stringResource(R.string.sleep_bedtime_no_days_subtitle)
    val next = BedtimeSchedule.nextNotice(bedtime, now, zone) ?: return stringResource(R.string.sleep_bedtime_off_subtitle)
    val at = f.time.dayAndTime(next.triggerAt, zone, now)
    return if (next.kind == BedtimeTriggerKind.REMINDER) stringResource(R.string.sleep_bedtime_next, at) else stringResource(R.string.sleep_bedtime_next_bedtime, at)
}

@Composable
private fun percent(value: Int, f: UiFormatters): String = stringResource(R.string.sleep_percent, f.time.number(value))

@Composable
internal fun reminderLabel(minutes: Int, f: UiFormatters): String =
    if (minutes <= 0) stringResource(R.string.sleep_bedtime_reminder_at) else f.time.localize(pluralStringResource(R.plurals.sleep_bedtime_reminder_before, minutes, minutes))

/** Reminder lead times offered (0 = at bedtime). */
internal val REMINDER_OPTIONS = listOf(0, 15, 30, 45, 60, 90, 120)

/** Body of the "Remind me" bottom sheet. */
@Composable
internal fun ColumnScope.ReminderSheetContent(selected: Int, f: UiFormatters, onSelect: (Int) -> Unit) {
    REMINDER_OPTIONS.forEach { option ->
        AppListItem(
            headline = reminderLabel(option, f),
            leading = { AppRadioButton(selected = option == selected, onClick = null) },
            modifier = Modifier
                .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onSelect(option) })
                .semantics(mergeDescendants = true) {},
        )
    }
    Spacer(Modifier.height(AppTheme.spacing.sm))
}

/** Body of the "Sleep goal" bottom sheet: 5–11 h in 15-minute steps. */
@Composable
internal fun ColumnScope.GoalSheetContent(minutes: Int, f: UiFormatters, onChange: (Int) -> Unit, onDone: () -> Unit) {
    val tokens = AppTheme.tokens
    val value = f.duration.duration(minutes * MINUTE)
    Text(
        text = value,
        style = tokens.typography.displaySmall.thaiSafe(value),
        color = tokens.colors.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = tokens.spacing.md),
    )
    AppSlider(
        value = minutes.toFloat(),
        onValueChange = { onChange((it / GOAL_STEP).roundToInt() * GOAL_STEP) },
        valueRange = GOAL_MIN.toFloat()..GOAL_MAX.toFloat(),
        steps = (GOAL_MAX - GOAL_MIN) / GOAL_STEP - 1,
        label = stringResource(R.string.sleep_bedtime_goal),
        valueLabel = { f.duration.duration(it.roundToInt() * MINUTE) },
        modifier = Modifier.padding(horizontal = tokens.spacing.lg),
    )
    HelpText(stringResource(R.string.sleep_bedtime_goal_supporting))
    AppButton(
        text = stringResource(R.string.sleep_done),
        onClick = onDone,
        variant = AppButtonVariant.Primary,
        modifier = Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.md),
        leadingIcon = AppIcons.Check,
    )
}

internal const val GOAL_MIN = 5 * 60
internal const val GOAL_MAX = 11 * 60
internal const val GOAL_STEP = 15
private const val MINUTE = 60_000L
