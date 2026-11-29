package io.github.tweeter042.alarmclock.feature.sleep.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.sleep.SleepTestTags
import io.github.tweeter042.alarmclock.feature.sleep.home.SleepActions
import io.github.tweeter042.alarmclock.feature.sleep.home.SleepScreen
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

/** 200 % font size: layouts stack instead of clipping (English and Thai). */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2.0f)
class SleepLargeFontScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
    }

    private fun capture(name: String, listTag: String, content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(Samples.settings(ThemeId.MINIMAL), dark = false, content) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/sleep_${name}_font200.png")
        repeat(3) { compose.onNodeWithTag(listTag).performTouchInput { swipeUp() } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/sleep_${name}_font200_end.png")
    }

    @Test
    fun home() = capture("home", SleepTestTags.HOME) { SleepScreen(Samples.sleepState(), SleepActions(), topActions = { SampleTopActions() }) }

    @Test
    fun sounds() = capture("sounds", SleepTestTags.SOUNDS) { SleepSoundsScreen(Samples.soundsPlaying, SoundsActions()) }

    @Test
    @Config(qualifiers = "th-w411dp-h891dp-xxhdpi")
    fun statsThai() = capture("stats_th", SleepTestTags.STATS) { SleepStatsScreen(Samples.stats(StatsPeriod.WEEK), StatsActions()) }
}
