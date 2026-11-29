package io.github.tweeter042.alarmclock.feature.widgets.theme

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
 * radius, outline, a hard offset shadow (drawn as a second layer), fonts and label style. The
 * values follow core:designsystem's design languages (card radius, border width, shadow kind).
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
        const val PILL: Float = 999f

        fun of(themeId: ThemeId): WidgetStyle = when (themeId) {
            ThemeId.MINIMAL -> WidgetStyle(
                cornerRadius = 22f, controlRadius = PILL, borderWidth = 1f,
                font = WidgetFont.SANS, clockFont = WidgetClockFont.INTER,
            )
            ThemeId.BRUTAL -> WidgetStyle(
                cornerRadius = 0f, controlRadius = 0f, borderWidth = 2.5f, shadowX = 5f, shadowY = 5f,
                font = WidgetFont.SANS, clockFont = WidgetClockFont.SPACE_MONO, boldTitles = true, uppercaseLabels = true,
            )
            ThemeId.RETRO_LCD -> WidgetStyle(
                cornerRadius = 6f, controlRadius = 6f, borderWidth = 2f, shadowY = 3f,
                font = WidgetFont.MONO, clockFont = WidgetClockFont.SHARE_TECH_MONO, boldTitles = true, uppercaseLabels = true,
            )
            ThemeId.FLIP_CLOCK -> WidgetStyle(
                cornerRadius = 14f, controlRadius = 10f, borderWidth = 0f,
                font = WidgetFont.SANS_CONDENSED, clockFont = WidgetClockFont.OSWALD, boldTitles = true, uppercaseLabels = true,
            )
            ThemeId.GLASS -> WidgetStyle(
                cornerRadius = 28f, controlRadius = PILL, borderWidth = 1f,
                font = WidgetFont.SANS_LIGHT, clockFont = WidgetClockFont.PROMPT, frosted = true,
            )
            ThemeId.MATERIAL_YOU -> WidgetStyle(
                cornerRadius = 24f, controlRadius = PILL, borderWidth = 0f,
                font = WidgetFont.SANS, clockFont = WidgetClockFont.ANUPHAN, systemCorners = true,
            )
            ThemeId.TERMINAL -> WidgetStyle(
                cornerRadius = 0f, controlRadius = 0f, borderWidth = 1f,
                font = WidgetFont.MONO, clockFont = WidgetClockFont.JETBRAINS_MONO, titlePrefix = "> ",
            )
            ThemeId.NEON -> WidgetStyle(
                cornerRadius = 6f, controlRadius = 6f, borderWidth = 1.5f,
                font = WidgetFont.SANS, clockFont = WidgetClockFont.ORBITRON, boldTitles = true, uppercaseLabels = true,
            )
            ThemeId.PAPER -> WidgetStyle(
                cornerRadius = 2f, controlRadius = 2f, borderWidth = 1f,
                font = WidgetFont.SERIF, clockFont = WidgetClockFont.DM_SERIF_DISPLAY, boldTitles = true, uppercaseLabels = true,
            )
            ThemeId.PIXEL -> WidgetStyle(
                cornerRadius = 0f, controlRadius = 0f, borderWidth = 3f, shadowX = 4f, shadowY = 4f,
                font = WidgetFont.MONO, clockFont = WidgetClockFont.PRESS_START_2P, uppercaseLabels = true,
            )
            ThemeId.ANALOG -> WidgetStyle(
                cornerRadius = 20f, controlRadius = PILL, borderWidth = 1f,
                font = WidgetFont.SANS, titleFont = WidgetFont.SERIF, clockFont = WidgetClockFont.PLAYFAIR_DISPLAY, boldTitles = true,
            )
            ThemeId.AMOLED -> WidgetStyle(
                cornerRadius = 20f, controlRadius = PILL, borderWidth = 1f,
                font = WidgetFont.SANS_LIGHT, clockFont = WidgetClockFont.OSWALD,
            )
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
