package io.github.tweeter042.alarmclock.feature.ringing.logic

import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import kotlin.math.roundToInt

/** Temperature display (pure). */
object WeatherMath {
    /** [celsius] in the user's [unit], rounded to whole degrees. */
    fun degrees(celsius: Double, unit: TemperatureUnit): Int = when (unit) {
        TemperatureUnit.CELSIUS -> celsius.roundToInt()
        TemperatureUnit.FAHRENHEIT -> (celsius * 9.0 / 5.0 + 32.0).roundToInt()
    }
}
