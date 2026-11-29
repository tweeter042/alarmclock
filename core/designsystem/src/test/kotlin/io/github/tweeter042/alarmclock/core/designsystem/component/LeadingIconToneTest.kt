package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.designsystem.theme.ResolvedFonts
import io.github.tweeter042.alarmclock.core.designsystem.theme.ThemeTokens
import io.github.tweeter042.alarmclock.core.designsystem.theme.buildThemeTokens
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** LeadingIcon tones stay readable in every theme, palette, light/dark and high contrast. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LeadingIconToneTest {

    private val fonts = ResolvedFonts(FontFamily.Default, FontFamily.Default, FontFamily.Default)

    private fun allTokens(): List<Pair<String, ThemeTokens>> = ThemeCatalog.themes.flatMap { theme ->
        theme.palettes.flatMap { palette ->
            listOf(false, true).flatMap { dark ->
                listOf(false, true).map { hc ->
                    "${theme.id}/${palette.id} dark=$dark hc=$hc" to buildThemeTokens(
                        theme.id, palette.id, if (dark) palette.dark else palette.light, dark, false, fonts,
                        AccessibilitySettings(highContrast = hc),
                    )
                }
            }
        }
    }

    /** What the icon is drawn on: its tile, or (bare / outlined icons) the card and the page. */
    private fun backgroundsOf(t: ThemeTokens, colors: LeadingIconColors): List<Color> = when (colors.container) {
        LeadingIconContainer.Filled -> listOf(colors.fill)
        else -> listOf(if (t.colors.card.alpha < 1f) t.colors.surface else t.colors.card, t.colors.background)
    }

    @Test
    fun dangerIconsReadOnTheirTileEverywhere() {
        allTokens().forEach { (where, t) ->
            val danger = leadingIconColors(t, LeadingIconTone.Danger)
            backgroundsOf(t, danger).forEach { behind ->
                val ratio = ColorContrast.ratio(danger.icon, behind)
                assertTrue("$where: danger icon $ratio:1", ratio >= 4.5f)
            }
            danger.border?.let { border ->
                if (danger.container == LeadingIconContainer.Outlined) {
                    assertTrue("$where: danger outline", ColorContrast.ratio(border.color, t.colors.background) >= 3f)
                }
            }
        }
    }

    @Test
    fun dangerLooksDifferentFromTheRegularTile() {
        allTokens().forEach { (where, t) ->
            val regular = leadingIconColors(t, LeadingIconTone.Default)
            val danger = leadingIconColors(t, LeadingIconTone.Danger)
            // Same kind of container (the design language), different colours.
            assertEquals(where, regular.container, danger.container)
            if (danger.container == LeadingIconContainer.Filled) {
                assertNotEquals("$where: tile", regular.fill, danger.fill)
            } else {
                assertNotEquals("$where: icon", regular.icon, danger.icon)
            }
        }
    }

    @Test
    fun regularTilesKeepTheirLook() {
        // The default tone is what LeadingIcon always drew (Brutal accent tile, Paper bare icon, …).
        val brutal = allTokens().first { it.first.startsWith("${ThemeId.BRUTAL}/") }.second
        val regular = leadingIconColors(brutal, LeadingIconTone.Default)
        assertEquals(LeadingIconContainer.Filled, regular.container)
        assertEquals(brutal.colors.accent, regular.fill)
        assertEquals(brutal.colors.onAccent, regular.icon)
        val paper = allTokens().first { it.first.startsWith("${ThemeId.PAPER}/") }.second
        assertEquals(LeadingIconContainer.None, leadingIconColors(paper, LeadingIconTone.Default).container)
        val amoled = allTokens().first { it.first.startsWith("${ThemeId.AMOLED}/") }.second
        assertEquals(LeadingIconContainer.Outlined, leadingIconColors(amoled, LeadingIconTone.Default).container)
    }
}
