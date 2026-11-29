package io.github.tweeter042.alarmclock.feature.clock.timer

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockText
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.ProgressRing
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.DurationStyle
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.clock.ClockTestTags
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.feature.clock.ui.rememberTickingNow

/** Callbacks of the timer screen. */
@Immutable
internal class TimerActions(
    val onToggle: (TimerModel) -> Unit = {},
    val onReset: (TimerModel) -> Unit = {},
    val onAddMinute: (TimerModel) -> Unit = {},
    val onDelete: (TimerModel) -> Unit = {},
    val onRename: (TimerModel) -> Unit = {},
    val onStartNew: (Long) -> Unit = {},
    val onStartPreset: (TimerPreset) -> Unit = {},
    val onEditPreset: (TimerPreset) -> Unit = {},
    val onAddPreset: () -> Unit = {},
    val onAddTimer: () -> Unit = {},
)

/** The timer's label, or "5 min timer". */
@Composable
internal fun timerTitle(timer: TimerModel): String {
    val formatters = rememberUiFormatters()
    return timer.label.ifBlank { stringResource(R.string.clock_timer_default_label, formatters.duration.durationWithSeconds(timer.durationMs)) }
}

/**
 * One timer: progress ring, remaining time (rounded up to the second, the ring moves every
 * frame), state and its buttons. [large] is the single-timer layout with a big ring; otherwise a
 * compact row for a list of concurrent timers.
 */
@Composable
internal fun TimerCard(timer: TimerModel, large: Boolean, actions: TimerActions, modifier: Modifier = Modifier) {
    val ringing = timer.state == TimerState.RINGING
    val running = timer.state == TimerState.RUNNING
    // Per frame while running (smooth ring), per second while ringing (overtime count).
    val now = rememberTickingNow(active = running || ringing, intervalMillis = if (ringing) 1_000L else 0L)
    AppCard(
        modifier = modifier.fillMaxWidth().testTag(ClockTestTags.timer(timer.id)),
        variant = if (ringing) AppCardVariant.Emphasis else AppCardVariant.Default,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!large) {
                TimerDial(timer, now, size = 64.dp, stroke = 6.dp) {
                    Icon(stateIcon(timer.state), contentDescription = null, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(AppTheme.spacing.md))
            }
            Column(Modifier.weight(1f)) {
                TimerTitle(timer, actions)
                if (!large) TimerReadout(timer, now, ClockSize.Compact, center = false)
            }
            AppIconButton(
                icon = AppIcons.Delete,
                contentDescription = stringResource(R.string.clock_timer_delete_cd, timerTitle(timer)),
                onClick = { actions.onDelete(timer) },
            )
        }
        if (large) {
            Box(Modifier.fillMaxWidth().padding(vertical = AppTheme.spacing.md), contentAlignment = Alignment.Center) {
                TimerDial(timer, now, size = LARGE_RING, stroke = 12.dp) {
                    TimerReadout(timer, now, ClockSize.Large, center = true, modifier = Modifier.padding(horizontal = 30.dp))
                }
            }
        } else {
            Spacer(Modifier.height(AppTheme.spacing.sm))
        }
        TimerButtons(timer, large, actions)
    }
}

@Composable
private fun TimerTitle(timer: TimerModel, actions: TimerActions) {
    val title = timerTitle(timer)
    val renameLabel = stringResource(R.string.clock_timer_rename)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(AppTheme.shapes.chip)
            .clickable(onClickLabel = renameLabel) { actions.onRename(timer) }
            .padding(vertical = AppTheme.spacing.xs)
            .semantics { heading() },
    ) {
        Text(
            text = title,
            style = AppTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(AppTheme.spacing.xs))
        Icon(AppIcons.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = AppTheme.colors.onSurfaceVariant)
    }
}

/** The ring: what is left of the timer (full and pulsing while it rings). */
@Composable
private fun TimerDial(timer: TimerModel, now: State<Long>, size: Dp, stroke: Dp, content: @Composable BoxScope.() -> Unit) {
    val ringing = timer.state == TimerState.RINGING
    val progress by remember(timer) { derivedStateOf { if (ringing) 1f else TimerTransitions.progress(timer, now.value) } }
    val motion = AppTheme.motion
    val pulse = if (ringing && motion.ambientEnabled) {
        rememberInfiniteTransition(label = "timesUp").animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "pulse",
        ).value
    } else {
        1f
    }
    // The readout inside describes the timer; the ring's percentage would only repeat it.
    Box(Modifier.alpha(pulse).clearAndSetSemantics { }) {
        ProgressRing(progress = progress, size = size, strokeWidth = stroke, content = content)
    }
}

