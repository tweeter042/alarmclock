package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * AppBottomSheet draws its body with AppSheetSurface and keeps Material's drag-handle
 * behaviour: TalkBack can close the sheet from the handle, which then reports the dismissal.
 * Robolectric does not route touches into dialog windows reliably, so actions go through
 * semantics.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppBottomSheetTest {

    @get:Rule
    val compose = createComposeRule()

    private fun themed(themeId: ThemeId = ThemeId.MINIMAL, content: @Composable () -> Unit) {
        compose.setContent {
            AlarmClockTheme(AppearanceSettings(themeId = themeId), AccessibilitySettings(reduceMotion = true), content = content)
        }
    }

    @Test
    fun sheetShowsTitleAsHeadingAndContent() {
        themed {
            AppBottomSheet(onDismissRequest = {}, title = "Alarm sound") { Text("Sunrise chime") }
        }
        compose.onNodeWithText("Alarm sound").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("Sunrise chime").assertExists()
    }

    @Test
    fun dragHandleClosesTheSheetForTalkBack() {
        var dismissals = 0
        themed {
            var open by remember { mutableStateOf(true) }
            if (open) {
                AppBottomSheet(
                    onDismissRequest = {
                        dismissals++
                        open = false
                    },
                    title = "Alarm sound",
                ) { Text("Sunrise chime") }
            }
        }
        val handle = compose.onNodeWithContentDescription("Drag handle")
        // Fully open without a half-open stop: close, but neither expand nor collapse.
        handle.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss))
        handle.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Expand))
        handle.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Collapse))
        handle.performSemanticsAction(SemanticsActions.Dismiss)
        compose.waitForIdle()
        assertEquals(1, dismissals)
        compose.onNodeWithText("Sunrise chime").assertDoesNotExist()
    }

    @Test
    fun surfaceAloneShowsTheSameBodyWithoutSheetActions() {
        compose.setContent {
            Column {
                for (themeId in listOf(ThemeId.BRUTAL, ThemeId.TERMINAL)) {
                    AlarmClockTheme(AppearanceSettings(themeId = themeId), AccessibilitySettings(reduceMotion = true)) {
                        AppSheetSurface(title = "Sound ${themeId.name}") { Text("Chime ${themeId.name}") }
                    }
                }
            }
        }
        compose.onNodeWithText("Sound BRUTAL").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        // Terminal prints titles as a prompt.
        compose.onNodeWithText("> Sound TERMINAL").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("Chime BRUTAL").assertExists()
        compose.onNodeWithText("Chime TERMINAL").assertExists()
        compose.onAllNodesWithContentDescription("Drag handle").assertCountEquals(2)
            .assertAll(SemanticsMatcher.keyNotDefined(SemanticsActions.Dismiss))
    }
}
