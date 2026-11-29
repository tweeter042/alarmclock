package io.github.tweeter042.alarmclock.feature.clock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.ui.ProvideAppEnvironment
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchDestination
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeAlarmEngine.Call
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.clock.testing.TestClockApplication
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerDestination
import io.github.tweeter042.alarmclock.feature.clock.worldclock.WorldClockDestination
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.ZoneId

/** The real destinations (route, ViewModel, controller) on in-memory repositories and a fake engine. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestClockApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
class DestinationsTest {

    @get:Rule
    val compose = createComposeRule()

    private val now = 1_795_966_200_000L
    private val settings = AppSettings(
        region = RegionSettings(timeFormat = TimeFormatPref.H24),
        accessibility = AccessibilitySettings(reduceMotion = true),
        onboardingCompleted = true,
    )
    private val graph = FakeAppGraph(settings = FakeSettingsRepository(settings))

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            ProvideAppEnvironment(graph, settings) {
                CompositionLocalProvider(LocalUiClock provides FixedUiClock(now, ZoneId.of("Asia/Bangkok"))) {
                    AlarmClockTheme(settings.appearance, settings.accessibility) { content() }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun typingALengthAndStartingSchedulesTheTimer() {
        show { TimerDestination(rememberNavController()) }
        compose.onNode(hasText("Start") and hasClickAction()).assertIsNotEnabled()
        listOf("1", "3", "0").forEach { compose.onNode(hasText(it) and hasClickAction()).performClick() }
        compose.onNode(hasText("Start") and hasClickAction()).assertIsEnabled().performClick()
        compose.waitForIdle()

        val timer = graph.timers.timersState.value.single()
        assertEquals(TimerState.RUNNING, timer.state)
        assertEquals(90_000L, timer.durationMs)
        assertEquals(listOf(Call.Schedule(timer.id, now + 90_000)), graph.engine.calls)
        compose.onNodeWithTag(ClockTestTags.timer(timer.id)).assertExists()

        compose.onNode(hasText("Pause") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(TimerState.PAUSED, graph.timers.timersState.value.single().state)
        assertEquals(Call.Cancel(timer.id), graph.engine.calls.last())

        compose.onNodeWithContentDescription("Delete 1 min 30 s timer").performClick()
        compose.waitForIdle()
        assertTrue(graph.timers.timersState.value.isEmpty())
        // Undo brings it back.
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(timer.id, graph.timers.timersState.value.single().id)
    }

    @Test
    fun presetsStartTimers() {
        runBlocking { graph.timers.upsertPreset(io.github.tweeter042.alarmclock.core.model.entity.TimerPreset(label = "Tea", durationMs = 180_000)) }
        show { TimerDestination(rememberNavController()) }
        compose.onNodeWithContentDescription("Start Tea, 3 minutes").performClick()
        compose.waitForIdle()
        val timer = graph.timers.timersState.value.single()
        assertEquals("Tea", timer.label)
        assertEquals(Call.Schedule(timer.id, now + 180_000), graph.engine.calls.single())
    }

    @Test
    fun stopwatchButtonsDriveThePersistedState() {
        show { StopwatchDestination(rememberNavController()) }
        compose.onNode(hasText("Lap") and hasClickAction()).assertIsNotEnabled()
        compose.onNode(hasText("Start") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertTrue(graph.stopwatch.stateFlow.value.running)
        compose.onNode(hasText("Lap") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(1, graph.stopwatch.stateFlow.value.laps.size)
        compose.onNode(hasText("Pause") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNode(hasText("Reset") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(StopwatchState(), graph.stopwatch.stateFlow.value.copy(updatedAt = 0L))
        assertTrue("stamped for the watch", graph.stopwatch.stateFlow.value.updatedAt > 0L)
    }

    @Test
    fun addingACityFromTheSearch() {
        show { WorldClockDestination(rememberNavController()) }
        compose.onNodeWithText("No cities yet").assertExists()
        compose.onNodeWithContentDescription("Add city").performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextInput("osaka")
        compose.waitForIdle()
        // Robolectric lays a ModalBottomSheet's dialog window out at the wrong size (rows get no
        // bounds), so the row's click is invoked through its accessibility action, as TalkBack does.
        compose.onNode(hasText("Osaka") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        val saved = graph.worldClocks.clocksState.value.single()
        assertEquals("Asia/Tokyo", saved.zoneId)
        assertEquals("Osaka", saved.label)
    }
}
