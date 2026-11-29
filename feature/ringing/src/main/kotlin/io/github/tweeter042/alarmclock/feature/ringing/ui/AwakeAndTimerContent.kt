package io.github.tweeter042.alarmclock.feature.ringing.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockText
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.ProgressRing
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.DurationStyle
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberRemainingMillis
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.ringing.R
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingUiState

/** "Are you awake?" with the time left to answer and a big "I'm awake". */
@Composable
internal fun AwakeCheckContent(state: RingUiState.AwakeCheck, actions: RingActions, modifier: Modifier = Modifier) {
    val f = rememberUiFormatters()
    val region = LocalRegionSettings.current
    val haptics = rememberAppHaptics()
    val remaining = rememberRemainingMillis(state.deadlineAt)
    val total = state.responseSeconds * 1_000L
    val title = stringResource(R.string.ring_awake_title)
    val left = stringResource(R.string.ring_awake_time_left, f.duration.durationWithSeconds(remaining, DurationStyle.LONG))

    RingLayout(
        paneTitle = title,
        modifier = modifier,
        top = {
            ProgressRing(
                progress = if (total > 0) remaining.toFloat() / total else 0f,
                size = 200.dp,
                strokeWidth = 12.dp,
                modifier = Modifier.clearAndSetSemantics { contentDescription = left },
            ) {
                // Inset so the digits stay inside the ring.
                ClockText(
                    f.duration.countdown(remaining),
                    size = ClockSize.Medium,
                    numerals = region.numerals,
                    modifier = Modifier.padding(horizontal = 34.dp),
                )
            }
            RingTitle(title)
            RingSubtitle(stringResource(R.string.ring_awake_body))
        },
        actions = {
            AppButton(
                text = stringResource(R.string.ring_awake_confirm),
                onClick = {
                    haptics.confirm()
                    actions.confirmAwake(state.header.ringId)
                },
                variant = AppButtonVariant.Primary,
                size = AppButtonSize.ExtraLarge,
                leadingIcon = AppIcons.CheckCircle,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

/** A timer that ended: "Time's up", its label, how long ago, "+1 min" and Stop. */
@Composable
internal fun TimerContent(state: RingUiState.Timer, actions: RingActions, modifier: Modifier = Modifier) {
    val f = rememberUiFormatters()
    val region = LocalRegionSettings.current
    val haptics = rememberAppHaptics()
    val now = rememberNow(1_000L)
    val zone = rememberZone()
    val title = stringResource(R.string.ring_timer_title)
    val label = state.header.label
    val overrun = ((now - state.endedAt).coerceAtLeast(0L) / 1_000L) * 1_000L
    val overrunSpoken = stringResource(R.string.ring_timer_overrun_cd, f.duration.durationWithSeconds(overrun, DurationStyle.LONG))
    val ringId = state.header.ringId

    RingLayout(
        paneTitle = if (label.isBlank()) title else "$title. $label",
        modifier = modifier,
        top = {
            Icon(AppIcons.Hourglass, contentDescription = null, tint = AppTheme.colors.primary, modifier = Modifier.size(48.dp))
            RingTitle(title)
            if (label.isNotBlank()) RingSubtitle(label)
            ClockText(
                text = stringResource(R.string.ring_timer_overrun, f.duration.countdown(overrun)),
                size = ClockSize.Large,
                numerals = region.numerals,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = overrunSpoken },
            )
            RingCaption(stringResource(R.string.ring_timer_ended_at, f.time.time(state.endedAt, zone)))
        },
        actions = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)) {
                val addMinute = stringResource(R.string.ring_timer_add_minute_cd)
                AppButton(
                    text = stringResource(R.string.ring_timer_add_minute),
                    onClick = {
                        haptics.click()
                        actions.snooze(ringId)
                    },
                    variant = AppButtonVariant.Tonal,
                    size = AppButtonSize.ExtraLarge,
                    modifier = Modifier.weight(1f).semantics { contentDescription = addMinute },
                )
                AppButton(
                    text = stringResource(R.string.ring_timer_stop),
                    onClick = {
                        haptics.confirm()
                        actions.dismiss(ringId)
                    },
                    variant = AppButtonVariant.Primary,
                    size = AppButtonSize.ExtraLarge,
                    leadingIcon = AppIcons.Stop,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    )
}
