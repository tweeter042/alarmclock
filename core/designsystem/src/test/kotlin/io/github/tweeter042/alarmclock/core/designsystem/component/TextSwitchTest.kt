package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.screenshot.OUT
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Terminal writes its switches as text ("ON" and "[OFF]", in Thai "เปิด" and "[ปิด]"). At 100 % and
 * 200 % text, in English and Thai, each state shows its whole label on one line, brackets and all,
 * and the switch is as wide in one state as in the other, so toggling it never moves the row it
 * sits in. text_switch_<language>_<size>.png shows both states and a settings row.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text measurement
@Config(sdk = [35], qualifiers = "w384dp-h640dp-xxhdpi")
class TextSwitchTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun englishAt100Percent() = check("en_100", on = "ON", off = "[OFF]", row = "Vibration")

    @Test
    @Config(fontScale = 2.0f)
    fun englishAt200Percent() = check("en_200", on = "ON", off = "[OFF]", row = "Vibration")

    @Test
    @Config(qualifiers = "+th")
    fun thaiAt100Percent() = check("th_100", on = "เปิด", off = "[ปิด]", row = "การสั่น")

    @Test
    @Config(qualifiers = "+th", fontScale = 2.0f)
    fun thaiAt200Percent() = check("th_200", on = "เปิด", off = "[ปิด]", row = "การสั่น")

    private fun check(name: String, on: String, off: String, row: String) {
        compose.setContent {
            AlarmClockTheme(
                appearance = AppearanceSettings(themeId = ThemeId.TERMINAL),
                accessibility = AccessibilitySettings(reduceMotion = true),
                forceDark = true,
            ) {
                ThemedBackground(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppSwitch(checked = true, onCheckedChange = {}, modifier = Modifier.testTag("on"))
                            AppSwitch(checked = false, onCheckedChange = {}, modifier = Modifier.testTag("off"))
                        }
                        SettingsSwitchRow(title = row, checked = false, onCheckedChange = {})
                        SettingsSwitchRow(title = row, checked = true, onCheckedChange = {})
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("$OUT/text_switch_$name.png")
        listOf("on" to on, "off" to off).forEach { (tag, label) ->
            val switch = compose.onNode(hasTestTag(tag)).fetchSemanticsNode().boundsInRoot
            val text = compose.onNode(hasAnyAncestor(hasTestTag(tag)) and hasText(label), useUnmergedTree = true).fetchSemanticsNode()
            val layout = layoutOf(text)
            assertEquals("$name \"$label\": lines", 1, layout.lineCount)
            assertEquals("$name \"$label\": first line ends at", label.length, layout.getLineEnd(0))
            // Laid out as wide as the whole label, inside the switch.
            val textWidth = layout.multiParagraph.intrinsics.maxIntrinsicWidth
            assertTrue("$name \"$label\": ${text.size.width}px for ${textWidth}px of text", text.size.width >= textWidth - 1f)
            assertTrue("$name \"$label\": ${text.boundsInRoot} outside $switch", text.boundsInRoot.left >= switch.left && text.boundsInRoot.right <= switch.right)
        }
        val widths = listOf("on", "off").map { compose.onNode(hasTestTag(it)).fetchSemanticsNode().size.width }
        assertEquals("$name: switch widths on and off", widths[0], widths[1])
    }

    private fun layoutOf(node: SemanticsNode): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.single()
    }
}
