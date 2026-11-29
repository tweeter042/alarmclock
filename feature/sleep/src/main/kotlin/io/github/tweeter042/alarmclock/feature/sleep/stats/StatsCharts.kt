package io.github.tweeter042.alarmclock.feature.sleep.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.LocalContainerColor
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.SelectionStyle
import io.github.tweeter042.alarmclock.feature.sleep.ui.SleepChartColors
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** A value tick on the y axis. */
internal data class AxisTick(val value: Float, val label: String)

/**
 * One bar per day (sleep, snoozes, mission time). [estimated] bars are drawn lighter with an
 * outline; [goal] draws a dashed target line. Everything is themed: square bars for the blocky
 * themes, rounded otherwise.
 */
@Composable
internal fun DayBarChart(
    values: List<Float?>,
    xLabels: List<String?>,
    ticks: List<AxisTick>,
    maxValue: Float,
    colors: SleepChartColors,
    description: String,
    modifier: Modifier = Modifier,
    estimated: List<Boolean> = emptyList(),
    goal: Float? = null,
    height: Dp = CHART_HEIGHT,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = AppTheme.typography.labelSmall.copy(color = colors.label)
    val square = AppTheme.traits.selectionStyle != SelectionStyle.Rounded
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description },
    ) {
        val frame = chartFrame(measurer, labelStyle, ticks, xLabels)
        drawGrid(frame, ticks, maxValue.coerceAtLeast(1f), 0f, measurer, labelStyle, colors)
        val count = values.size.coerceAtLeast(1)
        val slot = frame.width / count
        val barWidth = max(2.dp.toPx(), slot * if (count <= 7) 0.52f else 0.66f)
        val radius = if (square) 0f else min(barWidth / 2f, 6.dp.toPx())
        values.forEachIndexed { index, value ->
            if (value == null || value <= 0f) return@forEachIndexed
            val h = (value / maxValue.coerceAtLeast(1f)).coerceIn(0f, 1f) * frame.height
            val x = frame.left + slot * index + (slot - barWidth) / 2f
            val top = frame.bottom - h
            val isEstimate = estimated.getOrNull(index) == true
            drawRoundRect(
                color = if (isEstimate) colors.estimated else colors.bar,
                topLeft = Offset(x, top),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(radius, radius),
            )
            if (isEstimate && h > 2f) {
                val stroke = 1.5.dp.toPx()
                drawRoundRect(
                    color = colors.bar,
                    topLeft = Offset(x + stroke / 2, top + stroke / 2),
                    size = Size(barWidth - stroke, h - stroke),
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(width = stroke),
                )
            }
        }
        if (goal != null && goal > 0f) {
            val y = frame.bottom - (goal / maxValue.coerceAtLeast(1f)).coerceIn(0f, 1f) * frame.height
            drawLine(
                color = colors.goal,
                start = Offset(frame.left, y),
                end = Offset(frame.right, y),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx())),
                cap = StrokeCap.Round,
            )
        }
        drawXLabels(frame, xLabels, measurer, labelStyle)
        // Baseline on top of the bars' feet.
        drawLine(colors.grid, Offset(frame.left, frame.bottom), Offset(frame.right, frame.bottom), 1.dp.toPx())
    }
}

/**
 * Wake-up time per day: dots joined by a line, with the average as a dashed line inside a band of
 * ± the spread. Earlier times are at the top, like a calendar.
 */
@Composable
internal fun WakeTimeChart(
    minutes: List<Int?>,
    average: Int?,
    spread: Int?,
    xLabels: List<String?>,
    hourLabel: (Int) -> String,
    colors: SleepChartColors,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = CHART_HEIGHT,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = AppTheme.typography.labelSmall.copy(color = colors.label)
    val container = LocalContainerColor.current.takeIf { it != Color.Unspecified && it.alpha > 0f } ?: AppTheme.colors.surface
    val known = minutes.filterNotNull()
    val range = WakeAxis.range(known, average, spread)
    val ticks = WakeAxis.hours(range).map { hour -> AxisTick((hour * 60).toFloat(), hourLabel(hour)) }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description },
    ) {
        val frame = chartFrame(measurer, labelStyle, ticks, xLabels)
        fun yOf(minute: Float): Float = frame.top + (minute - range.first) / (range.last - range.first).coerceAtLeast(1) * frame.height
        // Grid with hour labels (top = earliest).
        for (tick in ticks) {
            val y = yOf(tick.value)
            drawLine(colors.grid, Offset(frame.left, y), Offset(frame.right, y), 1.dp.toPx())
            drawAxisLabel(measurer, tick.label, labelStyle, frame.left, y)
        }
        if (average != null) {
            if (spread != null && spread > 0) {
                val top = yOf((average - spread).toFloat()).coerceIn(frame.top, frame.bottom)
                val bottom = yOf((average + spread).toFloat()).coerceIn(frame.top, frame.bottom)
                drawRect(colors.band, topLeft = Offset(frame.left, top), size = Size(frame.width, bottom - top))
            }
            val y = yOf(average.toFloat())
            drawLine(
                colors.goal,
                Offset(frame.left, y),
                Offset(frame.right, y),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx())),
            )
        }
        val count = minutes.size.coerceAtLeast(1)
        val slot = frame.width / count
        val points = minutes.mapIndexed { i, m -> m?.let { Offset(frame.left + slot * i + slot / 2f, yOf(it.toFloat())) } }
        val path = Path()
        var drawing = false
        for (p in points) {
            if (p == null) {
                drawing = false
                continue
            }
            if (drawing) path.lineTo(p.x, p.y) else path.moveTo(p.x, p.y)
            drawing = true
        }
        drawPath(path, colors.bar.copy(alpha = 0.55f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        val radius = if (count <= 7) 5.dp.toPx() else 3.5.dp.toPx()
        for (p in points.filterNotNull()) {
            drawCircle(container, radius + 1.5.dp.toPx(), p)
            drawCircle(colors.bar, radius, p)
        }
        drawXLabels(frame, xLabels, measurer, labelStyle)
    }
}

