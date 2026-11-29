package io.github.tweeter042.alarmclock.feature.sleep.calculator

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockDisplay
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSegmentedButtons
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.picker.TimeWheelPicker
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.sleep.R
import io.github.tweeter042.alarmclock.feature.sleep.SleepTestTags
import io.github.tweeter042.alarmclock.feature.sleep.ui.FieldLabel
import io.github.tweeter042.alarmclock.feature.sleep.ui.Group
import io.github.tweeter042.alarmclock.feature.sleep.ui.HelpText
import io.github.tweeter042.alarmclock.feature.sleep.ui.Pill
import io.github.tweeter042.alarmclock.feature.sleep.ui.SleepScaffold
import io.github.tweeter042.alarmclock.feature.sleep.ui.thaiSafe
import java.time.Instant
import java.time.ZoneId

internal class CalculatorActions(
    val onBack: () -> Unit = {},
    /** Opens the alarm editor prefilled with this time. */
    val onSetAlarm: (AlarmTime) -> Unit = {},
    /** Makes this time the bedtime. */
    val onUseAsBedtime: (AlarmTime) -> Unit = {},
    val onEditFallAsleep: () -> Unit = {},
)

/**
 * "Sleep now" lists the wake-up times after 4, 5 or 6 sleep cycles (tap one to set an alarm);
 * "Wake up at…" picks a wake-up time and lists the bedtimes that fit (tap one to make it the
 * bedtime; the button below sets the alarm).
 */
