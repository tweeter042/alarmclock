package io.github.tweeter042.alarmclock.feature.connected.sunrise

import io.github.tweeter042.alarmclock.feature.connected.smartthings.LightReading
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The bedtime dim (pure): the sunrise ramp the other way round. From the brightest light's level
 * down to the target, one step every [STEP_MILLIS] over the duration. A step's level is a ceiling:
 * a light brighter than it goes down to it, a dimmer one waits until the ramp reaches it, so every
 * light ends at the target together and none is ever made brighter. Steps that would not lower
 * the level are left out; only the last one, at the end, reaches the target. Played by
 * [SunriseRunner] with a [DimLightCommander].
 */
internal object DimRamp {
    const val STEP_MILLIS: Long = SunriseRamp.STEP_MILLIS

    /** Nothing to do when [fromPercent] is not above [toPercent]. */
    fun plan(startAt: Long, fromPercent: Int, toPercent: Int, durationMillis: Long): List<SunriseStep> {
        val to = toPercent.coerceIn(1, 100)
        val from = fromPercent.coerceIn(1, 100)
        if (from <= to) return emptyList()
        val duration = durationMillis.coerceAtLeast(STEP_MILLIS)
        val end = startAt + duration
        val count = ceil(duration / STEP_MILLIS.toDouble()).toInt()
        val steps = ArrayList<SunriseStep>(count)
        var previous = from
        for (i in 1..count) {
            val at = if (i == count) end else startAt + i * STEP_MILLIS
            // Rounded up (whole numbers, exact): only the last step reaches the target.
            val level = to + (((from - to).toLong() * (end - at) + duration - 1) / duration).toInt()
            if (level < previous) {
                steps += SunriseStep(at, level, kelvin = null)
                previous = level
            }
        }
        return steps
    }
}

/** What one step of the bedtime dim does with one light. */
internal enum class DimMove {
    /** Brighter than the step's level: set it to that level. */
    DIM,

    /** Not brighter than the step's level: wait until the ramp reaches it. */
    WAIT,

    /** Off, not reporting its level, or set by someone else: leave it alone from now on. */
    RELEASE,
}

/** How the bedtime dim treats a light at each step (pure). */
internal object DimDecisions {
    /** Levels within this many percent of what the dim set count as unchanged (bulbs round). */
    const val TOLERANCE_PERCENT = 3

    /**
     * @param reading the light now.
     * @param expected the level the dim set last, or found when it started.
     * @param beforeLast the level before the dim's last command: SmartThings may not report the
     *   new level yet, which is no sign that someone changed it.
     * @param target this step's level.
     */
    fun move(reading: LightReading, expected: Int, beforeLast: Int?, target: Int): DimMove {
        val level = reading.levelPercent ?: return DimMove.RELEASE
        if (!reading.isOn) return DimMove.RELEASE
        val asLeft = abs(level - expected) <= TOLERANCE_PERCENT || (beforeLast != null && abs(level - beforeLast) <= TOLERANCE_PERCENT)
        if (!asLeft) return DimMove.RELEASE
        return if (level > target) DimMove.DIM else DimMove.WAIT
    }
}
