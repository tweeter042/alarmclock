package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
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

/** SectionHeader keeps its title readable next to (or above) an action at any text size. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text measurement
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SectionHeaderTest {

    @get:Rule
    val compose = createComposeRule()

    private fun show(title: String, themeId: ThemeId = ThemeId.MINIMAL, action: (@Composable () -> Unit)?) {
        compose.setContent {
            AlarmClockTheme(AppearanceSettings(themeId = themeId), AccessibilitySettings(reduceMotion = true)) {
                SectionHeader(title, Modifier.width(379.dp), action = action)
            }
        }
    }

    private fun titleLayout(title: String): TextLayoutResult {
        val node = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.single()
    }

    private fun assertNotCut(title: String) {
        val layout = titleLayout(title)
        assertTrue("$title is cut", (0 until layout.lineCount).none { layout.isLineEllipsized(it) } && !layout.didOverflowHeight)
    }

    @Test
    fun shortTitleAndIconActionShareOneLine() {
        show("Devices") { AppIconButton(AppIcons.Refresh, "Refresh", onClick = {}) }
        assertEquals(1, titleLayout("Devices").lineCount)
        val title = compose.onNodeWithText("Devices").getBoundsInRoot()
        val action = compose.onNodeWithContentDescription("Refresh").getBoundsInRoot()
        assertTrue("action beside the title", action.left >= title.right && action.top < title.bottom)
    }

    @Test
    @Config(fontScale = 2.0f)
    fun longTitleWrapsBesideACompactActionAt200Percent() {
        val title = "Latest sleep session from Health Connect"
        show(title) { AppIconButton(AppIcons.Refresh, "Reload", onClick = {}) }
        assertNotCut(title)
        val lines = titleLayout(title).lineCount
        assertTrue("wraps onto two lines ($lines)", lines == 2)
        val titleBounds = compose.onNodeWithText(title).getBoundsInRoot()
        val action = compose.onNodeWithContentDescription("Reload").getBoundsInRoot()
        assertTrue("action beside the title", action.left >= titleBounds.right && action.top < titleBounds.bottom)
    }

    @Test
    @Config(fontScale = 2.0f)
    fun wideActionMovesBelowTheTitleAt200Percent() {
        val title = "Devices and scenes"
        show(title) { AppButton("Refresh lists", onClick = {}, variant = AppButtonVariant.Text, size = AppButtonSize.Small) }
        assertNotCut(title)
        val titleBounds = compose.onNodeWithText(title).getBoundsInRoot()
        val action = compose.onNodeWithText("Refresh lists").getBoundsInRoot()
        assertTrue("action below the title", action.top >= titleBounds.bottom)
    }

    @Test
    @Config(fontScale = 2.0f, qualifiers = "th-w411dp-h891dp-xxhdpi")
    fun thaiTitleIsNeverCut() {
        // Brutal: bold capitals and a rule under the title.
        val title = "การนอนหลับครั้งล่าสุดจาก Health Connect"
        show(title, ThemeId.BRUTAL) { AppIconButton(AppIcons.Refresh, "Reload", onClick = {}) }
        assertNotCut(title.uppercase())
    }

    @Test
    fun layoutDecision() {
        // Fits on one line beside the action.
        assertEquals(SectionHeaderLayout.ActionBeside, chooseSectionHeaderLayout(200, 40, 40, 120, 400, 20))
        // Two lines beside a compact action.
        assertEquals(SectionHeaderLayout.ActionBeside, chooseSectionHeaderLayout(500, 40, 80, 120, 400, 20))
        // Three lines beside the action: the action moves below.
        assertEquals(SectionHeaderLayout.ActionBelow, chooseSectionHeaderLayout(900, 40, 120, 120, 400, 20))
        // A wide action never squeezes a title that does not fit on one line.
        assertEquals(SectionHeaderLayout.ActionBelow, chooseSectionHeaderLayout(500, 40, 80, 200, 400, 20))
        // No room at all.
        assertEquals(SectionHeaderLayout.ActionBelow, chooseSectionHeaderLayout(100, 40, 40, 390, 400, 20))
    }
}
