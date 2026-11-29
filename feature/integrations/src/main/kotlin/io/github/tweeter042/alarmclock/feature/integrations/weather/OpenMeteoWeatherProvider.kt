package io.github.tweeter042.alarmclock.feature.integrations.weather

import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.LocationMode
import io.github.tweeter042.alarmclock.core.model.settings.WeatherSettings
import io.github.tweeter042.alarmclock.feature.integrations.R
import io.github.tweeter042.alarmclock.feature.integrations.common.HttpFetcher
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegLog
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationClock
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationException
import io.github.tweeter042.alarmclock.feature.integrations.common.JsonFileStore
import io.github.tweeter042.alarmclock.feature.integrations.common.LocationPermissionException
import io.github.tweeter042.alarmclock.feature.integrations.common.LocationUnavailableException
import io.github.tweeter042.alarmclock.feature.integrations.common.NoPlaceChosenException
import io.github.tweeter042.alarmclock.feature.integrations.common.WeatherDisabledException
import io.github.tweeter042.alarmclock.feature.integrations.common.bounded
import io.github.tweeter042.alarmclock.feature.integrations.common.get
import io.github.tweeter042.alarmclock.feature.integrations.common.integrationResult
import io.github.tweeter042.alarmclock.feature.integrations.common.orNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable

/** What is persisted: the last snapshot, its hourly forecast and where it was fetched for. */
@Serializable
internal data class WeatherCache(
    val snapshot: WeatherSnapshot,
    val hourly: List<HourlyPoint> = emptyList(),
    val latitude: Double,
    val longitude: Double,
    val locationMode: LocationMode,
    val zoneId: String? = null,
)

/** No hourly forecast covers the requested time (yet). */
class ForecastUnavailableException : IntegrationException(R.string.integ_error_no_forecast, "No forecast for that time")

/**
 * [WeatherProvider] on Open-Meteo.
 *
 * - Location: [WeatherSettings.locationMode] DEVICE (current fix with the coarse permission, else
 *   the last known position, else the coordinates of the previous device-mode snapshot) or MANUAL
 *   (the chosen place).
 * - The last snapshot and its 48-hour hourly forecast are cached as JSON in device-protected
 *   storage, so the ring screen and [conditionAt] work in Direct Boot and offline.
 * - Refreshes are single-flight: concurrent callers (the engine's prefetch, the hooks, the
 *   periodic worker, the settings screen) share one request; a snapshot younger than 15 minutes
 *   for the same location is reused unless `force`.
 */
