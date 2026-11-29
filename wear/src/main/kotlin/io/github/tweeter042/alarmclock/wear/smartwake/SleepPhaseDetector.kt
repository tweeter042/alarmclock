package io.github.tweeter042.alarmclock.wear.smartwake

import io.github.tweeter042.alarmclock.wear.data.SmartWakeReason
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * One 30-second epoch of sensor data.
 * [movement] is the mean absolute deviation of the acceleration magnitude from its slowly moving
 * gravity baseline (m/s²): ~0.01–0.03 for a still wrist, well above 0.3 when turning over.
 */
data class Epoch(
    val startAt: Long,
    val movement: Double,
    val samples: Int,
    /** Mean heart rate in the epoch (bpm); null without heart-rate data. */
    val heartRate: Double? = null,
)

/**
 * Groups raw accelerometer and heart-rate samples into [epochMillis] epochs (pure, unit tested).
 * Timestamps are on one monotonic clock (sensor event time). Gaps longer than an epoch (batched
 * delivery, sensor pauses) produce no empty epochs.
 */
class EpochAccumulator(private val epochMillis: Long = EPOCH_MILLIS, private val gravityAlpha: Double = 0.9) {
    private var gravity: Double? = null
    private var epochStart: Long? = null
    private var deviationSum = 0.0
    private var samples = 0
    private var heartSum = 0.0
    private var heartSamples = 0

    /** Adds an accelerometer sample; returns the epoch it closed, if any. */
    fun addAcceleration(at: Long, x: Float, y: Float, z: Float): Epoch? {
        val closed = advance(at)
        val magnitude = sqrt((x * x + y * y + z * z).toDouble())
        val baseline = gravity?.let { gravityAlpha * it + (1 - gravityAlpha) * magnitude } ?: magnitude
        gravity = baseline
        deviationSum += abs(magnitude - baseline)
        samples++
        return closed
    }

    /** Adds a heart-rate sample (bpm); implausible values are ignored. */
    fun addHeartRate(at: Long, bpm: Float): Epoch? {
        val closed = advance(at)
        if (bpm in MIN_BPM..MAX_BPM) {
            heartSum += bpm
            heartSamples++
        }
        return closed
    }

    private fun advance(at: Long): Epoch? {
        val start = epochStart
        if (start == null) {
            epochStart = at
            return null
        }
        if (at < start + epochMillis) return null
        val closed = current(start)
        // The next epoch starts at the epoch boundary that contains [at] (gaps are skipped).
        epochStart = start + ((at - start) / epochMillis) * epochMillis
        deviationSum = 0.0
        samples = 0
        heartSum = 0.0
        heartSamples = 0
        return closed
    }

    private fun current(start: Long): Epoch? {
        if (samples == 0 && heartSamples == 0) return null
        return Epoch(
            startAt = start,
            movement = if (samples == 0) 0.0 else deviationSum / samples,
            samples = samples,
            heartRate = if (heartSamples == 0) null else heartSum / heartSamples,
        )
    }

    companion object {
        const val EPOCH_MILLIS = 30_000L
        private const val MIN_BPM = 30f
        private const val MAX_BPM = 220f
    }
}

/**
 * Light-sleep detector for the smart-wake window (pure, unit tested). Two signals:
 * 1. Movement: an epoch with a clear burst of movement right after a quiet period (deep sleep is
 *    still; people move as sleep becomes lighter).
 * 2. Heart rate: the last [Config.heartRateSustainEpochs] epochs are at least
 *    [Config.heartRateRise] above the window's baseline (median of the earlier epochs).
 * Nothing is decided during the first [Config.warmupEpochs] epochs (baseline, settling in).
 */
class SleepPhaseDetector(private val config: Config = Config()) {

    data class Config(
        val quietMovement: Double = 0.08,
        val burstMovement: Double = 0.45,
        val quietEpochs: Int = 6,
        /** Epochs of the quiet period allowed above [quietMovement] (a twitch is not waking up). */
        val allowedRestlessEpochs: Int = 1,
        val warmupEpochs: Int = 4,
        val baselineMinEpochs: Int = 6,
        val heartRateRise: Double = 0.10,
        val heartRateSustainEpochs: Int = 2,
    )

    sealed interface Decision {
        data object Continue : Decision

        data class Wake(val reason: SmartWakeReason) : Decision
    }

    /** [epochs] oldest first, all from this window. */
    fun evaluate(epochs: List<Epoch>): Decision {
        if (epochs.size <= config.warmupEpochs) return Decision.Continue
        if (movementBurst(epochs)) return Decision.Wake(SmartWakeReason.MOVEMENT)
        if (heartRateRise(epochs)) return Decision.Wake(SmartWakeReason.HEART_RATE)
        return Decision.Continue
    }

    private fun movementBurst(epochs: List<Epoch>): Boolean {
        val latest = epochs.last()
        if (latest.samples == 0 || latest.movement < config.burstMovement) return false
        if (epochs.size < config.quietEpochs + 1) return false
        val before = epochs.subList(epochs.size - 1 - config.quietEpochs, epochs.size - 1).filter { it.samples > 0 }
        if (before.size < config.quietEpochs - config.allowedRestlessEpochs) return false
        val restless = before.count { it.movement > config.quietMovement }
        return restless <= config.allowedRestlessEpochs && before.all { it.movement < config.burstMovement }
    }

    private fun heartRateRise(epochs: List<Epoch>): Boolean {
        val sustain = config.heartRateSustainEpochs
        val recent = epochs.takeLast(sustain)
        if (recent.size < sustain || recent.any { it.heartRate == null }) return false
        val baselineValues = epochs.dropLast(sustain).mapNotNull { it.heartRate }
        if (baselineValues.size < config.baselineMinEpochs) return false
        val baseline = median(baselineValues)
        val threshold = baseline * (1 + config.heartRateRise)
        return recent.all { it.heartRate!! >= threshold }
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }
}
