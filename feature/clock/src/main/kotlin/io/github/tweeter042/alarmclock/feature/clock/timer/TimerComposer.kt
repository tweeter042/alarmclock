package io.github.tweeter042.alarmclock.feature.clock.timer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.ui.format.DurationStyle
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.picker.DurationDigits
import io.github.tweeter042.alarmclock.core.ui.picker.DurationKeypad
import io.github.tweeter042.alarmclock.feature.clock.R

/** Pure rules of the new-timer keypad (unit tested). */
object TimerComposerRules {
    /**
     * The keypad's length, or null while it cannot start a timer (nothing typed, 0 s). Typed
     * lengths beyond 99:59:59 (e.g. 99 h 99 min 99 s) are capped at it.
     */
    fun durationOf(digits: DurationDigits): Long? =
        digits.toMillis().takeIf { it >= 1_000L }?.coerceAtMost(TimerTransitions.MAX_DURATION_MS)

    fun canStart(digits: DurationDigits): Boolean = durationOf(digits) != null
}

/**
 * The new-timer composer: Samsung-style typed-digits keypad and the presets row below it (tap a
 * preset to start it, hold it to edit it, "+" adds the typed length as a new preset).
 */
@Composable
internal fun TimerComposer(
    digits: DurationDigits,
    onDigitsChange: (DurationDigits) -> Unit,
    presets: List<TimerPreset>,
    onStartPreset: (TimerPreset) -> Unit,
    onEditPreset: (TimerPreset) -> Unit,
    onAddPreset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = AppTheme.spacing
    Column(modifier.fillMaxWidth()) {
        DurationKeypad(digits, onDigitsChange, Modifier.padding(horizontal = spacing.screen))
        Spacer(Modifier.height(spacing.xl))
        PresetsRow(presets, onStartPreset, onEditPreset, onAddPreset)
    }
}

/** "Presets": horizontally scrolling preset tiles and an "Add preset" tile. */
@Composable
internal fun PresetsRow(
    presets: List<TimerPreset>,
    onStartPreset: (TimerPreset) -> Unit,
    onEditPreset: (TimerPreset) -> Unit,
    onAddPreset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = AppTheme.spacing
    Column(modifier.fillMaxWidth()) {
        SectionHeader(stringResource(R.string.clock_timer_presets), Modifier.padding(horizontal = spacing.screen))
        LazyRow(
            contentPadding = PaddingValues(horizontal = spacing.screen, vertical = spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            items(presets, key = { it.id }) { preset ->
                PresetTile(preset, onClick = { onStartPreset(preset) }, onLongClick = { onEditPreset(preset) })
            }
            item(key = "add") { AddPresetTile(onAddPreset) }
        }
        if (presets.isNotEmpty()) {
            Text(
                text = stringResource(R.string.clock_preset_hint),
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = spacing.screen, vertical = spacing.xs),
            )
        }
    }
}

@Composable
private fun PresetTile(preset: TimerPreset, onClick: () -> Unit, onLongClick: () -> Unit) {
    val formatters = rememberUiFormatters()
    val length = formatters.duration.durationWithSeconds(preset.durationMs)
    val name = preset.label.ifBlank { length }
    val description = stringResource(R.string.clock_preset_start_cd, name, formatters.duration.durationWithSeconds(preset.durationMs, DurationStyle.LONG))
    val editLabel = stringResource(R.string.clock_preset_edit_action)
    AppCard(
        onClick = onClick,
        onLongClick = onLongClick,
        onClickLabel = stringResource(R.string.clock_action_start),
        variant = AppCardVariant.Outlined,
        contentPadding = PaddingValues(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.md),
        modifier = Modifier
            .widthIn(min = 104.dp, max = 200.dp)
            .semantics {
                contentDescription = description
                // Holding is hard to discover with a screen reader: "Edit" is an action too.
                customActions = listOf(CustomAccessibilityAction(editLabel) { onLongClick(); true })
            },
    ) {
        // The card's description says it all ("Start Tea, 3 minutes").
        Column(Modifier.clearAndSetSemantics { }) {
            Text(name, style = AppTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (preset.label.isNotBlank()) {
                Text(length, style = AppTheme.typography.bodySmall, color = AppTheme.colors.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
private fun AddPresetTile(onClick: () -> Unit) {
    AppCard(
        onClick = onClick,
        variant = AppCardVariant.Outlined,
        contentPadding = PaddingValues(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.md),
        modifier = Modifier.widthIn(min = 104.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp), tint = AppTheme.colors.primary)
            Spacer(Modifier.width(AppTheme.spacing.xs))
            Text(stringResource(R.string.clock_preset_add), style = AppTheme.typography.titleSmall, maxLines = 1)
        }
    }
}

/** The big Start button under the composer (bottom bar of the screen, or the end of the sheet). */
@Composable
internal fun StartTimerButton(digits: DurationDigits, onStart: (Long) -> Unit, modifier: Modifier = Modifier) {
    val duration = TimerComposerRules.durationOf(digits)
    AppButton(
        text = stringResource(R.string.clock_action_start),
        onClick = { duration?.let(onStart) },
        enabled = duration != null,
        size = AppButtonSize.Large,
        leadingIcon = AppIcons.Play,
        modifier = modifier.fillMaxWidth(),
    )
}
