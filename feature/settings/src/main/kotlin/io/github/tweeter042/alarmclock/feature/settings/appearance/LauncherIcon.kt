package io.github.tweeter042.alarmclock.feature.settings.appearance

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import io.github.tweeter042.alarmclock.core.model.theme.AppIconVariant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/**
 * The superellipse |x|ⁿ + |y|ⁿ = 1 that One UI uses as its launcher icon mask (n ≈ 4.5): a
 * square with continuous, softly rounded corners. Only for launcher icon previews, which must look
 * like the home screen whatever the app theme is.
 */
internal class SuperellipseShape(private val exponent: Float = ONE_UI_EXPONENT, private val points: Int = 128) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val a = size.width / 2f
        val b = size.height / 2f
        val power = 2.0 / exponent
        val path = Path()
        for (i in 0..points) {
            val t = 2.0 * PI * i / points
            val c = cos(t)
            val s = sin(t)
            val x = a + a * (sign(c) * abs(c).pow(power)).toFloat()
            val y = b + b * (sign(s) * abs(s).pow(power)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }

    companion object {
        const val ONE_UI_EXPONENT = 4.5f
    }
}

/** The adaptive-icon layers (vector drawables in core:designsystem) of a launcher icon variant. */
@DrawableRes
internal fun AppIconVariant.backgroundRes(): Int = when (this) {
    AppIconVariant.DEFAULT -> DsR.drawable.ic_launcher_background
    AppIconVariant.MIDNIGHT -> DsR.drawable.ic_launcher_alt_midnight_background
    AppIconVariant.DAYLIGHT -> DsR.drawable.ic_launcher_alt_daylight_background
    AppIconVariant.NEON -> DsR.drawable.ic_launcher_alt_neon_background
}

@DrawableRes
internal fun AppIconVariant.foregroundRes(): Int = when (this) {
    AppIconVariant.DEFAULT -> DsR.drawable.ic_launcher_foreground
    AppIconVariant.MIDNIGHT -> DsR.drawable.ic_launcher_alt_midnight_foreground
    AppIconVariant.DAYLIGHT -> DsR.drawable.ic_launcher_alt_daylight_foreground
    AppIconVariant.NEON -> DsR.drawable.ic_launcher_alt_neon_foreground
}

/** Of the 108-unit adaptive icon canvas, the launcher shows the central 72 units. */
private const val ADAPTIVE_CANVAS = 108f
private const val ADAPTIVE_VISIBLE = 72f

/**
 * A launcher icon as One UI draws it: the background and foreground layers stacked, scaled so
 * the visible 72 of 108 units fill [size], clipped to the squircle. (Adaptive-icon XML cannot be
 * painted with painterResource, so the vector layers are drawn directly.)
 */
@Composable
internal fun LauncherIcon(variant: AppIconVariant, size: Dp, modifier: Modifier = Modifier) {
    val layer = size * (ADAPTIVE_CANVAS / ADAPTIVE_VISIBLE)
    Box(modifier.size(size).clip(SuperellipseShape()), contentAlignment = Alignment.Center) {
        Image(painterResource(variant.backgroundRes()), contentDescription = null, modifier = Modifier.requiredSize(layer))
        Image(painterResource(variant.foregroundRes()), contentDescription = null, modifier = Modifier.requiredSize(layer))
    }
}
