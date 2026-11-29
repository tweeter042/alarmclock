package io.github.tweeter042.alarmclock.feature.integrations.ui.weather

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.LocationMode
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.ui.time.UiClock
import io.github.tweeter042.alarmclock.feature.integrations.weather.HourlyPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class WeatherUiState(
    val loaded: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val snapshot: WeatherSnapshot? = null,
    /** The next hours of the cached forecast (from now). */
    val hourly: List<HourlyPoint> = emptyList(),
    val refreshing: Boolean = false,
    /** Last refresh failure (a LocalizedError when it comes from the provider). */
    val error: Throwable? = null,
    val query: String = "",
    val searching: Boolean = false,
    /** Null until a search ran for the current query. */
    val results: List<PlaceResult>? = null,
    val searchError: Throwable? = null,
)

/**
 * Settings › Weather: switch, location mode, place search (Open-Meteo geocoding), temperature
 * unit and the current snapshot with a refresh.
 */
internal class WeatherSettingsViewModel(
    private val settings: SettingsRepository,
    private val weather: WeatherProvider,
    private val clock: UiClock,
    private val hourly: suspend () -> List<HourlyPoint> = { emptyList() },
    private val searchDebounceMillis: Long = 400L,
) : ViewModel() {

    private val _state = MutableStateFlow(WeatherUiState())
    val state: StateFlow<WeatherUiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var refreshJob: Job? = null
    private var autoRefreshed = false
    private var settingsLoaded = false
    private var snapshotLoaded = false

    init {
        viewModelScope.launch {
            settings.settings.catch { emit(AppSettings()) }.collect { value ->
                _state.update { it.copy(loaded = true, settings = value) }
                settingsLoaded = true
                maybeAutoRefresh()
            }
        }
        viewModelScope.launch {
            weather.latest.catch { emit(null) }.collect { snapshot ->
                _state.update { it.copy(snapshot = snapshot) }
                snapshotLoaded = true
                maybeAutoRefresh()
                loadHourly()
            }
        }
    }

    /** On first open: refresh when weather is on and the snapshot is missing or older than 30 min. */
    private fun maybeAutoRefresh() {
        if (autoRefreshed || !settingsLoaded || !snapshotLoaded) return
        val current = _state.value
        if (!current.settings.weather.enabled) return
        autoRefreshed = true
        val snapshot = current.snapshot
        if (snapshot == null || clock.now() - snapshot.fetchedAt > AUTO_REFRESH_AGE_MILLIS) refresh(force = false)
    }

    private suspend fun loadHourly() {
        val now = clock.now()
        val points = try {
            hourly()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        _state.update { s -> s.copy(hourly = points.filter { it.startMillis + HOUR > now }.take(HOURS_SHOWN)) }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settings.update { it.copy(weather = it.weather.copy(enabled = enabled)) }
            if (enabled) refresh(force = false)
        }
    }

    fun setMode(mode: LocationMode) {
        if (_state.value.settings.weather.locationMode == mode) return
        viewModelScope.launch {
            settings.update { it.copy(weather = it.weather.copy(locationMode = mode)) }
            val weatherSettings = settings.current().weather
            val canFetch = mode == LocationMode.DEVICE || (weatherSettings.manualLatitude != null && weatherSettings.manualLongitude != null)
            if (weatherSettings.enabled && canFetch) refresh(force = true)
        }
    }

    fun setUnit(unit: TemperatureUnit) {
        viewModelScope.launch { settings.update { it.copy(region = it.region.copy(temperatureUnit = unit)) } }
    }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query, searchError = null, results = if (query.isBlank()) null else it.results) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < MIN_QUERY) {
            _state.update { it.copy(searching = false, results = null) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(searchDebounceMillis)
            search(trimmed)
        }
    }

    /** Search at once (keyboard search action). */
    fun searchNow() {
        val trimmed = _state.value.query.trim()
        if (trimmed.length < MIN_QUERY) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch { search(trimmed) }
    }

    private suspend fun search(query: String) {
        _state.update { it.copy(searching = true, searchError = null) }
        val language = _state.value.settings.region.language.tag
        val result = weather.searchPlaces(query, language)
        _state.update { s ->
            if (s.query.trim() != query) return@update s.copy(searching = false)
            result.fold(
                onSuccess = { s.copy(searching = false, results = it) },
                onFailure = { s.copy(searching = false, results = null, searchError = it) },
            )
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _state.update { it.copy(query = "", results = null, searching = false, searchError = null) }
    }

    fun choosePlace(place: PlaceResult) {
        searchJob?.cancel()
        _state.update { it.copy(query = "", results = null, searching = false, searchError = null) }
        viewModelScope.launch {
            settings.update {
                it.copy(
                    weather = it.weather.copy(
                        locationMode = LocationMode.MANUAL,
                        manualLatitude = place.latitude,
                        manualLongitude = place.longitude,
                        manualPlaceName = place.name,
                    ),
                )
            }
            if (settings.current().weather.enabled) refresh(force = true)
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        if (granted && _state.value.settings.weather.enabled) refresh(force = true)
    }

    fun refresh(force: Boolean = true) {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _state.update { it.copy(refreshing = true, error = null) }
            val result = weather.refresh(force)
            _state.update { it.copy(refreshing = false, error = result.exceptionOrNull()) }
            loadHourly()
        }
    }

    private companion object {
        const val MIN_QUERY = 2
        const val HOURS_SHOWN = 6
        const val HOUR = 60L * 60 * 1000
        const val AUTO_REFRESH_AGE_MILLIS = 30L * 60 * 1000
    }
}
