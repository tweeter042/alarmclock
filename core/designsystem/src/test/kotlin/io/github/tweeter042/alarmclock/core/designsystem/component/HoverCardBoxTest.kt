package io.github.tweeter042.alarmclock.core.designsystem.component

import android.os.Looper
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * [HoverCardBox] driven by real input events: the delay, every way the card goes away, that the
 * content keeps its clicks, and that the card's window can never take a touch. Mouse events come
 * from the Compose test injector; S Pen hover is sent as raw TOOL_TYPE_STYLUS MotionEvents
 * (ACTION_HOVER_ENTER / MOVE / EXIT), the way the system delivers it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class HoverCardBoxTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var clicks = 0
    private var anchorOffset by mutableStateOf(0.dp)
    private var enabled by mutableStateOf(true)
    private var popupView: View? = null

    @Before
    fun setUp() {
        compose.setContent {
            Subject()
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    @Composable
    private fun Subject() {
        AlarmClockTheme(AppearanceSettings(), AccessibilitySettings(reduceMotion = true)) {
            AppScaffold(
                title = "Alarms",
                subtitle = "Next alarm in 7 h 24 min",
                subtitleHoverCard = {
                    AppHoverCard(title = "07:00", lines = listOf(HoverCardLine("Every day")), modifier = Modifier.testTag(SUBTITLE_CARD))
                },
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    Box(Modifier.fillMaxWidth().height(320.dp).testTag(OTHER).clickable { })
                    HoverCardBox(
                        card = {
                            val view = LocalView.current
                            SideEffect { popupView = view }
                            AppHoverCard(
                                title = "07:30",
                                subtitle = "Wake up",
                                lines = listOf(HoverCardLine("Tomorrow at 07:30", emphasized = true), HoverCardLine("Weekdays")),
                                modifier = Modifier.testTag(CARD),
                            )
                        },
                        enabled = enabled,
                        modifier = Modifier.offset(y = anchorOffset).testTag(ANCHOR),
                    ) {
                        Box(Modifier.fillMaxWidth().height(120.dp).clickable { clicks++ })
                    }
                }
            }
        }
    }

    private fun advance(millis: Long) {
        compose.mainClock.advanceTimeBy(millis)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
    }

    private fun mouseHover() {
        compose.onNodeWithTag(ANCHOR).performMouseInput {
            enter(center)
            moveBy(Offset(12f, 0f))
        }
    }

    private fun showByMouse() {
        mouseHover()
        advance(HoverCardDefaults.DelayMillis + 100)
        compose.onNodeWithTag(CARD).assertIsDisplayed()
    }

    private fun cardGone() {
        advance(32)
        compose.onNodeWithTag(CARD).assertDoesNotExist()
    }

    @Test
    fun `a resting mouse shows the card after the delay, moving off hides it`() {
        mouseHover()
        advance(HoverCardDefaults.DelayMillis - 120)
        compose.onNodeWithTag(CARD).assertDoesNotExist()
        advance(240)
        compose.onNodeWithTag(CARD).assertIsDisplayed()

        compose.onNodeWithTag(ANCHOR).performMouseInput { moveTo(Offset(center.x, -40f)) }
        cardGone()
    }

    @Test
    fun `S Pen hover events show the card the same way`() {
        val bounds = compose.onNodeWithTag(ANCHOR).fetchSemanticsNode().boundsInWindow
        val x = bounds.center.x
        val y = bounds.center.y
        stylus(MotionEvent.ACTION_HOVER_ENTER, x, y)
        stylus(MotionEvent.ACTION_HOVER_MOVE, x + 6f, y)
        advance(HoverCardDefaults.DelayMillis - 120)
        compose.onNodeWithTag(CARD).assertDoesNotExist()
        advance(240)
        compose.onNodeWithTag(CARD).assertIsDisplayed()

        // The pen moves up, off the row, onto the element above it.
        stylus(MotionEvent.ACTION_HOVER_MOVE, x, bounds.top - 60f)
        cardGone()
        stylus(MotionEvent.ACTION_HOVER_EXIT, x, bounds.top - 60f)
    }

    @Test
    fun `touching the content hides the card and the click still works`() {
        showByMouse()
        compose.onNodeWithTag(ANCHOR).performClick()
        cardGone()
        assertEquals(1, clicks)
    }

    @Test
    fun `a touch anywhere on the screen hides the card`() {
        showByMouse()
        compose.onNodeWithTag(OTHER).performTouchInput {
            down(center)
            up()
        }
        cardGone()
        assertEquals(0, clicks)
    }

    @Test
    fun `a finger never shows a card`() {
        compose.onNodeWithTag(ANCHOR).performTouchInput {
            down(center)
            moveBy(Offset(0f, 2f))
        }
        advance(HoverCardDefaults.DelayMillis * 3)
        compose.onNodeWithTag(CARD).assertDoesNotExist()
        compose.onNodeWithTag(ANCHOR).performTouchInput { up() }
    }

    @Test
    fun `a mouse wheel scroll hides the card`() {
        showByMouse()
        compose.onNodeWithTag(ANCHOR).performMouseInput { scroll(3f) }
        cardGone()
    }

    @Test
    fun `the card goes when its anchor moves`() {
        showByMouse()
        anchorOffset = 24.dp
        cardGone()
    }

    @Test
    fun `leaving the app hides the card`() {
        showByMouse()
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        cardGone()
    }

    @Test
    fun `disabled, nothing shows and a visible card goes`() {
        showByMouse()
        enabled = false
        cardGone()
        compose.onNodeWithTag(ANCHOR).performMouseInput { moveBy(Offset(-24f, 4f)) }
        advance(HoverCardDefaults.DelayMillis * 3)
        compose.onNodeWithTag(CARD).assertDoesNotExist()
    }

    @Test
    fun `the card's window never takes a touch or the focus`() {
        showByMouse()
        val params = popupView!!.rootView.layoutParams as WindowManager.LayoutParams
        assertNotEquals(0, params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        assertNotEquals(0, params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
    }

    @Test
    fun `the card floats above the hovered row without covering it`() {
        showByMouse()
        val anchor = compose.onNodeWithTag(ANCHOR).fetchSemanticsNode().boundsInWindow
        // The popup's position in the activity window (Minimal has no shadow, so no inset).
        val params = popupView!!.rootView.layoutParams as WindowManager.LayoutParams
        val cardHeight = compose.onNodeWithTag(CARD).fetchSemanticsNode().size.height
        val gap = with(compose.density) { HoverCardDefaults.Gap.roundToPx() }
        val margin = with(compose.density) { HoverCardDefaults.ScreenMargin.roundToPx() }
        // The row starts at the screen's edge: the card starts at the screen margin instead.
        assertEquals(maxOf(anchor.left.toInt(), margin), params.x)
        assertEquals(anchor.top.toInt() - gap, params.y + cardHeight)
    }

    @Test
    fun `the scaffold's subtitle shows its own card`() {
        compose.onNodeWithText("Next alarm in 7 h 24 min").performMouseInput {
            enter(center)
            moveBy(Offset(6f, 0f))
        }
        advance(HoverCardDefaults.DelayMillis + 100)
        compose.onNodeWithTag(SUBTITLE_CARD).assertIsDisplayed()
        compose.onNodeWithTag(CARD).assertDoesNotExist()
        compose.onNodeWithText("Next alarm in 7 h 24 min").performMouseInput { moveTo(Offset(center.x, -30f)) }
        advance(32)
        compose.onNodeWithTag(SUBTITLE_CARD).assertDoesNotExist()
    }

    private var downTime = 0L

    /** Sends a stylus hover event to the activity window, as the system does for the S Pen. */
    private fun stylus(action: Int, x: Float, y: Float) {
        val now = android.os.SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_HOVER_ENTER) downTime = now
        val properties = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_STYLUS
        }
        val coords = MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
        }
        val event = MotionEvent.obtain(downTime, now, action, 1, arrayOf(properties), arrayOf(coords), 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_STYLUS, 0)
        compose.runOnUiThread { compose.activity.window.decorView.dispatchGenericMotionEvent(event) }
        event.recycle()
        advance(16)
    }

    private companion object {
        const val ANCHOR = "anchor"
        const val OTHER = "other"
        const val CARD = "card"
        const val SUBTITLE_CARD = "subtitle-card"
    }
}
