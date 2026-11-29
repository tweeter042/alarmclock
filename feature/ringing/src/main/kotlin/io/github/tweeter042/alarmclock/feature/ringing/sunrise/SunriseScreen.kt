package io.github.tweeter042.alarmclock.feature.ringing.sunrise

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockDisplay
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.LocalThemeTokens
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.ringing.R
import io.github.tweeter042.alarmclock.feature.ringing.logic.SkyColors
import io.github.tweeter042.alarmclock.feature.ringing.logic.SunriseMath
import io.github.tweeter042.alarmclock.feature.ringing.ui.forScript
import java.time.Instant
import kotlin.math.roundToInt

/** The live sunrise: progress follows the clock (one update a second is smooth over minutes). */
@Composable
internal fun SunriseRoute(state: SunriseUiState, onStop: () -> Unit) {
    val now = rememberNow(1_000L)
    SunriseScreen(state, progress = state.progress(now), now = now, onStop = onStop)
}

/**
 * The sunrise at [progress] (0..1): a sky from night blue through deep red, orange and warm
 * yellow to daylight with the sun rising from below the screen, the clock, the alarm time and
 * "Stop sunrise". Text switches between light and dark so it stays readable on the sky.
 */
@Composable
internal fun SunriseScreen(
    state: SunriseUiState,
    progress: Float,
    now: Long,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val f = rememberUiFormatters()
    val region = LocalRegionSettings.current
    val zone = rememberZone()
    val sky = remember(progress, state.warmToCool) { SunriseMath.sky(progress, state.warmToCool) }
    val skyBehindClock = SunriseMath.skyAt(sky, CLOCK_POSITION)
    val behindClock = Color(skyBehindClock)
    // White on dark sky, near-black on bright sky (simulation colours, not theme colours).
    val darkContent = SunriseMath.prefersDarkContent(skyBehindClock)
    val content = if (darkContent) DARK_CONTENT else Color.White
    val title = stringResource(R.string.ring_sunrise_title)
    val alarmAt = stringResource(R.string.ring_sunrise_alarm_at, f.time.time(state.endAt, zone))
    val brightness = stringResource(R.string.ring_sunrise_brightness, f.time.number((SunriseMath.brightness(progress, state.maxBrightnessPercent) * 100).roundToInt()))
    val spacing = AppTheme.spacing
    // The theme's clock faces draw on the page colour: give them the sky as their page, so the
    // digits, their AM/PM label and unlit segments read on it in every theme.
    val tokens = AppTheme.tokens
    val skyTokens = remember(tokens, behindClock, content) {
        tokens.copy(
            colors = tokens.colors.copy(
                background = behindClock,
                onBackground = content,
                onSurfaceVariant = content.copy(alpha = 0.82f),
                clockDigit = content,
                clockGhost = content.copy(alpha = 0.12f),
            ),
        )
    }
    // The clock alone also takes the sky as its surface (the analog face draws its dial in it,
    // which would otherwise stay the theme's, e.g. white under white hands) and is dark or light
    // with the sky, which faces use to shade their dial, panel and glow.
    val clockTokens = remember(skyTokens, behindClock, darkContent) {
        skyTokens.copy(isDark = !darkContent, colors = skyTokens.colors.copy(surface = behindClock, isDark = !darkContent))
    }

    SkySystemBars(sky)
    Box(
        modifier
            .fillMaxSize()
            .drawBehind { drawSky(sky, progress) }
            .semantics { paneTitle = title },
    ) {
        CompositionLocalProvider(LocalThemeTokens provides skyTokens, LocalContentColor provides content) {
            Column(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding().padding(horizontal = spacing.screen)) {
                Column(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.CenterVertically),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Sunrise, contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(spacing.sm))
                        Text(title, style = AppTheme.typography.titleMedium.forScript(title), color = content)
                    }
                    CompositionLocalProvider(LocalThemeTokens provides clockTokens) {
                        ClockDisplay(
                            time = Instant.ofEpochMilli(now).atZone(zone).toLocalTime(),
                            use24h = f.time.use24h,
                            numerals = region.numerals,
                            size = ClockSize.Hero,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(alarmAt, style = AppTheme.typography.titleLarge.forScript(alarmAt), color = content, textAlign = TextAlign.Center)
                    if (state.label.isNotBlank()) {
                        Text(state.label, style = AppTheme.typography.bodyLarge.forScript(state.label), color = content.copy(alpha = 0.85f), textAlign = TextAlign.Center)
                    }
                    Text(
                        text = brightness,
                        style = AppTheme.typography.bodyMedium.forScript(brightness),
                        color = content.copy(alpha = 0.75f),
                        modifier = Modifier.semantics { contentDescription = brightness },
                    )
                }
                AppButton(
                    text = stringResource(R.string.ring_sunrise_stop),
                    onClick = onStop,
                    variant = AppButtonVariant.Primary,
                    size = AppButtonSize.Large,
                    leadingIcon = AppIcons.Stop,
                    modifier = Modifier.fillMaxWidth().padding(bottom = spacing.xl),
                )
            }
        }
    }
}

/** Status and navigation bar icons that stay readable on the sky: light at night, dark in daylight. */
@Composable
private fun SkySystemBars(sky: SkyColors) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val darkStatusIcons = SunriseMath.prefersDarkContent(sky.zenith)
    val darkNavigationIcons = SunriseMath.prefersDarkContent(sky.horizon)
    DisposableEffect(view, darkStatusIcons, darkNavigationIcons) {
        view.context.findActivity()?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = darkStatusIcons
                isAppearanceLightNavigationBars = darkNavigationIcons
            }
        }
        onDispose { }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Where the clock sits on the sky (fraction of the height from the top). */
private const val CLOCK_POSITION = 0.4f

/** Text on bright sky: near-black at the usual high-emphasis alpha. */
private val DARK_CONTENT = Color(0xDE000000)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSky(sky: SkyColors, progress: Float) {
    val zenith = Color(sky.zenith)
    val horizon = Color(sky.horizon)
    drawRect(Brush.verticalGradient(listOf(zenith, Color(SunriseMath.skyAt(sky, 0.55f)), horizon)))
    val sun = Color(sky.sun)
    val center = Offset(size.width / 2f, size.height * SunriseMath.sunCenterY(progress))
    val glow = size.width * (0.75f + 0.35f * progress)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(sun.copy(alpha = 0.25f + 0.45f * progress), sun.copy(alpha = 0f)),
            center = center,
            radius = glow,
        ),
        radius = glow,
        center = center,
    )
    drawCircle(color = sun, radius = size.width * 0.14f, center = center)
}
