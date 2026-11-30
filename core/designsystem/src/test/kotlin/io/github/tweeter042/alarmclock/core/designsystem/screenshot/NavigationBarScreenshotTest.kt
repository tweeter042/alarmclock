package io.github.tweeter042.alarmclock.core.designsystem.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.AppNavigationBar
import io.github.tweeter042.alarmclock.core.designsystem.component.AppNavigationItem
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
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

/**
 * The bottom bar with the app's tab labels on a 384 dp wide phone (the Galaxy S24 Ultra's default
 * width) at 100 %, 130 % and 200 % text, in English and Thai, in six design languages, each with
 * the second and the fourth tab selected (a selected label is bold). Every label stays whole with a
 * gap to its neighbours: one line at 100 %; with larger text the labels stop growing at 130 % and
 * wrap onto two tight lines between words (NavigationBarLabelsTest checks all 12 themes).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h1800dp-xxhdpi")
class NavigationBarScreenshotTest {

    private val english = listOf("Alarms", "World clock", "Timer", "Stopwatch", "Sleep")
    private val thai = listOf("การปลุก", "นาฬิกาโลก", "ตัวจับเวลา", "นาฬิกาจับเวลา", "การนอน")
    private val themes = listOf(ThemeId.MINIMAL, ThemeId.BRUTAL, ThemeId.NEON, ThemeId.PAPER, ThemeId.ANALOG, ThemeId.RETRO_LCD)

    @Test
    fun englishAt100Percent() = capture("nav_bar_en_100", english)

    @Test
    @Config(fontScale = 1.3f)
    fun englishAt130Percent() = capture("nav_bar_en_130", english)

    @Test
    @Config(fontScale = 2.0f)
    fun englishAt200Percent() = capture("nav_bar_en_200", english)

    @Test
    @Config(qualifiers = "+th")
    fun thaiAt100Percent() = capture("nav_bar_th_100", thai)

    @Test
    @Config(qualifiers = "+th", fontScale = 1.3f)
    fun thaiAt130Percent() = capture("nav_bar_th_130", thai)

    @Test
    @Config(qualifiers = "+th", fontScale = 2.0f)
    fun thaiAt200Percent() = capture("nav_bar_th_200", thai)

    private fun capture(name: String, labels: List<String>) {
        captureRoboImage("$OUT/$name.png") {
            Column { themes.forEach { ThemeBand(it, labels) } }
        }
    }

    @Composable
    private fun ThemeBand(themeId: ThemeId, labels: List<String>) {
        AlarmClockTheme(
            appearance = AppearanceSettings(themeId = themeId),
            accessibility = AccessibilitySettings(reduceMotion = true),
            forceDark = !ThemeCatalog.theme(themeId).supportsLight,
        ) {
            ThemedBackground(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        ThemeCatalog.theme(themeId).nameEn,
                        style = AppTheme.typography.labelMedium,
                        color = AppTheme.colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = AppTheme.spacing.screen),
                    )
                    Bar(labels, selected = 1)
                    Bar(labels, selected = 3)
                }
            }
        }
    }

    @Composable
    private fun Bar(labels: List<String>, selected: Int) {
        val icons = listOf(AppIcons.Alarm, AppIcons.WorldClock, AppIcons.Hourglass, AppIcons.Stopwatch, AppIcons.Bedtime)
        AppNavigationBar {
            labels.forEachIndexed { i, label ->
                AppNavigationItem(
                    selected = i == selected,
                    onClick = {},
                    icon = icons[i],
                    label = label,
                    badgeCount = if (i == 2) 3 else null,
                )
            }
        }
    }
}
