package io.github.tweeter042.alarmclock.feature.settings.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSheetSurface
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.PaletteRules
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.theme.CustomPalette
import io.github.tweeter042.alarmclock.core.model.theme.CustomPalettes
import io.github.tweeter042.alarmclock.core.model.theme.PaletteKey
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.theme.with
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.appearance.ColorPickerContent
import io.github.tweeter042.alarmclock.feature.settings.appearance.PaletteEditorScreen
import io.github.tweeter042.alarmclock.feature.settings.appearance.PaletteEditorState
import io.github.tweeter042.alarmclock.feature.settings.appearance.suggestionsFor
import io.github.tweeter042.alarmclock.feature.settings.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.settings.testing.TestTime
import io.github.tweeter042.alarmclock.feature.settings.testing.sampleSettings
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** The palette editor (SPEC §12: users make their own palettes) and its colour picker. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PaletteEditorScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    private fun state(palette: CustomPalette, original: CustomPalette? = null): PaletteEditorState {
        val spec = CustomPalettes.spec(palette)
        val light = if (ThemeCatalog.theme(palette.themeId).supportsLight) PaletteRules.problems(palette.themeId, spec.light, false) else emptyList()
        return PaletteEditorState(true, palette, original, light, PaletteRules.problems(palette.themeId, spec.dark, true))
    }

    private fun show(themeId: ThemeId, dark: Boolean, language: AppLanguage = AppLanguage.ENGLISH, content: @Composable () -> Unit) {
        val settings = sampleSettings(themeId).let { it.copy(region = it.region.copy(language = language)) }
        compose.setContent { ScreenshotHost(settings, dark) { content() } }
        compose.waitForIdle()
    }

    @Composable
    private fun editor(state: PaletteEditorState) {
        PaletteEditorScreen(state, onBack = {}, onName = {}, onColor = { _, _, _ -> }, onSave = {}, onDelete = {})
    }

    private fun capture(name: String) = compose.onRoot().captureRoboImage("$OUT/settings_palette_$name.png")

    private val orange = CustomPalettes.startFrom(ThemeId.BRUTAL, null, "Orange crush").let {
        it.copy(light = it.light.copy(background = 0xFFFFF1E0, primary = 0xFFFF6A00, accent = 0xFF0050B5))
    }

    @Test
    fun brutalNewPalette() {
        show(ThemeId.BRUTAL, dark = false) { editor(state(orange)) }
        capture("brutal_new")
        compose.onNodeWithTag(SettingsTestTags.PALETTE_EDITOR).performTouchInput { swipeUp() }
        compose.onNodeWithTag(SettingsTestTags.PALETTE_EDITOR).performScrollToIndex(4)
        capture("brutal_new_bottom")
    }

    @Test
    fun unreadableColoursAreExplained() {
        val grey = orange.copy(light = orange.light.copy(text = 0xFFF0E0CC), dark = orange.dark.with(PaletteKey.PRIMARY, orange.dark.background))
        show(ThemeId.MINIMAL, dark = false) { editor(state(grey, original = orange)) }
        // A real swipe collapses the large title first (scrolling alone would leave it expanded).
        compose.onNodeWithTag(SettingsTestTags.PALETTE_EDITOR).performTouchInput { swipeUp() }
        compose.onNodeWithTag(SettingsTestTags.PALETTE_EDITOR).performScrollToIndex(4)
        capture("problems")
    }

    @Test
    fun terminalHasOneSetOfColours() {
        val amber = CustomPalettes.startFrom(ThemeId.TERMINAL, "amber", "Amber night")
        show(ThemeId.TERMINAL, dark = true) { editor(state(amber, original = amber)) }
        capture("terminal_edit")
    }

    @Test
    fun thai() {
        RuntimeEnvironment.setQualifiers("+th")
        val sakura = CustomPalettes.startFrom(ThemeId.PAPER, null, "ซากุระ")
        show(ThemeId.PAPER, dark = false, language = AppLanguage.THAI) { editor(state(sakura)) }
        capture("th")
    }

    @Test
    fun colourPicker() {
        show(ThemeId.BRUTAL, dark = false) {
            ThemedBackground(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(AppTheme.colors.scrim), contentAlignment = Alignment.BottomCenter) {
                    AppSheetSurface(title = "Main colour") {
                        ColorPickerContent(0xFFFF6A00, suggestionsFor(ThemeId.BRUTAL, dark = false, key = PaletteKey.PRIMARY), onPick = {}, onDone = {})
                    }
                }
            }
        }
        capture("picker")
    }
}
