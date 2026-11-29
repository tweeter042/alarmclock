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
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSegmentedButtons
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
 * Segmented controls at 200 % text with the app's real labels (dark mode, mission difficulty,
 * weather location, sleep calculator) in English and Thai: the controls keep one row, wrap their
 * labels or stack, and never cut a label. Six design languages with different selection styles.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], fontScale = 2.0f)
class SegmentedScreenshotTest {

    private class Labels(val darkMode: List<String>, val difficulty: List<String>, val weather: List<String>, val sleep: List<String>)

    private val english = Labels(
        darkMode = listOf("System", "Light", "Dark"),
        difficulty = listOf("Easy", "Medium", "Hard", "Expert"),
        weather = listOf("Where I am", "A chosen place"),
        sleep = listOf("Sleep now", "Wake up at…"),
    )

    private val thai = Labels(
        darkMode = listOf("ตามระบบ", "สว่าง", "มืด"),
        difficulty = listOf("ง่าย", "ปานกลาง", "ยาก", "ยากมาก"),
        weather = listOf("ตรงที่ฉันอยู่", "สถานที่ที่เลือก"),
        sleep = listOf("นอนตอนนี้", "ตื่นตอน…"),
    )

    private val groups = listOf(
        listOf(ThemeId.MINIMAL, ThemeId.BRUTAL, ThemeId.PAPER),
        listOf(ThemeId.TERMINAL, ThemeId.GLASS, ThemeId.PIXEL),
    )

    @Test
    @Config(qualifiers = "w411dp-h2400dp-xxhdpi")
    fun englishAt200Percent() {
        groups.forEachIndexed { i, themes -> capture("segmented_200_en_${i + 1}", themes, english) }
    }

    @Test
    @Config(qualifiers = "th-w411dp-h2400dp-xxhdpi")
    fun thaiAt200Percent() {
        groups.forEachIndexed { i, themes -> capture("segmented_200_th_${i + 1}", themes, thai) }
    }

    private fun capture(name: String, themes: List<ThemeId>, labels: Labels) {
        captureRoboImage("$OUT/$name.png") {
            Column { themes.forEach { ThemeBand(it, labels) } }
        }
    }

    @Composable
    private fun ThemeBand(themeId: ThemeId, labels: Labels) {
        AlarmClockTheme(
            appearance = AppearanceSettings(themeId = themeId),
            accessibility = AccessibilitySettings(reduceMotion = true),
            forceDark = !ThemeCatalog.theme(themeId).supportsLight,
        ) {
            ThemedBackground(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.screen, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(ThemeCatalog.theme(themeId).nameEn, style = AppTheme.typography.labelMedium, color = AppTheme.colors.onSurfaceVariant)
                    AppSegmentedButtons(labels.darkMode, selectedIndex = 0, onSelect = {})
                    AppSegmentedButtons(labels.difficulty, selectedIndex = 1, onSelect = {})
                    AppSegmentedButtons(labels.weather, selectedIndex = 1, onSelect = {}, icons = listOf(AppIcons.Location, AppIcons.Search))
                    AppSegmentedButtons(labels.sleep, selectedIndex = 0, onSelect = {}, icons = listOf(AppIcons.Bedtime, AppIcons.Alarm))
                }
            }
        }
    }
}
