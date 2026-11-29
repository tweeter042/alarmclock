package io.github.tweeter042.alarmclock.feature.alarms.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * Layout helpers for large text: with the system font at up to 200 % (and Thai, which is wider),
 * controls that sit side by side at normal sizes must make room instead of cutting their labels.
 */

/**
 * Two buttons next to each other, [second] (the primary action) on the right and [secondWeight]
 * times as wide as [first] when there is room; a button never gets narrower than its label needs.
 * When both labels cannot fit on one line they are stacked, [second] below (closest to the thumb).
 */
@Composable
internal fun ButtonPair(
    gap: Dp,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
    secondWeight: Float = 1f,
) {
    Layout(contents = listOf(first, second)) { (firstMeasurables, secondMeasurables), constraints ->
        val a = firstMeasurables.single()
        val b = secondMeasurables.single()
        val gapPx = gap.roundToPx()
        val naturalA = a.maxIntrinsicWidth(constraints.maxHeight)
        val naturalB = b.maxIntrinsicWidth(constraints.maxHeight)
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else naturalA + gapPx + naturalB
        val available = width - gapPx
        if (naturalA + naturalB <= available) {
            var widthA = max(naturalA, (available / (1f + secondWeight)).roundToInt())
            var widthB = available - widthA
            if (widthB < naturalB) {
                widthB = naturalB
                widthA = available - widthB
            }
            val pa = a.measure(Constraints.fixedWidth(widthA))
            val pb = b.measure(Constraints.fixedWidth(widthB))
            val height = max(pa.height, pb.height)
            layout(width, height) {
                pa.place(0, (height - pa.height) / 2)
                pb.place(widthA + gapPx, (height - pb.height) / 2)
            }
        } else {
            val pa = a.measure(Constraints.fixedWidth(width))
            val pb = b.measure(Constraints.fixedWidth(width))
            layout(width, pa.height + gapPx + pb.height) {
                pa.place(0, 0)
                pb.place(0, pa.height + gapPx)
            }
        }
    }
}

/**
 * [text] with a small [action] (a text button) at its end: beside the text while the text fits
 * there on one line, otherwise below it, at the end, so large text and Thai never squeeze the
 * text into a narrow column.
 */
@Composable
internal fun TextWithAction(
    gap: Dp,
    text: @Composable () -> Unit,
    action: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(text, action), modifier = modifier) { (textMeasurables, actionMeasurables), constraints ->
        val t = textMeasurables.single()
        val a = actionMeasurables.single()
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else t.maxIntrinsicWidth(Constraints.Infinity)
        val action = a.measure(Constraints(maxWidth = width))
        val room = width - action.width - gap.roundToPx()
        if (room > 0 && t.maxIntrinsicWidth(Constraints.Infinity) <= room) {
            val placed = t.measure(Constraints(maxWidth = room))
            val height = max(placed.height, action.height)
            layout(width, height) {
                placed.placeRelative(0, (height - placed.height) / 2)
                action.placeRelative(width - action.width, (height - action.height) / 2)
            }
        } else {
            val placed = t.measure(Constraints(maxWidth = width))
            layout(width, placed.height + action.height) {
                placed.placeRelative(0, 0)
                action.placeRelative(width - action.width, placed.height)
            }
        }
    }
}
