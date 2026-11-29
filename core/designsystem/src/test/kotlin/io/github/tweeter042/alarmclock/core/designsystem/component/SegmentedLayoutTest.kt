package io.github.tweeter042.alarmclock.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Test

/** The pure layout decision of AppSegmentedButtons (widths in pixels, icons included). */
class SegmentedLayoutTest {

    @Test
    fun labelsThatFitOnOneLineKeepTheRegularRow() {
        val layout = chooseSegmentedLayout(
            singleLine = listOf(80f, 120f, 100f),
            longestWord = listOf(80f, 120f, 100f),
            wrappedLines = listOf(1, 1, 1),
            segmentRoom = 120f,
        )
        assertEquals(SegmentedLayout.SingleLine, layout)
    }

    @Test
    fun oneTooLongLabelWrapsAllSegmentsWhenItsWordsFit() {
        val layout = chooseSegmentedLayout(
            singleLine = listOf(90f, 210f),
            longestWord = listOf(60f, 110f),
            wrappedLines = listOf(1, 2),
            segmentRoom = 150f,
        )
        assertEquals(SegmentedLayout.TwoLines, layout)
    }

    @Test
    fun aWordWiderThanItsSegmentStacksTheOptions() {
        // "Medium" at 200 % text in a quarter of the screen: wrapping would break the word.
        val layout = chooseSegmentedLayout(
            singleLine = listOf(60f, 94f, 55f, 90f),
            longestWord = listOf(60f, 94f, 55f, 90f),
            wrappedLines = listOf(1, 2, 1, 2),
            segmentRoom = 70f,
        )
        assertEquals(SegmentedLayout.Stacked, layout)
    }

    @Test
    fun labelsNeedingMoreThanTwoLinesStack() {
        val layout = chooseSegmentedLayout(
            singleLine = listOf(400f, 80f),
            longestWord = listOf(90f, 80f),
            wrappedLines = listOf(3, 1),
            segmentRoom = 150f,
        )
        assertEquals(SegmentedLayout.Stacked, layout)
    }

    @Test
    fun exactFitCountsAsFitting() {
        assertEquals(
            SegmentedLayout.SingleLine,
            chooseSegmentedLayout(listOf(120f), listOf(120f), listOf(1), segmentRoom = 120f),
        )
    }
}
