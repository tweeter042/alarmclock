package io.github.tweeter042.alarmclock.feature.alarms.list

import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import io.github.tweeter042.alarmclock.core.designsystem.component.HoverCardDefaults
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmSnooze
import io.github.tweeter042.alarmclock.feature.alarms.testing.SampleData
import io.github.tweeter042.alarmclock.feature.alarms.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.alarms.testing.TestTime
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.TimeZone

/**
 * The S Pen hover card on the alarm list, driven by input events: a mouse through the Compose
 * test injector and the S Pen as raw TOOL_TYPE_STYLUS hover MotionEvents. Both take the same
 * path; the rows keep every gesture; TalkBack gets the essentials from the row itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AlarmHoverCardTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableListOf<Alarm>()
    private val toggled = mutableListOf<Pair<Alarm, Boolean>>()
    private val selectionStarted = mutableListOf<Alarm>()

    private var listState by mutableStateOf(SampleData.listState())

    private val wakeUpRow get() = compose.onNodeWithTag(AlarmsTestTags.alarm(SampleData.wakeUp.id))
    private val card get() = compose.onNodeWithTag(AlarmsTestTags.HOVER_CARD)

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
        val actions = AlarmListActions(
            onOpen = { opened += it },
            onToggle = { alarm, on -> toggled += alarm to on },
            onStartSelection = { selectionStarted += it },
        )
        compose.setContent {
            ScreenshotHost(SampleData.settings(ThemeId.MINIMAL, use24h = true), dark = false) {
                AlarmListScreen(listState, actions, remember { SnackbarHostState() }, topActions = {})
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun advance(millis: Long) {
        compose.mainClock.advanceTimeBy(millis)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
    }

    private fun hoverWakeUpWithMouse() {
        wakeUpRow.performMouseInput {
            enter(center)
            moveBy(Offset(16f, 0f))
        }
        advance(HoverCardDefaults.DelayMillis + 100)
        card.assertIsDisplayed()
    }

    private fun assertCardGone() {
        advance(32)
        card.assertDoesNotExist()
    }

    @Test
    fun `a mouse resting on a row shows its details after the delay, moving off hides them`() {
        wakeUpRow.performMouseInput {
            enter(center)
            moveBy(Offset(16f, 0f))
        }
        advance(HoverCardDefaults.DelayMillis - 150)
        card.assertDoesNotExist()
        advance(250)
        card.assertIsDisplayed()
        card.assert(hasText("06:30"))
        card.assert(hasText("Wake up"))
        card.assert(hasText("Tuesday at 06:30 · in 2 days 6 h"))
        card.assert(hasText("Skips next: Monday at 06:30"))
        card.assert(hasText("Math · Medium · 3 problems"))

        wakeUpRow.performMouseInput { moveTo(Offset(center.x, -60f)) }
        assertCardGone()
    }

    @Test
    fun `the S Pen takes the same path`() {
        val bounds = wakeUpRow.fetchSemanticsNode().boundsInWindow
        stylus(MotionEvent.ACTION_HOVER_ENTER, bounds.center.x, bounds.center.y)
        stylus(MotionEvent.ACTION_HOVER_MOVE, bounds.center.x + 8f, bounds.center.y)
        advance(HoverCardDefaults.DelayMillis - 150)
        card.assertDoesNotExist()
        advance(250)
        card.assertIsDisplayed()
        card.assert(hasText("Weekdays · skips public holidays"))

        // Up past the row's top edge, onto the header.
        stylus(MotionEvent.ACTION_HOVER_MOVE, bounds.center.x, bounds.top - 40f)
        assertCardGone()
        stylus(MotionEvent.ACTION_HOVER_EXIT, bounds.center.x, bounds.top - 40f)
    }

    @Test
    fun `a tap hides the card and opens the alarm as always`() {
        hoverWakeUpWithMouse()
        wakeUpRow.performClick()
        assertCardGone()
        assertEquals(listOf(SampleData.wakeUp), opened)
    }

    @Test
    fun `a long press still starts multi-select`() {
        hoverWakeUpWithMouse()
        wakeUpRow.performTouchInput { longClick() }
        assertCardGone()
        assertEquals(listOf(SampleData.wakeUp), selectionStarted)
    }

    @Test
    fun `the switch still toggles the alarm`() {
        hoverWakeUpWithMouse()
        compose.onNodeWithContentDescription("06:30").performClick()
        assertCardGone()
        assertEquals(listOf(SampleData.wakeUp to false), toggled)
    }

    @Test
    fun `scrolling the list hides the card`() {
        hoverWakeUpWithMouse()
        compose.onNodeWithTag(AlarmsTestTags.LIST).performTouchInput { swipeUp() }
        assertCardGone()
    }

    @Test
    fun `a mouse wheel hides the card`() {
        hoverWakeUpWithMouse()
        wakeUpRow.performMouseInput { scroll(2f) }
        assertCardGone()
    }

    @Test
    fun `the next alarm subtitle shows the details of the alarm it names`() {
        compose.onNodeWithText("Next alarm in 7 h 39 min · Sun 07:15").performMouseInput {
            enter(center)
            moveBy(Offset(10f, 0f))
        }
        advance(HoverCardDefaults.DelayMillis + 100)
        card.assertIsDisplayed()
        card.assert(hasText("07:15"))
        card.assert(hasText("Tomorrow at 07:15 · in 7 h 39 min"))
        card.assert(hasText("Smart wake up to 30 min early · Galaxy Watch"))
    }

    @Test
    fun `TalkBack hears time, label, repeat, on or off and the next ring from the row itself`() {
        fun row(label: String) = compose.onNode(hasText(label) and hasClickAction())
        fun state(text: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text)
        fun spoken(text: String) = SemanticsMatcher("says \"$text\"") { node ->
            text in node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() ||
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
        }
        row("Wake up")
            .assert(state("On, next ring Tuesday at 06:30"))
            .assert(spoken("Time 06:30"))
            .assert(spoken("Weekdays"))
        row("Gym").assert(state("Off")).assert(spoken("Tue, Thu"))
        row("Night shift").assert(state("On, but its group is off"))
    }

    @Test
    fun `in multi-select TalkBack hears whether a row is selected and what a double tap does`() {
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { listState = SampleData.listState(selection = setOf(SampleData.wakeUp.id)) }
        compose.waitForIdle()
        fun row(label: String) = compose.onNode(hasText(label) and hasClickAction())
        fun state(text: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text)
        fun doubleTap(label: String) = SemanticsMatcher("double tap to \"$label\"") { node ->
            node.config.getOrNull(SemanticsActions.OnClick)?.label == label
        }
        // A custom state description replaces TalkBack's own "selected / not selected", so the
        // selection must be part of it.
        row("Wake up")
            .assert(state("Selected, On, next ring Tuesday at 06:30"))
            .assert(doubleTap("Deselect"))
        row("Gym").assert(state("Not selected, Off")).assert(doubleTap("Select"))
        row("Night shift").assert(state("Not selected, On, but its group is off"))

        // What TalkBack gets: the node info Compose builds for each row.
        fun info(label: String): AccessibilityNodeInfo {
            val id = row(label).fetchSemanticsNode().id
            val content = compose.activity.findViewById<ViewGroup>(android.R.id.content)
            val owner = (content.getChildAt(0) as ViewGroup).getChildAt(0)
            return requireNotNull(owner.accessibilityNodeProvider?.createAccessibilityNodeInfo(id))
        }
        fun AccessibilityNodeInfo.clickLabel() = actionList.firstOrNull { it.id == AccessibilityNodeInfo.ACTION_CLICK }?.label?.toString()
        with(info("Wake up")) {
            assertEquals(true, isChecked)
            assertEquals("Selected, On, next ring Tuesday at 06:30", stateDescription?.toString())
            assertEquals("Deselect", clickLabel())
        }
        with(info("Gym")) {
            assertEquals(false, isChecked)
            assertEquals("Not selected, Off", stateDescription?.toString())
            assertEquals("Select", clickLabel())
        }
    }

    @Test
    fun `a snoozed row tells TalkBack and its card when it rings again`() {
        // 23:30 rang and was snoozed until 23:45; now is 23:36.
        val late = Alarm(id = 20, time = AlarmTime(23, 30), label = "Late shift", repeat = RepeatRule.Weekly(IsoDays.ALL), groupId = SampleData.work.id)
        val snooze = AlarmSnooze(until = TestTime.NOW_MILLIS + 9 * 60_000L, occurrenceAt = TestTime.NOW_MILLIS - 6 * 60_000L)
        compose.mainClock.autoAdvance = true
        compose.runOnIdle {
            listState = SampleData.listState(alarms = SampleData.alarms + late).copy(snoozes = mapOf(late.id to snooze))
        }
        compose.waitForIdle()
        compose.onNode(hasText("Late shift") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "On, snoozed until 23:45"))

        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag(AlarmsTestTags.alarm(late.id)).performMouseInput {
            enter(center)
            moveBy(Offset(16f, 0f))
        }
        advance(HoverCardDefaults.DelayMillis + 100)
        card.assertIsDisplayed()
        card.assert(hasText("Today at 23:45 · in 9 min"))
        card.assert(hasText("Snoozed until 23:45"))
    }

    private var hoverDownTime = 0L

    /** A stylus hover event as the system sends it for the S Pen, dispatched to the activity window. */
    private fun stylus(action: Int, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_HOVER_ENTER) hoverDownTime = now
        val properties = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_STYLUS
        }
        val coords = MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
        }
        val event = MotionEvent.obtain(hoverDownTime, now, action, 1, arrayOf(properties), arrayOf(coords), 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_STYLUS, 0)
        compose.runOnUiThread { compose.activity.window.decorView.dispatchGenericMotionEvent(event) }
        event.recycle()
        advance(16)
    }
}
