package io.github.tweeter042.alarmclock.feature.alarms.edit

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.alarm.ButtonAction
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmRules
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorAction
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection
import io.github.tweeter042.alarmclock.feature.alarms.ui.descriptionRes
import io.github.tweeter042.alarmclock.feature.alarms.ui.labelRes
import io.github.tweeter042.alarmclock.feature.missions.MissionsEditor
import java.time.ZonedDateTime

/** Section 6: snooze length, how often, and the snooze style (each explained). */
@Composable
internal fun SnoozeSection(
    state: EditorUiState.Ready,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val editor = state.editor
    val snooze = editor.alarm.snooze
    val formatters = rememberUiFormatters()
    fun update(transform: (io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig) -> io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig) =
        onAction(EditorAction.UpdateSnooze(transform(snooze)))
    EditorSectionCard(
        section = EditorSection.SNOOZE,
        summary = sectionSummary(EditorSection.SNOOZE, state, now),
        expanded = editor.isExpanded(EditorSection.SNOOZE),
        onToggle = { onAction(EditorAction.ToggleSection(EditorSection.SNOOZE)) },
        issues = state.issuesIn(EditorSection.SNOOZE),
        modifier = modifier,
    ) {
        SettingsSwitchRow(
            title = stringResource(R.string.alarms_snooze_allow),
            checked = snooze.enabled,
            onCheckedChange = { enabled -> update { it.copy(enabled = enabled) } },
        )
        if (snooze.enabled) {
            IntSlider(
                label = stringResource(R.string.alarms_snooze_duration),
                value = snooze.durationMinutes,
                range = AlarmRules.SNOOZE_MINUTES,
                onValueChange = { minutes -> update { it.copy(durationMinutes = minutes) } },
                valueLabel = { formatters.minutes(it) },
            )
            // Positions 1…10, then "Unlimited" (stored as 0).
            val unlimitedPosition = AlarmRules.SNOOZE_MAX_COUNT.last + 1
            IntSlider(
                label = stringResource(R.string.alarms_snooze_max),
                value = if (snooze.maxCount <= 0) unlimitedPosition else snooze.maxCount,
                range = 1..unlimitedPosition,
                onValueChange = { position -> update { it.copy(maxCount = if (position == unlimitedPosition) 0 else position) } },
                valueLabel = {
                    if (it == unlimitedPosition) {
                        stringResource(R.string.alarms_snooze_unlimited)
                    } else {
                        formatters.time.localize(pluralStringResource(R.plurals.alarms_snooze_times, it, it))
                    }
                },
            )
            FieldLabel(stringResource(R.string.alarms_snooze_mode))
            SnoozeMode.entries.forEach { mode ->
                RadioRow(
                    title = stringResource(mode.labelRes()),
                    description = stringResource(mode.descriptionRes()),
                    selected = snooze.mode == mode,
                    onClick = { update { it.copy(mode = mode) } },
                )
            }
            if (snooze.mode == SnoozeMode.DECREASING) {
                IntSlider(
                    label = stringResource(R.string.alarms_snooze_step),
                    value = snooze.decreaseStepMinutes,
                    range = AlarmRules.SNOOZE_DECREASE_STEP,
                    onValueChange = { step -> update { it.copy(decreaseStepMinutes = step) } },
                    valueLabel = { formatters.minutes(it) },
                )
                if (snooze.durationMinutes > 1) {
                    IntSlider(
                        label = stringResource(R.string.alarms_snooze_min),
                        value = snooze.minDurationMinutes,
                        range = 1..snooze.durationMinutes,
                        onValueChange = { minutes -> update { it.copy(minDurationMinutes = minutes) } },
                        valueLabel = { formatters.minutes(it) },
                    )
                }
            }
        }
    }
}

