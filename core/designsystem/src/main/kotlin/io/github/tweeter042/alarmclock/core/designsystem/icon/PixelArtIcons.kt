package io.github.tweeter042.alarmclock.core.designsystem.icon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import java.nio.ByteBuffer
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Pixel-art versions of vector icons, for the Pixel theme (SPEC §12: letters *and icons* in pixel
 * art). An icon is rasterised once onto a [GRID] × [GRID] grid — a cell is set when the symbol
 * covers at least [THRESHOLD] of it — and redrawn as square cells, so every [AppIcons] symbol
 * becomes an 8-bit sprite without changes at the call sites. Cached per icon.
 */
internal object PixelArtIcons {

    /** Cells per side: 1.5 units of the 24-unit Material grid, so 2-unit strokes stay one cell wide. */
    const val GRID = 16

    /** Raster pixels per cell side when measuring how much of a cell the symbol covers. */
    private const val SAMPLES = 6

    /** Share of a cell the symbol must cover to set it. */
    private const val THRESHOLD = 0.45f

    private val byName = ConcurrentHashMap<String, ImageVector>()
    private val byIdentity: MutableMap<ImageVector, ImageVector> = Collections.synchronizedMap(IdentityHashMap())

    /** The pixel-art version of [icon] (Material icons are cached by their unique name). */
    fun of(icon: ImageVector): ImageVector {
        val name = icon.name
        return if (name.contains('.')) {
            byName.getOrPut(name) { pixelate(icon) }
        } else {
            synchronized(byIdentity) { byIdentity.getOrPut(icon) { pixelate(icon) } }
        }
    }

    /** The cells of [icon] on the [GRID] (row by row, top first); pure apart from the raster. */
    fun cells(icon: ImageVector): Array<BooleanArray> {
        val size = GRID * SAMPLES
        val bitmap = createBitmap(size, size, Bitmap.Config.ALPHA_8)
        try {
            val canvas = Canvas(bitmap)
            canvas.scale(size / icon.viewportWidth, size / icon.viewportHeight)
            draw(canvas, icon.root)
            val alpha = ByteBuffer.allocate(bitmap.rowBytes * size)
            bitmap.copyPixelsToBuffer(alpha)
            val row = bitmap.rowBytes
            return Array(GRID) { cy ->
                BooleanArray(GRID) { cx ->
                    var sum = 0
                    for (y in cy * SAMPLES until (cy + 1) * SAMPLES) {
                        for (x in cx * SAMPLES until (cx + 1) * SAMPLES) sum += alpha.get(y * row + x).toInt() and 0xFF
                    }
                    sum >= THRESHOLD * 255 * SAMPLES * SAMPLES
                }
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun pixelate(icon: ImageVector): ImageVector {
        val cells = cells(icon)
        val path = PathBuilder()
        // One rectangle per horizontal run of set cells; one path, so the cells meet without seams.
        cells.forEachIndexed { y, row ->
            var x = 0
            while (x < GRID) {
                if (!row[x]) {
                    x++
                    continue
                }
                val start = x
                while (x < GRID && row[x]) x++
                path.moveTo(start.toFloat(), y.toFloat())
                path.lineTo(x.toFloat(), y.toFloat())
                path.lineTo(x.toFloat(), y + 1f)
                path.lineTo(start.toFloat(), y + 1f)
                path.close()
            }
        }
        return ImageVector.Builder(
            name = "Pixel.${icon.name}",
            defaultWidth = icon.defaultWidth,
            defaultHeight = icon.defaultHeight,
            viewportWidth = GRID.toFloat(),
            viewportHeight = GRID.toFloat(),
            autoMirror = icon.autoMirror,
        ).addPath(pathData = path.nodes, fill = SolidColor(Color.Black)).build()
    }

    private fun draw(canvas: Canvas, group: VectorGroup) {
        // The same order as Compose's vector renderer.
        canvas.withTranslation(group.translationX + group.pivotX, group.translationY + group.pivotY) {
            rotate(group.rotation)
            scale(group.scaleX, group.scaleY)
            translate(-group.pivotX, -group.pivotY)
            if (group.clipPathData.isNotEmpty()) clipPath(group.clipPathData.toPath().asAndroidPath())
            for (i in 0 until group.size) draw(this, group[i])
        }
    }

    private fun draw(canvas: Canvas, node: VectorNode) {
        when (node) {
            is VectorGroup -> draw(canvas, node)
            is VectorPath -> {
                val path = node.pathData.toPath().asAndroidPath().apply {
                    fillType = if (node.pathFillType == PathFillType.EvenOdd) android.graphics.Path.FillType.EVEN_ODD else android.graphics.Path.FillType.WINDING
                }
                if (node.fill != null && node.fillAlpha > 0f) {
                    canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = (node.fillAlpha * 255).toInt() })
                }
                if (node.stroke != null && node.strokeLineWidth > 0f && node.strokeAlpha > 0f) {
                    canvas.drawPath(
                        path,
                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            strokeWidth = node.strokeLineWidth
                            strokeMiter = node.strokeLineMiter
                            strokeCap = when (node.strokeLineCap) {
                                StrokeCap.Round -> Paint.Cap.ROUND
                                StrokeCap.Square -> Paint.Cap.SQUARE
                                else -> Paint.Cap.BUTT
                            }
                            strokeJoin = when (node.strokeLineJoin) {
                                StrokeJoin.Round -> Paint.Join.ROUND
                                StrokeJoin.Bevel -> Paint.Join.BEVEL
                                else -> Paint.Join.MITER
                            }
                            alpha = (node.strokeAlpha * 255).toInt()
                        },
                    )
                }
            }
        }
    }
}
