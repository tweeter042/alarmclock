package io.github.tweeter042.alarmclock.feature.integrations.weather

import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import kotlin.math.roundToInt

/** Temperatures are stored in °C; shown and spoken in the user's unit. */
object Temperatures {
    fun convert(celsius: Double, unit: TemperatureUnit): Double = when (unit) {
        TemperatureUnit.CELSIUS -> celsius
        TemperatureUnit.FAHRENHEIT -> celsius * 9.0 / 5.0 + 32.0
    }

    /** Whole degrees (−0 shows as 0). */
    fun rounded(celsius: Double, unit: TemperatureUnit): Int = convert(celsius, unit).roundToInt().let { if (it == 0) 0 else it }
}
