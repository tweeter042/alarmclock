package io.github.tweeter042.alarmclock.feature.clock.screenshot

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.picker.DurationDigits
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.feature.clock.bedside.BedsideActions
import io.github.tweeter042.alarmclock.feature.clock.bedside.BedsideClockScreen
import io.github.tweeter042.alarmclock.feature.clock.bedside.BedsidePrefs
import io.github.tweeter042.alarmclock.feature.clock.bedside.BedsideUiState
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchActions
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchScreen
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchUiState
import io.github.tweeter042.alarmclock.feature.clock.timer.NewTimerSheetContent
import io.github.tweeter042.alarmclock.feature.clock.timer.PresetEditorContent
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerActions
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerScreen
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerUiState
import io.github.tweeter042.alarmclock.feature.clock.worldclock.AddCityContent
import io.github.tweeter042.alarmclock.feature.clock.worldclock.CityDetailContent
import io.github.tweeter042.alarmclock.feature.clock.worldclock.WorldClockActions
import io.github.tweeter042.alarmclock.feature.clock.worldclock.WorldClockScreen
import io.github.tweeter042.alarmclock.feature.clock.worldclock.WorldClockUiState
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.TimeZone

/**
 * All four clock screens (and their sheets) in Minimal (light, 24 h) and Neon (dark, 12 h).
 * PNGs go to build/screenshots-out/.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ClockScreenshotTest(private val themeId: ThemeId, private val dark: Boolean, private val use24h: Boolean) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} dark={1}")
        fun variants(): List<Array<Any>> = listOf(
            arrayOf(ThemeId.MINIMAL, false, true),
            arrayOf(ThemeId.NEON, true, false),
        )
    }

    @get:Rule
    val compose = createComposeRule()

    private val slug = themeId.name.lowercase(Locale.ROOT) + if (dark) "_dark" else "_light"
    private val settings: AppSettings get() = Samples.settings(themeId, use24h)

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
    }

    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(settings, dark, content) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/clock_${name}_$slug.png")
    }

    // --- World clock ----------------------------------------------------------------------

    private fun world(name: String, state: WorldClockUiState, reordering: Boolean = false) = capture(name) {
        WorldClockScreen(state, WorldClockActions(), reordering, remember { SnackbarHostState() }, topActions = { WorldTopActions() })
    }

    @Test
    fun worldClock() = world("world", Samples.worldClocks)

    @Test
    fun worldClockReorder() = world("world_reorder", Samples.worldClocks, reordering = true)

    @Test
    fun worldClockEmpty() = world("world_empty", WorldClockUiState(loaded = true))

    @Test
    fun addCitySheet() = capture("world_add") {
        SheetFrame(stringResource(R.string.clock_world_add)) {
            AddCityContent(existing = Samples.worldClocks.cities, onAdd = {}, initialQuery = "san")
        }
    }

    @Test
    fun cityDetail() = capture("world_detail") {
        SheetFrame(null) { CityDetailContent(Samples.worldClocks.cities.first(), onRemove = {}) }
    }

    // --- Timer ----------------------------------------------------------------------------

    private fun timer(name: String, state: TimerUiState, digits: DurationDigits = DurationDigits()) = capture(name) {
        TimerScreen(state, TimerActions(), digits, onDigitsChange = {}, snackbarHostState = remember { SnackbarHostState() }, topActions = { SampleTopActions() })
    }

    @Test
    fun timerComposer() = timer("timer_composer", Samples.noTimers, DurationDigits("1030"))

    @Test
    fun timerSingle() = timer("timer_single", Samples.oneTimer)

    @Test
    fun timerSeveral() = timer("timer_several", Samples.threeTimers)

    /** Phone timers and, under "On watch", the watch's own: one ringing (Stop, +1 min), one running. */
    @Test
    @Config(qualifiers = "+h1500dp")
    fun timerOnWatch() = timer("timer_on_watch", Samples.withWatch)

    /** Only watch timers, the watch out of reach: no countdown, "Not connected", buttons off. */
    @Test
    fun timerOnWatchNotConnected() = timer("timer_on_watch_offline", Samples.watchOnly)

    @Test
    fun newTimerSheet() = capture("timer_new_sheet") {
        SheetFrame(stringResource(R.string.clock_timer_new_title)) {
            NewTimerSheetContent(DurationDigits("500"), {}, Samples.presets, {}, {}, {}, {})
        }
    }

    @Test
    fun presetEditor() = capture("timer_preset_editor") {
        SheetFrame(stringResource(R.string.clock_preset_edit_title)) {
            PresetEditorContent(Samples.presets[1], DurationDigits(), onSave = {}, onDelete = {})
        }
    }

    // --- Stopwatch ------------------------------------------------------------------------

    private fun stopwatch(name: String, state: StopwatchUiState) = capture(name) {
        StopwatchScreen(state, StopwatchActions(), topActions = { SampleTopActions() })
    }

    @Test
    fun stopwatchRunning() = stopwatch("stopwatch_running", Samples.stopwatchRunning)

    @Test
    fun stopwatchReset() = stopwatch("stopwatch_reset", Samples.stopwatchReset)

    // --- Bedside clock --------------------------------------------------------------------

    private fun bedside(name: String, prefs: BedsidePrefs = BedsidePrefs(brightness = 1f), controls: Boolean = false) = capture(name) {
        BedsideClockScreen(BedsideUiState(Samples.nextAlarm, Samples.weather, prefs), controls, BedsideActions())
    }

    @Test
    fun bedside() = bedside("bedside")

    @Test
    fun bedsideControls() = bedside("bedside_controls", BedsidePrefs(brightness = 0.3f), controls = true)

    @Test
    fun bedsideRedTint() = bedside("bedside_red", BedsidePrefs(brightness = 1f, redTint = true))

    @Test
    @Config(qualifiers = "w891dp-h411dp-xxhdpi")
    fun bedsideLandscape() = bedside("bedside_landscape")
}
