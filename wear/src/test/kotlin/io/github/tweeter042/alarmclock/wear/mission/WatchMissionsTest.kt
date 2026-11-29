package io.github.tweeter042.alarmclock.wear.mission

import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.wear.ring.VibrationWaveforms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WatchMissionsTest {

    @Test
    fun `math problems have the right answer among four distinct options`() {
        val random = Random(7)
        repeat(500) {
            val problem = MathProblems.next(random)
            val expected = when (problem.op) {
                MathOp.PLUS -> problem.left + problem.right
                MathOp.MINUS -> problem.left - problem.right
                MathOp.TIMES -> problem.left * problem.right
            }
            assertEquals(expected, problem.answer)
            assertTrue("non-negative: $problem", problem.answer >= 0)
            assertEquals(MathProblems.OPTION_COUNT, problem.options.size)
            assertEquals(MathProblems.OPTION_COUNT, problem.options.toSet().size)
            assertTrue(problem.answer in problem.options)
            assertTrue(problem.options.all { it >= 0 })
        }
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
