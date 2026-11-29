package io.github.tweeter042.alarmclock.core.designsystem.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import kotlin.math.roundToInt

/**
 * A design language's shapes, outline and elevation as plain numbers (dp), for surfaces that
 * cannot use Compose shapes and modifiers: Glance app widgets, RemoteViews, notifications.
 *
 * Read with [SurfaceTokens.of]. The values come from the same design-language definitions as
 * `AppTheme.shapes`, `AppTheme.border` and `AppTheme.shadow`, so a widget follows the app (and
 * any change to a theme) without repeating numbers.
 */
@Immutable
data class SurfaceTokens(
    val themeId: ThemeId,
    /** Corners of cards (and of widget backgrounds, which are cards on the home screen). */
    val card: CornerSpec,
    /** Corners of buttons; chips and small controls follow them. */
    val control: CornerSpec,
    /** Outline width of cards in dp; 0 = the design language draws no outline. */
    val borderWidthDp: Float,
    /** Terminal draws its outlines dashed. */
    val borderDashed: Boolean,
    /** Brutal, Pixel and Neon also outline filled buttons, chips and the FAB. */
    val outlineFilledControls: Boolean,
    val shadow: SurfaceShadow,
    /** Glass: cards are translucent, so a widget may let the wallpaper show through. */
    val frosted: Boolean,
) {
    /** A solid, unblurred offset shadow (Brutal, Retro LCD, Pixel): draw it as a second layer. */
    val hasHardShadow: Boolean get() = shadow is SurfaceShadow.Hard

    companion object {
        /**
         * The tokens of [themeId]. [isDark] matters for Glass (no shadow on dark glass) and
         * [highContrast] for the outline (at least 1.5 dp), exactly as in the app.
         */
        fun of(themeId: ThemeId, isDark: Boolean = false, highContrast: Boolean = false): SurfaceTokens {
            val lang = DesignLanguages.of(themeId)
            return SurfaceTokens(
                themeId = themeId,
                card = cornerSpecOf(lang.shapes.card),
                control = cornerSpecOf(lang.shapes.button),
                borderWidthDp = lang.borderWidthFor(highContrast).value,
                borderDashed = lang.borderStyle == BorderStyle.Dashed,
                outlineFilledControls = lang.outlineFilledControls,
                shadow = when (val s = lang.shadowFor(isDark)) {
                    ShadowKind.None -> SurfaceShadow.None
                    is ShadowKind.Soft -> SurfaceShadow.Soft(s.radius.value, s.offsetY.value)
                    is ShadowKind.Hard -> SurfaceShadow.Hard(s.x.value, s.y.value)
                    is ShadowKind.Glow -> SurfaceShadow.Glow(s.radius.value)
                },
                frosted = lang.traits.cardFill == CardFill.Frosted,
            )
        }
    }
}

/** How a design language shapes corners. */
enum class CornerKind {
    /** Square corners (Brutal, Terminal). */
    Square,

    /** Rounded with a fixed radius. */
    Rounded,

    /** Fully rounded ends (stadium buttons). */
    Pill,

    /** Diagonally cut corners (Neon); [CornerSpec.sizeDp] is the length cut off. */
    Cut,

    /** Stepped 8-bit corners (Pixel); [CornerSpec.sizeDp] is the depth of the steps. */
    Stepped,
}

/** A corner treatment: [kind] and its size in dp (0 for square and pill corners). */
@Immutable
data class CornerSpec(val kind: CornerKind, val sizeDp: Float) {
    /**
     * One corner radius (dp) for surfaces that can only round all corners alike (RemoteViews):
     * rounded corners keep their radius, pills give [PILL_RADIUS_DP], cut corners a small radius
     * that keeps them angular, and square and stepped corners 0.
     */
    val uniformRadiusDp: Float
        get() = when (kind) {
            CornerKind.Square, CornerKind.Stepped -> 0f
            CornerKind.Rounded -> sizeDp
            CornerKind.Pill -> PILL_RADIUS_DP
            CornerKind.Cut -> (sizeDp * CUT_TO_RADIUS * 2).roundToInt() / 2f
        }

    companion object {
        /** A radius larger than any widget, so the ends are fully round. */
        const val PILL_RADIUS_DP: Float = 999f

        /** A cut of c dp reads like a radius of about 0.45 c that is still angular. */
        private const val CUT_TO_RADIUS = 0.45f
    }
}

/** Elevation of a design language, in dp. */
@Immutable
sealed interface SurfaceShadow {
    /** Flat (Minimal, Material You, Terminal, Paper, AMOLED, dark Glass). */
    data object None : SurfaceShadow

    /** Blurred drop shadow (Flip Clock, Glass, Analog). */
    data class Soft(val radiusDp: Float, val offsetYDp: Float) : SurfaceShadow

    /** Solid shadow shifted by [xDp]/[yDp] (Brutal, Retro LCD, Pixel). */
    data class Hard(val xDp: Float, val yDp: Float) : SurfaceShadow

    /** Coloured halo (Neon). */
    data class Glow(val radiusDp: Float) : SurfaceShadow
}

/** Reads the corner treatment off one of the design languages' Compose shapes. */
internal fun cornerSpecOf(shape: Shape): CornerSpec = when (shape) {
    RectangleShape -> CornerSpec(CornerKind.Square, 0f)
    is PixelCornerShape -> CornerSpec(CornerKind.Stepped, shape.pixel.value * shape.steps)
    is CornerBasedShape -> {
        val corners = listOf(shape.topStart, shape.topEnd, shape.bottomEnd, shape.bottomStart)
        val pill = corners.any { it.isProportional() && it.dpAt(REFERENCE_DP) >= REFERENCE_DP / 2 }
        // Proportional corners other than pills: their radius on a one-line (48 dp) control.
        val size = corners.maxOf { if (it.isProportional()) it.dpAt(ONE_LINE_DP) else it.dpAt(REFERENCE_DP) }
        when {
            pill -> CornerSpec(CornerKind.Pill, 0f)
            size == 0f -> CornerSpec(CornerKind.Square, 0f)
            shape is CutCornerShape -> CornerSpec(CornerKind.Cut, size)
            else -> CornerSpec(CornerKind.Rounded, size)
        }
    }
    else -> CornerSpec(CornerKind.Square, 0f)
}

private val UnitDensity = Density(1f)
private const val REFERENCE_DP = 200f
private const val ONE_LINE_DP = 48f

/** The corner's size in dp on a square of [sideDp]. */
private fun CornerSize.dpAt(sideDp: Float): Float = toPx(Size(sideDp, sideDp), UnitDensity)

/** True when the corner scales with the shape (percent sizes) rather than being fixed. */
private fun CornerSize.isProportional(): Boolean = dpAt(REFERENCE_DP) != dpAt(REFERENCE_DP * 2)
