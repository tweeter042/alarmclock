package io.github.tweeter042.alarmclock.feature.sleep.screenshot

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.connected.SmartThingsDevicePicker
import io.github.tweeter042.alarmclock.feature.sleep.SleepTestTags
import io.github.tweeter042.alarmclock.feature.sleep.calculator.CalculatorActions
import io.github.tweeter042.alarmclock.feature.sleep.calculator.CalculatorMode
import io.github.tweeter042.alarmclock.feature.sleep.calculator.WakeCalculatorScreen
import io.github.tweeter042.alarmclock.feature.sleep.home.LastNightState
import io.github.tweeter042.alarmclock.feature.sleep.home.SleepActions
import io.github.tweeter042.alarmclock.feature.sleep.home.SleepScreen
import io.github.tweeter042.alarmclock.feature.sleep.settings.BedtimeActions
import io.github.tweeter042.alarmclock.feature.sleep.settings.BedtimeSettingsScreen
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SleepSoundsScreen
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundsActions
import io.github.tweeter042.alarmclock.feature.sleep.stats.SleepStatsScreen
import io.github.tweeter042.alarmclock.feature.sleep.stats.StatsActions
import io.github.tweeter042.alarmclock.feature.sleep.stats.StatsPeriod
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** Thai: every screen in Minimal (light, 24 h), the Sleep tab also with Thai numerals and 12 h, to catch clipped Thai text. */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi")
class SleepThaiScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
    }

    private fun capture(name: String, settings: AppSettings = Samples.settings(ThemeId.MINIMAL), listTag: String? = null, content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(settings, dark = false, content) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/sleep_${name}_th.png")
        if (listTag != null) {
            repeat(3) { compose.onNodeWithTag(listTag).performTouchInput { swipeUp() } }
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("$OUT/sleep_${name}_th_end.png")
        }
    }

    @Test
    fun home() = capture("home", listTag = SleepTestTags.HOME) {
        SleepScreen(Samples.sleepState(), SleepActions(), topActions = { SampleTopActions() })
    }

    @Test
    fun homeThaiNumerals() = capture("home_numerals", Samples.settings(ThemeId.MINIMAL, use24h = false, numerals = NumeralStyle.THAI)) {
        SleepScreen(Samples.sleepState(lastNight = LastNightState.NotConnected, playback = Samples.playingRain), SleepActions(), topActions = { SampleTopActions() })
    }

    @Test
    fun calculatorNow() = capture("calculator_now") {
        WakeCalculatorScreen(Samples.calculator, CalculatorMode.SLEEP_NOW, {}, AlarmTime(6, 30), {}, CalculatorActions(), remember { SnackbarHostState() })
    }

    @Test
    fun calculatorWake() = capture("calculator_wake", listTag = SleepTestTags.CALCULATOR) {
        WakeCalculatorScreen(Samples.calculator, CalculatorMode.WAKE_AT, {}, AlarmTime(6, 30), {}, CalculatorActions(), remember { SnackbarHostState() })
    }

    @Test
    fun bedtime() = capture("bedtime", listTag = SleepTestTags.BEDTIME) {
        BedtimeSettingsScreen(
            Samples.bedtimeState(dndAccess = false),
            BedtimeActions(),
            lightsPicker = { SmartThingsDevicePicker(listOf("lamp"), "switchLevel", onChange = {}, onOpenSetup = {}) },
        )
    }

    @Test
    fun sounds() = capture("sounds", listTag = SleepTestTags.SOUNDS) { SleepSoundsScreen(Samples.soundsPlaying, SoundsActions()) }

    @Test
    fun stats() = capture("stats_week", listTag = SleepTestTags.STATS) { SleepStatsScreen(Samples.stats(StatsPeriod.WEEK), StatsActions()) }

    @Test
    fun statsEmpty() = capture("stats_empty") { SleepStatsScreen(Samples.statsEmpty, StatsActions()) }
}
