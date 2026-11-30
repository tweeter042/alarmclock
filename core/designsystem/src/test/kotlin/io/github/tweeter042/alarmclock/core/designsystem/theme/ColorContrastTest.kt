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

/** [ColorContrast.ensure] and the high-contrast colours built on it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ColorContrastTest {

    @Test
    fun aMidToneBackgroundGetsDarkerTextNotWhite() {
        // The Game Boy palette's surface: black reaches 8:1 on it, white only 2.6:1.
        val surface = Color(0xFF8BAC0F)
        val ink = Color(0xFF0F380F)
        val ensured = ColorContrast.ensure(ink, surface, 7f)
        assertTrue("${ColorContrast.ratio(ensured, surface)}:1", ColorContrast.ratio(ensured, surface) >= 7f)
    }

    @Test
    fun theDirectionFollowsTheBackground() {
        val grey = Color(0xFF777777)
        assertTrue(ColorContrast.ratio(ColorContrast.ensure(grey, Color.White), Color.White) >= 4.5f)
        assertTrue(ColorContrast.ratio(ColorContrast.ensure(grey, Color.Black), Color.Black) >= 4.5f)
        assertEquals("already enough: unchanged", Color.Black, ColorContrast.ensure(Color.Black, Color.White))
    }

    @Test
    fun anUnreachableRatioNeverEndsWorseThanItStarted() {
        // 21:1 cannot be reached on mid grey; the result is at least as good as what came in.
        val background = Color(0xFF808080)
        listOf(Color(0xFF101010), Color(0xFFEEEEEE), Color(0xFF7A7A7A)).forEach { preferred ->
            val ensured = ColorContrast.ensure(preferred, background, 21f)
            assertTrue("$preferred", ColorContrast.ratio(ensured, background) >= ColorContrast.ratio(preferred, background))
        }
    }

    @Test
    fun highContrastNeverLowersTheContrastOfText() {
        val fonts = ResolvedFonts(FontFamily.Default, FontFamily.Default, FontFamily.Default)
        for (theme in ThemeCatalog.themes) for (palette in theme.palettes) for (dark in listOf(false, true)) {
            val colors = if (dark) palette.dark else palette.light
            val plain = buildThemeTokens(theme.id, palette.id, colors, dark, false, fonts, AccessibilitySettings()).colors
            val high = buildThemeTokens(theme.id, palette.id, colors, dark, false, fonts, AccessibilitySettings(highContrast = true)).colors
            val where = "${theme.id}/${palette.id} dark=$dark"
            listOf(
                "onSurface" to Triple(plain.onSurface, high.onSurface, high.surface),
                "onBackground" to Triple(plain.onBackground, high.onBackground, high.background),
                "onSurfaceVariant" to Triple(plain.onSurfaceVariant, high.onSurfaceVariant, high.surfaceVariant),
            ).forEach { (role, triple) ->
                val (before, after, behind) = triple
                assertTrue(
                    "$where $role: ${ColorContrast.ratio(after, behind)}:1 < ${ColorContrast.ratio(before, behind)}:1",
                    ColorContrast.ratio(after, behind) >= ColorContrast.ratio(before, behind) - 0.01f,
                )
            }
        }
    }
}
