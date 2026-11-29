package io.github.tweeter042.alarmclock.feature.alarms.model

import kotlin.math.roundToInt

/**
 * Volume arithmetic of the sound preview, matching how the engine rings (pure; unit tested):
 * with "override system volume" the alarm stream is set to `volumePercent` of its maximum and the
 * player plays at full gain; without it the stream is left alone and the player gain is
 * `volumePercent / 100`.
 */
object PreviewVolume {
    /** Alarm-stream index for [volumePercent] of [maxIndex]: rounded, never below max(1, [minIndex]). */
    fun streamIndexFor(volumePercent: Int, minIndex: Int, maxIndex: Int): Int {
        if (maxIndex <= 0) return 0
        val floor = maxOf(1, minIndex).coerceAtMost(maxIndex)
        val wanted = (volumePercent.coerceIn(0, 100) / 100f * maxIndex).roundToInt()
        return wanted.coerceIn(floor, maxIndex)
    }

    /** Player gain (0..1). */
    fun playerGain(volumePercent: Int, overrideSystemVolume: Boolean): Float =
        if (overrideSystemVolume) 1f else (volumePercent.coerceIn(1, 100) / 100f)
}
