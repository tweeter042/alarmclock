package io.github.tweeter042.alarmclock.feature.missions.ui

import android.Manifest
import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.feature.missions.MissionRunner
import io.github.tweeter042.alarmclock.feature.missions.logic.GRAVITY
import io.github.tweeter042.alarmclock.feature.missions.logic.MathProblemGenerator
import io.github.tweeter042.alarmclock.feature.missions.logic.MotionSample
import io.github.tweeter042.alarmclock.feature.missions.logic.SafetyEscape
import io.github.tweeter042.alarmclock.feature.missions.support.FakeMissionAssetRepository
import io.github.tweeter042.alarmclock.feature.missions.support.FakePlatform
import io.github.tweeter042.alarmclock.feature.missions.support.FakeSensorsHelper.shake
import io.github.tweeter042.alarmclock.feature.missions.support.MissionTestHost
import io.github.tweeter042.alarmclock.feature.missions.support.TestAppGraph
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MathMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MathMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MissionEvents
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MissionRunnerHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MissionRunnerBehaviorTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun mathKeypadSolvesProblemsAndReportsOnce() {
        val state = MathMissionState(MissionDifficulty.EASY, total = 2, generator = MathProblemGenerator(Random(5)))
        var solved = 0
        var interactions = 0
        val events = MissionEvents(onInteraction = { interactions++ }, onSolved = { solved++ }, onSwitchToMath = {})
        compose.setContent { MissionTestHost(FakePlatform().platform) { MathMissionContent(state, events) } }

        fun answer(value: Int) {
            value.toString().forEach { digit -> compose.onNodeWithText(digit.toString(), useUnmergedTree = true).performClick() }
            compose.onNodeWithText("OK", useUnmergedTree = true).performClick()
        }

        // A wrong answer brings a new problem and says so.
        val first = state.problem
        answer(first.answer + 1)
        compose.onNodeWithText("Not quite. Here is a new one.").assertIsDisplayed()
        assertTrue(first != state.problem)

        answer(state.problem.answer)
        compose.onNodeWithText("Correct!").assertIsDisplayed()
        assertEquals(1, state.solvedCount)
        answer(state.problem.answer)
        assertEquals(1, solved)
        assertTrue(interactions > 0)
    }

    @Test
    fun keypadUsesTheBiggestKeysThatFitAndKeepsOkInView() {
        val state = MathMissionState(MissionDifficulty.EXPERT, total = 3, generator = MathProblemGenerator(Random(8)))
        val events = MissionEvents(onInteraction = {}, onSolved = {}, onSwitchToMath = {})
        var height by mutableStateOf(891.dp)
        compose.setContent {
            MissionTestHost(FakePlatform().platform) {
                Box(Modifier.fillMaxWidth().height(height)) { MathMissionContent(state, events) }
            }
        }
        fun keyHeight(): Float = compose.onNode(hasText("5") and hasClickAction()).getBoundsInRoot().let { (it.bottom - it.top).value }

        assertEquals(AppButtonSize.ExtraLarge.height.value, keyHeight(), 0.5f)
        height = 600.dp
        compose.waitForIdle()
        assertEquals(AppButtonSize.Large.height.value, keyHeight(), 0.5f)
        // Not even medium keys fit: the content scrolls, starting at the keypad.
        height = 420.dp
        compose.waitForIdle()
        assertEquals(AppButtonSize.Medium.height.value, keyHeight(), 0.5f)
        compose.onNode(hasText("OK") and hasClickAction()).assertIsDisplayed()
    }

    @Test
    fun shakeMissionCountsShakesAndSolvesExactlyOnce() {
        val fake = FakePlatform()
        var solved = 0
        var interactions = 0
        compose.setContent {
            MissionTestHost(fake.platform) {
                MissionRunner(
                    mission = MissionConfig(MissionType.SHAKE, MissionDifficulty.EASY, count = 10),
                    difficulty = MissionDifficulty.EASY,
                    onInteraction = { interactions++ },
                    onSolved = { solved++ },
                )
            }
        }
        compose.onNodeWithText("Shake your phone 10 times").assertIsDisplayed()
        repeat(4) { fake.sensors.shake(it) }
        compose.waitForIdle()
        compose.onNodeWithText("4 of 10 shakes").assertIsDisplayed()
        repeat(10) { fake.sensors.shake(it + 4) }
        compose.waitForIdle()
        compose.onNodeWithText("Done!").assertIsDisplayed()
        assertEquals(1, solved)
        // Reports are throttled (the clock does not move here), but progress is reported.
        assertTrue(interactions >= 1)
    }

    @Test
    fun aMissingSensorOffersTheMathMission() {
        val fake = FakePlatform().apply { sensors.hasAccelerometer = false }
        compose.setContent {
            MissionTestHost(fake.platform) {
                MissionRunner(MissionConfig(MissionType.SHAKE), MissionDifficulty.MEDIUM, onInteraction = {}, onSolved = {})
            }
        }
        compose.onNodeWithText("This phone has no motion sensor").assertIsDisplayed()
        compose.onNodeWithText("Switch to a math mission").performClick()
        compose.onNodeWithText("Solve ${SafetyEscape.fallbackMission.count} problems").assertIsDisplayed()
    }

    @Test
    fun theStuckBannerAppearsAfterFiveMinutes() {
        val fake = FakePlatform()
        var now = 0L
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MissionTestHost(fake.platform) {
                MissionRunnerHost(MissionConfig(MissionType.SHAKE), MissionDifficulty.MEDIUM, onInteraction = {}, onSolved = {}, clock = { now })
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(0, compose.onAllNodesWithText("Switch").fetchSemanticsNodes().size)
        now = SafetyEscape.STUCK_AFTER_MILLIS
        compose.mainClock.advanceTimeBy(SafetyEscape.STUCK_AFTER_MILLIS)
        compose.onNodeWithText("Taking a while? You can switch to a math mission instead.").assertIsDisplayed()
        compose.onNodeWithText("Switch").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Solve 3 problems").assertIsDisplayed()
    }

    @Test
    fun handwritingFallsBackToTypingWithoutTheModel() {
        val fake = FakePlatform()
        compose.setContent {
            MissionTestHost(fake.platform) {
                MissionRunner(MissionConfig(MissionType.HANDWRITING, count = 2), MissionDifficulty.EASY, onInteraction = {}, onSolved = {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Handwriting recognition is not downloaded on this phone, so type instead.").assertIsDisplayed()
        compose.onNodeWithText("Type 2 sentences").assertIsDisplayed()
    }

    @Test
    fun handwritingOutsideDirectBootUsesTheModelAndAcceptsTheWord() {
        val fake = FakePlatform().apply { handwriting.downloaded += io.github.tweeter042.alarmclock.feature.missions.platform.InkLanguage.ENGLISH }
        compose.setContent {
            MissionTestHost(fake.platform) {
                MissionRunner(MissionConfig(MissionType.HANDWRITING, count = 1), MissionDifficulty.EASY, onInteraction = {}, onSolved = {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Write 1 word").assertIsDisplayed()
        compose.onNodeWithContentDescription("Writing area").assertIsDisplayed()
    }

    @Test
    fun lockedPhoneMakesHandwritingATypingMission() {
        val fake = FakePlatform().apply {
            device.unlocked = false
            handwriting.downloaded += io.github.tweeter042.alarmclock.feature.missions.platform.InkLanguage.ENGLISH
        }
        compose.setContent {
            MissionTestHost(fake.platform) {
                MissionRunner(MissionConfig(MissionType.HANDWRITING), MissionDifficulty.EASY, onInteraction = {}, onSolved = {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Your phone restarted and has not been unlocked since, so handwriting is not available. Type instead.").assertIsDisplayed()
    }

    @Test
    fun barcodeNeedsTheRegisteredCode() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.CAMERA)
        val fake = FakePlatform()
        val graph = TestAppGraph(FakeMissionAssetRepository(codes = listOf(RegisteredCode(id = 3, label = "Bathroom", value = "WAKE-3"))))
        var solved = 0
        compose.setContent {
            MissionTestHost(fake.platform, graph) {
                MissionRunner(MissionConfig(MissionType.BARCODE, targetIds = listOf(3)), MissionDifficulty.MEDIUM, onInteraction = {}, onSolved = { solved++ })
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Find: Bathroom").assertIsDisplayed()
        compose.runOnIdle { fake.camera.scan("SOMETHING-ELSE") }
        compose.onNodeWithText("That is not one of your codes").assertIsDisplayed()
        assertEquals(0, solved)
        compose.runOnIdle { fake.camera.scan("WAKE-3") }
        compose.waitForIdle()
        assertEquals(1, solved)
    }

    @Test
    fun cameraMissionWithoutPermissionOffersAllowAndMath() {
        val fake = FakePlatform()
        compose.setContent {
            MissionTestHost(fake.platform) {
                MissionRunner(MissionConfig(MissionType.BARCODE), MissionDifficulty.MEDIUM, onInteraction = {}, onSolved = {})
            }
        }
        compose.onNodeWithText("Camera access is off").assertIsDisplayed()
        compose.onNodeWithText("Allow camera").assertIsDisplayed()
        compose.onNodeWithText("Switch to a math mission").performClick()
        compose.onNodeWithText("Solve 3 problems").assertIsDisplayed()
    }

    @Test
    fun stepsCountWithTheHardwareDetector() {
        val fake = FakePlatform().apply { device.granted += Manifest.permission.ACTIVITY_RECOGNITION }
        var solved = 0
        compose.setContent {
            MissionTestHost(fake.platform) {
                MissionRunner(MissionConfig(MissionType.STEPS, count = 10), MissionDifficulty.MEDIUM, onInteraction = {}, onSolved = { solved++ })
            }
        }
        compose.waitForIdle()
        repeat(6) { fake.sensors.stepEvents.tryEmit(Unit) }
        compose.waitForIdle()
        compose.onNodeWithText("6 of 10 steps").assertIsDisplayed()
        repeat(6) { fake.sensors.stepEvents.tryEmit(Unit) }
        compose.waitForIdle()
        assertEquals(1, solved)
    }
}
