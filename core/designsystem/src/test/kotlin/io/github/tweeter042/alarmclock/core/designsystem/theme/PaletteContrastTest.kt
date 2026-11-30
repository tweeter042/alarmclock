package io.github.tweeter042.alarmclock.core.designsystem.theme

import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every palette of every theme, light and dark, must keep text readable ([PaletteRules]: WCAG AA
 * 4.5:1 for text pairs, 3:1 for the large clock digits, icons and status colours, high contrast).
 */
class PaletteContrastTest {

    private fun forEachPalette(block: (label: String, theme: ThemeId, colors: PaletteColors, dark: Boolean) -> Unit) {
        for (theme in ThemeCatalog.themes) {
            for (palette in theme.palettes) {
                block("${theme.id}/${palette.id}/light", theme.id, palette.light, false)
                block("${theme.id}/${palette.id}/dark", theme.id, palette.dark, true)
            }
        }
    }

    /** The rules themselves live in [PaletteRules]: the palette editor applies the same ones to user palettes. */
    @Test
    fun everyPaletteKeepsTheContrastRules() {
        val failures = mutableListOf<String>()
        forEachPalette { label, theme, colors, dark ->
            PaletteRules.problems(theme, colors, dark).forEach { p ->
                failures += "$label ${p.pair} = ${"%.2f".format(p.ratio)} (< ${p.min})"
            }
        }
        assertTrue("Contrast failures:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun testedRolesAreOpaque() {
        val failures = mutableListOf<String>()
        forEachPalette { label, _, c, _ ->
            val roles = listOf(
                "background" to c.background, "onBackground" to c.onBackground, "surface" to c.surface,
                "onSurface" to c.onSurface, "surfaceVariant" to c.surfaceVariant,
                "onSurfaceVariant" to c.onSurfaceVariant, "primary" to c.primary, "onPrimary" to c.onPrimary,
                "secondary" to c.secondary, "onSecondary" to c.onSecondary, "accent" to c.accent,
                "onAccent" to c.onAccent, "error" to c.error, "onError" to c.onError, "clockDigit" to c.clockDigit,
            )
            for ((name, value) in roles) {
                if ((value ushr 24) != 0xFFL) failures += "$label $name is not opaque"
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
