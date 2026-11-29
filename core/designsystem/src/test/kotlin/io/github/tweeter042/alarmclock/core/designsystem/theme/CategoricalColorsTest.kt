package io.github.tweeter042.alarmclock.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** AppColors.categorical: distinct, visible, theme-derived category colours in every theme. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CategoricalColorsTest {

    private val fonts = ResolvedFonts(FontFamily.Default, FontFamily.Default, FontFamily.Default)

    /** Every theme × palette × light/dark × high contrast. */
    private val allColors: List<Pair<String, AppColors>> by lazy {
        ThemeCatalog.themes.flatMap { theme ->
            theme.palettes.flatMap { palette ->
                listOf(false, true).flatMap { dark ->
                    listOf(false, true).map { hc ->
                        "${theme.id}/${palette.id} dark=$dark hc=$hc" to buildThemeTokens(
                            theme.id, palette.id, if (dark) palette.dark else palette.light, dark, false, fonts,
                            AccessibilitySettings(highContrast = hc),
                        ).colors
                    }
                }
            }
        }
    }

    private fun closestPair(colors: List<Color>): Float =
        colors.flatMapIndexed { i, a -> colors.drop(i + 1).map { b -> ColorDifference.deltaE2000(a, b) } }.min()

    @Test
    fun firstFiveAreDistinctAndVisibleInEveryTheme() {
        val closest = allColors.map { (where, c) ->
            val five = c.categorical(5)
            assertEquals(where, 5, five.size)
            assertTrue("$where: translucent colour", five.all { it.alpha == 1f })
            val pair = closestPair(five)
            assertTrue("$where: two of the first five look alike (ΔE $pair)", pair >= MIN_PAIR)
            five.forEach { colour ->
                listOf(c.surface, c.background).forEach { behind ->
                    val d = ColorDifference.deltaE2000(colour, behind)
                    assertTrue("$where: $colour vanishes on $behind (ΔE $d)", d >= CategoricalPalette.VISIBLE)
                }
            }
            pair
        }
        // Only palettes with very few hues (Game Boy greens, amber terminals) fall below "clearly
        // different"; everything else keeps the first five at least 19 apart.
        val clearlyDifferent = closest.count { it >= 19f }
        assertTrue("$clearlyDifferent of ${closest.size}", clearlyDifferent >= closest.size * 0.9)
    }

    @Test
    fun moreColoursKeepTheFirstOnes() {
        allColors.forEach { (where, c) ->
            val twelve = c.categorical(12)
            assertEquals(where, 12, twelve.size)
            for (n in 1..11) assertEquals("$where n=$n", twelve.take(n), c.categorical(n))
        }
    }

    @Test
    fun beyondTwelveTheColoursRepeat() {
        allColors.forEach { (where, c) ->
            val many = c.categorical(30)
            assertEquals(where, 30, many.size)
            assertEquals(where, c.categorical(12), many.take(12))
            assertTrue(where, many.drop(12).all { it in many.take(12) })
        }
    }

    @Test
    fun indexWrapsAround() {
        val c = allColors.first().second
        val five = c.categorical(5)
        assertEquals(five[0], c.categorical(0, 5))
        assertEquals(five[4], c.categorical(4, 5))
        assertEquals(five[0], c.categorical(5, 5))
        assertEquals(five[4], c.categorical(-1, 5))
        assertTrue(c.categorical(0).isEmpty())
    }

    @Test
    fun themeRolesComeFirstAndLookAlikesAreSkipped() {
        val orange = Color(0xFFE5512D)
        val green = Color(0xFF1E8C45)
        val blue = Color(0xFF2F6BD8)
        val picked = CategoricalPalette.pick(
            roles = listOf(orange, green, Color(0xFFE6542F), blue),
            backgrounds = listOf(Color.White),
            ink = Color.Black,
            count = 3,
        )
        assertEquals(listOf(orange, green, blue), picked)
    }

    @Test
    fun rolesThatVanishOnTheBackgroundAreSkipped() {
        val picked = CategoricalPalette.pick(listOf(Color(0xFFFEFEFE), Color(0xFF151515)), listOf(Color.White), Color.Black, 1)
        assertEquals(listOf(Color(0xFF151515)), picked)
    }

    @Test
    fun aOneColourThemeIsCompletedWithItsOwnShadesAndTints() {
        val phosphor = Color(0xFF46F27A)
        val five = CategoricalPalette.pick(listOf(phosphor, phosphor, phosphor), listOf(Color(0xFF030B05)), phosphor, 5)
        assertEquals(phosphor, five.first())
        assertEquals(5, five.toSet().size)
        assertTrue(closestPair(five) >= CategoricalPalette.FALLBACK_FLOOR)
    }

    @Test
    fun deltaE2000MatchesPublishedValues() {
        // Sharma, Wu & Dalal (2005) test data.
        fun d(l1: Double, a1: Double, b1: Double, l2: Double, a2: Double, b2: Double) =
            ColorDifference.deltaE2000(ColorDifference.Lab(l1, a1, b1), ColorDifference.Lab(l2, a2, b2))
        assertEquals(2.0425, d(50.0, 2.6772, -79.7751, 50.0, 0.0, -82.7485), 1e-4)
        assertEquals(2.3669, d(50.0, -1.0, 2.0, 50.0, 0.0, 0.0), 1e-4)
        assertEquals(27.1492, d(50.0, 2.5, 0.0, 73.0, 25.0, -18.0), 1e-4)
        assertEquals(1.0000, d(50.0, 2.5, 0.0, 50.0, 3.2592, 0.3350), 1e-4)
        assertEquals(22.8977, d(50.0, 2.5, 0.0, 61.0, -5.0, 29.0), 1e-4)
        assertEquals(0.0, d(60.0, 10.0, -5.0, 60.0, 10.0, -5.0), 1e-9)
        val white = ColorDifference.lab(Color.White)
        assertEquals(100.0, white.l, 1e-3)
        assertEquals(0.0, white.a, 1e-2)
        assertEquals(0.0, white.b, 1e-2)
        assertEquals(0.0, ColorDifference.lab(Color.Black).l, 1e-6)
    }

    private companion object {
        /** Headroom below the closest pair in today's catalogue (Game Boy, 13.2). */
        const val MIN_PAIR = 12f
    }
}
