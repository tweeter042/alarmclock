package io.github.tweeter042.alarmclock.feature.alarms.edit

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmsRoute
import io.github.tweeter042.alarmclock.feature.alarms.alarmsGraph
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsTestTags
import io.github.tweeter042.alarmclock.feature.alarms.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.alarms.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.alarms.testing.SampleData
import io.github.tweeter042.alarmclock.feature.alarms.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.alarms.testing.TestTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.TimeZone

/**
 * The editor of an alarm that deletes itself after use (set by another app with
 * AlarmClock.EXTRA_SKIP_UI): it says so, saving keeps the flag, and "Keep alarm" clears it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class DeletesItselfFlowTest {

    @get:Rule
    val compose = createComposeRule()

    private val pasta = Alarm(id = 8, time = AlarmTime(12, 0), label = "Pasta", deleteAfterDismiss = true)
    private val daily = Alarm(id = 9, time = AlarmTime(13, 0), label = "Daily", repeat = RepeatRule.Weekly(IsoDays.ALL), deleteAfterDismiss = true)
    private val plain = Alarm(id = 10, time = AlarmTime(14, 0), label = "Plain")
    private val repo = FakeAlarmRepository(listOf(pasta, daily, plain))

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
        compose.setContent {
            ScreenshotHost(SampleData.settings(ThemeId.MINIMAL, use24h = true), dark = false, graph = FakeAppGraph(alarms = repo)) {
                val nav = rememberNavController()
                NavHost(nav, startDestination = AlarmsRoute) { alarmsGraph(nav) }
            }
        }
        compose.waitForIdle()
    }

    private fun open(label: String) {
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(AlarmsTestTags.EDITOR).assertIsDisplayed()
    }

    private fun showsRow(): Boolean =
        compose.onAllNodes(hasTestTag(AlarmsTestTags.EDITOR_DELETES_ITSELF)).fetchSemanticsNodes().isNotEmpty()

    private fun save() {
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
    }

    @Test
    fun `the editor says the alarm deletes itself, and saving keeps it that way`() {
        open("Pasta")
        compose.onNodeWithTag(AlarmsTestTags.EDITOR_DELETES_ITSELF).assertIsDisplayed()
        compose.onNodeWithText("Deletes itself after it rings").assertIsDisplayed()
        save()
        val saved = runBlocking { repo.getAlarm(8) }!!
        assertTrue(saved.deleteAfterDismiss)
        assertEquals("Pasta", saved.label)
    }

    @Test
    fun `keep alarm turns it into a regular alarm once saved`() {
        open("Pasta")
        compose.onNodeWithText("Keep alarm").performClick()
        compose.waitForIdle()
        assertFalse(showsRow())
        // Not saved yet.
        assertTrue(runBlocking { repo.getAlarm(8) }!!.deleteAfterDismiss)
        save()
        assertFalse(runBlocking { repo.getAlarm(8) }!!.deleteAfterDismiss)
    }

    @Test
    fun `repeating and regular alarms show nothing`() {
        open("Daily")
        assertFalse(showsRow())
        compose.onNodeWithContentDescription("Navigate up").performClick()
        compose.waitForIdle()
        open("Plain")
        assertFalse(showsRow())
    }
}
