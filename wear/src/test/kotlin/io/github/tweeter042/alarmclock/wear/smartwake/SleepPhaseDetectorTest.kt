package io.github.tweeter042.alarmclock.wear.smartwake

import io.github.tweeter042.alarmclock.wear.data.SmartWakeReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class SleepPhaseDetectorTest {
    private val detector = SleepPhaseDetector()
    private val random = Random(42)

    private fun epoch(i: Int, movement: Double, hr: Double? = null) = Epoch(startAt = i * 30_000L, movement = movement, samples = 300, heartRate = hr)

    /** Deep sleep: a still wrist with sensor noise. */
    private fun quiet(i: Int, hr: Double? = null) = epoch(i, 0.01 + random.nextDouble(0.03), hr)

    private fun decide(epochs: List<Epoch>) = detector.evaluate(epochs)

    @Test
    fun `a movement burst after a quiet period is light sleep`() {
        val epochs = (0 until 12).map { quiet(it) } + epoch(12, 0.9)
        assertEquals(SleepPhaseDetector.Decision.Wake(SmartWakeReason.MOVEMENT), decide(epochs))
    }

    @Test
    fun `one twitch during the quiet period still counts as quiet`() {
        val epochs = (0 until 12).map { if (it == 9) epoch(it, 0.2) else quiet(it) } + epoch(12, 0.7)
        assertEquals(SleepPhaseDetector.Decision.Wake(SmartWakeReason.MOVEMENT), decide(epochs))
    }

    @Test
    fun `constant tossing is not a burst after quiet`() {
        val epochs = (0 until 14).map { epoch(it, 0.3 + random.nextDouble(0.6)) }
        assertEquals(SleepPhaseDetector.Decision.Continue, decide(epochs))
    }

    @Test
    fun `small movements stay below the burst threshold`() {
        val epochs = (0 until 12).map { quiet(it) } + epoch(12, 0.2)
        assertEquals(SleepPhaseDetector.Decision.Continue, decide(epochs))
    }

    @Test
    fun `nothing is decided during the warm-up`() {
        val epochs = (0 until 3).map { quiet(it) } + epoch(3, 1.2)
        assertEquals(SleepPhaseDetector.Decision.Continue, decide(epochs))
    }

    @Test
    fun `heart rate rising ten percent above the window baseline is light sleep`() {
        val baseline = (0 until 10).map { quiet(it, hr = 54.0 + sin(it * PI / 3)) }
        val rising = listOf(quiet(10, hr = 60.5), quiet(11, hr = 61.0))
        assertEquals(SleepPhaseDetector.Decision.Wake(SmartWakeReason.HEART_RATE), decide(baseline + rising))
    }

    @Test
    fun `a single heart-rate spike or a small rise is not enough`() {
        val baseline = (0 until 10).map { quiet(it, hr = 55.0) }
        assertEquals(SleepPhaseDetector.Decision.Continue, decide(baseline + quiet(10, hr = 66.0) + quiet(11, hr = 55.0)))
        assertEquals(SleepPhaseDetector.Decision.Continue, decide(baseline + quiet(10, hr = 59.0) + quiet(11, hr = 59.5)))
    }

    @Test
    fun `heart rate needs a baseline first`() {
        val short = (0 until 5).map { quiet(it, hr = 55.0) } + quiet(5, hr = 70.0) + quiet(6, hr = 71.0)
        assertEquals(SleepPhaseDetector.Decision.Continue, decide(short))
    }

    @Test
    fun `without heart rate only movement decides`() {
        val epochs = (0 until 20).map { quiet(it) }
        assertEquals(SleepPhaseDetector.Decision.Continue, decide(epochs))
    }

    @Test
    fun `samples are grouped into 30-second epochs`() {
        val accumulator = EpochAccumulator()
        val closed = mutableListOf<Epoch>()
        // 10 Hz for 95 s: a still wrist, then shaking from 60 s on.
        for (i in 0 until 950) {
            val t = i * 100L
            val z = if (t >= 60_000L) 9.81f + if (i % 2 == 0) 3f else -3f else 9.81f
            accumulator.addAcceleration(t, 0f, 0.1f, z)?.let { closed += it }
            if (i % 10 == 0) accumulator.addHeartRate(t, 58f)?.let { closed += it }
        }
        assertEquals(3, closed.size)
        assertEquals(listOf(0L, 30_000L, 60_000L), closed.map { it.startAt })
        assertEquals(300, closed[0].samples)
        assertEquals(58.0, closed[0].heartRate!!, 0.001)
        assert(closed[0].movement < 0.05) { "still wrist: ${closed[0].movement}" }
        assert(closed[2].movement > 0.45) { "shaking: ${closed[2].movement}" }
    }

    @Test
    fun `gaps in the samples produce no empty epochs`() {
        val accumulator = EpochAccumulator()
        assertNull(accumulator.addAcceleration(0L, 0f, 0f, 9.81f))
        assertNull(accumulator.addAcceleration(10_000L, 0f, 0f, 9.81f))
        // Nothing for two minutes, then a sample: only the first epoch closes.
        val closed = accumulator.addAcceleration(150_000L, 0f, 0f, 9.81f)
        assertNotNull(closed)
        assertEquals(0L, closed!!.startAt)
        assertEquals(2, closed.samples)
        val next = accumulator.addAcceleration(181_000L, 0f, 0f, 9.81f)
        assertEquals(150_000L, next!!.startAt)
    }

    @Test
    fun `implausible heart rates are ignored`() {
        val accumulator = EpochAccumulator()
        accumulator.addHeartRate(0L, 0f)
        accumulator.addHeartRate(1_000L, 250f)
        accumulator.addHeartRate(2_000L, 60f)
        val closed = accumulator.addHeartRate(31_000L, 60f)!!
        assertEquals(60.0, closed.heartRate!!, 0.001)
    }
}
