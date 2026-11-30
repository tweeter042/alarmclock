package io.github.tweeter042.alarmclock.feature.widgets.theme

import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.designsystem.theme.SurfaceShadow
import io.github.tweeter042.alarmclock.core.designsystem.theme.SurfaceTokens
import io.github.tweeter042.alarmclock.core.model.font.FontIds
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.DarkModePref
import io.github.tweeter042.alarmclock.core.model.theme.DYNAMIC_PALETTE_ID
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetThemeTest {

    @Test
    fun `follows the user's theme, palette and dark mode`() {
        val sand = WidgetThemeSpec.from(AppearanceSettings(themeId = ThemeId.MINIMAL, paletteByTheme = mapOf(ThemeId.MINIMAL to "sand")))
        assertEquals("sand", sand.paletteId)
        assertEquals(WidgetDarkMode.SYSTEM, sand.mode)
        val palette = ThemeCatalog.palette(ThemeId.MINIMAL, "sand")
        assertEquals(palette.light, sand.light)
        assertEquals(palette.dark, sand.dark)
        assertEquals(WidgetDarkMode.LIGHT, WidgetThemeSpec.from(AppearanceSettings(darkMode = DarkModePref.LIGHT)).mode)
        assertEquals(WidgetDarkMode.DARK, WidgetThemeSpec.from(AppearanceSettings(darkMode = DarkModePref.DARK)).mode)
    }

    @Test
    fun `dark-only themes are always dark`() {
        for (id in listOf(ThemeId.NEON, ThemeId.TERMINAL, ThemeId.AMOLED)) {
            assertEquals(id.name, WidgetDarkMode.DARK, WidgetThemeSpec.from(AppearanceSettings(themeId = id, darkMode = DarkModePref.LIGHT)).mode)
        }
    }

    @Test
    fun `following the system gives light and dark colours, a fixed mode one colour`() {
        val system = WidgetColors.from(WidgetThemeSpec.from(AppearanceSettings()))
        assertTrue(system.background is WidgetColor.DayNight)
        val dark = WidgetColors.from(WidgetThemeSpec.from(AppearanceSettings(darkMode = DarkModePref.DARK)))
        val expected = ThemeCatalog.palette(ThemeId.MINIMAL, null).dark.background.toInt()
        assertEquals(WidgetColor.Fixed(expected), dark.background)
    }

    @Test
    fun `material you with the wallpaper palette uses the system's dynamic colours`() {
        val spec = WidgetThemeSpec.from(AppearanceSettings(themeId = ThemeId.MATERIAL_YOU, paletteByTheme = mapOf(ThemeId.MATERIAL_YOU to DYNAMIC_PALETTE_ID)))
        assertTrue(spec.dynamic)
        val colors = WidgetColors.from(spec)
        assertEquals(WidgetColor.Dynamic(DynamicRole.PRIMARY, WidgetDarkMode.SYSTEM), colors.primary)
        assertEquals(WidgetColor.Dynamic(DynamicRole.WIDGET_BACKGROUND, WidgetDarkMode.SYSTEM), colors.background)
        assertEquals(WidgetColor.Dynamic(DynamicRole.ON_SURFACE, WidgetDarkMode.SYSTEM), colors.onBackground)
        val forcedDark = WidgetColors.from(spec.copy(mode = WidgetDarkMode.DARK))
        assertEquals(WidgetColor.Dynamic(DynamicRole.PRIMARY, WidgetDarkMode.DARK), forcedDark.primary)
    }

    @Test
    fun `a fixed material you palette uses its own colours`() {
        val palette = ThemeCatalog.theme(ThemeId.MATERIAL_YOU).palettes.first { it.id != DYNAMIC_PALETTE_ID }
        val spec = WidgetThemeSpec.from(AppearanceSettings(themeId = ThemeId.MATERIAL_YOU, paletteByTheme = mapOf(ThemeId.MATERIAL_YOU to palette.id)))
        assertFalse(spec.dynamic)
        val colors = WidgetColors.from(spec)
        assertFalse(colors.primary is WidgetColor.Dynamic)
    }

    @Test
    fun `dynamic roles use one tonal palette entry per variant`() {
        for (role in DynamicRole.entries) {
            assertNotEquals(role.name, role.light, role.dark)
        }
        assertEquals(android.R.color.system_accent1_600, DynamicRole.PRIMARY.light)
        assertEquals(android.R.color.system_accent1_200, DynamicRole.PRIMARY.dark)
    }

    @Test
    fun `glass widgets are translucent`() {
        val colors = WidgetColors.from(WidgetThemeSpec.from(AppearanceSettings(themeId = ThemeId.GLASS, darkMode = DarkModePref.LIGHT)))
        val background = (colors.background as WidgetColor.Fixed).argb
        val alpha = background ushr 24
        assertTrue("alpha $alpha", alpha in 150..230)
    }

    @Test
    fun `accent text and icons are readable on the widget in every palette, light and dark`() {
        fun argb(color: WidgetColor): Long = ((color as WidgetColor.Fixed).argb.toLong() and 0xFFFFFFFFL)
        var checked = 0
        for (theme in ThemeCatalog.themes) for (palette in theme.palettes) for (hc in listOf(false, true)) {
            if (theme.id == ThemeId.MATERIAL_YOU && palette.id == DYNAMIC_PALETTE_ID) continue
            val modes = if (theme.supportsLight) listOf(DarkModePref.LIGHT, DarkModePref.DARK) else listOf(DarkModePref.DARK)
            for (mode in modes) {
                val appearance = AppearanceSettings(themeId = theme.id, paletteByTheme = mapOf(theme.id to palette.id), darkMode = mode)
                val spec = WidgetThemeSpec.from(appearance, AccessibilitySettings(highContrast = hc))
                val variant = if (mode == DarkModePref.LIGHT) palette.light else palette.dark
                // Frosted Glass: the text sits on the frosted panel (its surface colour).
                val behind = if (spec.style.frosted) variant.surface else variant.background
                val where = "${theme.id}/${palette.id} $mode hc=$hc"
                val readable = argb(WidgetColors.from(spec).readableAccent)
                val ratio = ColorContrast.ratio(readable, behind)
                assertTrue("$where: ${"%.2f".format(ratio)}:1", ratio >= 4.5f)
                // A palette accent that is readable already stays exactly as it is.
                if (ColorContrast.ratio(variant.accent, behind) >= (if (hc) 7f else 4.5f)) assertEquals(where, variant.accent, readable)
                checked++
            }
        }
        assertTrue(checked > 48)
    }

    @Test
    fun `an accent that vanishes on the background is darkened, not replaced`() {
        // Brutal Pink / Black (light): yellow accent on pink, 1.3:1 as it is.
        val appearance = AppearanceSettings(themeId = ThemeId.BRUTAL, paletteByTheme = mapOf(ThemeId.BRUTAL to "pink_black"), darkMode = DarkModePref.LIGHT)
        val colors = WidgetColors.from(WidgetThemeSpec.from(appearance))
        val palette = ThemeCatalog.palette(ThemeId.BRUTAL, "pink_black").light
        assertEquals(WidgetColor.Fixed(palette.accent.toInt()), colors.accent)
        val readable = (colors.readableAccent as WidgetColor.Fixed).argb
        assertNotEquals(palette.accent.toInt(), readable)
        assertNotEquals(palette.onBackground.toInt(), readable)
        assertTrue(ColorContrast.ratio(readable.toLong() and 0xFFFFFFFFL, palette.background) >= 4.5f)
        // Following the system, each variant is checked against its own background.
        val system = WidgetColors.from(WidgetThemeSpec.from(appearance.copy(darkMode = DarkModePref.SYSTEM))).readableAccent as WidgetColor.DayNight
        assertEquals(readable, system.day)
        assertTrue(ColorContrast.ratio(system.night.toLong() and 0xFFFFFFFFL, ThemeCatalog.palette(ThemeId.BRUTAL, "pink_black").dark.background) >= 4.5f)
    }

    @Test
    fun `high contrast makes secondary text and outlines full strength`() {
        val colors = WidgetColors.from(WidgetThemeSpec.from(AppearanceSettings(), AccessibilitySettings(highContrast = true)))
        assertEquals(colors.onBackground, colors.muted)
        assertEquals(colors.onBackground, colors.outline)
    }

    @Test
    fun `shapes, outline and shadow are the design system's tokens`() {
        for (id in ThemeId.entries) for (hc in listOf(false, true)) {
            val style = WidgetStyle.of(id, highContrast = hc)
            val tokens = SurfaceTokens.of(id, highContrast = hc)
            val where = "$id hc=$hc"
            assertEquals(where, tokens.card.uniformRadiusDp, style.cornerRadius)
            assertEquals(where, tokens.control.uniformRadiusDp, style.controlRadius)
            assertEquals(where, tokens.borderWidthDp, style.borderWidth)
            assertEquals(where, tokens.hasHardShadow, style.hasShadow)
            val hard = tokens.shadow as? SurfaceShadow.Hard
            assertEquals(where, hard?.xDp ?: 0f, style.shadowX)
            assertEquals(where, hard?.yDp ?: 0f, style.shadowY)
            assertEquals(where, tokens.frosted, style.frosted)
        }
    }

    @Test
    fun `the widget shapes of the design languages`() {
        fun shape(id: ThemeId) = WidgetStyle.of(id).let { listOf(it.cornerRadius, it.controlRadius, it.borderWidth, it.shadowX, it.shadowY) }
        val pill = WidgetStyle.PILL
        assertEquals(listOf(22f, pill, 1f, 0f, 0f), shape(ThemeId.MINIMAL))
        assertEquals(listOf(0f, 0f, 2.5f, 5f, 5f), shape(ThemeId.BRUTAL))
        assertEquals(listOf(6f, 6f, 2f, 0f, 3f), shape(ThemeId.RETRO_LCD))
        assertEquals(listOf(14f, 10f, 0f, 0f, 0f), shape(ThemeId.FLIP_CLOCK))
        assertEquals(listOf(28f, pill, 1f, 0f, 0f), shape(ThemeId.GLASS))
        assertEquals(listOf(16f, pill, 0f, 0f, 0f), shape(ThemeId.MATERIAL_YOU))
        assertEquals(listOf(0f, 0f, 1f, 0f, 0f), shape(ThemeId.TERMINAL))
        // Cut corners become small, still angular radii.
        assertEquals(listOf(6.5f, 4.5f, 1.5f, 0f, 0f), shape(ThemeId.NEON))
        assertEquals(listOf(2f, 2f, 1f, 0f, 0f), shape(ThemeId.PAPER))
        // Stepped corners stay square.
        assertEquals(listOf(0f, 0f, 3f, 4f, 4f), shape(ThemeId.PIXEL))
        assertEquals(listOf(20f, pill, 1f, 0f, 0f), shape(ThemeId.ANALOG))
        assertEquals(listOf(20f, pill, 1f, 0f, 0f), shape(ThemeId.AMOLED))
    }

    @Test
    fun `high contrast outlines are at least one and a half dp, as in the app`() {
        val hc = AccessibilitySettings(highContrast = true)
        assertEquals(1.5f, WidgetThemeSpec.from(AppearanceSettings(themeId = ThemeId.MINIMAL), hc).style.borderWidth)
        assertEquals(1.5f, WidgetThemeSpec.from(AppearanceSettings(themeId = ThemeId.MATERIAL_YOU), hc).style.borderWidth)
        assertEquals(2.5f, WidgetThemeSpec.from(AppearanceSettings(themeId = ThemeId.BRUTAL), hc).style.borderWidth)
        assertEquals(0f, WidgetThemeSpec.from(AppearanceSettings(themeId = ThemeId.MATERIAL_YOU)).style.borderWidth)
    }

    @Test
    fun `every theme has a style that follows its design language`() {
        for (id in ThemeId.entries) {
            val style = WidgetStyle.of(id)
            assertTrue(style.cornerRadius >= 0f)
        }
        assertEquals(0f, WidgetStyle.of(ThemeId.BRUTAL).cornerRadius)
        assertTrue(WidgetStyle.of(ThemeId.BRUTAL).hasShadow)
        assertTrue(WidgetStyle.of(ThemeId.PIXEL).hasShadow)
        assertFalse(WidgetStyle.of(ThemeId.MINIMAL).hasShadow)
        assertEquals(28f, WidgetStyle.of(ThemeId.GLASS).cornerRadius)
        assertTrue(WidgetStyle.of(ThemeId.GLASS).frosted)
        assertTrue(WidgetStyle.of(ThemeId.MATERIAL_YOU).systemCorners)
        assertEquals("> Alarms", WidgetStyle.of(ThemeId.TERMINAL).title("Alarms"))
        assertEquals("SKIP", WidgetStyle.of(ThemeId.BRUTAL).label("Skip"))
    }

    @Test
    fun `clock font is the theme's unless the user picked one widgets can show`() {
        assertEquals(WidgetClockFont.SHARE_TECH_MONO, WidgetStyle.clockFont(ThemeId.RETRO_LCD, FontIds.THEME_DEFAULT))
        assertEquals(WidgetClockFont.ORBITRON, WidgetStyle.clockFont(ThemeId.MINIMAL, "orbitron"))
        assertEquals(WidgetClockFont.INTER, WidgetStyle.clockFont(ThemeId.MINIMAL, FontIds.SYSTEM))
        assertEquals(WidgetClockFont.INTER, WidgetStyle.clockFont(ThemeId.MINIMAL, "custom:mine.ttf"))
        // Every theme's own clock font has a widget layout.
        for (theme in ThemeCatalog.themes) {
            assertTrue(theme.id.name, WidgetClockFont.byFontId(theme.defaultClockFontId) != null)
        }
    }
}