class OpenMeteoWeatherProvider internal constructor(
    private val settings: SettingsRepository,
    private val store: JsonFileStore<WeatherCache>,
    private val http: HttpFetcher,
    private val locator: DeviceLocator,
    private val namer: PlaceNamer,
    private val clock: IntegrationClock = IntegrationClock.System,
) : WeatherProvider {

    private val log = IntegLog.weather
    private val cache = MutableStateFlow<WeatherCache?>(null)
    private val loadLock = Mutex()
    private val refreshLock = Mutex()

    @Volatile
    private var loaded = false

    override val latest: Flow<WeatherSnapshot?> = flow {
        ensureLoaded()
        emitAll(cache.map { it?.snapshot })
    }.distinctUntilChanged()

    override suspend fun refresh(force: Boolean): Result<WeatherSnapshot> = integrationResult {
        val weather = settings.current().weather
        if (!weather.enabled) throw WeatherDisabledException()
        val language = settings.current().region.language.tag
        refreshLock.withLock {
            ensureLoaded()
            val previous = cache.value
            val now = clock.now()
            if (!force && previous != null && WeatherPolicy.isFresh(previous, weather, now)) return@withLock previous.snapshot
            val place = resolvePlace(weather, previous)
            val body = bounded(FETCH_TIMEOUT_MILLIS) { http.get(OpenMeteo.forecastUrl(place.coordinates.latitude, place.coordinates.longitude)) }
            val forecast = OpenMeteo.parseForecast(body.text(), now)
            val name = place.name ?: placeNameFor(place.coordinates, previous, language)
            val updated = WeatherCache(
                snapshot = forecast.snapshot.copy(placeName = name),
                hourly = forecast.hourly,
                latitude = place.coordinates.latitude,
                longitude = place.coordinates.longitude,
                locationMode = weather.locationMode,
                zoneId = forecast.zoneId,
            )
            orNull(log, "Saving the weather cache") { store.write(updated) }
            cache.value = updated
            log.i("Weather updated (code ${updated.snapshot.weatherCode}, ${updated.hourly.size} hours)")
            updated.snapshot
        }
    }

    override suspend fun cached(maxAgeMinutes: Int): WeatherSnapshot? {
        ensureLoaded()
        val snapshot = cache.value?.snapshot ?: return null
        return snapshot.takeIf { WeatherPolicy.isWithinAge(it.fetchedAt, clock.now(), maxAgeMinutes.toLong() * MINUTE) }
    }

    override suspend fun conditionAt(atMillis: Long): Result<WeatherCondition> = integrationResult {
        ensureLoaded()
        var current = cache.value
        val now = clock.now()
        if (current == null || !WeatherPolicy.forecastUsable(current, atMillis, now, WeatherPolicy.FORECAST_FRESH_MILLIS)) {
            val refreshed = withTimeoutOrNull(FORECAST_REFRESH_TIMEOUT_MILLIS) { refresh(force = false) }
            refreshed?.exceptionOrNull()?.let { log.w("Forecast refresh failed", it) }
            current = cache.value
        }
        val usable = current?.takeIf { WeatherPolicy.forecastUsable(it, atMillis, now, WeatherPolicy.FORECAST_MAX_AGE_MILLIS) }
            ?: throw ForecastUnavailableException()
        val point = WeatherPolicy.hourAt(usable.hourly, atMillis) ?: throw ForecastUnavailableException()
        WmoCodes.condition(point.weatherCode)
    }

    override suspend fun searchPlaces(query: String, languageTag: String): Result<List<PlaceResult>> = integrationResult {
        val trimmed = query.trim()
        if (trimmed.length < MIN_QUERY_LENGTH) return@integrationResult emptyList()
        val body = bounded(FETCH_TIMEOUT_MILLIS) { http.get(OpenMeteo.geocodingUrl(trimmed, languageTag)) }
        OpenMeteo.parsePlaces(body.text())
    }

    /** The hourly forecast currently cached (for the settings screen's "next hours" strip). */
    internal suspend fun cachedHourly(): List<HourlyPoint> {
        ensureLoaded()
        return cache.value?.hourly.orEmpty()
    }

    private suspend fun ensureLoaded() {
        if (loaded) return
        loadLock.withLock {
            if (loaded) return
            val stored = orNull(log, "Reading the weather cache") { store.read() }
            if (cache.value == null) cache.value = stored
            loaded = true
        }
    }

    private class ResolvedPlace(val coordinates: Coordinates, val name: String?)

    private suspend fun resolvePlace(weather: WeatherSettings, previous: WeatherCache?): ResolvedPlace = when (weather.locationMode) {
        LocationMode.MANUAL -> {
            val latitude = weather.manualLatitude
            val longitude = weather.manualLongitude
            if (latitude == null || longitude == null) throw NoPlaceChosenException()
            ResolvedPlace(Coordinates(latitude, longitude), weather.manualPlaceName?.trim()?.takeIf { it.isNotEmpty() })
        }
        LocationMode.DEVICE -> {
            if (!locator.hasPermission()) throw LocationPermissionException()
            val fix = locator.currentLocation(LOCATION_TIMEOUT_MILLIS)
                ?: locator.lastKnown()
                ?: previous?.takeIf { it.locationMode == LocationMode.DEVICE }?.let { Coordinates(it.latitude, it.longitude) }
                ?: throw LocationUnavailableException()
            ResolvedPlace(fix, null)
        }
    }

    /** Reverse-geocoded name; falls back to the previous name when the position barely moved. */
    private suspend fun placeNameFor(coordinates: Coordinates, previous: WeatherCache?, language: String): String? {
        val named = orNull(log, "Naming the place") { namer.nameFor(coordinates, language) }
        if (!named.isNullOrBlank()) return named
        val before = previous?.takeIf { it.locationMode == LocationMode.DEVICE } ?: return null
        val moved = coordinates.distanceTo(Coordinates(before.latitude, before.longitude))
        return before.snapshot.placeName.takeIf { moved <= SAME_PLACE_METERS }
    }

    internal companion object {
        const val MINUTE = 60_000L
        const val FETCH_TIMEOUT_MILLIS = 20_000L
        const val LOCATION_TIMEOUT_MILLIS = 8_000L
        const val FORECAST_REFRESH_TIMEOUT_MILLIS = 6_000L
        const val MIN_QUERY_LENGTH = 2
        const val SAME_PLACE_METERS = 3_000.0
    }
}

/** Pure freshness and forecast-lookup rules of the weather cache (unit tested). */
internal object WeatherPolicy {
    /** A snapshot this young is reused instead of fetching again. */
    const val FRESH_MILLIS = 15L * 60 * 1000

    /** A forecast this young is trusted for weather-adjusted alarms without refreshing. */
    const val FORECAST_FRESH_MILLIS = 3L * 60 * 60 * 1000

    /** Older forecasts are not used at all. */
    const val FORECAST_MAX_AGE_MILLIS = 24L * 60 * 60 * 1000

    /** Tolerated clock skew (a snapshot "from the future" after the user changed the clock). */
    private const val SKEW_MILLIS = 5L * 60 * 1000

    private const val HOUR = 60L * 60 * 1000

    fun isWithinAge(fetchedAt: Long, now: Long, maxAgeMillis: Long): Boolean {
        val age = now - fetchedAt
        return age in -SKEW_MILLIS..maxAgeMillis
    }

    /** Fresh and for the location the settings ask for. */
    fun isFresh(cache: WeatherCache, weather: WeatherSettings, now: Long): Boolean =
        sameLocation(cache, weather) && isWithinAge(cache.snapshot.fetchedAt, now, FRESH_MILLIS)

    /** The cache was fetched for the place the settings currently describe. */
    fun sameLocation(cache: WeatherCache, weather: WeatherSettings): Boolean = when (weather.locationMode) {
        LocationMode.DEVICE -> cache.locationMode == LocationMode.DEVICE
        LocationMode.MANUAL -> {
            val lat = weather.manualLatitude
            val lon = weather.manualLongitude
            cache.locationMode == LocationMode.MANUAL && lat != null && lon != null &&
                Coordinates(lat, lon).distanceTo(Coordinates(cache.latitude, cache.longitude)) < 100.0
        }
    }

    fun forecastUsable(cache: WeatherCache, atMillis: Long, now: Long, maxAgeMillis: Long): Boolean =
        isWithinAge(cache.snapshot.fetchedAt, now, maxAgeMillis) && hourAt(cache.hourly, atMillis) != null

    /** The forecast hour containing [atMillis] (hours start on the hour). */
    fun hourAt(hourly: List<HourlyPoint>, atMillis: Long): HourlyPoint? =
        hourly.lastOrNull { it.startMillis <= atMillis && atMillis < it.startMillis + HOUR }
}
