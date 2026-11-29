package io.github.tweeter042.alarmclock.feature.integrations.weather

import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.feature.integrations.common.ParseException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.roundToInt

/** One hour of the forecast (start of the hour, epoch millis). */
@Serializable
data class HourlyPoint(
    val startMillis: Long,
    val weatherCode: Int,
    /** 0..100, null when the model has no value for that hour. */
    val precipitationChance: Int? = null,
)

/** A parsed Open-Meteo forecast: the current snapshot (without place name) and the hourly forecast. */
data class Forecast(
    val snapshot: WeatherSnapshot,
    val hourly: List<HourlyPoint>,
    /** IANA zone of the forecast location (from `timezone=auto`), if Open-Meteo sent one. */
    val zoneId: String?,
)

/**
 * Open-Meteo (https://open-meteo.com, no API key, CC BY 4.0): request URLs and response parsing.
 * Pure (no I/O), unit tested with recorded JSON.
 */
object OpenMeteo {
    const val FORECAST_BASE = "https://api.open-meteo.com/v1/forecast"
    const val GEOCODING_BASE = "https://geocoding-api.open-meteo.com/v1/search"

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        isLenient = true
    }

    fun forecastUrl(latitude: Double, longitude: Double): String =
        FORECAST_BASE +
            "?latitude=${coordinate(latitude)}&longitude=${coordinate(longitude)}" +
            "&current=temperature_2m,apparent_temperature,weather_code,is_day" +
            "&hourly=weather_code,precipitation_probability" +
            "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&timezone=auto&forecast_days=2"

    fun geocodingUrl(query: String, languageTag: String, count: Int = 10): String =
        GEOCODING_BASE +
            "?name=${URLEncoder.encode(query.trim(), Charsets.UTF_8)}" +
            "&count=$count" +
            "&language=${if (languageTag.startsWith("th", ignoreCase = true)) "th" else "en"}" +
            "&format=json"

    /** Four decimals ≈ 11 m: plenty for weather, and no more precision than needed leaves the phone. */
    private fun coordinate(value: Double): String = String.format(Locale.ROOT, "%.4f", value)

    /** Parses a forecast response; [fetchedAt] is stored in the snapshot. Throws [ParseException]. */
    fun parseForecast(body: String, fetchedAt: Long): Forecast {
        val dto = decode<ForecastDto>(body)
        if (dto.error == true) throw ParseException()
        val current = dto.current ?: throw ParseException()
        val temperature = current.temperature ?: throw ParseException()
        val code = current.weatherCode ?: throw ParseException()
        val zone = zoneOf(dto.timezone, dto.utcOffsetSeconds ?: 0)
        val hourly = dto.hourly?.let { h ->
            h.time.mapIndexedNotNull { index, time ->
                val start = epochMillis(time, zone) ?: return@mapIndexedNotNull null
                val hourCode = h.weatherCode.getOrNull(index) ?: return@mapIndexedNotNull null
                HourlyPoint(start, hourCode, h.precipitationProbability.getOrNull(index)?.roundToInt()?.coerceIn(0, 100))
            }
        }.orEmpty()
        val daily = dto.daily
        val snapshot = WeatherSnapshot(
            temperatureC = temperature,
            apparentTemperatureC = current.apparentTemperature,
            condition = WmoCodes.condition(code),
            weatherCode = code,
            highC = daily?.temperatureMax?.firstOrNull(),
            lowC = daily?.temperatureMin?.firstOrNull(),
            precipitationChance = daily?.precipitationProbabilityMax?.firstOrNull()?.roundToInt()?.coerceIn(0, 100),
            placeName = null,
            isDay = (current.isDay ?: 1) != 0,
            fetchedAt = fetchedAt,
        )
        return Forecast(snapshot, hourly, dto.timezone?.takeIf { runCatching { ZoneId.of(it) }.isSuccess })
    }

    /** Parses a geocoding response (no "results" = nothing found). Throws [ParseException]. */
    fun parsePlaces(body: String): List<PlaceResult> {
        val dto = decode<GeocodingDto>(body)
        if (dto.error == true) throw ParseException()
        return dto.results.orEmpty().mapNotNull { r ->
            val name = r.name?.trim().takeUnless { it.isNullOrEmpty() } ?: return@mapNotNull null
            val latitude = r.latitude ?: return@mapNotNull null
            val longitude = r.longitude ?: return@mapNotNull null
            PlaceResult(
                name = name,
                admin = r.admin1?.trim()?.takeIf { it.isNotEmpty() && !it.equals(name, ignoreCase = true) },
                country = r.country?.trim()?.takeIf { it.isNotEmpty() },
                latitude = latitude,
                longitude = longitude,
            )
        }
    }

    private inline fun <reified T> decode(body: String): T = try {
        json.decodeFromString<T>(body)
    } catch (e: IllegalArgumentException) {
        throw ParseException(e)
    }

    private fun zoneOf(name: String?, offsetSeconds: Int): ZoneId =
        name?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneOffset.ofTotalSeconds(offsetSeconds.coerceIn(-18 * 3600, 18 * 3600))

    /** "2026-11-29T07:00" in the forecast's zone → epoch millis. */
    private fun epochMillis(localIso: String, zone: ZoneId): Long? = try {
        LocalDateTime.parse(localIso).atZone(zone).toInstant().toEpochMilli()
    } catch (e: DateTimeException) {
        null
    }

    @Serializable
    private class ForecastDto(
        val error: Boolean? = null,
        @SerialName("utc_offset_seconds") val utcOffsetSeconds: Int? = null,
        val timezone: String? = null,
        val current: CurrentDto? = null,
        val hourly: HourlyDto? = null,
        val daily: DailyDto? = null,
    )

    @Serializable
    private class CurrentDto(
        val time: String? = null,
        @SerialName("temperature_2m") val temperature: Double? = null,
        @SerialName("apparent_temperature") val apparentTemperature: Double? = null,
        @SerialName("weather_code") val weatherCode: Int? = null,
        @SerialName("is_day") val isDay: Int? = null,
    )

    @Serializable
    private class HourlyDto(
        val time: List<String> = emptyList(),
        @SerialName("weather_code") val weatherCode: List<Int?> = emptyList(),
        @SerialName("precipitation_probability") val precipitationProbability: List<Double?> = emptyList(),
    )

    @Serializable
    private class DailyDto(
        val time: List<String> = emptyList(),
        @SerialName("temperature_2m_max") val temperatureMax: List<Double?> = emptyList(),
        @SerialName("temperature_2m_min") val temperatureMin: List<Double?> = emptyList(),
        @SerialName("precipitation_probability_max") val precipitationProbabilityMax: List<Double?> = emptyList(),
    )

    @Serializable
    private class GeocodingDto(
        val error: Boolean? = null,
        val results: List<PlaceDto>? = null,
    )

    @Serializable
    private class PlaceDto(
        val name: String? = null,
        val latitude: Double? = null,
        val longitude: Double? = null,
        val country: String? = null,
        val admin1: String? = null,
    )
}
