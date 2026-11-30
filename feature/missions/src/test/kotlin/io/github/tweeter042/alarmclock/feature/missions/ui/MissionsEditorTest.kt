package io.github.tweeter042.alarmclock.feature.missions.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.feature.missions.support.FakePlatform
import io.github.tweeter042.alarmclock.feature.missions.support.MissionTestHost
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.EditorEnvironment
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.EditorFixes
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.MissionsEditorContent
import io.github.tweeter042.alarmclock.feature.missions.ui.handwriting.InkModelStatus
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The editor's flows through its sheets, with a host that stores the list like a view model would. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MissionsEditorTest {

    @get:Rule
    val compose = createComposeRule()

    /** Shows the editor; [onChange] results reach it [hostDelayMillis] later, as through a StateFlow. */
    private fun showEditor(
        initial: List<MissionConfig>,
        hostDelayMillis: Long = 100L,
        environment: EditorEnvironment = EditorEnvironment(),
        fixes: EditorFixes = EditorFixes(),
    ): () -> List<MissionConfig> {
        var stored by mutableStateOf(initial)
        compose.setContent {
            MissionTestHost(FakePlatform().platform) {
                var pending by remember { mutableStateOf<List<MissionConfig>?>(null) }
                LaunchedEffect(pending) {
                    val next = pending ?: return@LaunchedEffect
                    delay(hostDelayMillis)
                    stored = next
                }
                MissionsEditorContent(
                    missions = stored,
                    codes = emptyList(),
                    photos = emptyList(),
                    environment = environment,
                    fixes = fixes,
                    onChange = { pending = it },
                    onManageAssets = {},
                    onTryMission = {},
                    onAdded = {},
                )
            }
        }
        return { stored }
    }

    /** Lets the host deliver the list (its delay runs on the test clock). */
    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(HOST_SETTLE_MILLIS)
        compose.waitForIdle()
    }

    @Test
    fun aNewMissionOpensItsSettingsEvenWhenTheHostAnswersLater() {
        val missions = showEditor(emptyList())
        compose.onNodeWithText("No missions").assertIsDisplayed()

        compose.onNodeWithText("Add mission").performClick()
        compose.onNodeWithText("Memory").performSemanticsAction(SemanticsActions.OnClick)
        settle()

        assertEquals(listOf(MissionType.MEMORY), missions().map { it.type })
        // The settings sheet of the new mission stayed open.
        compose.mainClock.advanceTimeBy(SHEET_GRACE_CHECK_MILLIS)
        compose.onNodeWithText("Remove mission").assertExists()

        // Robolectric does not lay out the sheet's window, so press the button through its action.
        compose.onNodeWithText("Remove mission").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        assertEquals(emptyList<MissionConfig>(), missions())
        compose.onNodeWithText("No missions").assertIsDisplayed()
    }

    @Test
    fun missionsMoveUpAndDown() {
        val missions = showEditor(listOf(MissionConfig(MissionType.MATH), MissionConfig(MissionType.SHAKE)))
        compose.onNodeWithContentDescription("Move Shake up").performClick()
        settle()
        assertEquals(listOf(MissionType.SHAKE, MissionType.MATH), missions().map { it.type })
        compose.onNodeWithContentDescription("Move Shake down").performClick()
        settle()
        assertEquals(listOf(MissionType.MATH, MissionType.SHAKE), missions().map { it.type })
    }

    @Test
    fun noMoreThanFiveMissions() {
        showEditor(List(5) { MissionConfig(MissionType.MATH) })
        compose.onNodeWithText("Add mission").assertIsNotEnabled()
        compose.onNodeWithText("That is the maximum number of missions. Remove one to add another.").assertIsDisplayed()
    }

    @Test
    fun aDownloadedHandwritingModelCanBeManaged() {
        var managed = 0
        showEditor(
            listOf(MissionConfig(MissionType.HANDWRITING)),
            environment = EditorEnvironment(inkStatus = InkModelStatus.DOWNLOADED),
            fixes = EditorFixes(manageInk = { managed++ }),
        )
        compose.onNodeWithText("S Pen handwriting").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Downloaded and ready").assertExists()
        compose.onNodeWithText("Download").assertDoesNotExist()

        // One button, named for what it opens (it reads "Manage").
        compose.onNodeWithContentDescription("Manage handwriting recognition")
            .assert(hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()

        assertEquals(1, managed)
        // The sheet closed first, as for the QR codes and photos screen.
        compose.onNodeWithText("Remove mission").assertDoesNotExist()
    }

    @Test
    fun aMissingModelOffersDownloadNotManage() {
        showEditor(
            listOf(MissionConfig(MissionType.HANDWRITING)),
            environment = EditorEnvironment(inkStatus = InkModelStatus.NOT_DOWNLOADED),
            fixes = EditorFixes(manageInk = {}),
        )
        compose.onNodeWithText("S Pen handwriting").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Not downloaded yet. Typing is used until it is.").assertExists()
        compose.onNodeWithContentDescription("Manage handwriting recognition").assertDoesNotExist()
    }

    @Test
    fun withoutAWayToTheModelsScreenThereIsNoManage() {
        showEditor(listOf(MissionConfig(MissionType.HANDWRITING)), environment = EditorEnvironment(inkStatus = InkModelStatus.DOWNLOADED))
        compose.onNodeWithText("S Pen handwriting").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Downloaded and ready").assertExists()
        compose.onNodeWithContentDescription("Manage handwriting recognition").assertDoesNotExist()
    }

    private companion object {
        /** Longer than the host's delay, shorter than the editor's grace period for a missing mission. */
        const val HOST_SETTLE_MILLIS = 300L
        /** Past the editor's grace period for a missing mission: the sheet must still be there. */
        const val SHEET_GRACE_CHECK_MILLIS = 1_000L
    }
}
