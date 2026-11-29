package io.github.tweeter042.alarmclock.feature.alarms.screenshot

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.component.TopLevelActions
import io.github.tweeter042.alarmclock.feature.alarms.R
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
import io.github.tweeter042.alarmclock.feature.alarms.testing.SampleData
import io.github.tweeter042.alarmclock.feature.alarms.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.alarms.testing.TestTime
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.TimeZone

internal const val OUT = "build/screenshots-out"

/** The alarm list's top-bar actions as the route shows them. */
@Composable
internal fun SampleTopActions() {
    TopLevelActions(onOpenSettings = {}) {
        AppIconButton(AppIcons.Nap, stringResource(R.string.alarms_action_nap), onClick = {})
        AppIconButton(AppIcons.Folder, stringResource(R.string.alarms_action_groups), onClick = {})
        AppIconButton(AppIcons.More, stringResource(R.string.alarms_action_more), onClick = {})
    }
}

/**
 * The alarm list, the editor (top and scrolled sections) and the groups screen in Minimal and
 * Brutal (light), Flip Clock (light) and Neon (dark). PNGs go to build/screenshots-out/.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AlarmsScreenshotTest(private val themeId: ThemeId, private val dark: Boolean, private val use24h: Boolean) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} dark={1}")
        fun variants(): List<Array<Any>> = listOf(
            arrayOf(ThemeId.MINIMAL, false, true),
            arrayOf(ThemeId.BRUTAL, false, false),
            arrayOf(ThemeId.FLIP_CLOCK, false, true),
            arrayOf(ThemeId.NEON, true, false),
        )
    }

    @get:Rule
    val compose = createComposeRule()

    private val slug = themeId.name.lowercase(Locale.ROOT) + if (dark) "_dark" else "_light"
    private val settings: AppSettings get() = SampleData.settings(themeId, use24h)

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    private fun list(state: AlarmListUiState) {
        compose.setContent {
            ScreenshotHost(settings, dark) {
                AlarmListScreen(state, AlarmListActions(), remember { SnackbarHostState() }, topActions = { SampleTopActions() })
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun alarmList() {
        list(SampleData.listState())
        compose.onRoot().captureRoboImage("$OUT/alarms_list_$slug.png")
    }

    @Test
    fun alarmListScrolled() {
        list(SampleData.listState())
        compose.onNodeWithTag(AlarmsTestTags.LIST).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/alarms_list_scrolled_$slug.png")
    }

    @Test
    fun alarmListSelecting() {
        list(SampleData.listState(selection = setOf(SampleData.wakeUp.id, SampleData.nap.id), collapsed = setOf(SampleData.hospital.id)))
        compose.onRoot().captureRoboImage("$OUT/alarms_list_selecting_$slug.png")
    }

    @Test
    fun alarmListEmpty() {
        list(SampleData.listState(alarms = emptyList()))
        compose.onRoot().captureRoboImage("$OUT/alarms_list_empty_$slug.png")
    }

    private fun editor(state: EditorUiState.Ready) {
        compose.setContent {
            ScreenshotHost(settings, dark) {
                AlarmEditorScreen(state, onAction = {}, callbacks = EditorCallbacks(), snackbarHostState = remember { SnackbarHostState() })
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun editorTop() {
        editor(SampleData.editorState())
        compose.onRoot().captureRoboImage("$OUT/alarms_editor_top_$slug.png")
    }

    @Test
    fun editorDeletesItself() {
        editor(SampleData.editorState(alarm = SampleData.pasta))
        compose.onRoot().captureRoboImage("$OUT/alarms_editor_deletes_itself_$slug.png")
    }

    @Test
    fun editorSections() {
        editor(SampleData.editorState(expanded = EditorSection.entries.toSet()))
        // Collapse the large title first, then show the sections one screen at a time.
        compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performTouchInput { swipeUp() }
        compose.waitForIdle()
        listOf(
            1 to "repeat",
            3 to "sound",
            5 to "snooze",
            6 to "dismiss",
            8 to "helpers",
            10 to "watch",
        ).forEach { (index, name) ->
            compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performScrollToIndex(index)
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("$OUT/alarms_editor_${name}_$slug.png")
        }
    }

    @Test
    fun groups() {
        val rows = listOf(
            GroupRow(SampleData.work, alarmCount = 2, enabledCount = 1),
            GroupRow(SampleData.hospital, alarmCount = 1, enabledCount = 1),
            GroupRow(SampleData.work.copy(id = 9, name = "School holidays", colorIndex = 2), alarmCount = 0, enabledCount = 0),
        )
        compose.setContent {
            ScreenshotHost(settings, dark) {
                AlarmGroupsScreen(GroupsUiState(loaded = true, rows = rows), GroupsActions(), remember { SnackbarHostState() })
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/alarms_groups_$slug.png")
    }
}
