package io.github.tweeter042.alarmclock.feature.connected.sunrise

import kotlin.math.ceil
import kotlin.math.roundToInt

/** One change of the lights during a sunrise. */
internal data class SunriseStep(
    /** Epoch millis. */
    val at: Long,
    /** 1..100. */
    val levelPercent: Int,
    /** Colour temperature, or null when the ramp does not change colour. */
    val kelvin: Int?,
)

/**
 * The sunrise light ramp (pure): from [START_LEVEL] % warm light to the alarm's maximum
 * brightness (and, with warm-to-cool, from [WARM_KELVIN] to [COOL_KELVIN]) between the start of
 * the sunrise and the alarm time, one step every [STEP_MILLIS]. Steps that would not change
 * anything are left out, the first and the last step are always present.
 */
internal object SunriseRamp {
    const val STEP_MILLIS: Long = 30_000L
    const val START_LEVEL: Int = 1
    const val WARM_KELVIN: Int = 2_200
    const val COOL_KELVIN: Int = 5_000

    /** Colour temperatures are rounded to this many kelvin (bulbs ignore finer changes). */
    private const val KELVIN_ROUNDING = 50

    /**
     * @param startAt when the ramp starts (usually now).
     * @param endAt the alarm time: the last step reaches the maximum exactly then.
     * @param maxBrightnessPercent the alarm's maximum (clamped to 1..100).
     */
    fun plan(startAt: Long, endAt: Long, maxBrightnessPercent: Int, warmToCool: Boolean): List<SunriseStep> {
        val max = maxBrightnessPercent.coerceIn(START_LEVEL, 100)
        if (endAt <= startAt) return listOf(SunriseStep(startAt, max, if (warmToCool) COOL_KELVIN else null))
        val duration = endAt - startAt
        val count = ceil(duration / STEP_MILLIS.toDouble()).toInt().coerceAtLeast(1)
        val steps = ArrayList<SunriseStep>(count + 1)
        for (i in 0..count) {
            val at = if (i == count) endAt else startAt + i * STEP_MILLIS
            val fraction = (at - startAt).toDouble() / duration
            steps += SunriseStep(at, levelAt(fraction, max), if (warmToCool) kelvinAt(fraction) else null)
        }
        return steps.filterIndexed { index, step ->
            index == 0 || index == steps.lastIndex || step.levelPercent != steps[index - 1].levelPercent || step.kelvin != steps[index - 1].kelvin
        }
    }

    /** Brightness at [fraction] (0..1) of the ramp. */
    fun levelAt(fraction: Double, max: Int): Int {
        val f = fraction.coerceIn(0.0, 1.0)
        return (START_LEVEL + (max - START_LEVEL) * f).roundToInt().coerceIn(START_LEVEL, max)
    }

    /** Colour temperature at [fraction] (0..1) of the ramp, warm to cool. */
    fun kelvinAt(fraction: Double): Int {
        val f = fraction.coerceIn(0.0, 1.0)
        val raw = WARM_KELVIN + (COOL_KELVIN - WARM_KELVIN) * f
        return ((raw / KELVIN_ROUNDING).roundToInt() * KELVIN_ROUNDING).coerceIn(WARM_KELVIN, COOL_KELVIN)
    }

    /**
     * The ramp of an alarm: it starts now (the pre-alarm may fire late) and never lasts longer
     * than [durationMinutes] before [occurrenceAt].
     */
    fun planFor(now: Long, occurrenceAt: Long, durationMinutes: Int, maxBrightnessPercent: Int, warmToCool: Boolean): List<SunriseStep> {
        val earliest = occurrenceAt - durationMinutes.coerceAtLeast(0) * 60_000L
        return plan(maxOf(now, earliest), occurrenceAt, maxBrightnessPercent, warmToCool)
    }
}
