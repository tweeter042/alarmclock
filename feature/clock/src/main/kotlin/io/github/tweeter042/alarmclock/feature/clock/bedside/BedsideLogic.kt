package io.github.tweeter042.alarmclock.feature.clock.bedside

import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import kotlin.math.roundToInt

/**
 * Burn-in protection of the night clock: once a minute the content moves to another spot of a
 * 3 × 3 grid around the centre, in an order where consecutive spots are never the same (pure).
 */
object BurnInShift {
    /** Spots as fractions (−1…1) of the largest shift. */
    private val SPOTS: List<Pair<Float, Float>> = listOf(
        0f to 0f, 1f to -1f, -1f to 0f, 0f to 1f, 1f to 0f, -1f to -1f, 0f to -1f, 1f to 1f, -1f to 1f,
    )

    val spotCount: Int get() = SPOTS.size

    /** The spot for the minute containing [epochMillis]. */
    fun fraction(epochMillis: Long): Pair<Float, Float> = SPOTS[Math.floorMod(Math.floorDiv(epochMillis, MINUTE), SPOTS.size.toLong()).toInt()]

    private const val MINUTE = 60_000L
}

/** Brightness and weather rules of the night clock (pure). */
object BedsideMath {
    /** Lowest window brightness the slider reaches (0 would mean "system default" for some devices). */
    const val MIN_BRIGHTNESS = 0.01f
    const val DEFAULT_BRIGHTNESS = 0.05f

    /** Cached weather older than this is not shown. */
    const val WEATHER_MAX_AGE_MILLIS = 6 * 60 * 60 * 1000L

    fun clampBrightness(value: Float): Float = if (value.isNaN()) DEFAULT_BRIGHTNESS else value.coerceIn(MIN_BRIGHTNESS, 1f)

    /** Extra dimming of the clock itself at the low end of the slider (OLED pixels emit less). */
    fun contentAlpha(brightness: Float): Float = 0.55f + 0.45f * clampBrightness(brightness)

    /** The weather to show at [now], or null when there is none, it is off, or it is too old. */
    fun visibleWeather(snapshot: WeatherSnapshot?, enabled: Boolean, now: Long): WeatherSnapshot? =
        snapshot?.takeIf { enabled && now - it.fetchedAt in 0..WEATHER_MAX_AGE_MILLIS }

    /** [celsius] in the user's [unit], whole degrees. */
    fun degrees(celsius: Double, unit: TemperatureUnit): Int = when (unit) {
        TemperatureUnit.CELSIUS -> celsius.roundToInt()
        TemperatureUnit.FAHRENHEIT -> (celsius * 9.0 / 5.0 + 32.0).roundToInt()
    }

    /** True for an alarm in the next 24 hours (shown as a plain time on the night clock). */
    fun isWithinDay(triggerAt: Long, now: Long): Boolean = triggerAt - now in 0 until DAY

    private const val DAY = 24 * 60 * 60 * 1000L
}
