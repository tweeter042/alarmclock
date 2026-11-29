package io.github.tweeter042.alarmclock.wear.ui.theme

import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteMapperTest {

    /** Every theme and palette the phone can send (it always sends the dark variant). */
    private val palettes = ThemeCatalog.themes.flatMap { theme -> theme.palettes.map { "${theme.id}/${it.id}" to it.dark } }

    @Test
    fun `every synced palette gives readable text on the watch`() {
        palettes.forEach { (name, palette) ->
            val c = PaletteMapper.map(palette)
            fun check(what: String, fg: Long, bg: Long, min: Double = PaletteMapper.TEXT_CONTRAST) {
                val ratio = PaletteMapper.contrast(fg, bg)
                assertTrue("$name $what contrast $ratio", ratio >= min - 0.01)
            }
            check("onPrimary/primary", c.onPrimary, c.primary)
            check("onPrimaryContainer", c.onPrimaryContainer, c.primaryContainer)
            check("onSecondary/secondary", c.onSecondary, c.secondary)
            check("onSecondaryContainer", c.onSecondaryContainer, c.secondaryContainer)
            check("onTertiary/tertiary", c.onTertiary, c.tertiary)
            check("onTertiaryContainer", c.onTertiaryContainer, c.tertiaryContainer)
            check("onSurface/low", c.onSurface, c.surfaceContainerLow)
            check("onSurface/container", c.onSurface, c.surfaceContainer)
            check("onSurface/high", c.onSurface, c.surfaceContainerHigh)
            check("onSurfaceVariant/container", c.onSurfaceVariant, c.surfaceContainer)
            check("onSurfaceVariant/high", c.onSurfaceVariant, c.surfaceContainerHigh)
            check("onBackground", c.onBackground, c.background)
            check("onError/error", c.onError, c.error)
            check("onErrorContainer", c.onErrorContainer, c.errorContainer)
            check("primary on black (large)", c.primary, c.background, 3.0)
            check("clock digits on black", c.clockDigit, c.background, 3.0)
        }
    }

    @Test
    fun `the watch screen stays black and containers read as shapes on it`() {
        palettes.forEach { (name, palette) ->
            val c = PaletteMapper.map(palette)
            assertEquals(name, PaletteMapper.BLACK, c.background)
            assertTrue("$name low ${PaletteMapper.luminance(c.surfaceContainerLow)}", PaletteMapper.luminance(c.surfaceContainerLow) >= 0.0099)
            assertTrue("$name container", PaletteMapper.luminance(c.surfaceContainer) >= 0.0199)
            assertTrue("$name high", PaletteMapper.luminance(c.surfaceContainerHigh) >= PaletteMapper.luminance(c.surfaceContainer) - 0.001)
            listOf(c.primary, c.surfaceContainer, c.onSurface, c.outline).forEach {
                assertEquals("$name opaque", 0xFF000000, it and 0xFF000000)
            }
        }
    }

    @Test
    fun `colour math`() {
        assertEquals(21.0, PaletteMapper.contrast(PaletteMapper.WHITE, PaletteMapper.BLACK), 0.01)
        assertEquals(1.0, PaletteMapper.contrast(0xFF777777, 0xFF777777), 0.0001)
        assertEquals(0xFF7F7F7F, PaletteMapper.mix(PaletteMapper.BLACK, PaletteMapper.WHITE, 0.5f))
        val fixed = PaletteMapper.ensureContrast(0xFF333333, PaletteMapper.BLACK)
        assertTrue(PaletteMapper.contrast(fixed, PaletteMapper.BLACK) >= 4.5)
        assertEquals(0xFFEEEEEE, PaletteMapper.ensureContrast(0xFFEEEEEE, PaletteMapper.BLACK))
        assertTrue(PaletteMapper.luminance(PaletteMapper.lift(0xFF050505, 0.02, PaletteMapper.WHITE)) >= 0.02)
    }

    @Test
    fun `the default palette is Minimal's dark one`() {
        assertEquals(ThemeCatalog.palette(io.github.tweeter042.alarmclock.core.model.theme.ThemeId.MINIMAL, null).dark, PaletteMapper.defaultPalette())
    }
}
