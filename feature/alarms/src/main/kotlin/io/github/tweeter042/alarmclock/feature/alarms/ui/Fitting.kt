package io.github.tweeter042.alarmclock.feature.alarms.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * Layout helpers for large text: with the system font at up to 200 % (and Thai, which is wider),
 * controls that sit side by side at normal sizes must make room instead of cutting their labels.
 */

/** The width of the widest of [texts] on one line in [style], at the current font scale. */
@Composable
internal fun rememberWidestText(texts: List<String>, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(texts, style, density, measurer) {
        texts.maxOfOrNull { text ->
            with(density) { measurer.measure(text, style, maxLines = 1, softWrap = false).size.width.toDp() }
        } ?: 0.dp
    }
}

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
