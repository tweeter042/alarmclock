package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A 1080 × 2340 px window with a status bar of 100 px and a navigation bar of 60 px. */
class HoverCardPlacementTest {

    private val limits = HoverCardLimits(left = 20, top = 120, right = 1060, bottom = 2260)
    private val gap = 20

    private fun row(top: Int, height: Int = 300) = IntRect(left = 48, top = top, right = 1032, bottom = top + height)

    private fun cardRect(anchor: IntRect, card: IntSize, inset: HoverCardInset = HoverCardInset(), rtl: Boolean = false): IntRect {
        val popup = HoverCardPlacement.position(anchor, card, limits, gap, inset, rtl)
        return IntRect(IntOffset(popup.x + inset.left, popup.y + inset.top), card)
    }

    private fun assertBeside(anchor: IntRect, card: IntRect) {
        assertFalse("card $card covers $anchor", card.overlaps(anchor))
        assertTrue("card $card is off screen", card.left >= limits.left && card.top >= limits.top && card.right <= limits.right && card.bottom <= limits.bottom)
    }

    @Test
    fun `the card goes above the row when it fits there`() {
        val anchor = row(top = 1200)
        val card = cardRect(anchor, IntSize(900, 700))
        assertEquals(anchor.top - gap, card.bottom)
        assertEquals(anchor.left, card.left)
        assertBeside(anchor, card)
    }

    @Test
    fun `near the top it goes below the row`() {
        val anchor = row(top = 400)
        val card = cardRect(anchor, IntSize(900, 700))
        assertEquals(anchor.bottom + gap, card.top)
        assertBeside(anchor, card)
    }

    @Test
    fun `the height limit is the larger side, so a limited card always fits beside the row`() {
        for (top in listOf(130, 500, 900, 1300, 1700, 1940)) {
            val anchor = row(top = top)
            val max = HoverCardPlacement.maxCardHeight(anchor, limits, gap)
            assertEquals(maxOf(anchor.top - gap - limits.top, limits.bottom - anchor.bottom - gap), max)
            val card = cardRect(anchor, IntSize(900, max))
            assertBeside(anchor, card)
        }
    }

    @Test
    fun `a wide card or a row at the edge is pushed inside the screen`() {
        val anchor = IntRect(left = 700, top = 1200, right = 1060, bottom = 1500)
        val card = cardRect(anchor, IntSize(800, 400))
        assertEquals(limits.right, card.right)
        assertBeside(anchor, card)
        val tooWide = cardRect(row(top = 1200), IntSize(2000, 400))
        assertEquals(limits.left, tooWide.left)
    }

    @Test
    fun `right to left the card ends at the row's end`() {
        val anchor = IntRect(left = 300, top = 1200, right = 1000, bottom = 1500)
        val card = cardRect(anchor, IntSize(500, 400), rtl = true)
        assertEquals(anchor.right, card.right)
    }

    @Test
    fun `the shadow's room is outside the card, the card keeps its gap`() {
        val inset = HoverCardInset(left = 0, top = 0, right = 15, bottom = 15)
        val anchor = row(top = 1200)
        val popup = HoverCardPlacement.position(anchor, IntSize(900, 600), limits, gap, inset)
        assertEquals(IntOffset(anchor.left, anchor.top - gap - 600), popup)
        val glow = HoverCardInset(left = 54, top = 54, right = 54, bottom = 54)
        val below = HoverCardPlacement.position(row(top = 300), IntSize(900, 600), limits, gap, glow)
        assertEquals(IntOffset(48 - 54, 600 + gap - 54), below)
    }

    @Test
    fun `shadow extents follow the theme's elevation`() {
        assertEquals(ShadowExtent(), ShadowSpec.None.extent())
        assertEquals(ShadowExtent(0.dp, 0.dp, 5.dp, 5.dp), ShadowSpec.HardOffset(5.dp, 5.dp, Color.Black).extent())
        assertEquals(ShadowExtent(18.dp, 18.dp, 18.dp, 18.dp), ShadowSpec.Glow(18.dp, Color.Cyan).extent())
        assertEquals(ShadowExtent(12.dp, 8.dp, 12.dp, 16.dp), ShadowSpec.Soft(12.dp, 4.dp, Color.Black).extent())
    }
}
