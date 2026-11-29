package io.github.tweeter042.alarmclock.feature.clock.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/**
 * Measures [content] at its natural size and scales it up (at most [maxScale]) or down to fill
 * the incoming constraints, centred. Used to make the theme's clock face as big as the night
 * clock's space allows without changing how the face is drawn.
 */
@Composable
internal fun ScaleToFit(modifier: Modifier = Modifier, maxScale: Float = 3f, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val placeable = measurables.first().measure(Constraints())
        val width = placeable.width.coerceAtLeast(1)
        val height = placeable.height.coerceAtLeast(1)
        val byWidth = if (constraints.hasBoundedWidth) constraints.maxWidth / width.toFloat() else maxScale
        val byHeight = if (constraints.hasBoundedHeight) constraints.maxHeight / height.toFloat() else maxScale
        val scale = minOf(maxScale, byWidth, byHeight)
        val outWidth = (width * scale).roundToInt().coerceIn(constraints.minWidth, constraints.maxWidth)
        val outHeight = (height * scale).roundToInt().coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(outWidth, outHeight) {
            val x = ((outWidth - width * scale) / 2f).roundToInt()
            val y = ((outHeight - height * scale) / 2f).roundToInt()
            placeable.placeWithLayer(x, y) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}