/** The y range (minutes of day) and hour ticks of the wake-up chart (pure). */
internal object WakeAxis {
    fun range(values: List<Int>, average: Int?, spread: Int?): IntRange {
        if (values.isEmpty()) return 6 * 60..9 * 60
        var lo = values.min().toFloat()
        var hi = values.max().toFloat()
        if (average != null && spread != null) {
            lo = min(lo, (average - spread).toFloat())
            hi = max(hi, (average + spread).toFloat())
        }
        var start = (floor((lo - 20f) / 60f) * 60f).toInt().coerceAtLeast(0)
        var end = (ceil((hi + 20f) / 60f) * 60f).toInt().coerceAtMost(24 * 60)
        if (end - start < 120) {
            end = (start + 120).coerceAtMost(24 * 60)
            start = end - 120
        }
        return start..end
    }

    /** Whole hours inside [range]: every hour up to 4 h of span, else every 2nd (or 3rd) hour. */
    fun hours(range: IntRange): List<Int> {
        val first = ceil(range.first / 60f).toInt()
        val last = floor(range.last / 60f).toInt()
        val span = last - first
        val step = when {
            span <= 4 -> 1
            span <= 8 -> 2
            else -> 3
        }
        return (first..last step step).toList()
    }
}

private class ChartFrame(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

private fun DrawScope.chartFrame(measurer: TextMeasurer, style: TextStyle, ticks: List<AxisTick>, xLabels: List<String?>): ChartFrame {
    val labelWidth = ticks.maxOfOrNull { measurer.measure(it.label, style).size.width } ?: 0
    val labelHeight = measurer.measure("0", style).size.height
    val hasX = xLabels.any { it != null }
    return ChartFrame(
        left = labelWidth + 8.dp.toPx(),
        top = labelHeight / 2f + 2.dp.toPx(),
        right = size.width - 4.dp.toPx(),
        bottom = size.height - if (hasX) labelHeight + 6.dp.toPx() else labelHeight / 2f,
    )
}

private fun DrawScope.drawGrid(
    frame: ChartFrame,
    ticks: List<AxisTick>,
    maxValue: Float,
    minValue: Float,
    measurer: TextMeasurer,
    style: TextStyle,
    colors: SleepChartColors,
) {
    for (tick in ticks) {
        val y = frame.bottom - ((tick.value - minValue) / (maxValue - minValue)).coerceIn(0f, 1f) * frame.height
        drawLine(colors.grid, Offset(frame.left, y), Offset(frame.right, y), 1.dp.toPx())
        drawAxisLabel(measurer, tick.label, style, frame.left, y)
    }
}

private fun DrawScope.drawAxisLabel(measurer: TextMeasurer, text: String, style: TextStyle, left: Float, y: Float) {
    val layout = measurer.measure(text, style)
    drawText(layout, topLeft = Offset(left - layout.size.width - 6.dp.toPx(), y - layout.size.height / 2f))
}

private fun DrawScope.drawXLabels(frame: ChartFrame, labels: List<String?>, measurer: TextMeasurer, style: TextStyle) {
    if (labels.isEmpty()) return
    val slot = frame.width / labels.size
    labels.forEachIndexed { index, label ->
        if (label == null) return@forEachIndexed
        val layout = measurer.measure(label, style)
        val x = (frame.left + slot * index + slot / 2f - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
        drawText(layout, topLeft = Offset(x, frame.bottom + 4.dp.toPx()))
    }
}

internal val CHART_HEIGHT = 176.dp
