package io.github.tweeter042.alarmclock.core.designsystem.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockDisplay
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSwitch
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime

/**
 * 12-hour clocks at 200 % text in all 12 themes, one sheet per size: the AM/PM label must read
 * in full and the digits must not be cut (see ClockLabelSizingTest). Each theme draws its own
 * face; the hero sheet is as tall as twelve ring-screen clocks.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], fontScale = 2.0f)
class ClockLargeTextScreenshotTest {

    @Test
    @Config(qualifiers = "w411dp-h2600dp-xxhdpi")
    fun heroAt200Percent() {
        captureRoboImage("$OUT/clock_large_text_hero.png") {
            Column {
                ThemeId.entries.forEach { themeId ->
                    ThemeCell(themeId) {
                        ClockDisplay(time = LocalTime.of(10, 8), use24h = false, size = ClockSize.Hero, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-xxhdpi")
    fun compactAt200Percent() {
        captureRoboImage("$OUT/clock_large_text_compact.png") {
            Column {
                ThemeId.entries.forEach { themeId ->
                    ThemeCell(themeId) {
                        // As in the alarm list: a card with the time and a switch.
                        AppCard(Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ClockDisplay(
                                    time = LocalTime.of(23, 59),
                                    use24h = false,
                                    size = ClockSize.Compact,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                AppSwitch(checked = true, onCheckedChange = {})
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One theme's band: its background, its name and [content] at the page margin. */
@Composable
private fun ThemeCell(themeId: ThemeId, content: @Composable () -> Unit) {
    AlarmClockTheme(
        appearance = AppearanceSettings(themeId = themeId),
        accessibility = AccessibilitySettings(reduceMotion = true),
        forceDark = !ThemeCatalog.theme(themeId).supportsLight,
    ) {
        ThemedBackground(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.screen, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(ThemeCatalog.theme(themeId).nameEn, style = AppTheme.typography.labelMedium, color = AppTheme.colors.onSurfaceVariant)
                content()
            }
        }
    }
}
