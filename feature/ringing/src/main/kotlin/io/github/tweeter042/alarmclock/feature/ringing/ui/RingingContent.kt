package io.github.tweeter042.alarmclock.feature.ringing.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockDisplay
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.ringing.R
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingUiState
import io.github.tweeter042.alarmclock.feature.ringing.logic.SnoozeBlock
import io.github.tweeter042.alarmclock.feature.ringing.logic.WeatherUi
import java.time.Instant

/** The ringing alarm: the time, date, label and weather above; Snooze and Dismiss below. */
@Composable
internal fun RingingContent(state: RingUiState.Ringing, actions: RingActions, modifier: Modifier = Modifier) {
    val f = rememberUiFormatters()
    val region = LocalRegionSettings.current
    val haptics = rememberAppHaptics()
    // The clock shows hours and minutes: wake up once a minute (aligned to the wall clock).
    val now = rememberNow(60_000L)
    val zone = rememberZone()
    val local = Instant.ofEpochMilli(now).atZone(zone)
    val header = state.header
    val title = ringTitle(header)

    RingLayout(
        paneTitle = stringResource(R.string.ring_announce_ringing, title),
        modifier = modifier,
        top = {
            if (header.kind != RingKind.ALARM) IconLine(kindIcon(header.kind), kindTitle(header.kind), emphasis = true)
            RingingBell()
            // Hero clocks are sized in dp and keep their proportions at any font scale (AM/PM included).
            ClockDisplay(
                time = local.toLocalTime(),
                use24h = f.time.use24h,
                numerals = region.numerals,
                size = ClockSize.Hero,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppTheme.spacing.xs))
            if (state.showDate) RingSubtitle(f.time.dateLong(local.toLocalDate(), withYear = false))
            Spacer(Modifier.height(AppTheme.spacing.sm))
            RingTitle(title)
            state.weather?.let { WeatherLine(it) }
            if (state.dismiss.startsMission) {
                IconLine(AppIcons.Mission, stringResource(R.string.ring_missions_line, missionList(state.dismiss.missions)))
            }
        },
        actions = {
            val snooze = state.snooze
            AppButton(
                text = stringResource(R.string.ring_snooze_for, f.duration.duration(snooze.minutes * MINUTE)),
                onClick = {
                    haptics.click()
                    actions.snooze(header.ringId)
                },
                variant = AppButtonVariant.Tonal,
                size = AppButtonSize.ExtraLarge,
                enabled = snooze.enabled,
                leadingIcon = AppIcons.Snooze,
                modifier = Modifier.fillMaxWidth(),
            )
            val caption = when {
                snooze.block == SnoozeBlock.OFF -> stringResource(R.string.ring_snooze_off)
                snooze.block == SnoozeBlock.LIMIT_REACHED -> stringResource(R.string.ring_snooze_limit)
                snooze.viaMissions -> stringResource(R.string.ring_snooze_needs_missions)
                snooze.left != null -> countString(R.plurals.ring_snoozes_left, snooze.left)
                else -> null
            }
            if (caption != null) RingCaption(caption)
            Spacer(Modifier.height(AppTheme.spacing.xs))
            DismissControl(state, actions)
        },
    )
}

@Composable
private fun DismissControl(state: RingUiState.Ringing, actions: RingActions) {
    val haptics = rememberAppHaptics()
    val dismiss = state.dismiss
    val ringId = state.header.ringId
    val label = if (dismiss.startsMission) {
        pluralStringResource(R.plurals.ring_start_missions, dismiss.missions.size)
    } else {
        stringResource(R.string.ring_dismiss)
    }
    val icon = if (dismiss.startsMission) AppIcons.Mission else AppIcons.AlarmOff
    if (dismiss.slide) {
        SlideToConfirm(
            text = if (dismiss.startsMission) {
                pluralStringResource(R.plurals.ring_slide_to_start_missions, dismiss.missions.size)
            } else {
                stringResource(R.string.ring_slide_to_dismiss)
            },
            actionLabel = label,
            icon = icon,
            onConfirmed = { actions.dismiss(ringId) },
        )
    } else {
        AppButton(
            text = label,
            onClick = {
                haptics.confirm()
                actions.dismiss(ringId)
            },
            variant = AppButtonVariant.Primary,
            size = AppButtonSize.ExtraLarge,
            leadingIcon = icon,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A softly breathing alarm icon above the clock (still with reduce motion). */
@Composable
private fun RingingBell() {
    val motion = AppTheme.motion
    val scale = if (motion.ambientEnabled) {
        val transition = rememberInfiniteTransition(label = "bell")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(tween(motion.longMillis.coerceAtLeast(600), easing = motion.effectiveEasing), RepeatMode.Reverse),
            label = "bell-scale",
        )
        value
    } else {
        1f
    }
    Icon(
        imageVector = AppIcons.Alarm,
        contentDescription = null,
        tint = AppTheme.colors.primary,
        modifier = Modifier.size(36.dp).scale(scale),
    )
}

/** "☁ 28° Partly cloudy", read as one phrase. */
@Composable
internal fun WeatherLine(weather: WeatherUi, modifier: Modifier = Modifier) {
    val snapshot = weather.snapshot
    val degrees = temperature(snapshot.temperatureC, weather.unit)
    val condition = weatherName(snapshot.condition)
    val c = AppTheme.colors
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = "$condition, ${degrees.spoken}" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(weatherIcon(snapshot.condition, snapshot.isDay), contentDescription = null, tint = c.primary, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(AppTheme.spacing.sm))
        Text(degrees.shown, style = AppTheme.typography.titleLarge, color = c.onBackground)
        Spacer(Modifier.width(AppTheme.spacing.sm))
        Text(condition, style = AppTheme.typography.bodyLarge.forScript(condition), color = c.onSurfaceVariant)
    }
}

private const val MINUTE = 60_000L
