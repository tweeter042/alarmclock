package io.github.tweeter042.alarmclock.wear.ui.theme

import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import kotlin.math.pow

/** The Wear Material 3 colour roles as ARGB longs (no Compose types, so it is unit tested on the JVM). */
data class WearColors(
    val primary: Long,
    val primaryDim: Long,
    val primaryContainer: Long,
    val onPrimary: Long,
    val onPrimaryContainer: Long,
    val secondary: Long,
    val secondaryDim: Long,
    val secondaryContainer: Long,
    val onSecondary: Long,
    val onSecondaryContainer: Long,
    val tertiary: Long,
    val tertiaryDim: Long,
    val tertiaryContainer: Long,
    val onTertiary: Long,
    val onTertiaryContainer: Long,
    val surfaceContainerLow: Long,
    val surfaceContainer: Long,
    val surfaceContainerHigh: Long,
    val onSurface: Long,
    val onSurfaceVariant: Long,
    val outline: Long,
    val outlineVariant: Long,
    val background: Long,
    val onBackground: Long,
    val error: Long,
    val errorDim: Long,
    val errorContainer: Long,
    val onError: Long,
    val onErrorContainer: Long,
    /** Big clock digits (ring screen, next alarm). */
    val clockDigit: Long,
)

/**
 * Maps the phone's palette (always its dark variant, see the phone's WearSync) to the watch's
 * colour roles (pure, unit tested):
 * - the screen stays pure black (OLED: battery and a seamless bezel); the palette's own background
 *   and surfaces become the containers, lifted just enough to read as shapes on black;
 * - primary / accent / clock digit become primary / secondary / tertiary, with dimmed variants and
 *   tinted containers derived from them;
 * - every text colour is checked against its container and nudged until it reaches 4.5:1.
 */
object PaletteMapper {
    const val BLACK = 0xFF000000
    const val WHITE = 0xFFFFFFFF
    const val TEXT_CONTRAST = 4.5

    /** The app's default look before the phone sent one: Minimal, default palette, dark. */
    fun defaultPalette(): PaletteColors = ThemeCatalog.palette(ThemeId.MINIMAL, null).dark

    fun map(p: PaletteColors): WearColors {
        val surfaceLow = lift(p.surface, 0.010, p.onSurface)
        val surface = lift(p.surfaceVariant, 0.020, p.onSurface)
        val surfaceHigh = lift(mix(p.surfaceVariant, p.onSurface, 0.08f), 0.032, p.onSurface)

        val primaryContainer = lift(mix(p.primary, p.surface, CONTAINER_MIX), 0.020, p.primary)
        val secondaryContainer = lift(mix(p.accent, p.surface, CONTAINER_MIX), 0.020, p.accent)
        val tertiaryContainer = lift(mix(p.clockDigit, p.surface, CONTAINER_MIX), 0.020, p.clockDigit)
        val errorContainer = lift(mix(p.error, p.surface, CONTAINER_MIX), 0.020, p.error)

        return WearColors(
            primary = opaque(p.primary),
            primaryDim = dim(p.primary),
            primaryContainer = primaryContainer,
            onPrimary = ensureContrast(p.onPrimary, p.primary),
            onPrimaryContainer = ensureContrast(mix(p.primary, p.onSurface, 0.35f), primaryContainer),
            secondary = opaque(p.accent),
            secondaryDim = dim(p.accent),
            secondaryContainer = secondaryContainer,
            onSecondary = ensureContrast(p.onAccent, p.accent),
            onSecondaryContainer = ensureContrast(mix(p.accent, p.onSurface, 0.35f), secondaryContainer),
            tertiary = opaque(p.clockDigit),
            tertiaryDim = dim(p.clockDigit),
            tertiaryContainer = tertiaryContainer,
            onTertiary = ensureContrast(p.background, p.clockDigit),
            onTertiaryContainer = ensureContrast(mix(p.clockDigit, p.onSurface, 0.35f), tertiaryContainer),
            surfaceContainerLow = surfaceLow,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            onSurface = ensureContrast(p.onSurface, surfaceHigh),
            onSurfaceVariant = ensureContrast(p.onSurfaceVariant, surfaceHigh),
            outline = opaque(p.outline),
            outlineVariant = mix(p.outline, BLACK, 0.45f),
            background = BLACK,
            onBackground = ensureContrast(p.onBackground, BLACK),
            error = opaque(p.error),
            errorDim = dim(p.error),
            errorContainer = errorContainer,
            onError = ensureContrast(p.onError, p.error),
            onErrorContainer = ensureContrast(mix(p.error, p.onSurface, 0.35f), errorContainer),
            clockDigit = ensureContrast(p.clockDigit, BLACK, 3.0),
        )
    }

    // --- colour math (sRGB, WCAG 2 contrast) ------------------------------------------------------

    private const val CONTAINER_MIX = 0.68f

    fun luminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    fun contrast(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** Linear blend of two opaque colours: [t] = 0 → [a], 1 → [b]. */
    fun mix(a: Long, b: Long, t: Float): Long {
        fun channel(shift: Int): Long {
            val ca = (a shr shift) and 0xFF
            val cb = (b shr shift) and 0xFF
            return (ca + (cb - ca) * t).toLong().coerceIn(0L, 255L)
        }
        return 0xFF000000 or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** [fg] moved towards white or black (whichever helps) until it has [minRatio] against [bg]. */
    fun ensureContrast(fg: Long, bg: Long, minRatio: Double = TEXT_CONTRAST): Long {
        val color = opaque(fg)
        val base = opaque(bg)
        if (contrast(color, base) >= minRatio) return color
        val towards = if (contrast(WHITE, base) >= contrast(BLACK, base)) WHITE else BLACK
        var t = 0.1f
        while (t <= 1f) {
            val candidate = mix(color, towards, t)
            if (contrast(candidate, base) >= minRatio) return candidate
            t += 0.1f
        }
        return towards
    }

    /** Raises a dark colour towards [towards] until its luminance is at least [minLuminance]. */
    fun lift(color: Long, minLuminance: Double, towards: Long): Long {
        var current = opaque(color)
        var t = 0.04f
        while (luminance(current) < minLuminance && t <= 1f) {
            current = mix(opaque(color), opaque(towards), t)
            t += 0.04f
        }
        return current
    }

    private fun dim(color: Long): Long = mix(opaque(color), BLACK, 0.25f)

    private fun opaque(color: Long): Long = 0xFF000000 or (color and 0xFFFFFF)
}
