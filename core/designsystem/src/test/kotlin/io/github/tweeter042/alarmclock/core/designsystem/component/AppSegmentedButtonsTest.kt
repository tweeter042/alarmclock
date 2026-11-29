package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * AppSegmentedButtons picks its own layout: one row normally, two-line labels or stacked rows
 * when labels do not fit (200 % text, Thai), always showing every label in full.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text measurement
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AppSegmentedButtonsTest {

    @get:Rule
    val compose = createComposeRule()

    private val selections = mutableListOf<Int>()

    private fun show(options: List<String>, withIcons: Boolean = false) {
        compose.setContent {
            AlarmClockTheme(AppearanceSettings(themeId = ThemeId.MINIMAL), AccessibilitySettings(reduceMotion = true)) {
                var selected by remember { mutableStateOf(0) }
                Box(Modifier.padding(16.dp)) {
                    AppSegmentedButtons(
                        options = options,
                        selectedIndex = selected,
                        onSelect = {
                            selections += it
                            selected = it
                        },
                        icons = if (withIcons) listOf(AppIcons.Location, AppIcons.Search) else null,
                    )
                }
            }
        }
    }

    private fun top(label: String) = compose.onNodeWithText(label).getBoundsInRoot().top

    private fun bottom(label: String) = compose.onNodeWithText(label).getBoundsInRoot().bottom

    /**
     * The label's own text is not cut: no line ends in an ellipsis and no line is lost to the
     * height. (Labels wrap rather than clip, so a too-long label would show up as an ellipsis.)
     */
    private fun assertShownInFull(label: String) {
        val node = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val layout = results.single()
        assertFalse("$label loses lines", layout.didOverflowHeight)
        assertTrue("$label is ellipsized", (0 until layout.lineCount).none { layout.isLineEllipsized(it) })
    }

    @Test
    fun shortLabelsShareOneRow() {
        show(listOf("System", "Light", "Dark"))
        assertEquals(top("System"), top("Light"))
        assertEquals(top("Light"), top("Dark"))
        listOf("System", "Light", "Dark").forEach(::assertShownInFull)
    }

    @Test
    fun optionsAreARadioGroupThatReportsTheNewChoice() {
        show(listOf("System", "Light", "Dark"))
        compose.onNodeWithText("System").assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        compose.onNodeWithText("Dark").assertIsNotSelected().performClick()
        compose.onNodeWithText("Dark").assertIsSelected()
        compose.onNodeWithText("System").assertIsNotSelected()
        // Tapping the selected option again reports nothing.
        compose.onNodeWithText("Dark").performClick()
        assertEquals(listOf(2), selections)
    }

    @Test
    @Config(fontScale = 2.0f)
    fun longLabelsWrapOntoTwoLinesAt200Percent() {
        // Every word fits half the width, the whole label does not.
        show(listOf("Where I am", "A chosen place"), withIcons = true)
        assertEquals(top("Where I am"), top("A chosen place"))
        listOf("Where I am", "A chosen place").forEach(::assertShownInFull)
        // Both segments grow to the two-line label.
        assertEquals(bottom("Where I am"), bottom("A chosen place"))
    }

    @Test
    @Config(fontScale = 2.0f)
    fun wordsWiderThanTheirSegmentStackAt200Percent() {
        val options = listOf("Easy", "Medium", "Hard", "Expert")
        show(options)
        options.zipWithNext().forEach { (above, below) -> assertTrue("$below under $above", top(below) >= bottom(above)) }
        options.forEach(::assertShownInFull)
        compose.onNodeWithText("Hard").performClick()
        compose.onNodeWithText("Hard").assertIsSelected()
        assertEquals(listOf(2), selections)
    }

    @Test
    @Config(fontScale = 2.0f, qualifiers = "th-w411dp-h891dp-xxhdpi")
    fun thaiLabelsAreNeverCutAt200Percent() {
        val options = listOf("ง่าย", "ปานกลาง", "ยาก", "ยากมาก")
        show(options)
        options.forEach(::assertShownInFull)
    }
}
