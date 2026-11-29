package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupPaletteTest {

    private fun candidates(p: PaletteColors) = listOf(p.accent, p.success, p.warning, p.primary, p.glow, p.secondary, p.error, p.clockDigit)

    @Test
    fun `roles that look alike are taken once`() {
        val orange = 0xFFE5512DL
        val green = 0xFF1E8C45L
        val picked = GroupPalette.pick(listOf(orange, green, orange, 0xFFE6542FL), backgrounds = listOf(0xFFFFFFFFL), count = 2)
        assertEquals(listOf(orange, green), picked)
    }

    @Test
    fun `colours that vanish on the background are skipped`() {
        val picked = GroupPalette.pick(listOf(0xFFFEFEFEL, 0xFF151515L), backgrounds = listOf(0xFFFFFFFFL), count = 1)
        assertEquals(listOf(0xFF151515L), picked)
    }

    @Test
    fun `missing colours are tints of the picked ones`() {
        val picked = GroupPalette.pick(listOf(0xFF000000L), backgrounds = listOf(0xFFFFFFFFL), count = 3)
        // One round of tints per missing colour: 30 % and 65 % of the way to the background.
        assertEquals(listOf(0xFF000000L, 0xFF4D4D4DL, 0xFFA6A6A6L), picked)
    }

    @Test
    fun `every palette of every theme gives five visible, different colours`() {
        ThemeCatalog.themes.forEach { theme ->
            theme.palettes.forEach { palette ->
                listOf(false to palette.light, true to palette.dark).forEach { (dark, p) ->
                    val where = "${theme.id}/${palette.id} dark=$dark"
                    val backgrounds = listOf(p.surface, p.background)
                    val picked = GroupPalette.pick(candidates(p), backgrounds, GroupOrdering.COLOR_COUNT)
                    assertEquals(where, GroupOrdering.COLOR_COUNT, picked.size)
                    val closestPair = picked.flatMapIndexed { i, a -> picked.drop(i + 1).map { b -> GroupPalette.distance(a, b) } }.min()
                    assertTrue("$where: two group colours look the same ($closestPair)", closestPair >= MIN_PAIR_DISTANCE)
                    val closestToBackground = picked.minOf { colour -> backgrounds.minOf { GroupPalette.distance(it, colour) } }
                    assertTrue("$where: a group colour vanishes on the background ($closestToBackground)", closestToBackground >= MIN_BACKGROUND_DISTANCE)
                }
            }
        }
    }

    @Test
    fun `tints step away from the original colour round by round`() {
        assertEquals(0.5, GroupPalette.tintFraction(0, 1), 1e-9)
        assertEquals(0.3, GroupPalette.tintFraction(0, 2), 1e-9)
        assertEquals(0.65, GroupPalette.tintFraction(1, 2), 1e-9)
    }

    @Test
    fun `distance is symmetric and zero for equal colours`() {
        assertEquals(0.0, GroupPalette.distance(0xFF336699L, 0xFF336699L), 1e-9)
        assertEquals(GroupPalette.distance(0xFF000000L, 0xFFFFFFFFL), GroupPalette.distance(0xFFFFFFFFL, 0xFF000000L), 1e-9)
        // Alpha does not matter.
        assertEquals(0.0, GroupPalette.distance(0x80336699L, 0xFF336699L), 1e-9)
    }

    private companion object {
        /** Lower bounds with headroom below today's catalogue (closest pair 56, closest to a background 105). */
        const val MIN_PAIR_DISTANCE = 40.0
        const val MIN_BACKGROUND_DISTANCE = 50.0
    }
}
