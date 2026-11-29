package io.github.tweeter042.alarmclock.feature.ringing.logic

import kotlin.math.pow
import kotlin.math.roundToInt

/** Colours of the simulated sky (ARGB). */
data class SkyColors(val zenith: Int, val horizon: Int, val sun: Int)

/**
 * The sunrise simulation (pure, unit tested): how far along it is, how bright the screen is and
 * what the sky looks like.
 *
 * The light is the point of a sunrise alarm, so its colours are a physical simulation (night
 * blue → deep red → orange → warm yellow → daylight) rather than theme colours; the controls on
 * top of it are regular themed components.
 */
object SunriseMath {

    /** Lowest window brightness (the screen is on, but barely). */
    const val MIN_BRIGHTNESS = 0.01f

    private const val MINUTE = 60_000L
    private const val MAX_MINUTES = 120

    /** When the light starts: [durationMinutes] before the alarm at [occurrenceAt]. */
    fun startAt(occurrenceAt: Long, durationMinutes: Int): Long =
        occurrenceAt - durationMinutes.coerceIn(1, MAX_MINUTES) * MINUTE

    /** 0 at [startAt] … 1 at [endAt] (the alarm), clamped. */
    fun progress(now: Long, startAt: Long, endAt: Long): Float {
        if (endAt <= startAt) return 1f
        return ((now - startAt).toDouble() / (endAt - startAt)).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Window brightness for [progress]: from [MIN_BRIGHTNESS] to [maxPercent] % on a quadratic
     * curve, so the room stays dark for a long time and brightens faster near the alarm, the way
     * daylight does (and the eye perceives brightness roughly logarithmically).
     */
    fun brightness(progress: Float, maxPercent: Int): Float {
        val max = (maxPercent.coerceIn(1, 100) / 100f).coerceAtLeast(MIN_BRIGHTNESS)
        val p = progress.coerceIn(0f, 1f)
        return MIN_BRIGHTNESS + (max - MIN_BRIGHTNESS) * p * p
    }

    /** Sky at [progress]. [warmToCool] ends in cool daylight, otherwise in warm white. */
    fun sky(progress: Float, warmToCool: Boolean = true): SkyColors {
        val frames = if (warmToCool) COOL_FRAMES else WARM_FRAMES
        val p = progress.coerceIn(0f, 1f)
        val upper = frames.indexOfFirst { it.at >= p }.coerceAtLeast(1)
        val a = frames[upper - 1]
        val b = frames[upper]
        val t = if (b.at <= a.at) 1f else (p - a.at) / (b.at - a.at)
        return SkyColors(
            zenith = mixLinear(a.colors.zenith, b.colors.zenith, t),
            horizon = mixLinear(a.colors.horizon, b.colors.horizon, t),
            sun = mixLinear(a.colors.sun, b.colors.sun, t),
        )
    }

    /** The sky colour [fraction] of the way from the top (0) to the horizon (1). */
    fun skyAt(sky: SkyColors, fraction: Float): Int = mixLinear(sky.zenith, sky.horizon, fraction.coerceIn(0f, 1f))

    /**
     * Height of the sun's centre as a fraction of the screen height from the top: below the
     * bottom edge at the start (only its glow shows), clearly up at the end.
     */
    fun sunCenterY(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val eased = p * p * (3f - 2f * p)
        return SUN_START_Y + (SUN_END_Y - SUN_START_Y) * eased
    }

    /** True when dark text reads better than white text on [argb]. */
    fun prefersDarkContent(argb: Int): Boolean {
        val l = luminance(argb)
        val onWhiteText = (1.0 + 0.05) / (l + 0.05)
        val onBlackText = (l + 0.05) / 0.05
        return onBlackText > onWhiteText
    }

    /** WCAG relative luminance of an ARGB colour (alpha ignored). */
    fun luminance(argb: Int): Double {
        val r = toLinear(((argb shr 16) and 0xFF) / 255.0)
        val g = toLinear(((argb shr 8) and 0xFF) / 255.0)
        val b = toLinear((argb and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** Mixes two opaque colours in linear light (no muddy midpoints). */
    fun mixLinear(from: Int, to: Int, fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f).toDouble()
        fun channel(shift: Int): Int {
            val a = toLinear(((from shr shift) and 0xFF) / 255.0)
            val b = toLinear(((to shr shift) and 0xFF) / 255.0)
            return (toSrgb(a + (b - a) * t) * 255.0).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private fun toLinear(c: Double): Double = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun toSrgb(c: Double): Double = if (c <= 0.0031308) c * 12.92 else 1.055 * c.pow(1.0 / 2.4) - 0.055

    private const val SUN_START_Y = 1.12f
    /** Low enough to stay below the clock and the alarm time, above the button. */
    private const val SUN_END_Y = 0.8f

    private class Frame(val at: Float, val colors: SkyColors)

    private val NIGHT = Frame(0f, SkyColors(zenith = 0xFF050816.toInt(), horizon = 0xFF141D45.toInt(), sun = 0xFF5C2238.toInt()))
    private val DEEP_RED = Frame(0.25f, SkyColors(zenith = 0xFF140F33.toInt(), horizon = 0xFF7A1B2C.toInt(), sun = 0xFFB52F35.toInt()))
    private val ORANGE = Frame(0.5f, SkyColors(zenith = 0xFF3E2250.toInt(), horizon = 0xFFE5652D.toInt(), sun = 0xFFFF8A3A.toInt()))
    private val WARM_YELLOW = Frame(0.75f, SkyColors(zenith = 0xFFE9A07E.toInt(), horizon = 0xFFFFCF73.toInt(), sun = 0xFFFFDB7E.toInt()))
    private val DAYLIGHT_COOL = Frame(1f, SkyColors(zenith = 0xFFD3E8FF.toInt(), horizon = 0xFFFFF9EE.toInt(), sun = 0xFFFFEFB0.toInt()))
    private val DAYLIGHT_WARM = Frame(1f, SkyColors(zenith = 0xFFFFE3BA.toInt(), horizon = 0xFFFFF5DE.toInt(), sun = 0xFFFFE9A6.toInt()))

    private val COOL_FRAMES = listOf(NIGHT, DEEP_RED, ORANGE, WARM_YELLOW, DAYLIGHT_COOL)
    private val WARM_FRAMES = listOf(NIGHT, DEEP_RED, ORANGE, WARM_YELLOW, DAYLIGHT_WARM)
}
