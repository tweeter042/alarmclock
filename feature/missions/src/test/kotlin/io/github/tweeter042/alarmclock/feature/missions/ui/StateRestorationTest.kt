package io.github.tweeter042.alarmclock.feature.missions.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionLanguage
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MathMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MemoryMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.TypingMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.rememberMathMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.rememberMemoryMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.rememberTypingMissionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Mission progress survives a configuration change or process death (saved instance state). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class StateRestorationTest {

    @get:Rule
    val compose = createComposeRule()

    private fun <T> restore(create: @Composable () -> T, mutate: (T) -> Unit): Pair<T, T> {
        val tester = StateRestorationTester(compose)
        val seen = mutableListOf<T>()
        tester.setContent {
            val state = create()
            SideEffect { if (seen.lastOrNull() !== state) seen += state }
        }
        compose.runOnIdle { mutate(seen.last()) }
        tester.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        return seen.first() to seen.last()
    }

    @Test
    fun mathKeepsProblemProgressAndInput() {
        val (before, after) = restore<MathMissionState>({ rememberMathMissionState(MissionDifficulty.HARD, 3) }) { state ->
            state.problem.answer.toString().forEach(state::type)
            state.submit()
            "12".forEach(state::type)
        }
        assertNotSame(before, after)
        assertEquals(1, after.solvedCount)
        assertEquals("12", after.input)
        assertEquals(before.problem, after.problem)
    }

    @Test
    fun typingKeepsSentenceAndText() {
        val (before, after) = restore<TypingMissionState>({ rememberTypingMissionState(MissionLanguage.ENGLISH, MissionDifficulty.MEDIUM, 2) }) { state ->
            state.onTyped(state.sentence)
            state.onTyped(state.sentence.take(5))
        }
        assertNotSame(before, after)
        assertEquals(1, after.completed)
        assertEquals(before.sentence, after.sentence)
        assertEquals(before.typed, after.typed)
    }

    @Test
    fun memoryKeepsRoundAndSequence() {
        val (before, after) = restore<MemoryMissionState>({ rememberMemoryMissionState(MissionDifficulty.EASY, 3) }) { state ->
            state.phase = io.github.tweeter042.alarmclock.feature.missions.ui.runner.MemoryPhase.INPUT
            state.attempt.sequence.forEach { state.tap(it) }
            state.nextSequence()
        }
        assertNotSame(before, after)
        assertEquals(1, after.roundsDone)
        assertEquals(before.attempt.sequence, after.attempt.sequence)
        assertEquals(4, after.attempt.sequence.size)
    }
}
