package io.github.tweeter042.alarmclock.feature.alarms.screenshot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.alarms.edit.AlarmEditorScreen
import io.github.tweeter042.alarmclock.feature.alarms.edit.EditorCallbacks
import io.github.tweeter042.alarmclock.feature.alarms.edit.TimeSection
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmListActions
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmListScreen
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsTestTags
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection
import io.github.tweeter042.alarmclock.feature.alarms.testing.SampleData
import io.github.tweeter042.alarmclock.feature.alarms.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.alarms.testing.TestTime
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** The list and the editor with the system font at 200 % (the largest Android offers), English and Thai. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2.0f)
class AlarmsLargeFontScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val settings = SampleData.settings(ThemeId.MINIMAL, use24h = false)

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    private fun list(name: String) {
        compose.setContent {
            ScreenshotHost(settings, dark = false) {
                AlarmListScreen(SampleData.listState(), AlarmListActions(), remember { SnackbarHostState() }, topActions = { SampleTopActions() })
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/alarms_${name}.png")
        compose.onNodeWithTag(AlarmsTestTags.LIST).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/alarms_${name}_scrolled.png")
        // A group header whose name and status do not fit side by side: the status goes below.
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(SampleData.hospital.name))
        compose.onNodeWithTag(AlarmsTestTags.LIST).performTouchInput { swipeUp(startY = centerY, endY = centerY - 600f, durationMillis = 1_000) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/alarms_${name}_group_header.png")
    }

    @Test
    fun listLargeFont() = list("list_font200_minimal")

    @Test
    @Config(qualifiers = "th-w411dp-h891dp-xxhdpi")
    fun listLargeFontThai() = list("list_font200_th_minimal")

    /**
     * The time card of an alarm that deletes itself after use, on its own: at 200 % it is taller
     * than the screen left under the editor's title, and scrolling the editor in a test would
     * either turn the time wheels or leave the title expanded over the content.
     */
    private fun deletesItself(name: String) {
        compose.setContent {
            ScreenshotHost(settings, dark = false) {
                ThemedBackground(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AppTheme.spacing.screen)) {
                        TimeSection(SampleData.editorState(alarm = SampleData.pasta), TestTime.NOW, onAction = {}, onTypeTime = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/alarms_editor_font200_${name}_minimal.png")
    }

    @Test
    fun editorDeletesItselfLargeFont() = deletesItself("deletes_itself")

    @Test
    @Config(qualifiers = "th-w411dp-h891dp-xxhdpi")
    fun editorDeletesItselfLargeFontThai() = deletesItself("th_deletes_itself")

    /** The editor with every section open: the top, then sections with segmented choices. */
    private fun editor(prefix: String) {
        compose.setContent {
            ScreenshotHost(settings, dark = false) {
                AlarmEditorScreen(
                    SampleData.editorState(expanded = EditorSection.entries.toSet()),
                    onAction = {},
                    callbacks = EditorCallbacks(),
                    snackbarHostState = remember { SnackbarHostState() },
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/alarms_editor_${prefix}_top_minimal.png")
        compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performTouchInput { swipeUp() }
        compose.waitForIdle()
        listOf(1 to "repeat", 5 to "snooze", 6 to "dismiss", 8 to "helpers").forEach { (index, name) ->
            compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performScrollToIndex(index)
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("$OUT/alarms_editor_${prefix}_${name}_minimal.png")
        }
        // The button choices further down the dismiss section.
        compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performScrollToIndex(6)
        compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performTouchInput {
            swipeUp(startY = centerY + 400f, endY = centerY - 400f, durationMillis = 1_000)
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/alarms_editor_${prefix}_dismiss_buttons_minimal.png")
    }

    @Test
    fun editorLargeFont() = editor("font200")

    @Test
    @Config(qualifiers = "th-w411dp-h891dp-xxhdpi")
    fun editorLargeFontThai() = editor("font200_th")
}
