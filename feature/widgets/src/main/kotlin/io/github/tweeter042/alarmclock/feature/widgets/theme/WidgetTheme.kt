package io.github.tweeter042.alarmclock.feature.widgets.theme

import androidx.annotation.ColorRes
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.DarkModePref
import io.github.tweeter042.alarmclock.core.model.theme.DYNAMIC_PALETTE_ID
import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.widgets.R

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
                style = WidgetStyle.of(info.id),
                clockFont = WidgetStyle.clockFont(info.id, appearance.clockFontId),
                highContrast = accessibility.highContrast,
            )
        }
    }
}

/** A colour as RemoteViews can carry it: fixed, a light/dark pair the launcher picks from, or a resource. */
sealed interface WidgetColor {
    data class Fixed(val argb: Int) : WidgetColor
    data class DayNight(val day: Int, val night: Int) : WidgetColor
    data class Resource(@ColorRes val resId: Int) : WidgetColor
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
    val accent: WidgetColor,
    val onAccent: WidgetColor,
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
                outline = outline,
                shadow = role { it.shadow },
                clock = role { it.clockDigit },
            )
        }

        /** Material You (wallpaper): Android 14+ dynamic colour resources, so wallpaper changes apply at once. */
        private fun dynamic(spec: WidgetThemeSpec): WidgetColors {
            fun role(system: Int, light: Int, dark: Int): WidgetColor = WidgetColor.Resource(
                when (spec.mode) {
                    WidgetDarkMode.SYSTEM -> system
                    WidgetDarkMode.LIGHT -> light
                    WidgetDarkMode.DARK -> dark
                },
            )
            val onBackground = role(R.color.widget_dyn_on_surface, android.R.color.system_on_surface_light, android.R.color.system_on_surface_dark)
            return WidgetColors(
                background = role(R.color.widget_dyn_background, android.R.color.system_surface_container_light, android.R.color.system_surface_container_dark),
                onBackground = onBackground,
                muted = if (spec.highContrast) onBackground else role(R.color.widget_dyn_on_surface_variant, android.R.color.system_on_surface_variant_light, android.R.color.system_on_surface_variant_dark),
                surface = role(R.color.widget_dyn_surface, android.R.color.system_surface_container_highest_light, android.R.color.system_surface_container_highest_dark),
                onSurface = onBackground,
                primary = role(R.color.widget_dyn_primary, android.R.color.system_primary_light, android.R.color.system_primary_dark),
                onPrimary = role(R.color.widget_dyn_on_primary, android.R.color.system_on_primary_light, android.R.color.system_on_primary_dark),
                tonal = role(R.color.widget_dyn_secondary_container, android.R.color.system_secondary_container_light, android.R.color.system_secondary_container_dark),
                onTonal = role(R.color.widget_dyn_on_secondary_container, android.R.color.system_on_secondary_container_light, android.R.color.system_on_secondary_container_dark),
                accent = role(R.color.widget_dyn_tertiary, android.R.color.system_tertiary_light, android.R.color.system_tertiary_dark),
                onAccent = role(R.color.widget_dyn_on_tertiary, android.R.color.system_on_tertiary_light, android.R.color.system_on_tertiary_dark),
                outline = if (spec.highContrast) onBackground else role(R.color.widget_dyn_outline, android.R.color.system_outline_variant_light, android.R.color.system_outline_variant_dark),
                shadow = role(R.color.widget_dyn_shadow, android.R.color.system_shadow_light, android.R.color.system_shadow_dark),
                clock = role(R.color.widget_dyn_primary, android.R.color.system_primary_light, android.R.color.system_primary_dark),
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
