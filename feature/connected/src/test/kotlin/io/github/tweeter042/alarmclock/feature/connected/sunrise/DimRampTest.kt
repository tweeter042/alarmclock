package io.github.tweeter042.alarmclock.feature.connected.sunrise

import io.github.tweeter042.alarmclock.feature.connected.smartthings.LightReading
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DimRampTest {

    private val start = 1_800_000_000_000L
    private val minute = 60_000L

    @Test
    fun `the dim steps down every 30 seconds and ends at the target`() {
        val steps = DimRamp.plan(start, fromPercent = 100, toPercent = 10, durationMillis = 5 * minute)
        assertEquals(10, steps.size)
        assertEquals((1..10).map { start + it * 30_000L }, steps.map { it.at })
        assertEquals(91, steps.first().levelPercent)
        assertEquals(10, steps.last().levelPercent)
        assertEquals(start + 5 * minute, steps.last().at)
        assertTrue(steps.zipWithNext().all { (a, b) -> b.levelPercent < a.levelPercent })
        assertTrue(steps.all { it.kelvin == null })
    }

    @Test
    fun `steps that would change nothing are left out, the last one stays`() {
        val steps = DimRamp.plan(start, fromPercent = 13, toPercent = 10, durationMillis = 5 * minute)
        assertEquals(listOf(12, 11, 10), steps.map { it.levelPercent })
        assertEquals(start + 5 * minute, steps.last().at)
    }

    @Test
    fun `nothing to dim when the lights are not brighter than the target`() {
        assertTrue(DimRamp.plan(start, fromPercent = 10, toPercent = 10, durationMillis = 5 * minute).isEmpty())
        assertTrue(DimRamp.plan(start, fromPercent = 5, toPercent = 10, durationMillis = 5 * minute).isEmpty())
    }

    @Test
    fun `a very short dim still takes one step`() {
        val steps = DimRamp.plan(start, fromPercent = 80, toPercent = 10, durationMillis = 0)
        assertEquals(listOf(SunriseStep(start + 30_000L, 10, null)), steps)
    }

    @Test
    fun `a light is dimmed while it is on and as the dim left it`() {
        val on = { level: Int -> LightReading(on = true, levelPercent = level) }
        assertEquals(DimMove.DIM, DimDecisions.move(on(80), expected = 80, beforeLast = null, target = 71))
        // Bulbs round the level they are given.
        assertEquals(DimMove.DIM, DimDecisions.move(on(70), expected = 71, beforeLast = 80, target = 62))
        // SmartThings may still report the level before the last command.
        assertEquals(DimMove.DIM, DimDecisions.move(on(80), expected = 71, beforeLast = 80, target = 62))
        // Not brighter than this step: it waits for the ramp to reach it.
        assertEquals(DimMove.WAIT, DimDecisions.move(on(40), expected = 40, beforeLast = null, target = 62))
        assertEquals(DimMove.WAIT, DimDecisions.move(on(10), expected = 10, beforeLast = 19, target = 10))
        // No switch reported: on while it has some brightness.
        assertEquals(DimMove.DIM, DimDecisions.move(LightReading(on = null, levelPercent = 50), expected = 50, beforeLast = null, target = 41))
    }

    @Test
    fun `a light that is off, silent or set by hand is left alone`() {
        assertEquals(DimMove.RELEASE, DimDecisions.move(LightReading(on = false, levelPercent = 71), expected = 71, beforeLast = 80, target = 62))
        assertEquals(DimMove.RELEASE, DimDecisions.move(LightReading(on = true, levelPercent = null), expected = 71, beforeLast = 80, target = 62))
        assertEquals(DimMove.RELEASE, DimDecisions.move(LightReading(on = null, levelPercent = 0), expected = 5, beforeLast = null, target = 3))
        // Turned up to read, or down further by hand.
        assertEquals(DimMove.RELEASE, DimDecisions.move(LightReading(on = true, levelPercent = 100), expected = 71, beforeLast = 80, target = 62))
        assertEquals(DimMove.RELEASE, DimDecisions.move(LightReading(on = true, levelPercent = 20), expected = 71, beforeLast = 80, target = 62))
    }

    /** Lights whose readings the test sets; setLevel changes them as a real light would. */
    private class Lights(vararg start: Pair<String, LightReading>) : DimLightsBackend {
        val now = linkedMapOf(*start)
        val sent = mutableListOf<Pair<List<String>, Int>>()
        var readError: Throwable? = null
        var setError: Throwable? = null
        override suspend fun isReady(): Boolean = true
        override suspend fun capabilitiesOf(deviceIds: List<String>): Map<String, Set<String>> = emptyMap()
        override suspend fun read(deviceIds: List<String>): Map<String, Result<LightReading>> =
            deviceIds.associateWith { id -> readError?.let { Result.failure(it) } ?: Result.success(now.getValue(id)) }
        override suspend fun setLevel(deviceIds: List<String>, percent: Int): Map<String, Throwable?> {
            sent += deviceIds to percent
            return deviceIds.associateWith { id -> setError ?: run { now[id] = now.getValue(id).copy(levelPercent = percent); null } }
        }
    }

    private fun step(level: Int) = SunriseStep(start, level, null)

    @Test
    fun `the commander only ever lowers lights and lets go of the ones someone changed`() = runBlocking {
        val lights = Lights("lamp" to LightReading(true, 80), "ceiling" to LightReading(true, 40))
        val commander = DimLightCommander(lights, mapOf("lamp" to 80, "ceiling" to 40))

        assertEquals(StepResult(succeeded = 2, failed = 0), commander.send(step(60), last = false))
        assertEquals(listOf(listOf("lamp") to 60), lights.sent)

        lights.now["lamp"] = LightReading(on = false, levelPercent = 60)
        commander.send(step(30), last = false)
        assertEquals(listOf("ceiling") to 30, lights.sent.last())
        assertEquals(setOf("ceiling"), commander.remaining)

        lights.now["ceiling"] = LightReading(on = true, levelPercent = 90)
        assertEquals(StepResult(succeeded = 0, failed = 0), commander.send(step(10), last = true))
        assertTrue(commander.remaining.isEmpty())
        assertEquals(2, lights.sent.size)
    }

    @Test
    fun `failures are counted, credential problems are fatal`() = runBlocking {
        val lights = Lights("lamp" to LightReading(true, 80))
        val commander = DimLightCommander(lights, mapOf("lamp" to 80))
        lights.setError = SmartThingsException(SmartThingsException.Kind.NETWORK)
        val failed = commander.send(step(60), last = false)
        assertEquals(0, failed.succeeded)
        assertEquals(1, failed.failed)
        assertNull(failed.fatal)
        // A failed command keeps the light: the next step tries again.
        assertEquals(setOf("lamp"), commander.remaining)

        lights.setError = null
        lights.readError = SmartThingsException(SmartThingsException.Kind.UNAUTHORIZED, 401)
        val fatal = commander.send(step(50), last = false)
        assertNotNull(fatal.fatal)
        assertEquals(1, lights.sent.size)
    }
}
