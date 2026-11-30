package io.github.tweeter042.alarmclock.feature.widgets.theme

import androidx.annotation.ColorRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.DarkModePref
import io.github.tweeter042.alarmclock.core.model.theme.DYNAMIC_PALETTE_ID
import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId

/** Light, dark, or whatever the launcher (system) uses at the moment. */
enum class WidgetDarkMode { SYSTEM, LIGHT, DARK }

/**
 * Everything a widget needs to look like the app: the user's theme and palette (both light and
 * dark variants, so "follow system" switches without an update), the dark-mode choice, the design
 * language's [WidgetStyle] and the clock font. Pure: built from the settings only.
 */
data class WidgetThemeSpec(
    val themeId: ThemeId,
    val paletteId: String,
    val light: PaletteColors,
    val dark: PaletteColors,
    val mode: WidgetDarkMode,
    /** Material You with the wallpaper palette: colours come from the system's dynamic colours. */
    val dynamic: Boolean,
    val style: WidgetStyle,
    val clockFont: WidgetClockFont,
    val highContrast: Boolean,
) {
    companion object {
        fun from(appearance: AppearanceSettings, accessibility: AccessibilitySettings = AccessibilitySettings()): WidgetThemeSpec {
            val info = ThemeCatalog.theme(appearance.themeId)
            val palette = ThemeCatalog.palette(appearance.themeId, appearance.paletteIdFor(appearance.themeId))
            val mode = when {
                !info.supportsLight -> WidgetDarkMode.DARK
                appearance.darkMode == DarkModePref.LIGHT -> WidgetDarkMode.LIGHT
                appearance.darkMode == DarkModePref.DARK -> WidgetDarkMode.DARK
                else -> WidgetDarkMode.SYSTEM
            }
            return WidgetThemeSpec(
                themeId = info.id,
                paletteId = palette.id,
                light = palette.light,
                dark = palette.dark,
                mode = mode,
                dynamic = info.id == ThemeId.MATERIAL_YOU && palette.id == DYNAMIC_PALETTE_ID,
                style = WidgetStyle.of(info.id, highContrast = accessibility.highContrast),
                clockFont = WidgetStyle.clockFont(info.id, appearance.clockFontId),
                highContrast = accessibility.highContrast,
            )
        }
    }
}

/** A colour as a widget can carry it. */
sealed interface WidgetColor {
    /** The same colour in light and dark. */
    data class Fixed(val argb: Int) : WidgetColor

    /** A light/dark pair: the launcher shows the one that matches its own dark mode. */
    data class DayNight(val day: Int, val night: Int) : WidgetColor

    /**
     * A Material You (wallpaper) colour [role]. With [mode] SYSTEM the launcher looks the colour up
     * whenever it draws the widget, so a new wallpaper palette shows at once; LIGHT and DARK pin
     * that variant, looked up when the widget is updated.
     */
    data class Dynamic(val role: DynamicRole, val mode: WidgetDarkMode) : WidgetColor
}

/**
 * The Material You roles widgets use, as entries of the system's wallpaper tonal palette for light
 * and dark. They are the entries Glance's default (dynamic) theme uses, so pinned colours and the
 * ones the launcher looks up look the same.
 */
enum class DynamicRole(@ColorRes val light: Int, @ColorRes val dark: Int) {
    WIDGET_BACKGROUND(android.R.color.system_accent2_50, android.R.color.system_accent2_800),
    SURFACE_VARIANT(android.R.color.system_neutral2_100, android.R.color.system_neutral2_700),
    ON_SURFACE(android.R.color.system_neutral1_900, android.R.color.system_neutral1_100),
    ON_SURFACE_VARIANT(android.R.color.system_neutral2_700, android.R.color.system_neutral2_200),
    PRIMARY(android.R.color.system_accent1_600, android.R.color.system_accent1_200),
    ON_PRIMARY(android.R.color.system_accent1_0, android.R.color.system_accent1_800),
    SECONDARY_CONTAINER(android.R.color.system_accent2_100, android.R.color.system_accent2_700),
    ON_SECONDARY_CONTAINER(android.R.color.system_accent2_900, android.R.color.system_accent2_100),
    TERTIARY(android.R.color.system_accent3_600, android.R.color.system_accent3_200),
    ON_TERTIARY(android.R.color.system_accent3_0, android.R.color.system_accent3_800),
    OUTLINE(android.R.color.system_neutral2_500, android.R.color.system_neutral2_400),
}

