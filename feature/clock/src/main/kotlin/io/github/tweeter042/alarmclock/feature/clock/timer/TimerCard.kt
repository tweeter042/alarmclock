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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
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
import io.github.tweeter042.alarmclock.core.model.service.WatchTimers
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.DurationStyle
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.clock.ClockTestTags
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.feature.clock.ui.rememberTickingNow
import kotlinx.coroutines.delay

/** Callbacks of the timer screen (the phone's own timers, or the watch's under "On watch"). */
@Immutable
internal class TimerActions(
    val onToggle: (TimerModel) -> Unit = {},
    val onReset: (TimerModel) -> Unit = {},
    /** Stop on a ringing timer (the phone's own timers: a reset). */
    val onStop: (TimerModel) -> Unit = onReset,
    val onAddMinute: (TimerModel) -> Unit = {},
    val onDelete: (TimerModel) -> Unit = {},
    val onRename: (TimerModel) -> Unit = {},
    val onStartNew: (Long) -> Unit = {},
    val onStartPreset: (TimerPreset) -> Unit = {},
    val onEditPreset: (TimerPreset) -> Unit = {},
    val onAddPreset: () -> Unit = {},
    val onAddTimer: () -> Unit = {},
)

/** Whose timer a [TimerCard] shows. */
@Immutable
internal sealed interface TimerSource {
    /** One of the phone's own timers. */
    data object Phone : TimerSource

    /**
     * A timer the Galaxy Watch runs (under "On watch"); its buttons ask the watch. It cannot be
     * renamed (watch timers have no names). While [connected] is false the watch is out of reach,
     * and a running one long past its end without news from the watch is out of touch
     * ([WatchTimers.isStale]): the card stops counting, says "Not connected" and its buttons are off.
     */
    data class Watch(val connected: Boolean) : TimerSource
}

/** The timer's label, or "5 min timer". */
@Composable
internal fun timerTitle(timer: TimerModel): String {
    val formatters = rememberUiFormatters()
    return timer.label.ifBlank { stringResource(R.string.clock_timer_default_label, formatters.duration.durationWithSeconds(timer.durationMs)) }
}

/**
 * One timer: progress ring, remaining time (rounded up to the second, the ring moves every
 * frame), state and its buttons. [large] is the single-timer layout with a big ring; otherwise a
 * compact row for a list of concurrent timers. [source] tells the phone's own timers from the
 * Galaxy Watch's (no rename; frozen and disabled while the watch is out of reach).
 */
@Composable
internal fun TimerCard(
    timer: TimerModel,
    large: Boolean,
    actions: TimerActions,
    modifier: Modifier = Modifier,
    source: TimerSource = TimerSource.Phone,
) {
    val connected = source !is TimerSource.Watch || source.connected
    val ringing = timer.state == TimerState.RINGING
    val running = timer.state == TimerState.RUNNING
    val stale = rememberStale(timer, watch = source is TimerSource.Watch)
    val live = connected && !stale
    // Per frame while running (smooth ring), per second while ringing (overtime count).
    val now = rememberTickingNow(active = live && (running || ringing), intervalMillis = if (ringing) 1_000L else 0L)
    val tag = if (source is TimerSource.Watch) ClockTestTags.watchTimer(timer.id) else ClockTestTags.timer(timer.id)
    AppCard(
        modifier = modifier.fillMaxWidth().testTag(tag),
        variant = if (ringing && live) AppCardVariant.Emphasis else AppCardVariant.Default,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!large) {
                TimerDial(timer, now, size = 64.dp, stroke = 6.dp, live = live) {
                    Icon(stateIcon(timer.state), contentDescription = null, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(AppTheme.spacing.md))
            }
            Column(Modifier.weight(1f)) {
                TimerTitle(timer, actions, renamable = source is TimerSource.Phone)
                if (!large) TimerReadout(timer, now, ClockSize.Compact, center = false, live = live)
            }
            AppIconButton(
                icon = AppIcons.Delete,
                contentDescription = stringResource(R.string.clock_timer_delete_cd, timerTitle(timer)),
                onClick = { actions.onDelete(timer) },
                enabled = live,
            )
        }
        if (large) {
            Box(Modifier.fillMaxWidth().padding(vertical = AppTheme.spacing.md), contentAlignment = Alignment.Center) {
                TimerDial(timer, now, size = LARGE_RING, stroke = 12.dp, live = live) {
                    TimerReadout(timer, now, ClockSize.Large, center = true, live = live, modifier = Modifier.padding(horizontal = 30.dp))
                }
            }
        } else {
            Spacer(Modifier.height(AppTheme.spacing.sm))
        }
        TimerButtons(timer, large, actions, enabled = live)
    }
}

/**
 * True once [watch] timer [timer] runs so long past its end without news from the watch that it is
 * out of touch ([WatchTimers.isStale]); a newer [timer] from the watch starts over. Always false
 * for the phone's own timers.
 */
@Composable
private fun rememberStale(timer: TimerModel, watch: Boolean): Boolean {
    val clock = LocalUiClock.current
    var stale by remember(timer, clock, watch) { mutableStateOf(watch && WatchTimers.isStale(timer, clock.now())) }
    val endAt = timer.endAt
    if (watch && !stale && timer.state == TimerState.RUNNING && endAt != null && clock !is FixedUiClock) {
        LaunchedEffect(timer, clock) {
            delay((endAt + WatchTimers.STALE_AFTER_END_MILLIS + 1 - clock.now()).coerceAtLeast(0L))
            stale = true
        }
    }
    return stale
}

