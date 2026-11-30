package io.github.tweeter042.alarmclock.core.designsystem.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFab
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSlider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSnackbar
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSwitch
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.DayOfWeekSelector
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
 * Thai in the components that draw tracked label styles: the text field's label, a list row's
 * overline, the snackbar's action, the slider's value, the day letters and the extended FAB, at
 * 100 % and 200 % text. Paper (0.12 em) and Analog (0.1 em) track their labels widely;
 * Thai must still come out unspaced (TextStyle.forText). Terminal is the theme that writes its
 * switches as text ("เปิด", "[ปิด]").
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w384dp-h1000dp-xxhdpi")
class ThaiLabelsScreenshotTest {

    private val themes = listOf(ThemeId.PAPER, ThemeId.ANALOG, ThemeId.TERMINAL)

    @Test
    fun at100Percent() = themes.forEach { capture(it, "100") }

    @Test
    @Config(fontScale = 2.0f, qualifiers = "th-w384dp-h1600dp-xxhdpi")
    fun at200Percent() = themes.forEach { capture(it, "200") }

    private fun capture(themeId: ThemeId, scale: String) {
        captureRoboImage("$OUT/thai_labels_${themeId.slug()}_$scale.png") {
            AlarmClockTheme(
                appearance = AppearanceSettings(themeId = themeId),
                accessibility = AccessibilitySettings(reduceMotion = true),
                forceDark = !ThemeCatalog.theme(themeId).supportsLight,
            ) {
                ThemedBackground(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.screen, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(ThemeCatalog.theme(themeId).nameEn, style = AppTheme.typography.labelMedium, color = AppTheme.colors.onSurfaceVariant)
                        AppTextField(
                            value = "ประชุมทีมตอนเช้า",
                            onValueChange = {},
                            label = "ชื่อการปลุก",
                            supportingText = "แสดงบนหน้าจอปลุก",
                        )
                        AppListItem(
                            overline = "ปลุกครั้งถัดไป",
                            headline = "พรุ่งนี้ 06:30",
                            supporting = "วันทำงาน",
                            leadingIcon = AppIcons.Alarm,
                        )
                        AppSlider(value = 0.4f, onValueChange = {}, label = "ระยะเลื่อนปลุก", valueLabel = { "10 นาที" })
                        DayOfWeekSelector(selectedDays = setOf(1, 2, 3, 4, 5), onSelectedDaysChange = {}, firstDayOfWeek = 7)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppSwitch(checked = true, onCheckedChange = {})
                            Spacer(Modifier.width(8.dp))
                            AppSwitch(checked = false, onCheckedChange = {})
                            Spacer(Modifier.weight(1f))
                            AppFab(AppIcons.Add, contentDescription = null, onClick = {}, text = "ตั้งปลุก")
                        }
                        AppSnackbar(FakeSnackbar("ลบการปลุกแล้ว", "เลิกทำ"))
                    }
                }
            }
        }
    }
}
