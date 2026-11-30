package io.github.tweeter042.alarmclock.feature.clock.screenshot

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.picker.DurationDigits
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.feature.clock.bedside.BedsideActions
import io.github.tweeter042.alarmclock.feature.clock.bedside.BedsideClockScreen
import io.github.tweeter042.alarmclock.feature.clock.bedside.BedsidePrefs
import io.github.tweeter042.alarmclock.feature.clock.bedside.BedsideUiState
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchActions
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchScreen
import io.github.tweeter042.alarmclock.feature.clock.timer.PresetEditorContent
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerActions
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerScreen
import io.github.tweeter042.alarmclock.feature.clock.worldclock.AddCityContent
import io.github.tweeter042.alarmclock.feature.clock.worldclock.CityDetailContent
import io.github.tweeter042.alarmclock.feature.clock.worldclock.WorldClockActions
import io.github.tweeter042.alarmclock.feature.clock.worldclock.WorldClockScreen
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/**
 * Thai: every screen in Minimal (light, 24 h), plus the world clock and the timers with Thai
 * numerals (๐–๙), to catch clipped or badly wrapped Thai text.
 */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi")
class ClockThaiScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
    }

    private fun capture(name: String, settings: AppSettings = Samples.settings(ThemeId.MINIMAL), content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(settings, dark = false, content) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/clock_${name}_th.png")
    }

    private val thaiDigits = Samples.settings(ThemeId.MINIMAL, use24h = false, numerals = NumeralStyle.THAI)

    @Test
    fun worldClock() = capture("world") {
        WorldClockScreen(Samples.worldClocks, WorldClockActions(), reordering = false, remember { SnackbarHostState() }, topActions = { WorldTopActions() })
    }

    @Test
    fun worldClockThaiNumerals() = capture("world_numerals", thaiDigits) {
        WorldClockScreen(Samples.worldClocks, WorldClockActions(), reordering = false, remember { SnackbarHostState() }, topActions = { WorldTopActions() })
    }

    @Test
    fun addCity() = capture("world_add") {
        SheetFrame(stringResource(R.string.clock_world_add)) { AddCityContent(Samples.worldClocks.cities, onAdd = {}, initialQuery = "ญี่ปุ่น") }
    }

    @Test
    fun cityDetail() = capture("world_detail") {
        SheetFrame(null) { CityDetailContent(Samples.worldClocks.cities[3], onRemove = {}) }
    }

    @Test
    fun timerComposer() = capture("timer_composer") {
        TimerScreen(Samples.noTimers, TimerActions(), DurationDigits("130"), {}, remember { SnackbarHostState() }, topActions = { SampleTopActions() })
    }

    @Test
    @Config(qualifiers = "+h1500dp")
    fun timerOnWatch() = capture("timer_on_watch") {
        TimerScreen(Samples.withWatch, TimerActions(), DurationDigits(), {}, remember { SnackbarHostState() }, topActions = { SampleTopActions() })
    }

    /** The watch's fixed names wrap at 200 %: both lines keep their first letter. */
    @Test
    @Config(qualifiers = "+h1500dp", fontScale = 2.0f)
    fun timerOnWatchLargeText() = capture("timer_on_watch_large_text", thaiDigits) {
        TimerScreen(Samples.withWatch, TimerActions(), DurationDigits(), {}, remember { SnackbarHostState() }, topActions = { SampleTopActions() })
    }

    @Test
    fun timersThaiNumerals() = capture("timer_several_numerals", thaiDigits) {
        TimerScreen(Samples.threeTimers, TimerActions(), DurationDigits(), {}, remember { SnackbarHostState() }, topActions = { SampleTopActions() })
    }

    @Test
    fun timerSingle() = capture("timer_single") {
        TimerScreen(Samples.oneTimer, TimerActions(), DurationDigits(), {}, remember { SnackbarHostState() }, topActions = { SampleTopActions() })
    }

    @Test
    fun presetEditor() = capture("timer_preset_editor") {
        SheetFrame(stringResource(R.string.clock_preset_new_title)) { PresetEditorContent(null, DurationDigits("300"), onSave = {}, onDelete = {}) }
    }

    @Test
    fun stopwatch() = capture("stopwatch_running") {
        StopwatchScreen(Samples.stopwatchRunning, StopwatchActions(), topActions = { SampleTopActions() })
    }

    @Test
    fun bedside() = capture("bedside_controls") {
        BedsideClockScreen(BedsideUiState(Samples.nextAlarm, Samples.weather, BedsidePrefs(brightness = 0.6f)), controlsVisible = true, actions = BedsideActions())
    }
}
