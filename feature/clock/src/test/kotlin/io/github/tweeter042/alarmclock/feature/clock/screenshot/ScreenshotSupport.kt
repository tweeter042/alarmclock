package io.github.tweeter042.alarmclock.feature.clock.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSheetSurface
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.entity.WorldClock
import io.github.tweeter042.alarmclock.core.model.service.WatchTimers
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

    /** Timers the Galaxy Watch runs (its own ids, no names): one ringing, one running. */
    val watchTimers = WatchTimers(
        timers = listOf(
            TimerModel(id = 2, durationMs = 60_000L, state = TimerState.RINGING, endAt = NOW - 8_000L, remainingMs = 0, createdAt = 2),
            TimerModel(id = 1, durationMs = 15 * 60_000L, state = TimerState.RUNNING, endAt = NOW + 9 * 60_000L + 12_000L, remainingMs = 15 * 60_000L, createdAt = 1),
        ),
        connected = true,
    )

    val oneTimer = TimerUiState(loaded = true, timers = listOf(pasta), presets = presets)
    val withWatch = TimerUiState(loaded = true, timers = listOf(pasta, laundry), presets = presets, watch = watchTimers)
    val watchOnly = TimerUiState(loaded = true, timers = emptyList(), presets = presets, watch = watchTimers.copy(connected = false))
    val threeTimers = TimerUiState(loaded = true, timers = ringingFirst(listOf(pasta, laundry, oven)), presets = presets)

    /** Names long enough to wrap onto a second line in the compact cards. */
    val longTitles = TimerUiState(
        loaded = true,
        timers = ringingFirst(listOf(pasta.copy(label = "Washing machine downstairs"), laundry.copy(label = "Sourdough proofing in the kitchen"), oven)),
        presets = presets,
    )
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
 * its own window, which Robolectric draws blank at wrap-content size, so the sheet's body is drawn
 * by [AppSheetSurface], exactly as `AppBottomSheet` draws it in its window ([title] included).
 */
@Composable
internal fun SheetFrame(title: String?, content: @Composable ColumnScope.() -> Unit) {
    ThemedBackground(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(AppTheme.colors.scrim), contentAlignment = Alignment.BottomCenter) {
            AppSheetSurface(title = title, content = content)
        }
    }
}
