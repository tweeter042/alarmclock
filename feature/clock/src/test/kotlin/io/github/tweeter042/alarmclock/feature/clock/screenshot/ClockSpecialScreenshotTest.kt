package io.github.tweeter042.alarmclock.feature.clock.screenshot

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.picker.DurationDigits
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchActions
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchScreen
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerActions
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerScreen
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
 * Cases with their own code paths: the stopwatch on split-flap cards (hundredths on a small
 * card), the world clock on analog dials, and the timer and stopwatch with 200 % text.
 */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ClockSpecialScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
    }

    private fun capture(name: String, settings: AppSettings, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(settings, dark, content) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/clock_$name.png")
    }

    @Test
    fun flipStopwatch() = capture("stopwatch_running_flip_clock_light", Samples.settings(ThemeId.FLIP_CLOCK)) {
        StopwatchScreen(Samples.stopwatchRunning, StopwatchActions(), topActions = { SampleTopActions() })
    }

    @Test
    fun analogWorldClock() = capture("world_analog_light", Samples.settings(ThemeId.ANALOG, use24h = false)) {
        WorldClockScreen(Samples.worldClocks, WorldClockActions(), reordering = false, remember { SnackbarHostState() }, topActions = { WorldTopActions() })
    }

    @Test
    fun retroLcdTimers() = capture("timer_several_retro_lcd_light", Samples.settings(ThemeId.RETRO_LCD)) {
        TimerScreen(Samples.threeTimers, TimerActions(), DurationDigits(), {}, remember { SnackbarHostState() }, topActions = { SampleTopActions() })
    }

    @Test
    @Config(fontScale = 2.0f)
    fun largeTextTimers() = capture("timer_several_large_text", Samples.settings(ThemeId.MINIMAL)) {
        TimerScreen(Samples.threeTimers, TimerActions(), DurationDigits(), {}, remember { SnackbarHostState() }, topActions = { SampleTopActions() })
    }

    @Test
    @Config(fontScale = 2.0f)
    fun largeTextStopwatch() = capture("stopwatch_running_large_text", Samples.settings(ThemeId.MINIMAL)) {
        StopwatchScreen(Samples.stopwatchRunning, StopwatchActions(), topActions = { SampleTopActions() })
    }

    /** Titles that wrap keep the first letter of each line (no pill-shaped clip cuts into them). */
    @Test
    fun longTimerTitles() = capture("timer_long_titles", Samples.settings(ThemeId.MINIMAL)) {
        TimerScreen(Samples.longTitles, TimerActions(), DurationDigits(), {}, remember { SnackbarHostState() }, topActions = { SampleTopActions() })
    }

    @Test
    @Config(fontScale = 2.0f)
    fun largeTextWorldClock() = capture("world_large_text", Samples.settings(ThemeId.MINIMAL)) {
        WorldClockScreen(Samples.worldClocks, WorldClockActions(), reordering = true, remember { SnackbarHostState() }, topActions = { WorldTopActions() })
    }
}
