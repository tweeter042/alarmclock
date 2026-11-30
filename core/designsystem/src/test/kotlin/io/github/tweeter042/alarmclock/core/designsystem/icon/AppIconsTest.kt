package io.github.tweeter042.alarmclock.core.designsystem.icon

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.sharp.Add
import androidx.compose.material.icons.sharp.Alarm
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.IconStyle
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** AppIcons pick the variant of the theme's icon style (sleep sounds and statistics included). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // pixel art is measured on a real raster
@Config(sdk = [35])
class AppIconsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun sleepIconsFollowTheThemeIconStyle() {
        val seen = mutableMapOf<ThemeId, Pair<IconStyle, List<ImageVector>>>()
        compose.setContent {
            ThemeId.entries.forEach { themeId ->
                AlarmClockTheme(AppearanceSettings(themeId = themeId)) {
                    seen[themeId] = AppTheme.iconStyle to listOf(
                        AppIcons.BarChart, AppIcons.Grain, AppIcons.BlurOn, AppIcons.GraphicEq,
                        AppIcons.Waves, AppIcons.Air, AppIcons.Fireplace, AppIcons.Forest,
                    )
                }
            }
        }
        compose.waitForIdle()
        assertEquals(ThemeId.entries.toSet(), seen.keys)
        val symbols = listOf("BarChart", "Grain", "BlurOn", "GraphicEq", "Waves", "Air", "Fireplace", "Forest")
        seen.forEach { (themeId, value) ->
            val (style, icons) = value
            // Pixel draws its (sharp) symbols as pixel art.
            val prefix = if (themeId == ThemeId.PIXEL) "Pixel." else ""
            assertEquals("$themeId", symbols.map { "$prefix${style.name}.$it" }, icons.map { it.name })
        }
        // Spot checks: Brutal is sharp, Minimal outlined, Glass rounded.
        assertEquals(IconStyle.Sharp, seen.getValue(ThemeId.BRUTAL).first)
        assertEquals(IconStyle.Outlined, seen.getValue(ThemeId.MINIMAL).first)
        assertEquals(IconStyle.Rounded, seen.getValue(ThemeId.GLASS).first)
    }

    @Test
    fun thePixelThemeDrawsItsIconsAsPixelArt() {
        val seen = mutableMapOf<ThemeId, List<ImageVector>>()
        compose.setContent {
            listOf(ThemeId.PIXEL, ThemeId.BRUTAL).forEach { themeId ->
                AlarmClockTheme(AppearanceSettings(themeId = themeId)) {
                    seen[themeId] = listOf(AppIcons.Alarm, AppIcons.Add, AppIcons.Settings, AppIcons.Backspace, AppIcons.themed(Icons.Sharp.Alarm))
                }
            }
        }
        compose.waitForIdle()
        val pixel = seen.getValue(ThemeId.PIXEL)
        assertEquals(
            listOf("Pixel.Sharp.Alarm", "Pixel.Sharp.Add", "Pixel.Sharp.Settings", "Pixel.AutoMirrored.Sharp.Backspace", "Pixel.Sharp.Alarm"),
            pixel.map { it.name },
        )
        pixel.forEach { icon ->
            assertEquals(PixelArtIcons.GRID.toFloat(), icon.viewportWidth)
            assertEquals(24.dp, icon.defaultWidth)
        }
        assertTrue("the backspace still mirrors in right-to-left layouts", pixel[3].autoMirror)
        assertSame("cached", pixel[0], pixel[4])
        // Brutal keeps the smooth sharp symbols.
        assertEquals(listOf("Sharp.Alarm", "Sharp.Add", "Sharp.Settings", "AutoMirrored.Sharp.Backspace", "Sharp.Alarm"), seen.getValue(ThemeId.BRUTAL).map { it.name })
    }

    @Test
    fun aPlusBecomesACrossOfWholeCells() {
        // Sharp.Add: two bars 2 units wide from 5 to 19 on the 24-unit grid; a cell is 1.5 units.
        val cells = PixelArtIcons.cells(Icons.Sharp.Add)
        val bar = 7..8 // [10.5, 13.5] holds the bar [11, 13]: two thirds of each cell
        // [6, 18] is covered whole; the cells at the ends ([4.5, 6], [18, 19.5]) only by two thirds
        // along and across the bar: 4/9 of the cell, below the threshold.
        val ends = 4..11
        for (y in 0 until PixelArtIcons.GRID) {
            for (x in 0 until PixelArtIcons.GRID) {
                val expected = (y in bar && x in ends) || (x in bar && y in ends)
                assertEquals("cell ($x, $y)", expected, cells[y][x])
            }
        }
        assertFalse(cells[0][0])
    }
}
