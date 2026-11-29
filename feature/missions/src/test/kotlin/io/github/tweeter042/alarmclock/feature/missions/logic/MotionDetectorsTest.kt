package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Detectors fed with synthetic accelerometer signals at 50 Hz. */
class MotionDetectorsTest {

    private val dt = 20L

    /** A phone lying still with gravity along z, plus sensor noise. */
    private fun still(seconds: Double, noise: Float = 0.15f, seed: Int = 1): List<MotionSample> {
        val random = Random(seed)
        return List((seconds * 1000 / dt).toInt()) { i ->
            MotionSample(random.nextFloat() * noise, random.nextFloat() * noise, GRAVITY + (random.nextFloat() - 0.5f) * noise, i * dt)
        }
    }

    /**
     * [count] shake bursts: the acceleration magnitude jumps by [strength] for 60 ms every
     * [periodMillis]. Gravity (and the burst) is along z, or along x for [axis] 1.
     */
    private fun shakes(count: Int, strength: Float, periodMillis: Long = 400, axis: Int = 0): List<MotionSample> {
        val total = count * periodMillis + 400
        return (0 until (total / dt).toInt()).map { i ->
            val t = i * dt
            val inBurst = t >= 200 && (t - 200) % periodMillis < 60 && (t - 200) / periodMillis < count
            val a = GRAVITY + if (inBurst) strength else 0f
            if (axis == 0) MotionSample(0f, 0f, a, t) else MotionSample(a, 0f, 0f, t)
        }
    }

    /** Walking: vertical bounce at [hz] with [amplitude] m/s², plus noise. */
    private fun walking(seconds: Double, hz: Double = 1.8, amplitude: Float = 3f, seed: Int = 3): List<MotionSample> {
        val random = Random(seed)
        return List((seconds * 1000 / dt).toInt()) { i ->
            val t = i * dt
            val bounce = amplitude * sin(2 * PI * hz * t / 1000.0).toFloat()
            MotionSample(0.3f * (random.nextFloat() - 0.5f), 0.3f * (random.nextFloat() - 0.5f), GRAVITY + bounce + 0.2f * (random.nextFloat() - 0.5f), t)
        }
    }

    private fun ShakeDetector.count(samples: List<MotionSample>) = samples.count(::onSample)
    private fun AccelerometerStepDetector.count(samples: List<MotionSample>) = samples.count(::onSample)

    @Test
    fun aStillPhoneNeverShakesOrWalks() {
        MissionDifficulty.entries.forEach { d -> assertEquals(0, ShakeDetector.forDifficulty(d).count(still(10.0))) }
        assertEquals(0, AccelerometerStepDetector().count(still(10.0)))
    }

    @Test
    fun everyBurstAboveTheThresholdIsOneShake() {
        assertEquals(10, ShakeDetector.forDifficulty(MissionDifficulty.MEDIUM).count(shakes(10, strength = 12f)))
        // Gravity along another axis (phone held upright) changes nothing.
        assertEquals(10, ShakeDetector.forDifficulty(MissionDifficulty.MEDIUM).count(shakes(10, strength = 12f, axis = 1)))
    }

    @Test
    fun thresholdRisesWithDifficulty() {
        val gentle = shakes(8, strength = 7f)
        assertEquals(8, ShakeDetector.forDifficulty(MissionDifficulty.EASY).count(gentle))
        assertEquals(0, ShakeDetector.forDifficulty(MissionDifficulty.MEDIUM).count(gentle))
        val firm = shakes(8, strength = 13f)
        assertEquals(8, ShakeDetector.forDifficulty(MissionDifficulty.HARD).count(firm))
        assertEquals(0, ShakeDetector.forDifficulty(MissionDifficulty.EXPERT).count(firm))
        val thresholds = MissionDifficulty.entries.map(ShakeDetector::thresholdFor)
        assertEquals(thresholds.sorted(), thresholds)
    }

    @Test
    fun peaksCloserThanTheDebounceCountOnce() {
        // Bursts every 120 ms (faster than anyone can shake) are debounced.
        val fast = shakes(10, strength = 15f, periodMillis = 120)
        val counted = ShakeDetector.forDifficulty(MissionDifficulty.EASY).count(fast)
        assertTrue("counted $counted", counted in 4..6)
    }

    @Test
    fun aLongPeakIsOneShakeUntilTheSignalCalmsDown() {
        val samples = (0 until 50).map { i -> MotionSample(0f, 0f, GRAVITY + if (i in 10..30) 14f else 0f, i * dt) }
        assertEquals(1, ShakeDetector.forDifficulty(MissionDifficulty.EASY).count(samples))
    }

    @Test
    fun aSecondShakeNeedsTheSignalToCalmDownFirst() {
        val detector = ShakeDetector.forDifficulty(MissionDifficulty.EASY)
        assertTrue(detector.onSample(MotionSample(0f, 0f, GRAVITY + 10f, 0)))
        // Still shaking hard 300 ms later: the same peak, not a new shake.
        assertFalse(detector.onSample(MotionSample(0f, 0f, GRAVITY + 10f, 300)))
        assertFalse(detector.onSample(MotionSample(0f, 0f, GRAVITY, 320)))
        assertTrue(detector.onSample(MotionSample(0f, 0f, GRAVITY + 10f, 600)))
    }

    @Test
    fun walkingIsCountedStepByStep() {
        // 1.8 steps per second for 20 s = 36 steps.
        val steps = AccelerometerStepDetector().count(walking(20.0))
        assertTrue("counted $steps", steps in 33..37)
    }

    @Test
    fun slowAndBriskWalkingAreCounted() {
        val slow = AccelerometerStepDetector().count(walking(20.0, hz = 1.2, amplitude = 2f))
        assertTrue("slow: $slow", slow in 21..25)
        val brisk = AccelerometerStepDetector().count(walking(20.0, hz = 2.6, amplitude = 4f))
        assertTrue("brisk: $brisk", brisk in 48..53)
    }

    @Test
    fun runningIsCountedButViolentShakingIsNot() {
        val running = AccelerometerStepDetector().count(walking(20.0, hz = 2.0, amplitude = 10f))
        assertTrue("running: $running", running in 38..41)
        listOf(3.0 to 28f, 4.0 to 25f, 6.0 to 20f, 3.0 to 15f).forEach { (hz, amplitude) ->
            val steps = AccelerometerStepDetector().count(walking(10.0, hz = hz, amplitude = amplitude))
            assertTrue("$hz Hz × $amplitude: counted $steps", steps <= 2)
        }
    }

    @Test
    fun movementIsDetectedOnlyWhenThePhoneMoves() {
        val detector = MovementDetector()
        assertEquals(0, still(5.0).count(detector::onSample))
        assertTrue(walking(5.0).count(MovementDetector()::onSample) > 20)
    }
}
