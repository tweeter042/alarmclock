package io.github.tweeter042.alarmclock.feature.integrations.weather

import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.feature.integrations.common.ParseException
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import io.github.tweeter042.alarmclock.feature.integrations.testing.fixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WmoCodesTest {

    @Test
    fun `Open-Meteo codes map to their conditions`() {
        val expected = mapOf(
            0 to WeatherCondition.CLEAR, 1 to WeatherCondition.CLEAR, 2 to WeatherCondition.PARTLY_CLOUDY, 3 to WeatherCondition.CLOUDY,
            45 to WeatherCondition.FOG, 48 to WeatherCondition.FOG,
            51 to WeatherCondition.DRIZZLE, 53 to WeatherCondition.DRIZZLE, 55 to WeatherCondition.DRIZZLE,
            56 to WeatherCondition.DRIZZLE, 57 to WeatherCondition.DRIZZLE,
            61 to WeatherCondition.RAIN, 63 to WeatherCondition.RAIN, 65 to WeatherCondition.HEAVY_RAIN,
            66 to WeatherCondition.RAIN, 67 to WeatherCondition.HEAVY_RAIN,
            71 to WeatherCondition.SNOW, 73 to WeatherCondition.SNOW, 75 to WeatherCondition.SNOW, 77 to WeatherCondition.SNOW,
            80 to WeatherCondition.RAIN, 81 to WeatherCondition.RAIN, 82 to WeatherCondition.HEAVY_RAIN,
            85 to WeatherCondition.SNOW, 86 to WeatherCondition.SNOW,
            95 to WeatherCondition.THUNDERSTORM, 96 to WeatherCondition.THUNDERSTORM, 99 to WeatherCondition.THUNDERSTORM,
        )
        expected.forEach { (code, condition) -> assertEquals("code $code", condition, WmoCodes.condition(code)) }
    }

    @Test
    fun `every WMO 4677 code has a meaning and anything else is unknown`() {
        (0..99).forEach { code -> assertTrue("code $code", WmoCodes.condition(code) != WeatherCondition.UNKNOWN) }
        listOf(-1, 100, 255, Int.MAX_VALUE).forEach { assertEquals(WeatherCondition.UNKNOWN, WmoCodes.condition(it)) }
    }

    @Test
    fun `the rest of the table follows the WMO groups`() {
        assertEquals(WeatherCondition.FOG, WmoCodes.condition(10)) // mist
        assertEquals(WeatherCondition.THUNDERSTORM, WmoCodes.condition(17)) // thunder, no precipitation
        assertEquals(WeatherCondition.SNOW, WmoCodes.condition(38)) // blowing snow
        assertEquals(WeatherCondition.HEAVY_RAIN, WmoCodes.condition(64)) // intermittent heavy rain
        assertEquals(WeatherCondition.SNOW, WmoCodes.condition(88)) // hail showers
        assertTrue(WmoCodes.isWet(WeatherCondition.THUNDERSTORM))
        assertFalse(WmoCodes.isWet(WeatherCondition.CLOUDY))
    }
}

class OpenMeteoParsingTest {

    @Test
    fun `forecast url asks for exactly the fields we use`() {
        val url = OpenMeteo.forecastUrl(13.75632, 100.50176)
        assertEquals(
            "https://api.open-meteo.com/v1/forecast?latitude=13.7563&longitude=100.5018" +
                "&current=temperature_2m,apparent_temperature,weather_code,is_day" +
                "&hourly=weather_code,precipitation_probability" +
                "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&timezone=auto&forecast_days=2",
            url,
        )
    }

    @Test
    fun `geocoding url encodes the query and picks the language`() {
        assertEquals(
            "https://geocoding-api.open-meteo.com/v1/search?name=Chiang+Mai&count=10&language=en&format=json",
            OpenMeteo.geocodingUrl("  Chiang Mai ", "en"),
        )
        assertTrue(OpenMeteo.geocodingUrl("เชียงใหม่", "th-TH").contains("name=%E0%B9%80%E0%B8%8A") && OpenMeteo.geocodingUrl("x", "th").endsWith("language=th&format=json"))
    }

    @Test
    fun `forecast fixture becomes a snapshot with today's high, low and rain chance`() {
        val forecast = OpenMeteo.parseForecast(fixture("forecast_bangkok.json"), fetchedAt = 42L)
        val s = forecast.snapshot
        assertEquals(26.4, s.temperatureC, 0.001)
        assertEquals(29.8, s.apparentTemperatureC!!, 0.001)
        assertEquals(2, s.weatherCode)
        assertEquals(WeatherCondition.PARTLY_CLOUDY, s.condition)
        assertEquals(32.6, s.highC!!, 0.001)
        assertEquals(23.1, s.lowC!!, 0.001)
        assertEquals(85, s.precipitationChance)
        assertTrue(s.isDay)
        assertEquals(42L, s.fetchedAt)
        assertNull(s.placeName)
        assertEquals("Asia/Bangkok", forecast.zoneId)
    }

    @Test
    fun `hourly times are local to the forecast's zone`() {
        val hourly = OpenMeteo.parseForecast(fixture("forecast_bangkok.json"), 0L).hourly
        assertEquals(48, hourly.size)
        assertEquals(TestTime.at(2026, 11, 29, 0), hourly.first().startMillis)
        val threePm = hourly.first { it.startMillis == TestTime.at(2026, 11, 29, 15) }
        assertEquals(95, threePm.weatherCode)
        assertEquals(85, threePm.precipitationChance)
        assertNull(hourly.last().precipitationChance) // null in the response
    }

    @Test
    fun `error and broken responses are parse errors`() {
        assertThrows(ParseException::class.java) { OpenMeteo.parseForecast(fixture("forecast_error.json"), 0L) }
        assertThrows(ParseException::class.java) { OpenMeteo.parseForecast("<html>", 0L) }
        assertThrows(ParseException::class.java) { OpenMeteo.parseForecast("""{"current":{"weather_code":1}}""", 0L) }
    }

    @Test
    fun `geocoding fixture lists named places with coordinates only`() {
        val places = OpenMeteo.parsePlaces(fixture("geocoding_chiang_mai.json"))
        assertEquals(2, places.size)
        val city = places[0]
        assertEquals("Chiang Mai", city.name)
        assertNull("admin equal to the name is dropped", city.admin)
        assertEquals("Thailand", city.country)
        assertEquals(18.79038, city.latitude, 1e-6)
        assertEquals(98.98468, city.longitude, 1e-6)
        assertEquals("Chiang Mai", places[1].admin)
    }

    @Test
    fun `thai results and empty searches`() {
        val thai = OpenMeteo.parsePlaces(fixture("geocoding_chiang_mai_th.json")).single()
        assertEquals("เชียงใหม่", thai.name)
        assertEquals("จังหวัดเชียงใหม่", thai.admin)
        assertTrue(OpenMeteo.parsePlaces(fixture("geocoding_none.json")).isEmpty())
    }
}
