package io.github.tweeter042.alarmclock.feature.alarms.screenshot

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.alarms.edit.AlarmEditorScreen
import io.github.tweeter042.alarmclock.feature.alarms.edit.EditorCallbacks
import io.github.tweeter042.alarmclock.feature.alarms.edit.EditorUiState
import io.github.tweeter042.alarmclock.feature.alarms.groups.AlarmGroupsScreen
import io.github.tweeter042.alarmclock.feature.alarms.groups.GroupRow
import io.github.tweeter042.alarmclock.feature.alarms.groups.GroupsActions
import io.github.tweeter042.alarmclock.feature.alarms.groups.GroupsUiState
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmListActions
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmListScreen
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmListUiState
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsTestTags
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection
import io.github.tweeter042.alarmclock.feature.alarms.model.RepeatMode
import io.github.tweeter042.alarmclock.feature.alarms.model.RotationPreset
import io.github.tweeter042.alarmclock.feature.alarms.testing.SampleData
import io.github.tweeter042.alarmclock.feature.alarms.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.alarms.testing.TestTime
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.util.TimeZone

/**
 * Thai: the list, the editor (time, shift rotation, helpers) and the groups in Minimal, plus the
 * list in Brutal with Thai numerals (๐–๙), to catch clipped or badly wrapped Thai text.
 */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi")
class AlarmsThaiScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val minimal: AppSettings = SampleData.settings(ThemeId.MINIMAL, use24h = true)

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    private fun list(settings: AppSettings, state: AlarmListUiState, dark: Boolean = false) {
        compose.setContent {
            ScreenshotHost(settings, dark) {
                AlarmListScreen(state, AlarmListActions(), remember { SnackbarHostState() }, topActions = { SampleTopActions() })
            }
        }
        compose.waitForIdle()
    }

    private fun editor(settings: AppSettings, state: EditorUiState.Ready) {
        compose.setContent {
            ScreenshotHost(settings, dark = false) {
                AlarmEditorScreen(state, onAction = {}, callbacks = EditorCallbacks(), snackbarHostState = remember { SnackbarHostState() })
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun listThai() {
        list(minimal, SampleData.listState())
        compose.onRoot().captureRoboImage("$OUT/alarms_list_th_minimal.png")
    }

    @Test
    fun listThaiNumeralsBrutal() {
        list(SampleData.settings(ThemeId.BRUTAL, use24h = false, numerals = NumeralStyle.THAI), SampleData.listState())
        compose.onRoot().captureRoboImage("$OUT/alarms_list_th_numerals_brutal.png")
    }

    @Test
    fun listThaiSelectingNeon() {
        list(SampleData.settings(ThemeId.NEON, use24h = true), SampleData.listState(selection = setOf(1L)), dark = true)
        compose.onRoot().captureRoboImage("$OUT/alarms_list_th_selecting_neon.png")
    }

    @Test
    fun emptyThai() {
        list(minimal, SampleData.listState(alarms = emptyList()))
        compose.onRoot().captureRoboImage("$OUT/alarms_list_th_empty_minimal.png")
    }

    @Test
    fun editorThai() {
        editor(minimal, SampleData.editorState(isNew = true))
        compose.onRoot().captureRoboImage("$OUT/alarms_editor_th_top_minimal.png")
    }

    @Test
    fun editorDeletesItselfThai() {
        editor(minimal, SampleData.editorState(alarm = SampleData.pasta))
        compose.onRoot().captureRoboImage("$OUT/alarms_editor_th_deletes_itself_minimal.png")
    }

    @Test
    fun editorRotationThai() {
        val rotation = SampleData.wakeUp.copy(
            repeat = RepeatRule.Rotation(LocalDate.of(2026, 11, 26), RotationPreset.FOUR_ON_TWO_OFF.pattern),
            skippedOccurrenceAt = null,
        )
        editor(minimal, SampleData.editorState(alarm = rotation, expanded = setOf(EditorSection.REPEAT)) { it.copy(repeatMode = RepeatMode.SHIFT_ROTATION) })
        compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performTouchInput { swipeUp() }
        compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performScrollToIndex(1)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/alarms_editor_th_rotation_minimal.png")
    }

    @Test
    fun editorSectionsThai() {
        editor(minimal, SampleData.editorState(expanded = EditorSection.entries.toSet()))
        compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performTouchInput { swipeUp() }
        listOf(3 to "sound", 5 to "snooze", 6 to "dismiss", 8 to "helpers", 10 to "watch").forEach { (index, name) ->
            compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performScrollToIndex(index)
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("$OUT/alarms_editor_th_${name}_minimal.png")
        }
    }

    @Test
    fun editorCollapsedThai() {
        // Every section closed: the summaries carry the values.
        editor(minimal, SampleData.editorState(expanded = emptySet()))
        compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performTouchInput { swipeUp() }
        compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performScrollToIndex(1)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/alarms_editor_th_collapsed_minimal.png")
    }

    @Test
    fun groupsThai() {
        compose.setContent {
            ScreenshotHost(minimal, dark = false) {
                AlarmGroupsScreen(
                    GroupsUiState(
                        loaded = true,
                        rows = listOf(GroupRow(SampleData.work.copy(name = "วันทำงาน"), 2, 1), GroupRow(SampleData.hospital.copy(name = "เวรโรงพยาบาล"), 1, 1)),
                    ),
                    GroupsActions(),
                    remember { SnackbarHostState() },
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/alarms_groups_th_minimal.png")
    }
}
