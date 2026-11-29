package io.github.tweeter042.alarmclock.wear.mission

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.wear.ring.VibrationWaveforms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WatchMissionsTest {

    @Test
    fun `math problems of every difficulty have the right answer among four distinct options`() {
        val random = Random(7)
        MissionDifficulty.entries.forEach { difficulty ->
            repeat(500) {
                val problem = MathProblems.next(random, difficulty)
                val expected = when (problem.op) {
                    MathOp.PLUS -> problem.left + problem.right
                    MathOp.MINUS -> problem.left - problem.right
                    MathOp.TIMES -> problem.left * problem.right
                } + (problem.plus ?: 0)
                assertEquals(expected, problem.answer)
                assertEquals(expected, problem.evaluate())
                assertTrue("non-negative: $problem", problem.answer >= 0)
                assertEquals(MathProblems.OPTION_COUNT, problem.options.size)
                assertEquals(MathProblems.OPTION_COUNT, problem.options.toSet().size)
                assertTrue(problem.answer in problem.options)
                assertTrue(problem.options.all { it >= 0 })
            }
        }
    }

    @Test
    fun `harder settings give harder sums`() {
        val random = Random(11)
        fun sample(difficulty: MissionDifficulty) = List(300) { MathProblems.next(random, difficulty) }
        val easy = sample(MissionDifficulty.EASY)
        assertTrue(easy.all { it.plus == null && it.op != MathOp.TIMES && it.left <= 20 && it.right <= 20 })
        val medium = sample(MissionDifficulty.MEDIUM)
        assertTrue(medium.all { it.plus == null && it.answer < 200 })
        assertTrue("some products", medium.any { it.op == MathOp.TIMES })
        val hard = sample(MissionDifficulty.HARD)
        assertTrue(hard.all { it.op == MathOp.TIMES && it.left in 11..29 && it.right in 3..9 && it.plus in 11..99 })
        val expert = sample(MissionDifficulty.EXPERT)
        assertTrue(expert.all { it.op == MathOp.TIMES && it.left in 11..29 && it.right in 11..19 && it.plus != null })
        // No "× 20": a factor is never a multiple of ten.
        assertTrue((hard + expert).none { it.left % 10 == 0 || it.right % 10 == 0 })
        assertTrue(expert.map { it.answer }.average() > hard.map { it.answer }.average())
    }

    @Test
    fun `wrong options stay close to the answer`() {
        val options = MathProblems.options(47, Random(1))
        assertTrue(options.all { kotlin.math.abs(it - 47) <= 40 })
        assertEquals(4, MathProblems.options(0, Random(2)).toSet().size)
    }

    @Test
    fun `shakes are counted once per swing`() {
        val counter = ShakeCounter()
        var t = 0L
        // Still wrist: nothing.
        repeat(50) {
            assertFalse(counter.onSample(t, 0.2f, 0.1f, 9.8f))
            t += 20L
        }
        // Ten vigorous swings, each a short burst of strong samples 400 ms apart.
        repeat(10) {
            counter.onSample(t, 18f, 4f, 9f)
            counter.onSample(t + 20L, 19f, 3f, 9f)
            counter.onSample(t + 40L, 17f, 2f, 9f)
            t += 400L
        }
        assertEquals(10, counter.count)
    }

    @Test
    fun `a gentle shake counts for an easy mission, not for an expert one`() {
        val easy = ShakeCounter.forDifficulty(MissionDifficulty.EASY)
        val expert = ShakeCounter.forDifficulty(MissionDifficulty.EXPERT)
        // About 7 m/s² beyond gravity.
        assertTrue(easy.onSample(0L, 16.5f, 1f, 1f))
        assertFalse(expert.onSample(0L, 16.5f, 1f, 1f))
        // A vigorous swing counts for both.
        assertTrue(expert.onSample(1_000L, 25f, 3f, 2f))
        assertTrue(MissionDifficulty.entries.zipWithNext().all { (a, b) -> ShakeCounter.thresholdFor(a) < ShakeCounter.thresholdFor(b) })
    }

    @Test
    fun `the test vibration plays the pattern once for its duration`() {
        VibrationPattern.entries.forEach { pattern ->
            val waveform = VibrationWaveforms.finite(pattern, 6_000L)
            assertEquals(pattern.name, -1, waveform.repeatIndex)
            assertEquals(pattern.name, 6_000L, waveform.totalMillis)
            assertEquals(pattern.name, waveform.timings.size, waveform.amplitudes.size)
            assertTrue(pattern.name, waveform.timings.all { it > 0 })
            assertTrue(pattern.name, waveform.amplitudes.first() > 0)
        }
        // The rhythm is the alarm's: BASIC is 900 ms on, 600 ms off, again and again.
        val basic = VibrationWaveforms.finite(VibrationPattern.BASIC, 4_000L)
        assertEquals(listOf(900L, 600L, 900L, 600L, 900L, 100L), basic.timings.toList())
        assertEquals(listOf(255, 0, 255, 0, 255, 0), basic.amplitudes.toList())
    }

    @Test
    fun `every vibration pattern is a valid repeating waveform`() {
        VibrationPattern.entries.forEach { pattern ->
            val waveform = VibrationWaveforms.of(pattern)
            assertEquals(pattern.name, waveform.timings.size, waveform.amplitudes.size)
            assertTrue(pattern.name, waveform.repeatIndex in waveform.timings.indices)
            assertTrue(pattern.name, waveform.timings.all { it > 0 })
            assertTrue(pattern.name, waveform.amplitudes.all { it in 0..255 })
            assertTrue(pattern.name, waveform.amplitudes.any { it > 0 })
            assertTrue(pattern.name, waveform.cycleMillis in 300L..8_000L)
        }
    }
}
