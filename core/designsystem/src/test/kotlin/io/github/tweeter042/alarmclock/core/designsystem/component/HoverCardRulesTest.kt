package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HoverCardRulesTest {

    private fun react(type: PointerEventType, pointer: PointerType?, pressed: Boolean = false) =
        HoverCardRules.reaction(type, pointer, pressed)

    @Test
    fun `the S Pen and a mouse hover the same way`() {
        for (pointer in listOf(PointerType.Stylus, PointerType.Mouse, PointerType.Eraser)) {
            assertTrue(HoverCardRules.canHover(pointer))
            assertEquals(HoverReaction.Arm, react(PointerEventType.Enter, pointer))
            assertEquals(HoverReaction.Arm, react(PointerEventType.Move, pointer))
            assertEquals(HoverReaction.Hide, react(PointerEventType.Exit, pointer))
            assertEquals(HoverReaction.Hide, react(PointerEventType.Press, pointer, pressed = true))
            assertEquals(HoverReaction.Hide, react(PointerEventType.Scroll, pointer))
            // Lifting the tip or releasing a button changes nothing until the pointer moves again.
            assertEquals(HoverReaction.Ignore, react(PointerEventType.Release, pointer))
        }
    }

    @Test
    fun `a finger never shows a card and hides one at once`() {
        assertFalse(HoverCardRules.canHover(PointerType.Touch))
        assertEquals(HoverReaction.Hide, react(PointerEventType.Press, PointerType.Touch, pressed = true))
        assertEquals(HoverReaction.Hide, react(PointerEventType.Move, PointerType.Touch, pressed = true))
        assertEquals(HoverReaction.Hide, react(PointerEventType.Release, PointerType.Touch))
        // TalkBack's touch exploration arrives as finger hover events.
        assertEquals(HoverReaction.Hide, react(PointerEventType.Enter, PointerType.Touch))
        assertEquals(HoverReaction.Hide, react(PointerEventType.Move, PointerType.Touch))
    }

    @Test
    fun `dragging with the S Pen tip down is not hovering`() {
        assertEquals(HoverReaction.Hide, react(PointerEventType.Move, PointerType.Stylus, pressed = true))
        assertEquals(HoverReaction.Hide, react(PointerEventType.Enter, PointerType.Mouse, pressed = true))
    }

    @Test
    fun `unknown events change nothing`() {
        assertEquals(HoverReaction.Ignore, react(PointerEventType.Unknown, PointerType.Stylus))
        assertEquals(HoverReaction.Ignore, react(PointerEventType.Move, null))
        assertEquals(HoverReaction.Hide, react(PointerEventType.Exit, null))
    }
}