/** Remaining time (or time over) in the theme's clock face, with the state line below. */
@Composable
private fun TimerReadout(timer: TimerModel, now: State<Long>, size: ClockSize, center: Boolean, modifier: Modifier = Modifier) {
    val formatters = rememberUiFormatters()
    val zone = rememberZone()
    val numerals = LocalRegionSettings.current.numerals
    val ringing = timer.state == TimerState.RINGING
    // Recompose the digits only when the shown second changes, not on every frame.
    val seconds by remember(timer) {
        derivedStateOf {
            if (ringing) TimerTransitions.overtime(timer, now.value) / 1000L else TimerFormat.shownSeconds(TimerTransitions.remaining(timer, now.value))
        }
    }
    val digits = if (ringing) TimerFormat.overtime(seconds * 1000L) else TimerFormat.countdown(seconds * 1000L)
    val status = when (timer.state) {
        TimerState.RUNNING -> timer.endAt?.let { stringResource(R.string.clock_timer_ends_at, formatters.time.time(it, zone)) }
            ?: stringResource(R.string.clock_timer_state_running)
        TimerState.PAUSED -> stringResource(R.string.clock_timer_state_paused)
        TimerState.RINGING -> stringResource(R.string.clock_timer_state_ringing)
        TimerState.IDLE -> stringResource(R.string.clock_timer_state_idle)
    }
    val spoken = if (ringing) {
        stringResource(R.string.clock_timer_overtime_cd, formatters.duration.durationWithSeconds(seconds * 1000L, DurationStyle.LONG))
    } else {
        stringResource(R.string.clock_timer_remaining_cd, formatters.duration.durationWithSeconds(seconds * 1000L, DurationStyle.LONG)) + ". " + status
    }
    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
        horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        ClockText(digits, size = size, numerals = numerals)
        Text(
            text = status,
            style = if (ringing) AppTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else AppTheme.typography.bodySmall,
            color = if (ringing) LocalContentColor.current else AppTheme.colors.onSurfaceVariant,
            textAlign = if (center) TextAlign.Center else TextAlign.Start,
            maxLines = 2,
        )
    }
}

@Composable
private fun TimerButtons(timer: TimerModel, large: Boolean, actions: TimerActions) {
    val size = if (large) AppButtonSize.Medium else AppButtonSize.Small
    val spacing = AppTheme.spacing
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm, if (large) Alignment.CenterHorizontally else Alignment.End),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val state = timer.state
        if (state == TimerState.RUNNING || state == TimerState.PAUSED) {
            AppIconButton(
                icon = AppIcons.Restart,
                contentDescription = stringResource(R.string.clock_action_reset),
                onClick = { actions.onReset(timer) },
                variant = AppIconButtonVariant.Tonal,
            )
        }
        if (state != TimerState.IDLE) {
            AddMinuteButton(size) { actions.onAddMinute(timer) }
        }
        when (state) {
            TimerState.RUNNING -> AppButton(stringResource(R.string.clock_action_pause), { actions.onToggle(timer) }, size = size, leadingIcon = AppIcons.Pause)
            TimerState.PAUSED -> AppButton(stringResource(R.string.clock_action_resume), { actions.onToggle(timer) }, size = size, leadingIcon = AppIcons.Play)
            TimerState.IDLE -> AppButton(stringResource(R.string.clock_action_start), { actions.onToggle(timer) }, size = size, leadingIcon = AppIcons.Play)
            TimerState.RINGING -> AppButton(stringResource(R.string.clock_action_stop), { actions.onReset(timer) }, size = size, leadingIcon = AppIcons.Stop)
        }
    }
}

@Composable
private fun AddMinuteButton(size: AppButtonSize, onClick: () -> Unit) {
    val description = stringResource(R.string.clock_action_add_minute_cd)
    AppButton(
        text = rememberUiFormatters().time.localize(stringResource(R.string.clock_action_add_minute)),
        onClick = onClick,
        variant = AppButtonVariant.Tonal,
        size = size,
        modifier = Modifier.semantics { contentDescription = description },
    )
}

@Composable
private fun stateIcon(state: TimerState): ImageVector = when (state) {
    TimerState.RUNNING -> AppIcons.Hourglass
    TimerState.PAUSED -> AppIcons.Pause
    TimerState.RINGING -> AppIcons.Alarm
    TimerState.IDLE -> AppIcons.Timer
}

private val LARGE_RING = 244.dp
