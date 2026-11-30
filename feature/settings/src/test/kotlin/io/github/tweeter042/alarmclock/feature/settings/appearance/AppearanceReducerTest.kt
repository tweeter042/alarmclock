package io.github.tweeter042.alarmclock.feature.settings.appearance

import io.github.tweeter042.alarmclock.core.model.font.FontCatalog
import io.github.tweeter042.alarmclock.core.model.font.FontCategory
import io.github.tweeter042.alarmclock.core.model.font.FontIds
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.DarkModePref
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceReducerTest {
    private val start = AppearanceSettings()
    private fun reduce(vararg actions: AppearanceAction, from: AppearanceSettings = start) =
        actions.fold(from) { state, action -> AppearanceReducer.reduce(state, action) }

    private val brutalSecond = ThemeCatalog.theme(ThemeId.BRUTAL).palettes[1].id
    private val minimalThird = ThemeCatalog.theme(ThemeId.MINIMAL).palettes[2].id

    @Test
    fun palettesAreRememberedPerTheme() {
        val state = reduce(
            AppearanceAction.SelectPalette(minimalThird),
            AppearanceAction.SelectTheme(ThemeId.BRUTAL),
            AppearanceAction.SelectPalette(brutalSecond),
            AppearanceAction.SelectTheme(ThemeId.MINIMAL),
        )
        assertEquals(ThemeId.MINIMAL, state.themeId)
        assertEquals(minimalThird, state.paletteIdFor(ThemeId.MINIMAL))
        assertEquals(brutalSecond, state.paletteIdFor(ThemeId.BRUTAL))
        // A theme never chosen uses its default palette.
        assertEquals(ThemeCatalog.theme(ThemeId.NEON).defaultPaletteId, state.paletteIdFor(ThemeId.NEON))
    }

    @Test
    fun aPaletteOfAnotherThemeIsIgnored() {
        assertEquals(start, reduce(AppearanceAction.SelectPalette(brutalSecond)))
        assertEquals(start, reduce(AppearanceAction.SelectPalette("no-such-palette")))
    }

    @Test
    fun darkModeAndWhichThemesAllowIt() {
        assertEquals(DarkModePref.DARK, reduce(AppearanceAction.SetDarkMode(DarkModePref.DARK)).darkMode)
        assertTrue(AppearanceReducer.darkModeChoosable(ThemeId.MINIMAL))
        assertFalse(AppearanceReducer.darkModeChoosable(ThemeId.NEON))
        assertFalse(AppearanceReducer.darkModeChoosable(ThemeId.AMOLED))
        assertFalse(AppearanceReducer.darkModeChoosable(ThemeId.TERMINAL))
    }

    @Test
    fun fontsMustSuitTheirUse() {
        val bodyOnly = FontCatalog.fonts.first { it.forBody && !it.forClock }
        val clockOnly = FontCatalog.fonts.firstOrNull { it.forClock && !it.forBody }
        assertEquals(bodyOnly.id, reduce(AppearanceAction.SetBodyFont(bodyOnly.id)).bodyFontId)
        assertEquals(FontIds.THEME_DEFAULT, reduce(AppearanceAction.SetClockFont(bodyOnly.id)).clockFontId)
        if (clockOnly != null) {
            assertEquals(FontIds.THEME_DEFAULT, reduce(AppearanceAction.SetBodyFont(clockOnly.id)).bodyFontId)
            assertEquals(clockOnly.id, reduce(AppearanceAction.SetClockFont(clockOnly.id)).clockFontId)
        }
        assertEquals(FontIds.SYSTEM, reduce(AppearanceAction.SetBodyFont(FontIds.SYSTEM)).bodyFontId)
        assertEquals("custom:my_font.ttf", reduce(AppearanceAction.SetClockFont("custom:my_font.ttf")).clockFontId)
        assertEquals(FontIds.THEME_DEFAULT, reduce(AppearanceAction.SetBodyFont(FontIds.CUSTOM_PREFIX)).bodyFontId)
        assertEquals(FontIds.THEME_DEFAULT, reduce(AppearanceAction.SetBodyFont("not_a_font")).bodyFontId)
    }

    @Test
    fun deletingAnImportedFontFallsBackToTheThemeFont() {
        val custom = "custom:hand.ttf"
        val state = reduce(AppearanceAction.SetBodyFont(custom), AppearanceAction.SetClockFont(custom), AppearanceAction.CustomFontRemoved(custom))
        assertEquals(FontIds.THEME_DEFAULT, state.bodyFontId)
        assertEquals(FontIds.THEME_DEFAULT, state.clockFontId)
        val other = reduce(AppearanceAction.SetBodyFont(FontIds.SYSTEM), AppearanceAction.CustomFontRemoved(custom))
        assertEquals(FontIds.SYSTEM, other.bodyFontId)
    }

    @Test
    fun fontScaleSnapsToTheSliderGridAndRange() {
        assertEquals(1.1f, AppearanceReducer.snapFontScale(1.12f), 0.0001f)
        assertEquals(0.85f, AppearanceReducer.snapFontScale(0.2f), 0.0001f)
        assertEquals(1.4f, AppearanceReducer.snapFontScale(3f), 0.0001f)
        assertEquals(1f, AppearanceReducer.snapFontScale(Float.NaN), 0.0001f)
        assertEquals(1.25f, reduce(AppearanceAction.SetFontScale(1.26f)).fontScale, 0.0001f)
    }

    @Test
    fun ringScreenThemeAndPalette() {
        val neonPalette = ThemeCatalog.theme(ThemeId.NEON).palettes[1].id
        val set = reduce(AppearanceAction.SetRingTheme(ThemeId.NEON), AppearanceAction.SetRingPalette(neonPalette))
        assertEquals(ThemeId.NEON, set.ringThemeId)
        assertEquals(neonPalette, set.ringPaletteId)
        // Choosing the same theme again keeps the palette; another theme resets it.
        assertEquals(neonPalette, reduce(AppearanceAction.SetRingTheme(ThemeId.NEON), from = set).ringPaletteId)
        assertNull(reduce(AppearanceAction.SetRingTheme(ThemeId.FLIP_CLOCK), from = set).ringPaletteId)
        // Back to "same as app" clears both.
        val cleared = reduce(AppearanceAction.SetRingTheme(null), from = set)
        assertNull(cleared.ringThemeId)
        assertNull(cleared.ringPaletteId)
        // A ring palette needs a ring theme, and must belong to it.
        assertEquals(start, reduce(AppearanceAction.SetRingPalette(neonPalette)))
        assertEquals(set, reduce(AppearanceAction.SetRingPalette(brutalSecond), from = set))
    }

    @Test
    fun resetRestoresTheDefaults() {
        val changed = reduce(
            AppearanceAction.SelectTheme(ThemeId.PAPER),
            AppearanceAction.SetDarkMode(DarkModePref.LIGHT),
            AppearanceAction.SetFontScale(1.3f),
            AppearanceAction.SetRingTheme(ThemeId.AMOLED),
        )
        assertTrue(AppearanceReducer.isCustomized(changed))
        val reset = reduce(AppearanceAction.Reset, from = changed)
        assertEquals(AppearanceSettings(), reset)
        assertFalse(AppearanceReducer.isCustomized(reset))
    }

    @Test
    fun fontPickerListsTheFixedRowsFirstAndFilters() {
        val imported = listOf(ImportedFont("custom:zeta.ttf", "Zeta"), ImportedFont("custom:alpha.ttf", "Alpha"))
        val all = FontOptions.options(FontPurpose.BODY, imported)
        assertEquals(listOf(FontOptionKind.THEME_DEFAULT, FontOptionKind.SYSTEM), all.take(2).map { it.kind })
        assertTrue(all.filter { it.kind == FontOptionKind.BUNDLED }.all { FontCatalog.byId(it.id)!!.forBody })
        assertEquals(listOf("Alpha", "Zeta"), all.filter { it.kind == FontOptionKind.IMPORTED }.map { it.name })

        val serif = FontOptions.options(FontPurpose.BODY, imported, category = FontCategory.SERIF)
        assertTrue(serif.drop(2).all { it.category == FontCategory.SERIF })
        assertTrue(serif.none { it.kind == FontOptionKind.IMPORTED })

        val thai = FontOptions.options(FontPurpose.CLOCK, imported, thaiOnly = true)
        assertTrue(thai.drop(2).all { it.supportsThai && it.kind == FontOptionKind.BUNDLED })
        // An imported font with Thai letters is a Thai font too.
        val withThai = imported + ImportedFont("custom:sarabun_copy.ttf", "Sarabun copy", supportsThai = true)
        assertEquals(
            listOf("custom:sarabun_copy.ttf"),
            FontOptions.options(FontPurpose.BODY, withThai, thaiOnly = true).filter { it.kind == FontOptionKind.IMPORTED }.map { it.id },
        )

        // Fonts without Thai letters name the font that sets their Thai text.
        val latinImport = all.single { it.id == "custom:alpha.ttf" }
        assertEquals("Prompt", thaiFontNameFor(latinImport, themeDefault = "prompt"))
        assertEquals("IBM Plex Sans Thai Looped", thaiFontNameFor(latinImport, themeDefault = "jetbrains_mono"))
        assertEquals("IBM Plex Sans Thai", thaiFontNameFor(all.single { it.id == "inter" }, themeDefault = "prompt"))
        assertEquals(null, thaiFontNameFor(all.single { it.id == "kanit" }, themeDefault = "prompt"))
        assertEquals(null, thaiFontNameFor(FontOption("custom:t.ttf", FontOptionKind.IMPORTED, "T", null, supportsThai = true), "prompt"))

        assertTrue(FontOptions.categories(FontPurpose.CLOCK).isNotEmpty())
        assertEquals(FontOptionKind.IMPORTED, FontOptions.kindOf("custom:x.ttf"))
        assertEquals(FontOptionKind.BUNDLED, FontOptions.kindOf("kanit"))
    }
}
