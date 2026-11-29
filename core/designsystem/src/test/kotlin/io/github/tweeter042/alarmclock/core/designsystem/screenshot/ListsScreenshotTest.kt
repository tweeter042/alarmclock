package io.github.tweeter042.alarmclock.core.designsystem.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIconTone
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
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
 * List building blocks across themes: regular and destructive (LeadingIconTone.Danger) rows in
 * all 12 themes, and section headers with long titles and actions at 200 % text in English and
 * Thai.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ListsScreenshotTest {

    @Test
    @Config(qualifiers = "w411dp-h1800dp-xxhdpi")
    fun leadingIconTones() {
        ThemeId.entries.chunked(6).forEachIndexed { i, themes ->
            captureRoboImage("$OUT/lists_icon_tones_${i + 1}.png") {
                Column {
                    themes.forEach { themeId ->
                        Band(themeId) {
                            AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                                AppListItem(headline = "Backup", supporting = "Last backup yesterday", leadingIcon = AppIcons.Backup, onClick = {})
                                AppListItem(
                                    headline = "Delete all alarms",
                                    supporting = "This can't be undone",
                                    leadingIcon = AppIcons.Delete,
                                    leadingIconTone = LeadingIconTone.Danger,
                                    onClick = {},
                                )
                                AppListItem(
                                    headline = "Reset settings",
                                    leading = { LeadingIcon(AppIcons.Restart, enabled = false, tone = LeadingIconTone.Danger) },
                                    enabled = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h2600dp-xxhdpi", fontScale = 2.0f)
    fun sectionHeadersAt200Percent() {
        captureHeaders("lists_headers_200_en", Headers("Latest sleep session from Health Connect", "Devices and scenes", "Refresh lists", "Alarms that ring on public holidays"))
    }

    @Test
    @Config(qualifiers = "th-w411dp-h2600dp-xxhdpi", fontScale = 2.0f)
    fun thaiSectionHeadersAt200Percent() {
        captureHeaders("lists_headers_200_th", Headers("การนอนหลับครั้งล่าสุดจาก Health Connect", "อุปกรณ์และฉาก", "รีเฟรชรายการ", "การปลุกที่ดังในวันหยุดนักขัตฤกษ์"))
    }

    private class Headers(val withIcon: String, val withButton: String, val button: String, val alone: String)

    private fun captureHeaders(name: String, h: Headers) {
        captureRoboImage("$OUT/$name.png") {
            Column {
                listOf(ThemeId.MINIMAL, ThemeId.BRUTAL, ThemeId.PAPER, ThemeId.TERMINAL).forEach { themeId ->
                    Band(themeId) {
                        SectionHeader(h.withIcon, action = { AppIconButton(AppIcons.Refresh, "Reload", onClick = {}) })
                        SectionHeader(h.withButton, action = {
                            AppButton(h.button, onClick = {}, variant = AppButtonVariant.Text, size = AppButtonSize.Small)
                        })
                        SectionHeader(h.alone)
                    }
                }
            }
        }
    }

    @Composable
    private fun Band(themeId: ThemeId, content: @Composable () -> Unit) {
        AlarmClockTheme(
            appearance = AppearanceSettings(themeId = themeId),
            accessibility = AccessibilitySettings(reduceMotion = true),
            forceDark = !ThemeCatalog.theme(themeId).supportsLight,
        ) {
            ThemedBackground(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.screen, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(ThemeCatalog.theme(themeId).nameEn, style = AppTheme.typography.labelMedium, color = AppTheme.colors.onSurfaceVariant)
                    content()
                }
            }
        }
    }
}
