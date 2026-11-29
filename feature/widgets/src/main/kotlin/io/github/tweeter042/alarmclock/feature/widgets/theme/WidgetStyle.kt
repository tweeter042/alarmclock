package io.github.tweeter042.alarmclock.feature.widgets.theme

import io.github.tweeter042.alarmclock.core.designsystem.theme.CornerSpec
import io.github.tweeter042.alarmclock.core.designsystem.theme.SurfaceShadow
import io.github.tweeter042.alarmclock.core.designsystem.theme.SurfaceTokens
import io.github.tweeter042.alarmclock.core.model.font.FontIds
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId

/** System font families an app widget can use for ordinary text (RemoteViews cannot load app fonts there). */
enum class WidgetFont(val family: String) {
    SANS("sans-serif"),
    SANS_LIGHT("sans-serif-light"),
    SANS_THIN("sans-serif-thin"),
    SANS_CONDENSED("sans-serif-condensed"),
    MONO("monospace"),
    SERIF("serif"),
}

/**
 * Bundled clock fonts (core:designsystem res/font) that widget layouts can show. The big clock and
 * alarm times are XML layouts (TextClock or an auto-sizing TextView) that reference these fonts.
 */
enum class WidgetClockFont(val fontId: String) {
    INTER("inter"),
    SPACE_MONO("space_mono"),
    SHARE_TECH_MONO("share_tech_mono"),
    OSWALD("oswald"),
    PROMPT("prompt"),
    ANUPHAN("anuphan"),
    JETBRAINS_MONO("jetbrains_mono"),
    ORBITRON("orbitron"),
    DM_SERIF_DISPLAY("dm_serif_display"),
    PRESS_START_2P("press_start_2p"),
    PLAYFAIR_DISPLAY("playfair_display"),
    ;

    companion object {
        fun byFontId(id: String?): WidgetClockFont? = entries.firstOrNull { it.fontId == id }
    }
}

/**
 * How one design language looks on an app widget, as far as RemoteViews can show it: corner
 * radius, outline, a hard offset shadow (drawn as a second layer), fonts and label style.
 *
 * The shapes, the outline, the shadow and the frosted fill are core:designsystem's
 * [SurfaceTokens] (the same definitions as `AppTheme.shapes`, `AppTheme.border` and
 * `AppTheme.shadow`), so widgets follow the app without repeating its numbers; fonts and label
 * style are the widget's own reading of the design language (RemoteViews cannot load the app's
 * fonts for ordinary text).
 *
 * Distances are in dp.
 */