@Composable
internal fun WakeCalculatorScreen(
    state: CalculatorUiState,
    mode: CalculatorMode,
    onModeChange: (CalculatorMode) -> Unit,
    wakeTime: AlarmTime,
    onWakeTimeChange: (AlarmTime) -> Unit,
    actions: CalculatorActions,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val f = rememberUiFormatters()
    val now = rememberNow(30_000L)
    val zone = rememberZone()
    val spacing = AppTheme.spacing
    SleepScaffold(
        title = stringResource(R.string.sleep_calc_title),
        onBack = actions.onBack,
        modifier = modifier,
        testTag = SleepTestTags.CALCULATOR,
        snackbarHostState = snackbarHostState,
        bottomBar = {
            if (mode == CalculatorMode.WAKE_AT) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(AppTheme.colors.bar)
                        .navigationBarsPadding()
                        .padding(horizontal = spacing.screen, vertical = spacing.md),
                ) {
                    AppButton(
                        text = stringResource(R.string.sleep_calc_set_alarm, f.time.time(wakeTime)),
                        onClick = { actions.onSetAlarm(wakeTime) },
                        size = AppButtonSize.Large,
                        leadingIcon = AppIcons.AlarmAdd,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    ) {
        item(key = "mode") {
            AppSegmentedButtons(
                options = listOf(stringResource(R.string.sleep_calc_mode_now), stringResource(R.string.sleep_calc_mode_wake)),
                selectedIndex = mode.ordinal,
                onSelect = { onModeChange(CalculatorMode.entries[it]) },
                icons = listOf(AppIcons.Bedtime, AppIcons.Alarm),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        when (mode) {
            CalculatorMode.SLEEP_NOW -> {
                val asleepAt = now + state.fallAsleepMinutes * MINUTE
                val suggestions = SleepCycles.wakeTimes(now, state.fallAsleepMinutes, state.goalMinutes)
                item(key = "now_intro") { Intro(stringResource(R.string.sleep_calc_now_intro, f.time.time(asleepAt, zone))) }
                items(suggestions, key = { "wake_${it.cycles}" }) { suggestion ->
                    SuggestionCard(suggestion, f, zone, actionLabel = stringResource(R.string.sleep_calc_set_alarm_action), actionIcon = AppIcons.AlarmAdd, now = now) {
                        actions.onSetAlarm(SleepCycles.timeOf(suggestion.at, zone))
                    }
                }
                item(key = "now_hint") { HelpText(stringResource(R.string.sleep_calc_tap_alarm_hint)) }
            }
            CalculatorMode.WAKE_AT -> {
                val wakeAt = SleepCycles.nextOccurrence(wakeTime, now, zone)
                val suggestions = SleepCycles.bedtimes(wakeAt, state.fallAsleepMinutes, now, state.goalMinutes)
                item(key = "wake_picker") {
                    Group(title = null) {
                        FieldLabel(stringResource(R.string.sleep_calc_wake_time))
                        TimeWheelPicker(
                            hour = wakeTime.hour,
                            minute = wakeTime.minute,
                            onTimeChange = { h, m -> onWakeTimeChange(AlarmTime(h, m)) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.sm),
                        )
                    }
                }
                item(key = "wake_intro") { Intro(stringResource(R.string.sleep_calc_wake_intro, f.time.time(wakeTime))) }
                items(suggestions, key = { "bed_${it.cycles}" }) { suggestion ->
                    SuggestionCard(suggestion, f, zone, actionLabel = stringResource(R.string.sleep_calc_use_bedtime_action), actionIcon = AppIcons.Bedtime, now = now) {
                        actions.onUseAsBedtime(SleepCycles.timeOf(suggestion.at, zone))
                    }
                }
                item(key = "wake_hint") { HelpText(stringResource(R.string.sleep_calc_tap_bedtime_hint)) }
            }
        }
        item(key = "fall_asleep") {
            Group(title = null, footer = stringResource(R.string.sleep_calc_footer)) {
                SettingsValueRow(
                    title = stringResource(R.string.sleep_calc_fall_asleep),
                    value = fallAsleepLabel(state.fallAsleepMinutes, f),
                    onClick = actions.onEditFallAsleep,
                    icon = AppIcons.Hourglass,
                )
            }
        }
    }
}

@Composable
private fun Intro(text: String) {
    Text(
        text = text,
        style = AppTheme.typography.bodyLarge.thaiSafe(text),
        color = AppTheme.colors.onBackground,
        modifier = Modifier.padding(horizontal = AppTheme.spacing.xs, vertical = AppTheme.spacing.xs),
    )
}

@Composable
private fun SuggestionCard(
    suggestion: CycleSuggestion,
    f: UiFormatters,
    zone: ZoneId,
    actionLabel: String,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector,
    now: Long,
    onClick: () -> Unit,
) {
    val tokens = AppTheme.tokens
    val region = LocalRegionSettings.current
    val local = Instant.ofEpochMilli(suggestion.at).atZone(zone)
    val cycles = f.time.localize(pluralStringResource(R.plurals.sleep_calc_cycles, suggestion.cycles, suggestion.cycles))
    val detail = stringResource(R.string.sleep_calc_cycles_sleep, cycles, f.duration.duration(suggestion.sleepMinutes * MINUTE))
    val tomorrow = local.toLocalDate() != Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    AppCard(
        onClick = onClick,
        enabled = suggestion.available,
        onClickLabel = actionLabel,
        variant = if (suggestion.recommended) AppCardVariant.Emphasis else AppCardVariant.Default,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    ClockDisplay(time = local.toLocalTime(), use24h = f.time.use24h, numerals = region.numerals, size = ClockSize.Compact)
                    if (tomorrow && suggestion.available) {
                        Spacer(Modifier.width(tokens.spacing.sm))
                        val label = stringResource(R.string.sleep_calc_tomorrow)
                        Text(label, style = tokens.typography.labelMedium.thaiSafe(label), color = LocalContentColor.current.copy(alpha = 0.75f), modifier = Modifier.padding(bottom = 4.dp))
                    }
                }
                Text(detail, style = tokens.typography.bodyMedium.thaiSafe(detail), color = LocalContentColor.current.copy(alpha = 0.85f))
                when {
                    !suggestion.available -> Pill(stringResource(R.string.sleep_calc_too_late), emphasized = false)
                    suggestion.recommended -> Pill(stringResource(R.string.sleep_calc_best), icon = AppIcons.Star)
                }
            }
            if (suggestion.available) {
                Spacer(Modifier.width(tokens.spacing.md))
                Icon(actionIcon, contentDescription = null, tint = LocalContentColor.current, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
internal fun fallAsleepLabel(minutes: Int, f: UiFormatters): String =
    if (minutes <= 0) stringResource(R.string.sleep_calc_fall_asleep_none) else f.duration.duration(minutes * MINUTE)

/** Body of the "time to fall asleep" bottom sheet: one radio row per option. */
@Composable
internal fun ColumnScope.FallAsleepSheetContent(selected: Int, f: UiFormatters, onSelect: (Int) -> Unit) {
    HelpText(stringResource(R.string.sleep_calc_fall_asleep_sheet), Modifier.padding(bottom = AppTheme.spacing.sm))
    SleepCycles.FALL_ASLEEP_OPTIONS.forEach { option ->
        val label = fallAsleepLabel(option, f)
        AppListItem(
            headline = label,
            leading = { AppRadioButton(selected = option == selected, onClick = null) },
            modifier = Modifier
                .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onSelect(option) })
                .semantics(mergeDescendants = true) {},
        )
    }
    Spacer(Modifier.height(AppTheme.spacing.sm))
}

private const val MINUTE = 60_000L
