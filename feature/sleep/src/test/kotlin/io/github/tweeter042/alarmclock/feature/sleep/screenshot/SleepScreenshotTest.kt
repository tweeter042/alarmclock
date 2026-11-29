package io.github.tweeter042.alarmclock.feature.sleep.screenshot

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.sleep.R
import io.github.tweeter042.alarmclock.feature.sleep.SleepTestTags
import io.github.tweeter042.alarmclock.feature.sleep.calculator.CalculatorActions
import io.github.tweeter042.alarmclock.feature.sleep.calculator.CalculatorMode
import io.github.tweeter042.alarmclock.feature.sleep.calculator.FallAsleepSheetContent
import io.github.tweeter042.alarmclock.feature.sleep.calculator.WakeCalculatorScreen
import io.github.tweeter042.alarmclock.feature.sleep.home.LastNightState
import io.github.tweeter042.alarmclock.feature.sleep.home.SleepActions
import io.github.tweeter042.alarmclock.feature.sleep.home.SleepScreen
import io.github.tweeter042.alarmclock.feature.sleep.settings.BedtimeActions
import io.github.tweeter042.alarmclock.feature.sleep.settings.BedtimeSettingsScreen
import io.github.tweeter042.alarmclock.feature.sleep.settings.GoalSheetContent
import io.github.tweeter042.alarmclock.feature.sleep.settings.ReminderSheetContent
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SleepSoundsScreen
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundsActions
import io.github.tweeter042.alarmclock.feature.sleep.stats.SleepStatsScreen
import io.github.tweeter042.alarmclock.feature.sleep.stats.StatsActions
import io.github.tweeter042.alarmclock.feature.sleep.stats.StatsPeriod
import io.github.tweeter042.alarmclock.feature.connected.SmartThingsDevicePicker
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** Every sleep screen in Minimal (light) and Neon (dark), the Sleep tab in more themes, and the sheets. */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SleepScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
    }

    /** Captures the screen, and (with [listTag]) once more after scrolling to its lower part. */
    private fun capture(name: String, theme: ThemeId, listTag: String? = null, content: @Composable () -> Unit) {
        val settings = Samples.settings(theme)
        compose.setContent { ScreenshotHost(settings, defaultDark(theme), content) }
        compose.waitForIdle()
        val suffix = theme.name.lowercase()
        compose.onRoot().captureRoboImage("$OUT/sleep_${name}_$suffix.png")
        if (listTag != null) {
            repeat(3) { compose.onNodeWithTag(listTag).performTouchInput { swipeUp() } }
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("$OUT/sleep_${name}_${suffix}_end.png")
        }
    }

    // --- Sleep tab ------------------------------------------------------------------------

    @Composable
    private fun Home(state: io.github.tweeter042.alarmclock.feature.sleep.home.SleepUiState = Samples.sleepState()) {
        SleepScreen(state, SleepActions(), topActions = { SampleTopActions() })
    }

    @Test
    fun homeMinimal() = capture("home", ThemeId.MINIMAL, SleepTestTags.HOME) { Home() }

    @Test
    fun homeNeon() = capture("home", ThemeId.NEON, SleepTestTags.HOME) { Home() }

    @Test
    fun homeBrutal() = capture("home", ThemeId.BRUTAL) { Home() }

    @Test
    fun homePaper() = capture("home", ThemeId.PAPER) { Home() }

    @Test
    fun homePixel() = capture("home", ThemeId.PIXEL) { Home() }

    @Test
    fun homeTerminal() = capture("home", ThemeId.TERMINAL) { Home() }

    @Test
    fun homeGlass() = capture("home", ThemeId.GLASS) { Home() }

    @Test
    fun homeRetroLcd() = capture("home", ThemeId.RETRO_LCD) { Home() }

    @Test
    fun homePlayingNotConnectedMinimal() = capture("home_playing", ThemeId.MINIMAL) {
        Home(Samples.sleepState(lastNight = LastNightState.NotConnected, playback = Samples.playingRain))
    }

    @Test
    fun homePlayingNotConnectedNeon() = capture("home_playing", ThemeId.NEON) {
        Home(Samples.sleepState(lastNight = LastNightState.NotConnected, playback = Samples.playingRain))
    }

    @Test
    fun homeNoAlarmMinimal() = capture("home_no_alarm", ThemeId.MINIMAL) {
        Home(Samples.sleepState(lastNight = LastNightState.NoData).copy(nextAlarm = null, nextAlarmConfig = null, watches = emptyList()))
    }

    // --- Wake-up calculator ----------------------------------------------------------------

    @Composable
    private fun Calculator(mode: CalculatorMode) {
        WakeCalculatorScreen(
            state = Samples.calculator,
            mode = mode,
            onModeChange = {},
            wakeTime = AlarmTime(6, 30),
            onWakeTimeChange = {},
            actions = CalculatorActions(),
            snackbarHostState = remember { SnackbarHostState() },
        )
    }

    @Test
    fun calculatorNowMinimal() = capture("calculator_now", ThemeId.MINIMAL, SleepTestTags.CALCULATOR) { Calculator(CalculatorMode.SLEEP_NOW) }

    @Test
    fun calculatorNowNeon() = capture("calculator_now", ThemeId.NEON) { Calculator(CalculatorMode.SLEEP_NOW) }

    @Test
    fun calculatorWakeMinimal() = capture("calculator_wake", ThemeId.MINIMAL, SleepTestTags.CALCULATOR) { Calculator(CalculatorMode.WAKE_AT) }

    @Test
    fun calculatorWakeNeon() = capture("calculator_wake", ThemeId.NEON, SleepTestTags.CALCULATOR) { Calculator(CalculatorMode.WAKE_AT) }

    // --- Bedtime settings ----------------------------------------------------------------

    @Composable
    private fun Bedtime(dndAccess: Boolean = false) {
        BedtimeSettingsScreen(
            state = Samples.bedtimeState(dndAccess),
            actions = BedtimeActions(),
            lightsPicker = { SmartThingsDevicePicker(listOf("lamp"), "switchLevel", onChange = {}, onOpenSetup = {}) },
        )
    }

    @Test
    fun bedtimeMinimal() = capture("bedtime", ThemeId.MINIMAL, SleepTestTags.BEDTIME) { Bedtime() }

    @Test
    fun bedtimeNeon() = capture("bedtime", ThemeId.NEON, SleepTestTags.BEDTIME) { Bedtime(dndAccess = true) }

    // --- Sleep sounds ------------------------------------------------------------------------

    @Test
    fun soundsMinimal() = capture("sounds", ThemeId.MINIMAL, SleepTestTags.SOUNDS) { SleepSoundsScreen(Samples.soundsIdle, SoundsActions()) }

    @Test
    fun soundsNeon() = capture("sounds", ThemeId.NEON, SleepTestTags.SOUNDS) { SleepSoundsScreen(Samples.soundsIdle, SoundsActions()) }

    @Test
    fun soundsPlayingMinimal() = capture("sounds_playing", ThemeId.MINIMAL) { SleepSoundsScreen(Samples.soundsPlaying, SoundsActions()) }

    @Test
    fun soundsPlayingBrutal() = capture("sounds_playing", ThemeId.BRUTAL) { SleepSoundsScreen(Samples.soundsPlaying, SoundsActions()) }

    // --- Sleep stats ---------------------------------------------------------------------

    @Test
    fun statsWeekMinimal() = capture("stats_week", ThemeId.MINIMAL, SleepTestTags.STATS) { SleepStatsScreen(Samples.stats(StatsPeriod.WEEK), StatsActions()) }

    @Test
    fun statsWeekNeon() = capture("stats_week", ThemeId.NEON, SleepTestTags.STATS) { SleepStatsScreen(Samples.stats(StatsPeriod.WEEK), StatsActions()) }

    @Test
    fun statsMonthMinimal() = capture("stats_month", ThemeId.MINIMAL, SleepTestTags.STATS) { SleepStatsScreen(Samples.stats(StatsPeriod.MONTH), StatsActions()) }

    @Test
    fun statsMonthPixel() = capture("stats_month", ThemeId.PIXEL) { SleepStatsScreen(Samples.stats(StatsPeriod.MONTH), StatsActions()) }

    @Test
    fun statsEmptyMinimal() = capture("stats_empty", ThemeId.MINIMAL) { SleepStatsScreen(Samples.statsEmpty, StatsActions()) }

    @Test
    fun statsEmptyNeon() = capture("stats_empty", ThemeId.NEON) { SleepStatsScreen(Samples.statsEmpty, StatsActions()) }

    // --- Sheets ------------------------------------------------------------------------------

    @Test
    fun fallAsleepSheet() = capture("sheet_fall_asleep", ThemeId.MINIMAL) {
        SheetFrame(stringResource(R.string.sleep_calc_fall_asleep)) { FallAsleepSheetContent(selected = 15, f = rememberUiFormatters(), onSelect = {}) }
    }

    @Test
    fun goalSheet() = capture("sheet_goal", ThemeId.MINIMAL) {
        SheetFrame(stringResource(R.string.sleep_bedtime_goal)) { GoalSheetContent(minutes = 480, f = rememberUiFormatters(), onChange = {}, onDone = {}) }
    }

    @Test
    fun reminderSheetNeon() = capture("sheet_reminder", ThemeId.NEON) {
        SheetFrame(stringResource(R.string.sleep_bedtime_reminder)) { ReminderSheetContent(selected = 30, f = rememberUiFormatters(), onSelect = {}) }
    }
}
