package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import kotlin.math.abs
import kotlin.math.sqrt

/** Standard gravity in m/s². */
const val GRAVITY: Float = 9.80665f

/** One accelerometer reading (m/s², including gravity). */
data class MotionSample(val x: Float, val y: Float, val z: Float, val timestampMillis: Long) {
    val magnitude: Float get() = sqrt(x * x + y * y + z * z)
}

/**
 * Counts shakes from accelerometer samples. A shake is a peak where the acceleration magnitude
 * deviates from gravity by at least [threshold] m/s² (orientation does not matter). After a peak
 * the detector re-arms only once the signal has calmed below `threshold × rearmFraction`, and
 * peaks closer than [minIntervalMillis] count once, so one back-and-forth motion is one shake.
 */
class ShakeDetector(
    val threshold: Float,
    private val minIntervalMillis: Long = 250L,
    private val rearmFraction: Float = 0.5f,
) {
    private var armed = true
    private var lastShakeAt = Long.MIN_VALUE / 2

    /** Feeds one sample; returns true when it completes a new shake. */
    fun onSample(sample: MotionSample): Boolean {
        val excess = abs(sample.magnitude - GRAVITY)
        if (!armed) {
            if (excess < threshold * rearmFraction) armed = true
            return false
        }
        if (excess >= threshold && sample.timestampMillis - lastShakeAt >= minIntervalMillis) {
            armed = false
            lastShakeAt = sample.timestampMillis
            return true
        }
        return false
    }

    fun reset() {
        armed = true
        lastShakeAt = Long.MIN_VALUE / 2
    }

    companion object {
        /** m/s² above (or below) gravity needed per shake: gentle for EASY, vigorous for EXPERT. */
        fun thresholdFor(difficulty: MissionDifficulty): Float = when (difficulty) {
            MissionDifficulty.EASY -> 6f
            MissionDifficulty.MEDIUM -> 9f
            MissionDifficulty.HARD -> 12f
            MissionDifficulty.EXPERT -> 15f
        }

        fun forDifficulty(difficulty: MissionDifficulty) = ShakeDetector(thresholdFor(difficulty))
    }
}

/**
 * Step counting from the accelerometer, used when the hardware step detector is missing or the
 * "physical activity" permission is denied.
 *
 * The magnitude is smoothed, a slowly adapting baseline (gravity + sensor bias) is subtracted and
 * every peak above [threshold] that is followed by a valley counts as a step, provided it comes at
 * a walking cadence ([minStepIntervalMillis]). A peak whose raw acceleration strays more than
 * [maxAmplitude] m/s² from gravity is shaking, not walking, and is ignored.
 */
class AccelerometerStepDetector(
    private val threshold: Float = 1.0f,
    private val minStepIntervalMillis: Long = 280L,
    private val maxAmplitude: Float = 14f,
) {
    private var smoothed = Float.NaN
    private var baseline = Float.NaN
    private var inPeak = false
    private var rawPeak = 0f
    private var lastStepAt = Long.MIN_VALUE / 2

    /** Feeds one sample; returns true when a step has just been detected. */
    fun onSample(sample: MotionSample): Boolean {
        val m = sample.magnitude
        if (smoothed.isNaN()) {
            smoothed = m
            baseline = m
            return false
        }
        smoothed += SMOOTHING * (m - smoothed)
        baseline += BASELINE_RATE * (smoothed - baseline)
        val signal = smoothed - baseline

        val raw = abs(m - GRAVITY)
        if (!inPeak) {
            if (signal > threshold) {
                inPeak = true
                rawPeak = raw
            }
            return false
        }
        if (raw > rawPeak) rawPeak = raw
        // The peak ends once the signal has fallen back below the baseline (the valley).
        if (signal < 0f) {
            inPeak = false
            val tooViolent = rawPeak > maxAmplitude
            val tooSoon = sample.timestampMillis - lastStepAt < minStepIntervalMillis
            if (!tooViolent && !tooSoon) {
                lastStepAt = sample.timestampMillis
                return true
            }
        }
        return false
    }

    private companion object {
        /** Exponential smoothing of the raw magnitude (≈ 50 Hz input). */
        const val SMOOTHING = 0.35f
        /** Very slow baseline so gravity and bias are removed but steps are not. */
        const val BASELINE_RATE = 0.02f
    }
}

/**
 * Detects that the phone is being carried or handled, used to keep the alarm quiet while the user
 * walks to a QR code or photo object with the camera open. Movement = the acceleration strays more
 * than [threshold] m/s² from its recent average (a phone lying still only shows sensor noise).
 */
class MovementDetector(private val threshold: Float = 1.0f) {
    private var ax = Float.NaN
    private var ay = 0f
    private var az = 0f

    fun onSample(sample: MotionSample): Boolean {
        if (ax.isNaN()) {
            ax = sample.x
            ay = sample.y
            az = sample.z
            return false
        }
        val dx = sample.x - ax
        val dy = sample.y - ay
        val dz = sample.z - az
        ax += AVERAGING * dx
        ay += AVERAGING * dy
        az += AVERAGING * dz
        return sqrt(dx * dx + dy * dy + dz * dz) >= threshold
    }

    private companion object {
        const val AVERAGING = 0.1f
    }
}
