package io.github.tweeter042.alarmclock.feature.alarms.ui

import io.github.tweeter042.alarmclock.core.designsystem.theme.AppColors
import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.feature.alarms.model.GroupOrdering
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Group colours are the theme's categorical colours (core:designsystem tests that those are
 * distinct and visible in every theme): a colour index always shows the same colour.
 */
class GroupColorsTest {

    private class Variant(val name: String, val palette: PaletteColors, val dark: Boolean) {
        fun colors(): AppColors = AppColors.fromPalette(palette, dark)
    }

    /** Every palette of every theme, light and dark. */
    private val variants: List<Variant> = ThemeCatalog.themes.flatMap { theme ->
        theme.palettes.flatMap { palette ->
            listOf(
                Variant("${theme.id}/${palette.id} light", palette.light, dark = false),
                Variant("${theme.id}/${palette.id} dark", palette.dark, dark = true),
            )
        }
    }

    @Test
    fun `a colour index shows the theme's categorical colour of that index`() {
        variants.forEach { variant ->
            val colors = variant.colors()
            val categorical = colors.categorical(GroupOrdering.COLOR_COUNT)
            (0 until GroupOrdering.COLOR_COUNT).forEach { index ->
                assertEquals("${variant.name} #$index", categorical[index], colors.groupColor(index))
            }
        }
    }

    @Test
    fun `the same index gives the same colour every time`() {
        variants.forEach { variant ->
            val first = variant.colors()
            val second = variant.colors()
            (0 until GroupOrdering.COLOR_COUNT).forEach { index ->
                assertEquals("${variant.name} #$index", first.groupColor(index), second.groupColor(index))
            }
        }
    }

    @Test
    fun `indices outside the group colours wrap around`() {
        variants.forEach { variant ->
            val colors = variant.colors()
            assertEquals(variant.name, colors.groupColor(0), colors.groupColor(GroupOrdering.COLOR_COUNT))
            assertEquals(variant.name, colors.groupColor(2), colors.groupColor(GroupOrdering.COLOR_COUNT * 3 + 2))
            assertEquals(variant.name, colors.groupColor(GroupOrdering.COLOR_COUNT - 1), colors.groupColor(-1))
        }
    }

    @Test
    fun `the group colours are opaque, all different and never the page or card colour`() {
        variants.forEach { variant ->
            val colors = variant.colors()
            val shown = (0 until GroupOrdering.COLOR_COUNT).map { colors.groupColor(it) }
            assertEquals(variant.name, GroupOrdering.COLOR_COUNT, shown.toSet().size)
            assertTrue(variant.name, shown.all { it.alpha == 1f })
            assertTrue(variant.name, shown.none { it == colors.surface || it == colors.background })
        }
    }
}
