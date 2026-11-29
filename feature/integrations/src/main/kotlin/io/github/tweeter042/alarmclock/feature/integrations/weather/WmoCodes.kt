package io.github.tweeter042.alarmclock.feature.integrations.weather

import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition

/**
 * WMO weather interpretation codes (WMO 4677 "present weather", 0–99) → [WeatherCondition].
 *
 * Open-Meteo uses a subset (0, 1, 2, 3, 45, 48, 51–57, 61–67, 71–77, 80–86, 95–99); every other
 * code of the table is mapped by its WMO meaning so data from other sources still makes sense.
 * Codes outside 0–99 are [WeatherCondition.UNKNOWN].
 */
object WmoCodes {

    fun condition(code: Int): WeatherCondition = when (code) {
        // Open-Meteo subset.
        0, 1 -> WeatherCondition.CLEAR // clear sky, mainly clear
        2 -> WeatherCondition.PARTLY_CLOUDY
        3 -> WeatherCondition.CLOUDY // overcast
        45, 48 -> WeatherCondition.FOG // fog, depositing rime fog
        51, 53, 55 -> WeatherCondition.DRIZZLE // light, moderate, dense drizzle
        56, 57 -> WeatherCondition.DRIZZLE // freezing drizzle
        61, 63 -> WeatherCondition.RAIN // slight, moderate rain
        65 -> WeatherCondition.HEAVY_RAIN
        66 -> WeatherCondition.RAIN // light freezing rain
        67 -> WeatherCondition.HEAVY_RAIN // heavy freezing rain
        71, 73, 75, 77 -> WeatherCondition.SNOW // snowfall, snow grains
        80, 81 -> WeatherCondition.RAIN // slight, moderate rain showers
        82 -> WeatherCondition.HEAVY_RAIN // violent rain showers
        85, 86 -> WeatherCondition.SNOW // snow showers
        95, 96, 99 -> WeatherCondition.THUNDERSTORM // thunderstorm (with hail)
        // The rest of WMO 4677.
        in 4..10 -> WeatherCondition.FOG // smoke, haze, dust, sand, mist
        11, 12 -> WeatherCondition.FOG // shallow fog
        13, 17, 29 -> WeatherCondition.THUNDERSTORM // lightning, thunder without precipitation, recent thunderstorm
        in 14..16 -> WeatherCondition.RAIN // precipitation in sight
        18, 19 -> WeatherCondition.CLOUDY // squalls, funnel clouds
        20 -> WeatherCondition.DRIZZLE // recent drizzle
        21, 24, 25 -> WeatherCondition.RAIN // recent rain, freezing rain, showers
        22, 23, 26, 27 -> WeatherCondition.SNOW // recent snow, sleet, snow showers, hail
        28 -> WeatherCondition.FOG // recent fog
        in 30..35 -> WeatherCondition.FOG // dust storm, sand storm
        in 36..39 -> WeatherCondition.SNOW // blowing / drifting snow
        in 40..44, 46, 47, 49 -> WeatherCondition.FOG
        50, 52, 54 -> WeatherCondition.DRIZZLE // intermittent drizzle
        58, 59 -> WeatherCondition.RAIN // drizzle and rain
        60, 62 -> WeatherCondition.RAIN // intermittent slight / moderate rain
        64 -> WeatherCondition.HEAVY_RAIN // intermittent heavy rain
        68, 69 -> WeatherCondition.RAIN // rain and snow
        70, 72, 74, 76, 78, 79 -> WeatherCondition.SNOW // intermittent snow, ice prisms, star crystals, ice pellets
        83, 84 -> WeatherCondition.RAIN // showers of rain and snow
        in 87..90 -> WeatherCondition.SNOW // showers of snow pellets / hail
        91, 92 -> WeatherCondition.RAIN // rain after a recent thunderstorm
        93, 94 -> WeatherCondition.SNOW // snow or hail after a recent thunderstorm
        97, 98 -> WeatherCondition.THUNDERSTORM
        else -> WeatherCondition.UNKNOWN
    }

    /** Conditions that count as "wet" (used for rain-related summaries). */
    fun isWet(condition: WeatherCondition): Boolean = condition in WET

    private val WET = setOf(
        WeatherCondition.DRIZZLE,
        WeatherCondition.RAIN,
        WeatherCondition.HEAVY_RAIN,
        WeatherCondition.THUNDERSTORM,
        WeatherCondition.SNOW,
    )
}
