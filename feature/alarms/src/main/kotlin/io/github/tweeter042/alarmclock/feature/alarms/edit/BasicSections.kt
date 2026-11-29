package io.github.tweeter042.alarmclock.feature.alarms.edit

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsNavRow
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmListLogic
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmRules
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorAction
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection
import io.github.tweeter042.alarmclock.feature.alarms.ui.labelRes
import io.github.tweeter042.alarmclock.feature.alarms.ui.soundName
import io.github.tweeter042.alarmclock.feature.alarms.vibration.VibrationPreviewer
import java.time.ZonedDateTime

/** Section 3: name, group and "skip public holidays". */
@Composable
internal fun DetailsSection(
    state: EditorUiState.Ready,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    onPickGroup: () -> Unit,
    onManageHolidays: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val editor = state.editor
    val alarm = editor.alarm
    val spacing = AppTheme.spacing
    // The text field keeps its own state (typing never waits for the ViewModel round trip).
    var label by rememberSaveable { mutableStateOf(alarm.label) }
    EditorSectionCard(
        section = EditorSection.DETAILS,
        summary = sectionSummary(EditorSection.DETAILS, state, now),
        expanded = editor.isExpanded(EditorSection.DETAILS),
        onToggle = { onAction(EditorAction.ToggleSection(EditorSection.DETAILS)) },
        issues = state.issuesIn(EditorSection.DETAILS),
        modifier = modifier,
    ) {
        AppTextField(
            value = label,
            onValueChange = {
                label = it.take(AlarmRules.LABEL_MAX_LENGTH)
                onAction(EditorAction.SetLabel(label))
            },
            label = stringResource(R.string.alarms_label),
            placeholder = stringResource(R.string.alarms_label_placeholder),
            leadingIcon = AppIcons.Label,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.sm),
        )
        SettingsValueRow(
            title = stringResource(R.string.alarms_group),
            value = state.group?.name ?: stringResource(R.string.alarms_group_none),
            onClick = onPickGroup,
            icon = AppIcons.Folder,
        )
        val applies = AlarmListLogic.holidaySkipApplies(alarm.repeat)
        SettingsSwitchRow(
            title = stringResource(R.string.alarms_holidays),
            checked = alarm.skipHolidays,
            onCheckedChange = { onAction(EditorAction.SetSkipHolidays(it)) },
            summary = stringResource(if (applies) R.string.alarms_holidays_summary else R.string.alarms_holidays_not_applicable),
            icon = AppIcons.Celebration,
        )
        SettingsNavRow(
            title = stringResource(R.string.alarms_holidays_manage),
            onClick = onManageHolidays,
            icon = AppIcons.Calendar,
        )
    }
}

/** Section 4: what plays, how loud, and the fade-in. */
@Composable
internal fun SoundSection(
    state: EditorUiState.Ready,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    onPickSound: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val editor = state.editor
    val sound = editor.alarm.sound
    val formatters = rememberUiFormatters()
    EditorSectionCard(
        section = EditorSection.SOUND,
        summary = sectionSummary(EditorSection.SOUND, state, now),
        expanded = editor.isExpanded(EditorSection.SOUND),
        onToggle = { onAction(EditorAction.ToggleSection(EditorSection.SOUND)) },
        issues = state.issuesIn(EditorSection.SOUND),
        modifier = modifier,
    ) {
        SettingsValueRow(
            title = stringResource(R.string.alarms_sound),
            value = soundName(sound),
            onClick = onPickSound,
            icon = if (sound.vibrateOnly) AppIcons.Vibration else AppIcons.Music,
        )
        if (!sound.vibrateOnly) {
            IntSlider(
                label = stringResource(R.string.alarms_sound_volume),
                value = sound.volumePercent,
                range = 5..100,
                step = 5,
                onValueChange = { onAction(EditorAction.UpdateSound(sound.copy(volumePercent = it))) },
                valueLabel = { stringResource(R.string.alarms_percent, formatters.time.number(it)) },
            )
            SettingsSwitchRow(
                title = stringResource(R.string.alarms_sound_override),
                checked = sound.overrideSystemVolume,
                onCheckedChange = { onAction(EditorAction.UpdateSound(sound.copy(overrideSystemVolume = it))) },
                summary = stringResource(R.string.alarms_sound_override_summary),
                icon = AppIcons.VolumeUp,
            )
            FieldLabel(stringResource(R.string.alarms_sound_fade))
            ChipChoice(
                options = AlarmRules.FADE_IN_SECONDS,
                selected = { it == sound.fadeInSeconds },
                label = { if (it == 0) stringResource(R.string.alarms_sound_fade_off) else formatters.seconds(it) },
                onSelect = { onAction(EditorAction.UpdateSound(sound.copy(fadeInSeconds = it))) },
            )
        }
    }
}

/** Section 5: vibration on/off and the pattern, each with a preview. */
@Composable
internal fun VibrationSection(
    state: EditorUiState.Ready,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    previewer: VibrationPreviewer,
    modifier: Modifier = Modifier,
) {
    val editor = state.editor
    val vibration = editor.alarm.vibration
    EditorSectionCard(
        section = EditorSection.VIBRATION,
        summary = sectionSummary(EditorSection.VIBRATION, state, now),
        expanded = editor.isExpanded(EditorSection.VIBRATION),
        onToggle = { onAction(EditorAction.ToggleSection(EditorSection.VIBRATION)) },
        issues = state.issuesIn(EditorSection.VIBRATION),
        modifier = modifier,
    ) {
        SettingsSwitchRow(
            title = stringResource(R.string.alarms_vibration),
            checked = vibration.enabled,
            onCheckedChange = {
                if (!it) previewer.stop()
                onAction(EditorAction.UpdateVibration(vibration.copy(enabled = it)))
            },
        )
        if (vibration.enabled) {
            FieldLabel(stringResource(R.string.alarms_vibration_pattern))
            VibrationPattern.entries.forEach { pattern ->
                val name = stringResource(pattern.labelRes())
                val selected = vibration.pattern == pattern
                val playing = previewer.playing == pattern
                AppListItem(
                    headline = name,
                    leading = { AppRadioButton(selected = selected, onClick = null) },
                    trailing = if (previewer.available) {
                        {
                            AppIconButton(
                                icon = if (playing) AppIcons.Stop else AppIcons.Vibration,
                                contentDescription = stringResource(if (playing) R.string.alarms_vibration_stop else R.string.alarms_vibration_preview, name),
                                onClick = { previewer.toggle(pattern) },
                                tint = if (playing) AppTheme.colors.primary else androidx.compose.ui.graphics.Color.Unspecified,
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        onAction(EditorAction.UpdateVibration(vibration.copy(pattern = pattern)))
                        previewer.play(pattern)
                    },
                    modifier = Modifier.semantics { this.selected = selected },
                )
            }
        }
    }
}
