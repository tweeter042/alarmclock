package io.github.tweeter042.alarmclock.feature.connected.sunrise

import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SunriseRampTest {

    private val start = 1_800_000_000_000L
    private val minute = 60_000L

    @Test
    fun `15 minute ramp - from 1 percent warm to the maximum in daylight white, every 30 s`() {
        val steps = SunriseRamp.plan(start, start + 15 * minute, maxBrightnessPercent = 80, warmToCool = true)
        assertEquals(SunriseStep(start, 1, 2_200), steps.first())
        assertEquals(SunriseStep(start + 15 * minute, 80, 5_000), steps.last())
        assertEquals(31, steps.size)
        steps.zipWithNext().forEach { (a, b) ->
            assertEquals(SunriseRamp.STEP_MILLIS, b.at - a.at)
            assertTrue(b.levelPercent >= a.levelPercent)
            assertTrue(b.kelvin!! >= a.kelvin!!)
        }
        // Half way: about half way in brightness and colour.
        val middle = steps.first { it.at == start + 7 * minute + 30_000L }
        assertEquals(41, middle.levelPercent)
        assertEquals(3_600, middle.kelvin)
    }

    @Test
    fun `without warm to cool the colour is never touched`() {
        val steps = SunriseRamp.plan(start, start + 5 * minute, maxBrightnessPercent = 100, warmToCool = false)
        assertTrue(steps.all { it.kelvin == null })
        assertEquals(100, steps.last().levelPercent)
    }

    @Test
    fun `steps that change nothing are left out (long ramp, low maximum)`() {
        val steps = SunriseRamp.plan(start, start + 60 * minute, maxBrightnessPercent = 5, warmToCool = false)
        // 1..5 percent: only the changes (and the last step) remain.
        assertEquals(listOf(1, 2, 3, 4, 5), steps.map { it.levelPercent }.distinct())
        assertTrue(steps.size < 10)
        assertEquals(start + 60 * minute, steps.last().at)
        steps.zipWithNext().dropLast(1).forEach { (a, b) -> assertTrue(a.levelPercent != b.levelPercent) }
    }

    @Test
    fun `a duration that is not a multiple of 30 s still ends exactly at the alarm`() {
        val end = start + 95_000L
        val steps = SunriseRamp.plan(start, end, maxBrightnessPercent = 60, warmToCool = true)
        assertEquals(listOf(start, start + 30_000L, start + 60_000L, start + 90_000L, end), steps.map { it.at })
        assertEquals(60, steps.last().levelPercent)
    }

    @Test
    fun `late or zero-length ramps jump to the maximum`() {
        assertEquals(listOf(SunriseStep(start, 70, 5_000)), SunriseRamp.plan(start, start, 70, true))
        assertEquals(listOf(SunriseStep(start, 70, null)), SunriseRamp.plan(start, start - minute, 70, false))
    }

    @Test
    fun `the maximum is clamped to 1 to 100`() {
        assertEquals(100, SunriseRamp.plan(start, start + minute, 250, false).last().levelPercent)
        assertEquals(1, SunriseRamp.plan(start, start + minute, 0, false).last().levelPercent)
    }

    @Test
    fun `colour temperatures are rounded to 50 K within 2200 to 5000 K`() {
        assertEquals(2_200, SunriseRamp.kelvinAt(0.0))
        assertEquals(5_000, SunriseRamp.kelvinAt(1.0))
        assertEquals(5_000, SunriseRamp.kelvinAt(2.0))
        (0..100).map { SunriseRamp.kelvinAt(it / 100.0) }.forEach { assertEquals(0, it % 50) }
    }

    @Test
    fun `an alarm's ramp starts now when the pre-alarm fired late, and never earlier than its duration`() {
        val occurrence = start + 30 * minute
        val late = SunriseRamp.planFor(now = start + 25 * minute, occurrenceAt = occurrence, durationMinutes = 15, maxBrightnessPercent = 100, warmToCool = false)
        assertEquals(start + 25 * minute, late.first().at)
        assertEquals(occurrence, late.last().at)
        val early = SunriseRamp.planFor(now = start, occurrenceAt = occurrence, durationMinutes = 15, maxBrightnessPercent = 100, warmToCool = false)
        assertEquals(occurrence - 15 * minute, early.first().at)
    }

    // --- runner ----------------------------------------------------------------------------------

    private class RecordingCommander(var answer: (Int) -> StepResult = { StepResult(1, 0) }) : LightCommander {
        val sent = mutableListOf<Pair<SunriseStep, Boolean>>()
        override suspend fun send(step: SunriseStep, last: Boolean): StepResult {
            sent += step to last
            return answer(sent.size)
        }
    }

    private fun TestScope.runner(commander: LightCommander, pending: () -> Boolean = { true }) =
        SunriseRunner(commander, clock = { currentTime }, stillPending = { pending() })

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `the runner plays every step at its time`() = runTest {
        val commander = RecordingCommander()
        val steps = SunriseRamp.plan(currentTime, currentTime + 2 * minute, 50, true)
        val outcome = runner(commander).run(steps)
        assertEquals(SunriseOutcome.Completed, outcome)
        assertEquals(steps, commander.sent.map { it.first })
        assertEquals(listOf(false, false, false, false, true), commander.sent.map { it.second })
        assertEquals(steps.last().at, currentTime)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `a ring that starts early jumps to full brightness at once`() = runTest {
        val commander = RecordingCommander()
        val steps = SunriseRamp.plan(currentTime, currentTime + 10 * minute, 90, true)
        val runner = runner(commander)
        var outcome: SunriseOutcome? = null
        val job = launch { outcome = runner.run(steps) }
        advanceTimeBy(65_000L)
        runCurrent()
        assertEquals(3, commander.sent.size)
        runner.finishNow.value = true
        runCurrent()
        job.join()
        assertEquals(SunriseOutcome.Completed, outcome)
        assertEquals(steps.last(), commander.sent.last().first)
        assertTrue(commander.sent.last().second)
        assertEquals(4, commander.sent.size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `the ramp stops when the occurrence is no longer pending`() = runTest {
        val commander = RecordingCommander()
        var pending = true
        val steps = SunriseRamp.plan(currentTime, currentTime + 5 * minute, 100, false)
        val runner = runner(commander) { pending }
        var outcome: SunriseOutcome? = null
        val job = launch { outcome = runner.run(steps) }
        advanceTimeBy(31_000L)
        pending = false
        job.join()
        assertEquals(SunriseOutcome.NoLongerPending, outcome)
        assertEquals(2, commander.sent.size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `a credentials problem ends the ramp at once`() = runTest {
        val rejected = SmartThingsException(SmartThingsException.Kind.UNAUTHORIZED, 401)
        val commander = RecordingCommander { StepResult(0, 1, fatal = rejected, error = rejected) }
        val outcome = runner(commander).run(SunriseRamp.plan(currentTime, currentTime + 5 * minute, 100, false))
        assertEquals(SunriseOutcome.Failed(rejected), outcome)
        assertEquals(1, commander.sent.size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `single failures are skipped, three in a row end the ramp`() = runTest {
        val offline = SmartThingsException(SmartThingsException.Kind.NETWORK)
        // Fails on the 2nd step only: the ramp goes on.
        val flaky = RecordingCommander { n -> if (n == 2) StepResult(0, 1, error = offline) else StepResult(1, 0) }
        val steps = SunriseRamp.plan(currentTime, currentTime + 3 * minute, 100, false)
        assertEquals(SunriseOutcome.Completed, runner(flaky).run(steps))
        assertEquals(steps.size, flaky.sent.size)

        val down = RecordingCommander { StepResult(0, 2, error = offline) }
        val outcome = runner(down).run(SunriseRamp.plan(currentTime, currentTime + 3 * minute, 100, false))
        assertEquals(SunriseOutcome.Failed(offline), outcome)
        assertEquals(SunriseRunner.MAX_FAILED_STEPS, down.sent.size)
    }

    @Test
    fun `an empty plan completes`() = runTest {
        assertEquals(SunriseOutcome.Completed, runner(RecordingCommander()).run(emptyList()))
    }
}
