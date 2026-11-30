package io.github.tweeter042.alarmclock.feature.settings.screenshot

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.CustomPalettes
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.appearance.AppearanceActions
import io.github.tweeter042.alarmclock.feature.settings.appearance.AppearanceScreen
import io.github.tweeter042.alarmclock.feature.settings.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.settings.testing.TestTime
import io.github.tweeter042.alarmclock.feature.settings.testing.sampleSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.TimeZone

/**
 * With a user palette selected, Appearance shows "Edit palette" and "Create palette" side by side.
 * At large text (and Brutal's capitals) they do not fit one line on a narrow phone: they wrap
 * rather than cut a label short ("CREATE P…"). Checked at 384 dp wide.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xxhdpi")
class PaletteButtonsLargeTextTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    /** [themeId] with a user palette of its own selected, the app's text size at [appScale]. */
    private fun settings(themeId: ThemeId, appScale: Float = 1f): AppSettings {
        val mine = CustomPalettes.startFrom(themeId, null, "Night red")
        return sampleSettings(themeId).let {
            it.copy(appearance = it.appearance.copy(customPalettes = listOf(mine), paletteByTheme = mapOf(themeId to mine.id), fontScale = appScale))
        }
    }

    private fun showPaletteButtons(settings: AppSettings) {
        compose.setContent { ScreenshotHost(settings, dark = false) { AppearanceScreen(ScreenshotStates.appearance(settings), AppearanceActions()) } }
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).performScrollToNode(hasText("Create palette", ignoreCase = true))
        compose.waitForIdle()
    }

    /** The label as laid out: the whole text on its line, not ellipsized and not wider than its button. */
    private fun assertWhole(label: String) {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, ignoreCase = true, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.last()
        assertEquals(label.lowercase(Locale.ROOT), layout.layoutInput.text.text.lowercase(Locale.ROOT))
        assertFalse("$label is ellipsized", layout.isLineEllipsized(0))
        assertFalse("$label is wider than its button", layout.didOverflowWidth)
    }

    private fun check(name: String) {
        compose.onRoot().captureRoboImage("$OUT/settings_palette_buttons_$name.png")
        assertWhole("Edit palette")
        assertWhole("Create palette")
    }

    @Test
    @Config(fontScale = 1.3f)
    fun brutalAt130Percent() {
        showPaletteButtons(settings(ThemeId.BRUTAL))
        check("brutal_130")
    }

    @Test
    @Config(fontScale = 2.0f)
    fun brutalAt200Percent() {
        showPaletteButtons(settings(ThemeId.BRUTAL))
        check("brutal_200")
    }

    /** The app's largest text size on top of a large phone setting: 196 %, near the 200 % the app supports in total. */
    @Test
    @Config(fontScale = 1.4f)
    fun brutalWithTheAppsLargestTextOnALargeSystemFont() {
        showPaletteButtons(settings(ThemeId.BRUTAL, appScale = 1.4f))
        check("brutal_140_app_140")
    }

    @Test
    @Config(fontScale = 2.0f)
    fun minimalAt200Percent() {
        showPaletteButtons(settings(ThemeId.MINIMAL))
        check("minimal_200")
    }
}
