package io.github.tweeter042.alarmclock.core.designsystem.screenshot

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppHoverCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.HoverCardBox
import io.github.tweeter042.alarmclock.core.designsystem.component.HoverCardDefaults
import io.github.tweeter042.alarmclock.core.designsystem.component.HoverCardLine
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * [AppHoverCard] in all 12 themes (light and dark), the "+N more" line of a card that gets
 * less height than it needs, Thai at 200 % text, and a real [HoverCardBox] popup over a screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class HoverCardScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Sample content (test text only; the app's cards come from resources). */
    private class Texts(val title: String, val subtitle: String, val lines: List<String>)

    private val english = Texts(
        "6:30 AM",
        "Wake up",
        listOf(
            "Tomorrow at 6:30 AM · in 6 h 54 min",
            "Weekdays · skips public holidays",
            "Gentle bells · 70% · fades in over 1 min",
            "Vibration: Heartbeat",
            "Snooze 5 min, up to 3 times · Shorter each time",
            "Math · Medium · 3 problems",
            "Sunrise starts 20 min before · screen",
        ),
    )

    private val thai = Texts(
        "๐๖:๓๐",
        "ตื่นนอนไปทำงาน",
        listOf(
            "พรุ่งนี้ เวลา ๐๖:๓๐ · อีก ๖ ชม. ๕๔ นาที",
            "วันทำงาน · เว้นวันหยุดนักขัตฤกษ์",
            "ระฆังแผ่วเบา · ๗๐% · ค่อย ๆ ดังขึ้นใน ๑ นาที",
            "สั่นแบบจังหวะหัวใจ",
            "เลื่อนปลุกครั้งละ ๕ นาที สูงสุด ๓ ครั้ง · สั้นลงทุกครั้ง",
            "โจทย์เลข · ปานกลาง · ๓ ข้อ",
            "แสงรุ่งอรุณเริ่มก่อนปลุก ๒๐ นาที · หน้าจอ",
        ),
    )

    @Composable
    private fun SampleCard(texts: Texts, modifier: Modifier = Modifier, numerals: NumeralStyle = NumeralStyle.ARABIC) {
        val icons = listOf(AppIcons.AlarmOn, AppIcons.Repeat, AppIcons.Music, AppIcons.Vibration, AppIcons.Snooze, AppIcons.Math, AppIcons.Sunrise)
        AppHoverCard(
            title = texts.title,
            subtitle = texts.subtitle,
            lines = texts.lines.mapIndexed { i, text -> HoverCardLine(text, icons[i], emphasized = i == 0) },
            modifier = modifier,
            numerals = numerals,
        )
    }

    @Composable
    private fun Band(themeId: ThemeId, dark: Boolean, content: @Composable () -> Unit) {
        AlarmClockTheme(
            appearance = AppearanceSettings(themeId = themeId),
            accessibility = AccessibilitySettings(reduceMotion = true),
            forceDark = dark || !ThemeCatalog.theme(themeId).supportsLight,
        ) {
            ThemedBackground(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.screen, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(ThemeCatalog.theme(themeId).nameEn, style = AppTheme.typography.labelMedium, color = AppTheme.colors.onSurfaceVariant)
                    // Room for the theme's shadow or glow around the card.
                    Box(Modifier.padding(start = 6.dp, end = 24.dp, bottom = 22.dp)) { content() }
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h2700dp-xxhdpi")
    fun allThemes() {
        listOf(false, true).forEach { dark ->
            ThemeId.entries.chunked(6).forEachIndexed { i, themes ->
                val mode = if (dark) "dark" else "light"
                captureRoboImage("$OUT/hover_card_${mode}_${i + 1}.png") {
                    Column { themes.forEach { Band(it, dark) { SampleCard(english) } } }
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h900dp-xxhdpi")
    fun overflowSumsUpTheRest() {
        captureRoboImage("$OUT/hover_card_overflow.png") {
            Column {
                listOf(ThemeId.MINIMAL, ThemeId.BRUTAL).forEach { themeId ->
                    Band(themeId, dark = false) {
                        // Less height than the seven lines need: the rest becomes "+N more".
                        Box(Modifier.heightIn(max = 230.dp)) { SampleCard(english) }
                    }
                }
                Band(ThemeId.TERMINAL, dark = true) { Box(Modifier.heightIn(max = 200.dp)) { SampleCard(english) } }
            }
        }
    }

    @Test
    @Config(qualifiers = "th-w411dp-h3000dp-xxhdpi", fontScale = 2.0f)
    fun thaiAt200Percent() {
        captureRoboImage("$OUT/hover_card_200_th.png") {
            Column {
                listOf(ThemeId.MINIMAL to false, ThemeId.BRUTAL to false, ThemeId.NEON to true).forEach { (themeId, dark) ->
                    Band(themeId, dark) { SampleCard(thai, numerals = NumeralStyle.THAI) }
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun popupMinimal() = capturePopup(ThemeId.MINIMAL, dark = false)

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun popupBrutal() = capturePopup(ThemeId.BRUTAL, dark = false)

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun popupNeon() = capturePopup(ThemeId.NEON, dark = true)

    private fun capturePopup(themeId: ThemeId, dark: Boolean) {
        compose.setContent {
            AlarmClockTheme(AppearanceSettings(themeId = themeId), AccessibilitySettings(reduceMotion = true), forceDark = dark) {
                AppScaffold(title = "Alarms", subtitle = "Next alarm in 6 h 54 min · Mon 06:30") { padding ->
                    LazyColumn(
                        contentPadding = padding,
                        modifier = Modifier.fillMaxSize().padding(horizontal = AppTheme.spacing.screen),
                    ) {
                        items((1..6).toList()) { i ->
                            HoverCardBox(
                                card = { SampleCard(english) },
                                modifier = Modifier.padding(vertical = 6.dp).testTag("row$i"),
                            ) {
                                AppCard(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                                    Text("0$i:30", style = AppTheme.typography.headlineMedium)
                                    Text("Weekdays", style = AppTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("row4").performMouseInput {
            enter(center)
            moveBy(Offset(10f, 0f))
        }
        compose.mainClock.advanceTimeBy(HoverCardDefaults.DelayMillis + 200)
        compose.waitForIdle()
        captureScreenRoboImage("$OUT/hover_card_popup_${themeId.name.lowercase(Locale.ROOT)}.png")
        compose.onNodeWithTag("row4").performMouseInput { exit() }
        compose.waitForIdle()
    }
}
