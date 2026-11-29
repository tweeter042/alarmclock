package io.github.tweeter042.alarmclock.feature.alarms.edit

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsTestTags
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection
import io.github.tweeter042.alarmclock.feature.alarms.screenshot.OUT
import io.github.tweeter042.alarmclock.feature.alarms.testing.SampleData
import io.github.tweeter042.alarmclock.feature.alarms.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.alarms.testing.TestTime
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/**
 * Smart wake in the editor: the Galaxy Watch tells light sleep, so there is no sensor to choose
 * (nothing on the phone reads its sensors for it). An alarm saved with the old "Phone on the bed"
 * source opens, and is saved, with the watch.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SmartWakeEditorTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    @Test
    fun `smart wake uses the Galaxy Watch, also for an alarm saved with the phone source`() {
        val saved = SampleData.wakeUp.copy(smartWake = SmartWakeConfig(enabled = true, windowMinutes = 20, source = SmartWakeSource.PHONE))
        val state = SampleData.editorState(alarm = saved, expanded = setOf(EditorSection.HELPERS))
        assertEquals(SmartWakeConfig(enabled = true, windowMinutes = 20, source = SmartWakeSource.WATCH), state.editor.alarm.smartWake)

        compose.setContent {
            ScreenshotHost(SampleData.settings(ThemeId.MINIMAL, use24h = true), dark = false) {
                AlarmEditorScreen(state, onAction = {}, callbacks = EditorCallbacks(), snackbarHostState = remember { SnackbarHostState() })
            }
        }
        val list = compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST)
        list.performScrollToNode(hasText("Set up Galaxy Watch"))
        // Clear of the bottom bar, for the screenshot.
        list.performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy -> scrollBy(0f, 700f) }
        compose.waitForIdle()
        compose.onNodeWithText("Your Galaxy Watch wakes you during light sleep shortly before the alarm time").assertExists()
        compose.onNodeWithText("Sleep sensor").assertDoesNotExist()
        compose.onNodeWithText("Phone on the bed").assertDoesNotExist()
        compose.onRoot().captureRoboImage("$OUT/alarms_editor_smart_wake_minimal_light.png")
    }
}
