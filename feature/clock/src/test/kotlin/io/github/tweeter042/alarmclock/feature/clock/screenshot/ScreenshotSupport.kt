package io.github.tweeter042.alarmclock.feature.clock.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.BorderStyle
import io.github.tweeter042.alarmclock.core.designsystem.theme.CardFill
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.entity.WorldClock
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.ProvideAppEnvironment
import io.github.tweeter042.alarmclock.core.ui.component.TopLevelActions
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchUiState
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerUiState
import io.github.tweeter042.alarmclock.feature.clock.timer.ringingFirst
import io.github.tweeter042.alarmclock.feature.clock.worldclock.ResolvedCity
import io.github.tweeter042.alarmclock.feature.clock.worldclock.WorldClockUiState
import java.time.ZoneId

internal const val OUT = "build/screenshots-out"

/** Sample data at a fixed moment: Sunday 29 November 2026, 22:30 in Bangkok. */
internal object Samples {
    val ZONE: ZoneId = ZoneId.of("Asia/Bangkok")
    const val NOW: Long = 1_795_966_200_000L

    fun settings(themeId: ThemeId, use24h: Boolean = true, numerals: NumeralStyle = NumeralStyle.ARABIC) = AppSettings(
        appearance = AppearanceSettings(themeId = themeId),
        region = RegionSettings(timeFormat = if (use24h) TimeFormatPref.H24 else TimeFormatPref.H12, numerals = numerals),
        // Static frames: reduce motion stops infinite animations (cursors, blinking colons, pulses).
        accessibility = AccessibilitySettings(reduceMotion = true),
        onboardingCompleted = true,
    )

    val worldClocks = WorldClockUiState(
        loaded = true,
        cities = listOf(
            WorldClock(id = 1, zoneId = "Asia/Tokyo", label = "Tokyo", sortOrder = 0),
            WorldClock(id = 2, zoneId = "Europe/London", label = "London", sortOrder = 1),
            WorldClock(id = 3, zoneId = "America/New_York", label = "New York", sortOrder = 2),
            WorldClock(id = 4, zoneId = "Asia/Kolkata", label = "Mumbai", sortOrder = 3),
            WorldClock(id = 5, zoneId = "Australia/Sydney", label = "Sydney", sortOrder = 4),
            WorldClock(id = 6, zoneId = "America/Sao_Paulo", label = "São Paulo", sortOrder = 5),
        ).map(ResolvedCity::of),
    )

    val presets = listOf(
        TimerPreset(id = 1, label = "Tea", durationMs = 3 * 60_000L, sortOrder = 0),
        TimerPreset(id = 2, label = "Eggs", durationMs = 7 * 60_000L, sortOrder = 1),
        TimerPreset(id = 3, label = "Power nap", durationMs = 20 * 60_000L, sortOrder = 2),
        TimerPreset(id = 4, label = "", durationMs = 45_000L, sortOrder = 3),
    )

    val pasta = TimerModel(
        id = 1, label = "Pasta", durationMs = 10 * 60_000L, state = TimerState.RUNNING,
        endAt = NOW + 6 * 60_000L + 42_400L, remainingMs = 0, createdAt = 1,
    )
    val laundry = TimerModel(id = 2, label = "", durationMs = 45 * 60_000L, state = TimerState.PAUSED, remainingMs = 31 * 60_000L + 5_000L, createdAt = 2)
    val oven = TimerModel(id = 3, label = "Oven", durationMs = 25 * 60_000L, state = TimerState.RINGING, endAt = NOW - 12_000L, remainingMs = 0, createdAt = 3)

    val oneTimer = TimerUiState(loaded = true, timers = listOf(pasta), presets = presets)
    val threeTimers = TimerUiState(loaded = true, timers = ringingFirst(listOf(pasta, laundry, oven)), presets = presets)
    val noTimers = TimerUiState(loaded = true, timers = emptyList(), presets = presets)

    val stopwatchRunning = StopwatchUiState.of(
        StopwatchState(
            running = true,
            startedAt = NOW - 83_000L,
            accumulatedMs = 41_230L,
            laps = listOf(21_400L, 44_870L, 63_120L, 88_910L, 107_560L),
        ),
    )
    val stopwatchReset = StopwatchUiState.of(StopwatchState())

    val nextAlarm = NextAlarm(RingKind.ALARM, 1, triggerAt = NOW + 8 * 3_600_000L + 30 * 60_000L, label = "Work")
    val weather = WeatherSnapshot(temperatureC = 26.4, condition = WeatherCondition.PARTLY_CLOUDY, weatherCode = 2, isDay = false, fetchedAt = NOW - 1_800_000L)
}

/** Light where the theme has a light mode (Terminal, Neon and AMOLED are dark-only). */
internal fun defaultDark(themeId: ThemeId): Boolean = !ThemeCatalog.theme(themeId).supportsLight

/** The app environment of a screenshot: fake graph, settings, the frozen clock and the theme. */
@Composable
internal fun ScreenshotHost(settings: AppSettings, dark: Boolean, content: @Composable () -> Unit) {
    val graph = FakeAppGraph(settings = FakeSettingsRepository(settings))
    ProvideAppEnvironment(graph, settings) {
        CompositionLocalProvider(LocalUiClock provides FixedUiClock(Samples.NOW, Samples.ZONE)) {
            AlarmClockTheme(settings.appearance, settings.accessibility, forceDark = dark, content = content)
        }
    }
}

/** The top-bar actions of a tab as the destinations show them. */
@Composable
internal fun SampleTopActions(extra: @Composable () -> Unit = {}) {
    TopLevelActions(onOpenSettings = {}) { extra() }
}

/** The World clock tab's actions: bedside clock, reorder, settings. */
@Composable
internal fun WorldTopActions() {
    SampleTopActions {
        AppIconButton(AppIcons.Night, stringResource(R.string.clock_world_bedside), onClick = {})
        AppIconButton(AppIcons.Sort, stringResource(R.string.clock_world_reorder), onClick = {})
    }
}

/**
 * A still picture of an `AppBottomSheet` over the dimmed screen. A real `ModalBottomSheet` lives in
 * its own dialog window, which Robolectric composites at the wrong size, so sheet bodies are
 * captured in this frame (like core:ui and the other features do).
 */
@Composable
internal fun SheetFrame(title: String?, content: @Composable ColumnScope.() -> Unit) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val container = when (tokens.traits.cardFill) {
        CardFill.Frosted -> c.surface.copy(alpha = 0.96f)
        CardFill.Outline -> c.background
        CardFill.Solid -> c.surface
    }
    val b = AppTheme.border
    val border = if (b.isVisible) ContainerBorder(b.width, b.color, b.style == BorderStyle.Dashed) else null
    ThemedBackground(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(c.scrim)) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .themedContainer(tokens.shapes.sheet, SolidColor(container), border, ShadowSpec.None)
                    .navigationBarsPadding(),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 12.dp, bottom = 8.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .themedContainer(tokens.shapes.track, SolidColor(c.onSurfaceVariant.copy(alpha = 0.5f)), null, ShadowSpec.None),
                )
                CompositionLocalProvider(LocalContentColor provides c.onSurface) {
                    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                        if (title != null) {
                            Text(
                                text = if (tokens.traits.bracketedLabels) "> $title" else title,
                                style = tokens.typography.titleLarge,
                                color = c.onSurface,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                            )
                        }
                        content()
                    }
                }
            }
        }
    }
}
