package io.github.tweeter042.alarmclock.core.designsystem.icon

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.IconStyle
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** AppIcons pick the variant of the theme's icon style (sleep sounds and statistics included). */
@RunWith(AndroidJUnit4::class)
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
            assertEquals("$themeId", symbols.map { "${style.name}.$it" }, icons.map { it.name })
        }
        // Spot checks: Brutal is sharp, Minimal outlined, Glass rounded.
        assertEquals(IconStyle.Sharp, seen.getValue(ThemeId.BRUTAL).first)
        assertEquals(IconStyle.Outlined, seen.getValue(ThemeId.MINIMAL).first)
        assertEquals(IconStyle.Rounded, seen.getValue(ThemeId.GLASS).first)
    }
}
