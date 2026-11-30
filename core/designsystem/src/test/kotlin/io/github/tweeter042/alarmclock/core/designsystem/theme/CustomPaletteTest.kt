package io.github.tweeter042.alarmclock.core.designsystem.theme

import io.github.tweeter042.alarmclock.core.model.theme.CustomPalette
import io.github.tweeter042.alarmclock.core.model.theme.CustomPalettes
import io.github.tweeter042.alarmclock.core.model.theme.PaletteKey
import io.github.tweeter042.alarmclock.core.model.theme.PaletteKeyColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.theme.with
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** User palettes (SPEC §12): key colours through each theme's own builder, the same contrast rules. */
class CustomPaletteTest {

    private fun problems(palette: CustomPalette): List<String> {
        val spec = CustomPalettes.spec(palette)
        val info = ThemeCatalog.theme(palette.themeId)
        val modes = if (info.supportsLight) listOf(false, true) else listOf(true)
        return modes.flatMap { dark ->
            PaletteRules.problems(palette.themeId, if (dark) spec.dark else spec.light, dark).map { "dark=$dark ${it.pair} ${it.ratio}" }
        }
    }

    @Test
    fun aPaletteStartedFromAnyBuiltInPaletteKeepsTheRules() {
        val failures = ThemeCatalog.themes.flatMap { theme ->
            theme.palettes.flatMap { base ->
                problems(CustomPalettes.startFrom(theme.id, base.id, "Mine")).map { "${theme.id}/${base.id}: $it" }
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun theIdCarriesThePaletteAndResolvesEverywhere() {
        val palette = CustomPalettes.startFrom(ThemeId.BRUTAL, null, "ส้ม: mine, 2")
            .let { it.copy(light = it.light.with(PaletteKey.PRIMARY, 0xFFFF6A00), dark = it.dark.with(PaletteKey.ACCENT, 0xFF00C2FF)) }
        assertEquals(palette, CustomPalettes.parse(palette.id))
        val spec = ThemeCatalog.palette(ThemeId.BRUTAL, palette.id)
        assertEquals(palette.id, spec.id)
        assertEquals("ส้ม: mine, 2", spec.nameEn)
        assertEquals(0xFFFF6A00, spec.light.primary)
        assertEquals(0xFF00C2FF, spec.dark.accent)
        // Another theme never takes it; damaged ids are no palette.
        assertEquals(ThemeCatalog.theme(ThemeId.MINIMAL).defaultPaletteId, ThemeCatalog.palette(ThemeId.MINIMAL, palette.id).id)
        assertNull(CustomPalettes.parse("custom:BRUTAL:123"))
        assertNull(CustomPalettes.parse("custom:NOPE:" + "F".repeat(32) + ":" + "F".repeat(32) + ":x"))
        assertNull(CustomPalettes.parse("mono"))
    }

    @Test
    fun theDesignLanguageStaysIntact() {
        val keys = PaletteKeyColors(background = 0xFFFFF4E0, text = 0xFF1A1A1A, primary = 0xFF0050B5, accent = 0xFFB00060)
        val brutal = CustomPalettes.spec(CustomPalette(ThemeId.BRUTAL, "B", keys, keys)).light
        assertEquals("Brutal: outline and hard shadow in the line (text) colour", keys.text, brutal.outline)
        assertEquals(keys.text, brutal.shadow)
        val terminalKeys = keys.copy(background = 0xFF020A04, primary = 0xFF46F27A)
        val terminal = CustomPalettes.spec(CustomPalette(ThemeId.TERMINAL, "T", terminalKeys, terminalKeys)).dark
        assertEquals("Terminal: everything in the phosphor colour", terminalKeys.primary, terminal.onBackground)
        assertEquals(terminalKeys.primary, terminal.clockDigit)
        val amoled = CustomPalettes.spec(CustomPalette(ThemeId.AMOLED, "A", keys, keys)).dark
        assertEquals("AMOLED stays pure black", 0xFF000000, amoled.background)
        assertEquals(keys.primary, amoled.primary)
        assertEquals(listOf(PaletteKey.PRIMARY), CustomPalettes.keysFor(ThemeId.AMOLED))
    }

    @Test
    fun unreadableKeyColoursAreReported() {
        val base = CustomPalettes.startFrom(ThemeId.MINIMAL, "mono", "Grey")
        val greyOnGrey = base.copy(light = base.light.copy(background = 0xFF9A9A9A, text = 0xFF808080))
        val light = CustomPalettes.spec(greyOnGrey).light
        val areas = PaletteRules.problems(ThemeId.MINIMAL, light, dark = false).map { it.area }.toSet()
        assertTrue(areas.toString(), PaletteRules.Area.TEXT in areas)

        val paleButton = base.copy(light = base.light.copy(primary = 0xFFF2F2F0))
        val pale = CustomPalettes.spec(paleButton).light
        assertTrue(PaletteRules.problems(ThemeId.MINIMAL, pale, dark = false).any { it.area == PaletteRules.Area.PRIMARY })
    }
}