@Composable
private fun TimerTitle(timer: TimerModel, actions: TimerActions, renamable: Boolean) {
    val title = timerTitle(timer)
    val renameLabel = stringResource(R.string.clock_timer_rename)
    // No clip: a wrapped title (two lines) is tall enough for a pill shape's rounded ends to cut
    // into the first letters of both lines. The press ripple is bounded to the row as it is.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(if (renamable) Modifier.clickable(onClickLabel = renameLabel) { actions.onRename(timer) } else Modifier)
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
        if (renamable) {
            Spacer(Modifier.width(AppTheme.spacing.xs))
            Icon(AppIcons.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = AppTheme.colors.onSurfaceVariant)
        }
    }
}

/** The ring: what is left of the timer (full and pulsing while it rings; still while not [live]). */
@Composable
private fun TimerDial(timer: TimerModel, now: State<Long>, size: Dp, stroke: Dp, live: Boolean, content: @Composable BoxScope.() -> Unit) {
    val ringing = timer.state == TimerState.RINGING
    val progress by remember(timer) { derivedStateOf { if (ringing) 1f else TimerTransitions.progress(timer, now.value) } }
    val motion = AppTheme.motion
    val pulse = if (ringing && live && motion.ambientEnabled) {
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

/**
 * Remaining time (or time over) in the theme's clock face, with the state line below. Not [live]
 * (a watch timer while the watch is out of reach): no countdown, "Not connected".
 */
@Composable
private fun TimerReadout(timer: TimerModel, now: State<Long>, size: ClockSize, center: Boolean, live: Boolean, modifier: Modifier = Modifier) {
    val formatters = rememberUiFormatters()
    val zone = rememberZone()
    val numerals = LocalRegionSettings.current.numerals
    val ringing = timer.state == TimerState.RINGING
    // Only paused and idle timers have a time that stays true without news from the watch.
    val unknown = !live && (ringing || timer.state == TimerState.RUNNING)
    // Recompose the digits only when the shown second changes, not on every frame.
    val seconds by remember(timer) {
        derivedStateOf {
            if (ringing) TimerTransitions.overtime(timer, now.value) / 1000L else TimerFormat.shownSeconds(TimerTransitions.remaining(timer, now.value))
        }
    }
    val digits = when {
        unknown -> stringResource(R.string.clock_timer_unknown_time)
        ringing -> TimerFormat.overtime(seconds * 1000L)
        else -> TimerFormat.countdown(seconds * 1000L)
    }
    val status = when {
        !live -> stringResource(R.string.clock_timer_watch_not_connected)
        else -> when (timer.state) {
            TimerState.RUNNING -> timer.endAt?.let { stringResource(R.string.clock_timer_ends_at, formatters.time.time(it, zone)) }
                ?: stringResource(R.string.clock_timer_state_running)
            TimerState.PAUSED -> stringResource(R.string.clock_timer_state_paused)
            TimerState.RINGING -> stringResource(R.string.clock_timer_state_ringing)
            TimerState.IDLE -> stringResource(R.string.clock_timer_state_idle)
        }
    }
    val spoken = when {
        unknown -> status
        ringing -> stringResource(R.string.clock_timer_overtime_cd, formatters.duration.durationWithSeconds(seconds * 1000L, DurationStyle.LONG))
        else -> stringResource(R.string.clock_timer_remaining_cd, formatters.duration.durationWithSeconds(seconds * 1000L, DurationStyle.LONG)) + ". " + status
    }
    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
        horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        ClockText(digits, size = size, numerals = numerals, color = if (live) Color.Unspecified else AppTheme.colors.onSurfaceVariant)
        Text(
            text = status,
            style = if (ringing && live) AppTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else AppTheme.typography.bodySmall,
            color = if (ringing && live) LocalContentColor.current else AppTheme.colors.onSurfaceVariant,
            textAlign = if (center) TextAlign.Center else TextAlign.Start,
            maxLines = 2,
        )
    }
}

@Composable
private fun TimerButtons(timer: TimerModel, large: Boolean, actions: TimerActions, enabled: Boolean) {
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
                enabled = enabled,
                variant = AppIconButtonVariant.Tonal,
            )
        }
        if (state != TimerState.IDLE) {
            AddMinuteButton(size, enabled) { actions.onAddMinute(timer) }
        }
        when (state) {
            TimerState.RUNNING -> AppButton(stringResource(R.string.clock_action_pause), { actions.onToggle(timer) }, size = size, enabled = enabled, leadingIcon = AppIcons.Pause)
            TimerState.PAUSED -> AppButton(stringResource(R.string.clock_action_resume), { actions.onToggle(timer) }, size = size, enabled = enabled, leadingIcon = AppIcons.Play)
            TimerState.IDLE -> AppButton(stringResource(R.string.clock_action_start), { actions.onToggle(timer) }, size = size, enabled = enabled, leadingIcon = AppIcons.Play)
            TimerState.RINGING -> AppButton(stringResource(R.string.clock_action_stop), { actions.onStop(timer) }, size = size, enabled = enabled, leadingIcon = AppIcons.Stop)
        }
    }
}

@Composable
private fun AddMinuteButton(size: AppButtonSize, enabled: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.clock_action_add_minute_cd)
    AppButton(
        text = rememberUiFormatters().time.localize(stringResource(R.string.clock_action_add_minute)),
        onClick = onClick,
        variant = AppButtonVariant.Tonal,
        size = size,
        enabled = enabled,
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
