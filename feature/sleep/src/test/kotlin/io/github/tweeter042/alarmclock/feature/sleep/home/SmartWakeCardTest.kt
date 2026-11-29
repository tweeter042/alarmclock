package io.github.tweeter042.alarmclock.feature.sleep.home

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.sleep.SleepTestTags
import io.github.tweeter042.alarmclock.feature.sleep.screenshot.Samples
import io.github.tweeter042.alarmclock.feature.sleep.screenshot.ScreenshotHost
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.TimeZone

/** The Sleep tab's Smart wake card: smart wake is the Galaxy Watch's, also for alarms saved with the old phone source. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SmartWakeCardTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
    }

    @Test
    fun `an alarm saved with the old phone source asks for the watch, not for the phone on the mattress`() {
        val base = Samples.sleepState()
        val state = base.copy(
            nextAlarmConfig = base.nextAlarmConfig!!.copy(smartWake = SmartWakeConfig(enabled = true, windowMinutes = 30, source = SmartWakeSource.PHONE)),
            watches = listOf(WearNode("node-1", "Galaxy Watch5", nearby = false)),
        )
        compose.setContent {
            ScreenshotHost(Samples.settings(ThemeId.MINIMAL), dark = false) { SleepScreen(state, SleepActions(), topActions = {}) }
        }
        val hint = "Wear your watch to bed: Smart wake uses its sensors."
        compose.onNodeWithTag(SleepTestTags.HOME).performScrollToNode(hasText(hint))
        compose.onNodeWithText(hint).assertExists()
        compose.onNodeWithText("mattress", substring = true).assertDoesNotExist()
    }
}
