package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MemoryMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MemoryPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MemoryGameTest {

    @Test
    fun boardGrowsFromThreeByThreeToFiveByFive() {
        assertEquals(3, MemorySpec.of(MissionDifficulty.EASY).gridSize)
        assertEquals(5, MemorySpec.of(MissionDifficulty.EXPERT).gridSize)
        val specs = MissionDifficulty.entries.map(MemorySpec::of)
        assertEquals(specs.map { it.gridSize }.sorted(), specs.map { it.gridSize })
        assertEquals(specs.map { it.startLength }.sorted(), specs.map { it.startLength })
        assertEquals(specs.map { it.flashMillis }.sortedDescending(), specs.map { it.flashMillis })
    }

    @Test
    fun sequenceGrowsByOneEachRoundUpToTheCap() {
        val spec = MemorySpec.of(MissionDifficulty.EASY)
        assertEquals(3, spec.lengthOfRound(0))
        assertEquals(4, spec.lengthOfRound(1))
        assertEquals(spec.maxLength, spec.lengthOfRound(50))
        assertEquals(3, spec.lengthOfRound(-1))
    }

    @Test
    fun sequencesStayOnTheBoardAndNeverRepeatATileTwiceInARow() {
        val generator = MemorySequenceGenerator(Random(11))
        MissionDifficulty.entries.map(MemorySpec::of).forEach { spec ->
            repeat(500) {
                val length = spec.lengthOfRound(it % 8)
                val sequence = generator.next(spec.cellCount, length)
                assertEquals(length, sequence.size)
                assertTrue(sequence.all { cell -> cell in 0 until spec.cellCount })
                sequence.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
            }
        }
    }

    @Test
    fun attemptAcceptsTheSequenceInOrder() {
        var attempt = MemoryAttempt(listOf(4, 1, 7))
        val (r1, a1) = attempt.tap(4)
        assertEquals(MemoryTap.CORRECT, r1)
        attempt = a1
        assertEquals(2, attempt.remaining)
        val (wrong, same) = attempt.tap(7)
        assertEquals(MemoryTap.WRONG, wrong)
        assertEquals(attempt, same)
        attempt = attempt.tap(1).second
        val (done, finished) = attempt.tap(7)
        assertEquals(MemoryTap.COMPLETE, done)
        assertEquals(0, finished.remaining)
    }

    @Test
    fun missionStateRoundsWrongTapsAndReplay() {
        val state = MemoryMissionState(MemorySpec.of(MissionDifficulty.EASY), total = 2, generator = MemorySequenceGenerator(Random(2)))
        assertEquals(MemoryPhase.SHOWING, state.phase)
        assertNull("no taps while showing", state.tap(state.attempt.sequence.first()))

        state.phase = MemoryPhase.INPUT
        val first = state.attempt.sequence
        assertEquals(3, first.size)
        // A wrong tile: a new sequence of the same length follows.
        val wrongCell = (0 until 9).first { it != first[0] }
        assertEquals(MemoryTap.WRONG, state.tap(wrongCell))
        assertEquals(MemoryPhase.WRONG, state.phase)
        assertEquals(wrongCell, state.wrongCell)
        state.nextSequence()
        assertEquals(MemoryPhase.SHOWING, state.phase)
        assertEquals(3, state.attempt.sequence.size)
        assertNull(state.wrongCell)

        // Round one.
        state.phase = MemoryPhase.INPUT
        state.attempt.sequence.forEach { state.tap(it) }
        assertEquals(1, state.roundsDone)
        assertEquals(MemoryPhase.ROUND_DONE, state.phase)
        state.nextSequence()
        assertEquals("round two is one tile longer", 4, state.attempt.sequence.size)

        // Replay keeps the sequence but starts the input over.
        state.phase = MemoryPhase.INPUT
        val second = state.attempt.sequence
        state.tap(second[0])
        val before = state.playback
        state.replay()
        assertEquals(MemoryPhase.SHOWING, state.phase)
        assertEquals(second, state.attempt.sequence)
        assertEquals(0, state.attempt.entered)
        assertEquals(before + 1, state.playback)

        state.phase = MemoryPhase.INPUT
        second.forEach { state.tap(it) }
        assertTrue(state.isComplete)
    }
}
