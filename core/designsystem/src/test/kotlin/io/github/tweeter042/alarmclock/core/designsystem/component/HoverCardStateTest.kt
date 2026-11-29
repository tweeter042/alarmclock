package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.ui.unit.IntRect
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HoverCardStateTest {

    private val delay = HoverCardDefaults.DelayMillis

    private val row = IntRect(0, 100, 400, 200)

    @Test
    fun `the card shows after the delay, and more hovering does not restart it`() = runTest {
        val state = HoverCardState()
        state.onAnchorPlaced(row)
        state.arm(this, delay)
        advanceTimeBy(delay - 100)
        state.arm(this, delay)
        advanceTimeBy(99)
        assertFalse(state.isVisible)
        advanceTimeBy(2)
        runCurrent()
        assertTrue(state.isVisible)
        assertEquals(row, state.shownAt)
    }

    @Test
    fun `nothing shows before the anchor was laid out`() = runTest {
        val state = HoverCardState()
        state.arm(this, delay)
        advanceTimeBy(delay * 2)
        assertFalse(state.isVisible)
    }

    @Test
    fun `hiding before the delay cancels the show`() = runTest {
        val state = HoverCardState()
        state.onAnchorPlaced(row)
        state.arm(this, delay)
        advanceTimeBy(delay / 2)
        state.hide()
        advanceTimeBy(delay * 2)
        assertFalse(state.isVisible)
        // The next hover starts over.
        state.arm(this, delay)
        advanceTimeBy(delay + 1)
        assertTrue(state.isVisible)
        state.hide()
        assertFalse(state.isVisible)
    }

    @Test
    fun `a moved anchor hides the card, a new size alone does not`() = runTest {
        val state = HoverCardState()
        state.onAnchorPlaced(IntRect(0, 100, 400, 200))
        state.arm(this, delay)
        advanceTimeBy(delay + 1)
        assertTrue(state.isVisible)
        state.onAnchorPlaced(IntRect(0, 100, 420, 230))
        assertTrue(state.isVisible)
        assertEquals(IntRect(0, 100, 420, 230), state.shownAt)
        state.onAnchorPlaced(IntRect(0, 60, 420, 190))
        assertFalse(state.isVisible)
        assertEquals(null, state.shownAt)
        assertEquals(IntRect(0, 60, 420, 190), state.anchor)
    }

    @Test
    fun `scrolling while the delay runs starts it over`() = runTest {
        val state = HoverCardState()
        state.onAnchorPlaced(IntRect(0, 100, 400, 200))
        state.arm(this, delay)
        advanceTimeBy(delay - 50)
        state.onAnchorPlaced(IntRect(0, 80, 400, 180))
        advanceTimeBy(100)
        assertFalse(state.isVisible)
    }
}