/** The colour roles of a widget, resolved for one [WidgetThemeSpec]. */
data class WidgetColors(
    /** The widget's own background. */
    val background: WidgetColor,
    val onBackground: WidgetColor,
    /** Secondary text. */
    val muted: WidgetColor,
    /** Rows and tiles inside the widget. */
    val surface: WidgetColor,
    val onSurface: WidgetColor,
    val primary: WidgetColor,
    val onPrimary: WidgetColor,
    /** Secondary buttons. */
    val tonal: WidgetColor,
    val onTonal: WidgetColor,
    /** A fill (buttons, the ringing timer's row) behind [onAccent] content; never text on the widget itself. */
    val accent: WidgetColor,
    val onAccent: WidgetColor,
    /**
     * The accent as text and icons on the widget's own background (titles, the nap time,
     * "N more"): [accent] where it is readable there, otherwise the same hue moved towards
     * black or white until it is (WCAG AA 4.5:1, AAA 7:1 in high contrast where the palette
     * allows), as the app's own accent text is.
     */
    val readableAccent: WidgetColor,
    val outline: WidgetColor,
    val shadow: WidgetColor,
    /** Big clock digits. */
    val clock: WidgetColor,
) {
    companion object {
        fun from(spec: WidgetThemeSpec): WidgetColors = if (spec.dynamic) dynamic(spec) else fromPalette(spec)

        private fun fromPalette(spec: WidgetThemeSpec): WidgetColors {
            fun role(pick: (PaletteColors) -> Long): WidgetColor = colorOf(spec.mode, pick(spec.light).toInt(), pick(spec.dark).toInt())
            val hc = spec.highContrast
            val background = if (spec.style.frosted) {
                colorOf(spec.mode, withAlpha(spec.light.surface, FROST_LIGHT), withAlpha(spec.dark.surface, FROST_DARK))
            } else {
                role { it.background }
            }
            val onBackground = role { if (spec.style.frosted) it.onSurface else it.onBackground }
            // Checked per variant: light against light, dark against dark (frosted Glass: its panel colour).
            fun readableAccent(palette: PaletteColors): Int {
                val behind = if (spec.style.frosted) palette.surface else palette.background
                return ColorContrast.ensure(Color(palette.accent), Color(behind), if (hc) HIGH_CONTRAST_TEXT else TEXT_CONTRAST).toArgb()
            }
            val outline = when {
                hc -> onBackground
                spec.style.frosted -> colorOf(spec.mode, withAlpha(WHITE, GLASS_EDGE_LIGHT), withAlpha(WHITE, GLASS_EDGE_DARK))
                else -> role { it.outline }
            }
            return WidgetColors(
                background = background,
                onBackground = onBackground,
                muted = if (hc) onBackground else role { it.onSurfaceVariant },
                surface = role { if (spec.style.frosted) it.surfaceVariant else it.surface },
                onSurface = role { it.onSurface },
                primary = role { it.primary },
                onPrimary = role { it.onPrimary },
                tonal = role { it.secondary },
                onTonal = role { it.onSecondary },
                accent = role { it.accent },
                onAccent = role { it.onAccent },
                readableAccent = colorOf(spec.mode, readableAccent(spec.light), readableAccent(spec.dark)),
                outline = outline,
                shadow = role { it.shadow },
                clock = role { it.clockDigit },
            )
        }

        /** Material You (wallpaper): the system's dynamic colours, see [WidgetColor.Dynamic]. */
        private fun dynamic(spec: WidgetThemeSpec): WidgetColors {
            fun role(role: DynamicRole): WidgetColor = WidgetColor.Dynamic(role, spec.mode)
            val onBackground = role(DynamicRole.ON_SURFACE)
            return WidgetColors(
                background = role(DynamicRole.WIDGET_BACKGROUND),
                onBackground = onBackground,
                muted = if (spec.highContrast) onBackground else role(DynamicRole.ON_SURFACE_VARIANT),
                surface = role(DynamicRole.SURFACE_VARIANT),
                onSurface = onBackground,
                primary = role(DynamicRole.PRIMARY),
                onPrimary = role(DynamicRole.ON_PRIMARY),
                tonal = role(DynamicRole.SECONDARY_CONTAINER),
                onTonal = role(DynamicRole.ON_SECONDARY_CONTAINER),
                accent = role(DynamicRole.TERTIARY),
                onAccent = role(DynamicRole.ON_TERTIARY),
                // Tonal palette tone 600 on 50 (light) and 200 on 800 (dark): readable by design.
                readableAccent = role(DynamicRole.TERTIARY),
                outline = if (spec.highContrast) onBackground else role(DynamicRole.OUTLINE),
                // Material You widgets draw no hard shadow.
                shadow = WidgetColor.Fixed(BLACK),
                clock = role(DynamicRole.PRIMARY),
            )
        }

        private fun colorOf(mode: WidgetDarkMode, day: Int, night: Int): WidgetColor = when (mode) {
            WidgetDarkMode.SYSTEM -> if (day == night) WidgetColor.Fixed(day) else WidgetColor.DayNight(day, night)
            WidgetDarkMode.LIGHT -> WidgetColor.Fixed(day)
            WidgetDarkMode.DARK -> WidgetColor.Fixed(night)
        }

        private fun withAlpha(argb: Long, alpha: Float): Int =
            ((alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24) or (argb.toInt() and 0x00FFFFFF)

        // Glass: frosted panels and their bright edge, as core:designsystem draws Glass cards.
        private const val FROST_LIGHT = 0.80f
        private const val FROST_DARK = 0.66f
        private const val GLASS_EDGE_LIGHT = 0.70f
        private const val GLASS_EDGE_DARK = 0.22f
        private const val WHITE = 0xFFFFFFFFL
        /** WCAG contrast of text, and of text in high contrast (where the palette allows). */
        private const val TEXT_CONTRAST = 4.5f
        private const val HIGH_CONTRAST_TEXT = 7f
        private const val BLACK = 0xFF000000.toInt()
    }
}

/** Theme + colours, provided to every widget composable. */
data class WidgetTheme(val spec: WidgetThemeSpec, val colors: WidgetColors) {
    val style: WidgetStyle get() = spec.style

    companion object {
        fun from(appearance: AppearanceSettings, accessibility: AccessibilitySettings = AccessibilitySettings()): WidgetTheme {
            val spec = WidgetThemeSpec.from(appearance, accessibility)
            return WidgetTheme(spec, WidgetColors.from(spec))
        }

        val Default: WidgetTheme by lazy { from(AppearanceSettings()) }
    }
}
