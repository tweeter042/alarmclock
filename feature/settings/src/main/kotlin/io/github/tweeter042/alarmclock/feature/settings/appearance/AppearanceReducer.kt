package io.github.tweeter042.alarmclock.feature.settings.appearance

import io.github.tweeter042.alarmclock.core.model.font.FontCatalog
import io.github.tweeter042.alarmclock.core.model.font.FontIds
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.DarkModePref
import io.github.tweeter042.alarmclock.core.model.theme.CustomPalette
import io.github.tweeter042.alarmclock.core.model.theme.CustomPalettes
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import kotlin.math.roundToInt

/** Every change the appearance screen can make. */
sealed interface AppearanceAction {
    data class SelectTheme(val themeId: ThemeId) : AppearanceAction

    /** A palette of the current theme (remembered per theme). */
    data class SelectPalette(val paletteId: String) : AppearanceAction
    data class SetDarkMode(val mode: DarkModePref) : AppearanceAction
    data class SetBodyFont(val fontId: String) : AppearanceAction
    data class SetClockFont(val fontId: String) : AppearanceAction
    data class SetFontScale(val scale: Float) : AppearanceAction

    /** null = the ring screen follows the app theme. */
    data class SetRingTheme(val themeId: ThemeId?) : AppearanceAction

    /** A palette of the ring-screen theme. */
    data class SetRingPalette(val paletteId: String) : AppearanceAction

    /** An imported font was deleted: settings that used it go back to the theme font. */
    data class CustomFontRemoved(val fontId: String) : AppearanceAction

    /**
     * A user palette made or changed ([previousId]: the id of the version it replaces; ids carry the
     * colours, so they change with them). It is selected for its theme, and the settings that used
     * the previous version use this one.
     */
    data class SavePalette(val previousId: String?, val palette: CustomPalette) : AppearanceAction

    /** A user palette deleted: the settings that used it go back to the theme's default palette. */
    data class DeletePalette(val paletteId: String) : AppearanceAction
    data object Reset : AppearanceAction
}

/** Pure appearance changes; invalid input leaves the settings unchanged. */
object AppearanceReducer {
    const val MIN_FONT_SCALE = 0.85f
    const val MAX_FONT_SCALE = 1.4f
    const val FONT_SCALE_STEP = 0.05f

    fun reduce(state: AppearanceSettings, action: AppearanceAction): AppearanceSettings = when (action) {
        is AppearanceAction.SelectTheme -> state.copy(themeId = action.themeId)
        is AppearanceAction.SelectPalette ->
            if (paletteBelongs(state.themeId, action.paletteId)) {
                state.copy(paletteByTheme = state.paletteByTheme + (state.themeId to action.paletteId))
            } else {
                state
            }
        is AppearanceAction.SetDarkMode -> state.copy(darkMode = action.mode)
        is AppearanceAction.SetBodyFont -> if (isValidFont(action.fontId, forClock = false)) state.copy(bodyFontId = action.fontId) else state
        is AppearanceAction.SetClockFont -> if (isValidFont(action.fontId, forClock = true)) state.copy(clockFontId = action.fontId) else state
        is AppearanceAction.SetFontScale -> state.copy(fontScale = snapFontScale(action.scale))
        is AppearanceAction.SetRingTheme -> when (val theme = action.themeId) {
            null -> state.copy(ringThemeId = null, ringPaletteId = null)
            state.ringThemeId -> state
            else -> state.copy(ringThemeId = theme, ringPaletteId = null)
        }
        is AppearanceAction.SetRingPalette -> {
            val ringTheme = state.ringThemeId
            if (ringTheme != null && paletteBelongs(ringTheme, action.paletteId)) state.copy(ringPaletteId = action.paletteId) else state
        }
        is AppearanceAction.CustomFontRemoved -> state.copy(
            bodyFontId = if (state.bodyFontId == action.fontId) FontIds.THEME_DEFAULT else state.bodyFontId,
            clockFontId = if (state.clockFontId == action.fontId) FontIds.THEME_DEFAULT else state.clockFontId,
        )
        is AppearanceAction.SavePalette -> savePalette(state, action.previousId, action.palette)
        is AppearanceAction.DeletePalette -> state.copy(
            customPalettes = state.customPalettes.filterNot { it.id == action.paletteId },
            paletteByTheme = state.paletteByTheme.filterValues { it != action.paletteId },
            ringPaletteId = state.ringPaletteId.takeUnless { it == action.paletteId },
        )
        // The user's own palettes are kept (they are things the user made, not choices).
        AppearanceAction.Reset -> AppearanceSettings(customPalettes = state.customPalettes)
    }

    /** Font scale on the slider's 5 % grid, within the supported range. */
    fun snapFontScale(scale: Float): Float {
        if (scale.isNaN()) return 1f
        val clamped = scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        val steps = ((clamped - MIN_FONT_SCALE) / FONT_SCALE_STEP).roundToInt()
        return ((MIN_FONT_SCALE + steps * FONT_SCALE_STEP) * 100f).roundToInt() / 100f
    }

    fun paletteBelongs(themeId: ThemeId, paletteId: String): Boolean =
        ThemeCatalog.theme(themeId).palettes.any { it.id == paletteId } || CustomPalettes.parse(paletteId)?.themeId == themeId

    private fun savePalette(state: AppearanceSettings, previousId: String?, palette: CustomPalette): AppearanceSettings {
        val id = palette.id
        val replaced = setOfNotNull(previousId, id)
        val list = state.customPalettes
        val at = list.indexOfFirst { it.id in replaced }
        val palettes = list.filterNot { it.id in replaced }.toMutableList().apply {
            add(if (at < 0) size else at.coerceAtMost(size), palette)
        }
        fun follow(paletteId: String?) = if (paletteId != null && paletteId == previousId) id else paletteId
        return state.copy(
            customPalettes = palettes,
            paletteByTheme = state.paletteByTheme.mapValues { (_, value) -> follow(value)!! } + (palette.themeId to id),
            ringPaletteId = follow(state.ringPaletteId),
        )
    }

    /** Theme font, system font, an imported font, or a catalog font meant for this use. */
    fun isValidFont(fontId: String, forClock: Boolean): Boolean = when {
        fontId == FontIds.THEME_DEFAULT || fontId == FontIds.SYSTEM -> true
        fontId.startsWith(FontIds.CUSTOM_PREFIX) -> fontId.length > FontIds.CUSTOM_PREFIX.length
        else -> FontCatalog.byId(fontId)?.let { if (forClock) it.forClock else it.forBody } == true
    }

    /** Dark mode can be chosen only for themes that also have a light look. */
    fun darkModeChoosable(themeId: ThemeId): Boolean = ThemeCatalog.theme(themeId).supportsLight

    /** True when anything differs from the defaults (enables "Reset appearance"). */
    fun isCustomized(state: AppearanceSettings): Boolean = state.copy(customPalettes = emptyList()) != AppearanceSettings()
}