/** Section 7: how long it rings and what then, gestures and buttons, slide to dismiss, anti-cheat. */
@Composable
internal fun DismissSection(
    state: EditorUiState.Ready,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val editor = state.editor
    val dismiss = editor.alarm.dismiss
    val formatters = rememberUiFormatters()
    fun update(transform: (io.github.tweeter042.alarmclock.core.model.alarm.DismissConfig) -> io.github.tweeter042.alarmclock.core.model.alarm.DismissConfig) =
        onAction(EditorAction.UpdateDismiss(transform(dismiss)))
    val buttonOptions = ButtonAction.entries
    EditorSectionCard(
        section = EditorSection.DISMISS,
        summary = sectionSummary(EditorSection.DISMISS, state, now),
        expanded = editor.isExpanded(EditorSection.DISMISS),
        onToggle = { onAction(EditorAction.ToggleSection(EditorSection.DISMISS)) },
        issues = state.issuesIn(EditorSection.DISMISS),
        modifier = modifier,
    ) {
        IntSlider(
            label = stringResource(R.string.alarms_dismiss_duration),
            value = dismiss.ringDurationMinutes,
            range = AlarmRules.RING_DURATION_MINUTES,
            onValueChange = { minutes -> update { it.copy(ringDurationMinutes = minutes) } },
            valueLabel = { formatters.minutes(it) },
        )
        SegmentedChoice(
            label = stringResource(R.string.alarms_dismiss_then),
            options = AutoAction.entries,
            selected = dismiss.autoAction,
            optionLabel = { stringResource(if (it == AutoAction.SNOOZE) R.string.alarms_dismiss_auto_snooze else R.string.alarms_dismiss_auto_stop) },
            onSelect = { action -> update { it.copy(autoAction = action) } },
        )
        SettingsSwitchRow(
            title = stringResource(R.string.alarms_dismiss_flip),
            checked = dismiss.flipToSnooze,
            onCheckedChange = { on -> update { it.copy(flipToSnooze = on) } },
            summary = stringResource(R.string.alarms_dismiss_flip_summary),
            icon = AppIcons.Phone,
        )
        SegmentedChoice(
            label = stringResource(R.string.alarms_dismiss_volume_buttons),
            options = buttonOptions,
            selected = dismiss.volumeButtons,
            optionLabel = { stringResource(it.labelRes()) },
            onSelect = { action -> update { it.copy(volumeButtons = action) } },
        )
        SegmentedChoice(
            label = stringResource(R.string.alarms_dismiss_power_button),
            options = buttonOptions,
            selected = dismiss.powerButton,
            optionLabel = { stringResource(it.labelRes()) },
            onSelect = { action -> update { it.copy(powerButton = action) } },
        )
        SegmentedChoice(
            label = stringResource(R.string.alarms_dismiss_media_button),
            options = buttonOptions,
            selected = dismiss.mediaButton,
            optionLabel = { stringResource(it.labelRes()) },
            onSelect = { action -> update { it.copy(mediaButton = action) } },
        )
        HelpText(stringResource(R.string.alarms_dismiss_media_help))
        SettingsSwitchRow(
            title = stringResource(R.string.alarms_dismiss_slide),
            checked = dismiss.slideToDismiss,
            onCheckedChange = { on -> update { it.copy(slideToDismiss = on) } },
            summary = stringResource(R.string.alarms_dismiss_slide_summary),
            icon = AppIcons.Forward,
        )
        SettingsSwitchRow(
            title = stringResource(R.string.alarms_dismiss_anticheat),
            checked = dismiss.antiCheat,
            onCheckedChange = { on -> update { it.copy(antiCheat = on) } },
            summary = stringResource(R.string.alarms_dismiss_anticheat_summary),
            icon = AppIcons.Shield,
        )
    }
}

/** Section 8: the wake-up missions (feature:missions' editor). */
@Composable
internal fun MissionsSection(
    state: EditorUiState.Ready,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    onManageAssets: () -> Unit,
    onTryMission: (MissionConfig) -> Unit,
    modifier: Modifier = Modifier,
    onManageHandwriting: (() -> Unit)? = null,
) {
    val editor = state.editor
    val alarm = editor.alarm
    EditorSectionCard(
        section = EditorSection.MISSIONS,
        summary = sectionSummary(EditorSection.MISSIONS, state, now),
        expanded = editor.isExpanded(EditorSection.MISSIONS),
        onToggle = { onAction(EditorAction.ToggleSection(EditorSection.MISSIONS)) },
        issues = state.issuesIn(EditorSection.MISSIONS),
        modifier = modifier,
    ) {
        MissionsEditor(
            missions = alarm.missions,
            onChange = { onAction(EditorAction.SetMissions(it)) },
            onManageAssets = onManageAssets,
            onTryMission = onTryMission,
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.xs),
            onManageHandwriting = onManageHandwriting,
        )
        if (alarm.missions.isNotEmpty()) {
            SettingsSwitchRow(
                title = stringResource(R.string.alarms_missions_lower_volume),
                checked = alarm.dismiss.lowerVolumeDuringMission,
                onCheckedChange = { on -> onAction(EditorAction.UpdateDismiss(alarm.dismiss.copy(lowerVolumeDuringMission = on))) },
                summary = stringResource(R.string.alarms_missions_lower_volume_summary),
                icon = AppIcons.VolumeOff,
            )
        }
    }
}
