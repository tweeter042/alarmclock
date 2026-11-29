package io.github.tweeter042.alarmclock.feature.alarms

import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import io.github.tweeter042.alarmclock.core.designsystem.component.HoverCardDefaults
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmsRoute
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.TimeZone

/** The real destinations of :feature:alarms in a NavHost, driven through the UI with a fake graph. */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AlarmsFlowTest {

    @get:Rule
    val compose = createComposeRule()

    private val repo = FakeAlarmRepository(listOf(SampleData.wakeUp, SampleData.gym), SampleData.groups)
    private val graph = FakeAppGraph(alarms = repo)

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
        compose.setContent {
            ScreenshotHost(SampleData.settings(ThemeId.MINIMAL, use24h = true), dark = false, graph = graph) {
                val nav = rememberNavController()
                NavHost(nav, startDestination = AlarmsRoute) { alarmsGraph(nav) }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `the list shows the stored alarms`() {
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        compose.onNodeWithText("Wake up").assertIsDisplayed()
        compose.onNodeWithText("Gym").assertIsDisplayed()
    }

    @Test
    fun `a new alarm is created from the FAB and reported in a snackbar`() {
        compose.onNodeWithContentDescription("Add alarm").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(AlarmsTestTags.EDITOR).assertIsDisplayed()
        compose.onAllNodesWithText("New alarm").onFirst().assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()

        assertEquals(3, repo.alarmsState.value.size)
        // Saturday 23:36: a new alarm starts at the next round half hour, midnight.
        assertTrue(repo.alarmsState.value.any { it.time == AlarmTime(0, 0) && it.enabled })
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Alarm set for 24 min from now")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `editing, then backing out with changes asks before discarding`() {
        compose.onNodeWithText("Wake up").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Edit alarm").onFirst().assertIsDisplayed()
        compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performScrollToIndex(2)
        compose.onNode(hasSetTextAction() and hasText("Wake up")).performTextReplacement("Run")
        compose.onNodeWithContentDescription("Navigate up").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Discard changes?").assertIsDisplayed()
        compose.onNodeWithText("Discard").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        assertEquals("Wake up", runBlocking { repo.getAlarm(1) }?.label)
    }

    @Test
    fun `the switch turns an alarm off`() {
        compose.onNodeWithContentDescription("06:30").performClick()
        compose.waitForIdle()
        assertFalse(runBlocking { repo.getAlarm(1) }!!.enabled)
        compose.onNodeWithContentDescription("06:30").assertIsOff()
    }

    @Test
    fun `a long press starts multi-select`() {
        compose.onNodeWithText("Gym").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onAllNodesWithText("1 selected").onFirst().assertIsDisplayed()
        compose.onNodeWithText("Turn on").performClick()
        compose.waitForIdle()
        assertTrue(runBlocking { repo.getAlarm(2) }!!.enabled)
        compose.onAllNodesWithText("Alarms").onFirst().assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithText("1 selected").fetchSemanticsNodes().size)
    }

    @Test
    fun `groups open from the top bar`() {
        compose.onNodeWithContentDescription("Alarm groups").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(AlarmsTestTags.GROUPS).assertIsDisplayed()
        compose.onNodeWithText("Hospital shifts").assertIsDisplayed()
    }

    private fun hoverWithMouse(node: SemanticsNodeInteraction) {
        compose.mainClock.autoAdvance = false
        node.performMouseInput {
            enter(center)
            moveBy(Offset(12f, 0f))
        }
        val wait = HoverCardDefaults.DelayMillis + 100
        compose.mainClock.advanceTimeBy(wait)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(wait))
    }

    @Test
    fun `hovering a stored alarm shows its details without opening it`() {
        hoverWithMouse(compose.onNodeWithTag(AlarmsTestTags.alarm(SampleData.gym.id)))
        val card = compose.onNodeWithTag(AlarmsTestTags.HOVER_CARD)
        card.assertIsDisplayed()
        card.assert(hasText("Gym"))
        card.assert(hasText("Off, it won't ring"))
        card.assert(hasText("Tue, Thu"))
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
    }

    @Test
    fun `hovering the next alarm in the header shows that alarm's details`() {
        // Tuesday 1 December 06:30 (Monday's ring is skipped).
        val ring = TestTime.NOW.plusDays(3).withHour(6).withMinute(30).toInstant().toEpochMilli()
        graph.engine.next.value = NextAlarm(RingKind.ALARM, SampleData.wakeUp.id, ring, "Wake up")
        compose.waitForIdle()
        hoverWithMouse(compose.onNodeWithText("Next alarm in 2 days 6 h · Tue 06:30"))
        val card = compose.onNodeWithTag(AlarmsTestTags.HOVER_CARD)
        card.assertIsDisplayed()
        card.assert(hasText("Wake up"))
        card.assert(hasText("Tuesday at 06:30 · in 2 days 6 h"))
        card.assert(hasText("Weekdays · skips public holidays"))
    }
}
