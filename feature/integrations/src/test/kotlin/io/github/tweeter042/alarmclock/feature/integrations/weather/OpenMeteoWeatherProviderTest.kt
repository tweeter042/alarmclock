package io.github.tweeter042.alarmclock.feature.integrations.weather

import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.LocationMode
import io.github.tweeter042.alarmclock.core.model.settings.WeatherSettings
import io.github.tweeter042.alarmclock.feature.integrations.common.JsonFileStore
import io.github.tweeter042.alarmclock.feature.integrations.common.LocationPermissionException
import io.github.tweeter042.alarmclock.feature.integrations.common.NoPlaceChosenException
import io.github.tweeter042.alarmclock.feature.integrations.common.OfflineException
import io.github.tweeter042.alarmclock.feature.integrations.common.WeatherDisabledException
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeClock
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeHttp
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeLocator
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeNamer
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import io.github.tweeter042.alarmclock.feature.integrations.testing.fixture
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OpenMeteoWeatherProviderTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val clock = FakeClock()
    private val http = FakeHttp().apply {
        respond(OpenMeteo.FORECAST_BASE, fixture("forecast_bangkok.json"))
        respond(OpenMeteo.GEOCODING_BASE, fixture("geocoding_chiang_mai.json"))
    }
    private val locator = FakeLocator()
    private val namer = FakeNamer()
    private val settings = FakeSettingsRepository(AppSettings())

    private fun provider(store: JsonFileStore<WeatherCache> = JsonFileStore(folder.root.resolve("weather.json"), WeatherCache.serializer())) =
        OpenMeteoWeatherProvider(settings, store, http, locator, namer, clock)

    @Test
    fun `device mode fetches for the current fix and names the place`() = runTest {
        val weather = provider()
        val snapshot = weather.refresh().getOrThrow()
        assertEquals("Pathum Wan", snapshot.placeName)
        assertEquals(TestTime.NOW_MILLIS, snapshot.fetchedAt)
        assertTrue(http.requests.single().contains("latitude=13.7466&longitude=100.5393"))
        assertEquals(snapshot, weather.latest.first())
    }

    @Test
    fun `a fresh snapshot is reused unless forced`() = runTest {
        val weather = provider()
        weather.refresh().getOrThrow()
        clock.advanceMinutes(10)
        weather.refresh().getOrThrow()
        assertEquals(1, http.requests.size)
        weather.refresh(force = true).getOrThrow()
        assertEquals(2, http.requests.size)
        clock.advanceMinutes(20)
        weather.refresh().getOrThrow()
        assertEquals(3, http.requests.size)
    }

    @Test
    fun `concurrent refreshes share one request`() = runTest {
        val weather = provider()
        val a = async { weather.refresh() }
        val b = async { weather.refresh() }
        assertTrue(a.await().isSuccess && b.await().isSuccess)
        assertEquals(1, http.requests.size)
    }

    @Test
    fun `manual mode uses the chosen place and its name`() = runTest {
        settings.state.value = AppSettings(
            weather = WeatherSettings(locationMode = LocationMode.MANUAL, manualLatitude = 18.79, manualLongitude = 98.98, manualPlaceName = "Chiang Mai"),
        )
        val snapshot = provider().refresh().getOrThrow()
        assertEquals("Chiang Mai", snapshot.placeName)
        assertTrue(http.requests.single().contains("latitude=18.7900&longitude=98.9800"))
        assertEquals(0, namer.calls)
    }

    @Test
    fun `changing the manual place makes the cache stale`() = runTest {
        settings.state.value = AppSettings(weather = WeatherSettings(locationMode = LocationMode.MANUAL, manualLatitude = 18.79, manualLongitude = 98.98))
        val weather = provider()
        weather.refresh().getOrThrow()
        settings.state.value = AppSettings(weather = WeatherSettings(locationMode = LocationMode.MANUAL, manualLatitude = 7.88, manualLongitude = 98.39))
        weather.refresh().getOrThrow()
        assertEquals(2, http.requests.size)
    }

    @Test
    fun `failures are localized errors`() = runTest {
        settings.state.value = AppSettings(weather = WeatherSettings(enabled = false))
        assertTrue(provider().refresh().exceptionOrNull() is WeatherDisabledException)

        settings.state.value = AppSettings(weather = WeatherSettings(locationMode = LocationMode.MANUAL))
        assertTrue(provider().refresh().exceptionOrNull() is NoPlaceChosenException)

        settings.state.value = AppSettings()
        locator.permission = false
        assertTrue(provider().refresh().exceptionOrNull() is LocationPermissionException)

        locator.permission = true
        http.fail(OpenMeteo.FORECAST_BASE, OfflineException())
        assertTrue(provider().refresh().exceptionOrNull() is OfflineException)
    }

    @Test
    fun `the cache survives a new provider (process restart, Direct Boot)`() = runTest {
        provider().refresh().getOrThrow()
        val restarted = provider()
        val cached = restarted.cached()
        assertNotNull(cached)
        assertEquals(26.4, cached!!.temperatureC, 0.001)
        clock.advanceMinutes(181)
        assertNull("older than 3 h", restarted.cached())
        assertNotNull(restarted.cached(maxAgeMinutes = 240))
    }

    @Test
    fun `the forecast hour decides the condition at an alarm time`() = runTest {
        val weather = provider()
        weather.refresh().getOrThrow()
        assertEquals(WeatherCondition.THUNDERSTORM, weather.conditionAt(TestTime.at(2026, 11, 29, 15, 30)).getOrThrow())
        assertEquals(WeatherCondition.HEAVY_RAIN, weather.conditionAt(TestTime.at(2026, 11, 30, 9, 0)).getOrThrow())
        assertEquals(WeatherCondition.PARTLY_CLOUDY, weather.conditionAt(TestTime.at(2026, 11, 30, 6, 59)).getOrThrow())
        assertTrue("beyond the forecast", weather.conditionAt(TestTime.at(2026, 12, 5, 7)).exceptionOrNull() is ForecastUnavailableException)
        assertEquals(1, http.requests.count { it.startsWith(OpenMeteo.FORECAST_BASE) })
    }

    @Test
    fun `an old forecast is refreshed before deciding`() = runTest {
        val weather = provider()
        weather.refresh().getOrThrow()
        clock.advanceMinutes(4 * 60)
        weather.conditionAt(TestTime.at(2026, 11, 30, 7)).getOrThrow()
        assertEquals(2, http.requests.size)
    }

    @Test
    fun `place search parses results and ignores very short queries`() = runTest {
        val weather = provider()
        assertTrue(weather.searchPlaces("C", "en").getOrThrow().isEmpty())
        assertTrue(http.requests.isEmpty())
        assertEquals("Chiang Mai", weather.searchPlaces("Chiang", "en").getOrThrow().first().name)
    }

    @Test
    fun `freshness rules`() {
        val cache = WeatherCache(
            snapshot = OpenMeteo.parseForecast(fixture("forecast_bangkok.json"), TestTime.NOW_MILLIS).snapshot,
            latitude = 13.7,
            longitude = 100.5,
            locationMode = LocationMode.DEVICE,
        )
        assertTrue(WeatherPolicy.isFresh(cache, WeatherSettings(), TestTime.NOW_MILLIS + 14 * 60_000))
        assertTrue(!WeatherPolicy.isFresh(cache, WeatherSettings(), TestTime.NOW_MILLIS + 16 * 60_000))
        assertTrue(!WeatherPolicy.isFresh(cache, WeatherSettings(locationMode = LocationMode.MANUAL, manualLatitude = 13.7, manualLongitude = 100.5), TestTime.NOW_MILLIS))
        assertTrue("small clock skew is tolerated", WeatherPolicy.isWithinAge(TestTime.NOW_MILLIS, TestTime.NOW_MILLIS - 60_000, 1))
    }
}
