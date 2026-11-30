package io.github.tweeter042.alarmclock.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId

/**
 * The contrast rules every palette keeps, built-in (PaletteContrastTest checks the catalogue) and
 * user-made (the palette editor refuses to save a palette that breaks one): WCAG AA 4.5:1 for text
 * pairs, 3:1 for the clock digits and for icons and status colours on the page, and in high
 * contrast 7:1 for secondary text and 4.5:1 for the clock.
 */
object PaletteRules {

    /** What a user would change to fix a problem. */
    enum class Area {
        /** Text against the page, cards or tinted surfaces. */
        TEXT,

        /** The main colour against the page, or its labels. */
        PRIMARY,

        /** The accent colour's labels. */
        ACCENT,

        /** The clock digits against the page or the flip cards. */
        CLOCK,

        /** Error, success and warning colours against the page. */
        STATUS,

        /** Contrast that high contrast mode cannot reach with these colours. */
        HIGH_CONTRAST,
    }

    /** One broken rule: [pair] (foreground/background) has [ratio], needs [min]. */
    data class Problem(val pair: String, val ratio: Float, val min: Float, val area: Area)

    /** Every rule [palette] breaks as a palette of [themeId] in light ([dark] false) or dark. */
    fun problems(themeId: ThemeId, palette: PaletteColors, dark: Boolean): List<Problem> {
        val problems = mutableListOf<Problem>()
        fun check(pair: String, fg: Color, bg: Color, min: Float, area: Area) {
            val ratio = ColorContrast.ratio(fg, bg)
            if (ratio < min) problems += Problem(pair, ratio, min, area)
        }
        fun check(pair: String, fg: Long, bg: Long, min: Float, area: Area) = check(pair, Color(fg), Color(bg), min, area)

        val p = palette
        check("onBackground/background", p.onBackground, p.background, 4.5f, Area.TEXT)
        check("onSurface/surface", p.onSurface, p.surface, 4.5f, Area.TEXT)
        check("onSurfaceVariant/surfaceVariant", p.onSurfaceVariant, p.surfaceVariant, 4.5f, Area.TEXT)
        check("onPrimary/primary", p.onPrimary, p.primary, 4.5f, Area.PRIMARY)
        check("onSecondary/secondary", p.onSecondary, p.secondary, 4.5f, Area.TEXT)
        check("onAccent/accent", p.onAccent, p.accent, 4.5f, Area.ACCENT)
        check("onError/error", p.onError, p.error, 4.5f, Area.STATUS)
        check("clockDigit/background", p.clockDigit, p.background, 3f, Area.CLOCK)

        // Roles the theme derives from the palette.
        val colors = AppColors.fromPalette(p, dark)
        check("onPrimaryContainer/primaryContainer", colors.onPrimaryContainer, colors.primaryContainer, 4.5f, Area.PRIMARY)
        if (themeId == ThemeId.FLIP_CLOCK) check("flipDigit/flipCard", colors.flipDigit, colors.flipCard, 4.5f, Area.CLOCK)
        // Secondary text is also shown on cards and on the page.
        check("onSurfaceVariant/surface", colors.onSurfaceVariant, colors.surface, 4.5f, Area.TEXT)
        check("onSurfaceVariant/background", colors.onSurfaceVariant, colors.background, 4.5f, Area.TEXT)
        // Icons and status colours on the page (non-text, 3:1). Brutal, Pixel and Neon always
        // outline primary fills, so the fill itself may sit close to the page colour.
        if (!DesignLanguages.of(themeId).outlineFilledControls) {
            check("primary/background", colors.primary, colors.background, 3f, Area.PRIMARY)
        }
        check("success/background", colors.success, colors.background, 3f, Area.STATUS)
        check("warning/background", colors.warning, colors.background, 3f, Area.STATUS)
        check("error/background", colors.error, colors.background, 3f, Area.STATUS)

        // High contrast must be able to reach its targets.
        val high = colors.highContrast()
        check("high contrast onSurfaceVariant/surfaceVariant", high.onSurfaceVariant, high.surfaceVariant, 7f, Area.HIGH_CONTRAST)
        check("high contrast clockDigit/background", high.clockDigit, high.background, 4.5f, Area.HIGH_CONTRAST)
        return problems
    }
}