data class WidgetStyle(
    val cornerRadius: Float,
    /** Buttons and chips; [PILL] = fully rounded ends. */
    val controlRadius: Float,
    val borderWidth: Float,
    /** Offset of a solid shadow layer (Brutal, Pixel, Retro LCD); 0 = none. */
    val shadowX: Float = 0f,
    val shadowY: Float = 0f,
    val font: WidgetFont,
    val titleFont: WidgetFont = font,
    val clockFont: WidgetClockFont,
    val boldTitles: Boolean = false,
    val uppercaseLabels: Boolean = false,
    /** Terminal draws a prompt in front of titles. */
    val titlePrefix: String = "",
    /** Glass: the widget lets the wallpaper show through. */
    val frosted: Boolean = false,
    /** Material You: the launcher's own widget corner radius. */
    val systemCorners: Boolean = false,
) {
    val hasShadow: Boolean get() = shadowX > 0f || shadowY > 0f

    /** [label] as this style shows it (upper case for themes with capital labels). */
    fun label(label: String): String = if (uppercaseLabels) label.uppercase() else label

    fun title(title: String): String = titlePrefix + title

    companion object {
        /** A radius larger than any widget: fully rounded ends. */
        const val PILL: Float = CornerSpec.PILL_RADIUS_DP

        /**
         * The style of [themeId]. With [highContrast] outlines are at least 1.5 dp, as the app
         * draws them.
         */
        fun of(themeId: ThemeId, highContrast: Boolean = false): WidgetStyle {
            // The shadow does not depend on dark mode for the hard shadows widgets can draw.
            val tokens = SurfaceTokens.of(themeId, highContrast = highContrast)
            val hardShadow = tokens.shadow as? SurfaceShadow.Hard

            fun style(
                font: WidgetFont,
                clockFont: WidgetClockFont,
                titleFont: WidgetFont = font,
                boldTitles: Boolean = false,
                uppercaseLabels: Boolean = false,
                titlePrefix: String = "",
                systemCorners: Boolean = false,
            ) = WidgetStyle(
                cornerRadius = tokens.card.uniformRadiusDp,
                controlRadius = tokens.control.uniformRadiusDp,
                borderWidth = tokens.borderWidthDp,
                shadowX = hardShadow?.xDp ?: 0f,
                shadowY = hardShadow?.yDp ?: 0f,
                font = font,
                titleFont = titleFont,
                clockFont = clockFont,
                boldTitles = boldTitles,
                uppercaseLabels = uppercaseLabels,
                titlePrefix = titlePrefix,
                frosted = tokens.frosted,
                systemCorners = systemCorners,
            )

            return when (themeId) {
                ThemeId.MINIMAL -> style(font = WidgetFont.SANS, clockFont = WidgetClockFont.INTER)
                ThemeId.BRUTAL -> style(
                    font = WidgetFont.SANS, clockFont = WidgetClockFont.SPACE_MONO, boldTitles = true, uppercaseLabels = true,
                )
                ThemeId.RETRO_LCD -> style(
                    font = WidgetFont.MONO, clockFont = WidgetClockFont.SHARE_TECH_MONO, boldTitles = true, uppercaseLabels = true,
                )
                ThemeId.FLIP_CLOCK -> style(
                    font = WidgetFont.SANS_CONDENSED, clockFont = WidgetClockFont.OSWALD, boldTitles = true, uppercaseLabels = true,
                )
                ThemeId.GLASS -> style(font = WidgetFont.SANS_LIGHT, clockFont = WidgetClockFont.PROMPT)
                ThemeId.MATERIAL_YOU -> style(font = WidgetFont.SANS, clockFont = WidgetClockFont.ANUPHAN, systemCorners = true)
                ThemeId.TERMINAL -> style(font = WidgetFont.MONO, clockFont = WidgetClockFont.JETBRAINS_MONO, titlePrefix = "> ")
                ThemeId.NEON -> style(
                    font = WidgetFont.SANS, clockFont = WidgetClockFont.ORBITRON, boldTitles = true, uppercaseLabels = true,
                )
                ThemeId.PAPER -> style(
                    font = WidgetFont.SERIF, clockFont = WidgetClockFont.DM_SERIF_DISPLAY, boldTitles = true, uppercaseLabels = true,
                )
                ThemeId.PIXEL -> style(font = WidgetFont.MONO, clockFont = WidgetClockFont.PRESS_START_2P, uppercaseLabels = true)
                ThemeId.ANALOG -> style(
                    font = WidgetFont.SANS, titleFont = WidgetFont.SERIF, clockFont = WidgetClockFont.PLAYFAIR_DISPLAY, boldTitles = true,
                )
                ThemeId.AMOLED -> style(font = WidgetFont.SANS_LIGHT, clockFont = WidgetClockFont.OSWALD)
            }
        }

        /**
         * The clock font for [themeId]: the user's clock font if a widget layout exists for it,
         * otherwise the theme's own (both from core:designsystem's catalogue).
         */
        fun clockFont(themeId: ThemeId, clockFontId: String): WidgetClockFont {
            val chosen = clockFontId.takeIf { it != FontIds.THEME_DEFAULT }?.let(WidgetClockFont::byFontId)
            return chosen
                ?: WidgetClockFont.byFontId(ThemeCatalog.theme(themeId).defaultClockFontId)
                ?: of(themeId).clockFont
        }
    }
}
