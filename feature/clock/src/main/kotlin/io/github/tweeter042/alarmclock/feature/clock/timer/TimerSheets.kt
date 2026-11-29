package io.github.tweeter042.alarmclock.feature.clock.timer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDialog
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.ui.picker.DurationDigits
import io.github.tweeter042.alarmclock.core.ui.picker.DurationKeypad
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.feature.clock.ui.ClockSheet

/** Longest timer and preset name. */
internal const val MAX_LABEL_LENGTH = 40

/** "New timer" sheet (the screen already shows timers): keypad, presets and Start at the bottom. */
@Composable
internal fun NewTimerSheet(
    presets: List<TimerPreset>,
    onDismiss: () -> Unit,
    onStart: (Long) -> Unit,
    onStartPreset: (TimerPreset) -> Unit,
    onEditPreset: (TimerPreset) -> Unit,
    onAddPreset: (DurationDigits) -> Unit,
) {
    var digits by rememberSaveable(stateSaver = DurationDigits.Saver) { mutableStateOf(DurationDigits()) }
    ClockSheet(onDismiss = onDismiss, title = stringResource(R.string.clock_timer_new_title)) { close ->
        NewTimerSheetContent(
            digits = digits,
            onDigitsChange = { digits = it },
            presets = presets,
            onStart = {
                onStart(it)
                close {}
            },
            onStartPreset = {
                onStartPreset(it)
                close {}
            },
            onEditPreset = onEditPreset,
            onAddPreset = { onAddPreset(digits) },
        )
    }
}

/** The body of [NewTimerSheet] (also captured in screenshots). */
@Composable
internal fun NewTimerSheetContent(
    digits: DurationDigits,
    onDigitsChange: (DurationDigits) -> Unit,
    presets: List<TimerPreset>,
    onStart: (Long) -> Unit,
    onStartPreset: (TimerPreset) -> Unit,
    onEditPreset: (TimerPreset) -> Unit,
    onAddPreset: () -> Unit,
) {
    val spacing = AppTheme.spacing
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        TimerComposer(digits, onDigitsChange, presets, onStartPreset, onEditPreset, onAddPreset)
        Spacer(Modifier.height(spacing.lg))
        StartTimerButton(digits, onStart, Modifier.padding(horizontal = spacing.xl))
    }
}

/**
 * Create ([preset] null, prefilled with [initial]) or edit a preset: name, keypad, Save (and
 * Delete when editing).
 */
@Composable
internal fun PresetEditorSheet(
    preset: TimerPreset?,
    initial: DurationDigits,
    onDismiss: () -> Unit,
    onSave: (TimerPreset) -> Unit,
    onDelete: (TimerPreset) -> Unit,
) {
    ClockSheet(
        onDismiss = onDismiss,
        title = stringResource(if (preset == null) R.string.clock_preset_new_title else R.string.clock_preset_edit_title),
    ) { close ->
        PresetEditorContent(
            preset = preset,
            initial = initial,
            onSave = {
                onSave(it)
                close {}
            },
            // Deleted once the sheet is gone, so it does not vanish under the finger.
            onDelete = { close { onDelete(it) } },
        )
    }
}

@Composable
internal fun PresetEditorContent(
    preset: TimerPreset?,
    initial: DurationDigits,
    onSave: (TimerPreset) -> Unit,
    onDelete: (TimerPreset) -> Unit,
) {
    val spacing = AppTheme.spacing
    var name by rememberSaveable(preset?.id) { mutableStateOf(preset?.label.orEmpty()) }
    var digits by rememberSaveable(preset?.id, stateSaver = DurationDigits.Saver) {
        mutableStateOf(preset?.let { DurationDigits.fromMillis(it.durationMs) } ?: initial)
    }
    val duration = TimerComposerRules.durationOf(digits)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        AppTextField(
            value = name,
            onValueChange = { name = it.take(MAX_LABEL_LENGTH) },
            label = stringResource(R.string.clock_preset_name),
            placeholder = stringResource(R.string.clock_preset_name_placeholder),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.xl),
        )
        Spacer(Modifier.height(spacing.lg))
        DurationKeypad(digits, { digits = it }, Modifier.padding(horizontal = spacing.xl))
        Spacer(Modifier.height(spacing.lg))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.xl),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (preset != null) {
                AppButton(
                    text = stringResource(R.string.clock_action_delete),
                    onClick = { onDelete(preset) },
                    variant = AppButtonVariant.Danger,
                    size = AppButtonSize.Large,
                    leadingIcon = AppIcons.Delete,
                    modifier = Modifier.weight(1f),
                )
            }
            AppButton(
                text = stringResource(R.string.clock_action_save),
                onClick = {
                    if (duration != null) {
                        onSave((preset ?: TimerPreset(label = "", durationMs = duration)).copy(label = name.trim(), durationMs = duration))
                    }
                },
                enabled = duration != null,
                size = AppButtonSize.Large,
                leadingIcon = AppIcons.Check,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Renames a timer (blank = back to "5 min timer"). */
@Composable
internal fun RenameTimerDialog(timer: TimerModel, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by rememberSaveable(timer.id) { mutableStateOf(timer.label) }
    AppDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.clock_timer_rename_title),
        confirmButton = {
            AppButton(
                text = stringResource(R.string.clock_action_save),
                onClick = {
                    onRename(name.trim())
                    onDismiss()
                },
                variant = AppButtonVariant.Text,
            )
        },
        dismissButton = { AppButton(stringResource(R.string.clock_action_cancel), onDismiss, variant = AppButtonVariant.Text) },
    ) {
        AppTextField(
            value = name,
            onValueChange = { name = it.take(MAX_LABEL_LENGTH) },
            placeholder = stringResource(R.string.clock_timer_rename_placeholder),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
