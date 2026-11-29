package io.github.tweeter042.alarmclock.feature.integrations.ui.location

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.entity.LocationAlarm
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.LocationAlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import io.github.tweeter042.alarmclock.feature.integrations.location.GeofenceState
import io.github.tweeter042.alarmclock.feature.integrations.location.GeofenceStatus
import io.github.tweeter042.alarmclock.feature.integrations.location.LocationAlarmRules
import io.github.tweeter042.alarmclock.feature.integrations.ui.Templates
import io.github.tweeter042.alarmclock.feature.integrations.weather.Coordinates
import io.github.tweeter042.alarmclock.feature.integrations.weather.DeviceLocator
import io.github.tweeter042.alarmclock.feature.integrations.weather.PlaceNamer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class LocationAlarmsUiState(
    val loaded: Boolean = false,
    val alarms: List<LocationAlarm> = emptyList(),
    val status: GeofenceStatus = GeofenceStatus(GeofenceState.IDLE),
)

/** Settings › Location alarms: the list, on/off switches and the geofence status. */
internal class LocationAlarmsViewModel(
    private val repository: LocationAlarmRepository,
    status: Flow<GeofenceStatus>,
    private val sync: suspend (reason: String) -> Unit,
) : ViewModel() {
    private val _state = MutableStateFlow(LocationAlarmsUiState())
    val state: StateFlow<LocationAlarmsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observe().catch { emit(emptyList()) }.collect { list ->
                _state.update { it.copy(loaded = true, alarms = list.sortedBy { alarm -> alarm.id }) }
            }
        }
        viewModelScope.launch {
            status.catch { }.collect { value -> _state.update { it.copy(status = value) } }
        }
    }

    fun setEnabled(alarm: LocationAlarm, enabled: Boolean) {
        _state.update { s -> s.copy(alarms = s.alarms.map { if (it.id == alarm.id) it.copy(enabled = enabled) else it }) }
        viewModelScope.launch { repository.upsert(alarm.copy(enabled = enabled)) }
    }

    /** Registers the geofences again (after a permission change or location switched on). */
    fun resync(reason: String) {
        viewModelScope.launch {
            try {
                sync(reason)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The registrar records failures in the status shown on the screen.
            }
        }
    }
}

internal data class LocationEditUiState(
    val loaded: Boolean = false,
    val isNew: Boolean = true,
    val alarm: LocationAlarm = LocationAlarm(latitude = DEFAULT_LATITUDE, longitude = DEFAULT_LONGITUDE),
    val baseline: LocationAlarm = alarm,
    /** The place name was filled in by the app (search, reverse geocoding), not typed. */
    val placeNameAuto: Boolean = true,
    /** Increases whenever the map should move to [alarm] (search, current location), not on taps. */
    val cameraVersion: Int = 0,
    val alarms: List<Alarm> = emptyList(),
    val defaults: Alarm = Alarm(),
    val query: String = "",
    val searching: Boolean = false,
    val results: List<PlaceResult>? = null,
    val searchError: Throwable? = null,
    val locating: Boolean = false,
    val locateFailed: Boolean = false,
    val saving: Boolean = false,
) {
    val dirty: Boolean get() = alarm != baseline
    val usesDefaults: Boolean get() = Templates.sameAs(alarm.template, Templates.fromAlarm(defaults))

    companion object {
        /** Bangkok (Democracy Monument): where a new alarm starts when nothing better is known. */
        const val DEFAULT_LATITUDE = 13.7567
        const val DEFAULT_LONGITUDE = 100.5018
    }
}

internal sealed interface LocationEditEvent {
    data object Saved : LocationEditEvent
    data object Deleted : LocationEditEvent
}

/** Settings › Location alarms › one alarm (new when [alarmId] is 0). The draft survives process death. */
internal class LocationAlarmEditViewModel(
    private val alarmId: Long,
    private val savedState: SavedStateHandle,
    private val repository: LocationAlarmRepository,
    private val alarms: AlarmRepository,
    private val settings: SettingsRepository,
    private val weather: WeatherProvider,
    private val locator: DeviceLocator,
    private val namer: PlaceNamer,
    private val searchDebounceMillis: Long = 400L,
) : ViewModel() {
    private val _state = MutableStateFlow(LocationEditUiState())
    val state: StateFlow<LocationEditUiState> = _state.asStateFlow()
    private val _events = Channel<LocationEditEvent>(Channel.BUFFERED)
    val events: Flow<LocationEditEvent> = _events.receiveAsFlow()
    private var searchJob: Job? = null
    private var nameJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = safe { settings.current() }
            val defaults = prefs?.alarmDefaults ?: Alarm()
            val stored = if (alarmId != 0L) safe { repository.get(alarmId) } else null
            val baseline = stored ?: newAlarm(defaults, prefs?.weather?.let { w ->
                val lat = w.manualLatitude
                val lon = w.manualLongitude
                if (lat != null && lon != null) Coordinates(lat, lon) else null
            })
            val draft = savedState.get<String>(KEY_DRAFT)?.let { json ->
                runCatching { ModelJson.decodeFromString(LocationAlarm.serializer(), json) }.getOrNull()
            } ?: baseline
            _state.update {
                it.copy(
                    loaded = true,
                    isNew = stored == null,
                    alarm = draft,
                    baseline = baseline,
                    defaults = defaults,
                    placeNameAuto = draft.placeName.isBlank(),
                    cameraVersion = it.cameraVersion + 1,
                )
            }
        }
        viewModelScope.launch {
            alarms.observeAlarms().catch { emit(emptyList()) }.collect { list ->
                _state.update { it.copy(alarms = list.sortedBy { alarm -> alarm.time.minuteOfDay }) }
            }
        }
    }

    private suspend fun newAlarm(defaults: Alarm, weatherPlace: Coordinates?): LocationAlarm {
        val start = safe { locator.lastKnown() } ?: weatherPlace
        return LocationAlarm(
            latitude = start?.latitude ?: LocationEditUiState.DEFAULT_LATITUDE,
            longitude = start?.longitude ?: LocationEditUiState.DEFAULT_LONGITUDE,
            template = Templates.fromAlarm(defaults),
        )
    }

    fun update(transform: (LocationAlarm) -> LocationAlarm) {
        _state.update { it.copy(alarm = transform(it.alarm)) }
        persistDraft()
    }

    fun setPlaceName(name: String) {
        _state.update { it.copy(alarm = it.alarm.copy(placeName = name), placeNameAuto = name.isBlank()) }
        persistDraft()
    }

    /** The user tapped the map. */
    fun moveTo(latitude: Double, longitude: Double) {
        update { it.copy(latitude = latitude, longitude = longitude) }
        nameIfAuto(Coordinates(latitude, longitude))
    }

    fun setRadius(meters: Int) = update { it.copy(radiusMeters = LocationAlarmRules.clampRadius(meters)) }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query, searchError = null, results = if (query.isBlank()) null else it.results) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _state.update { it.copy(searching = false, results = null) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(searchDebounceMillis)
            search(trimmed)
        }
    }

    fun searchNow() {
        val trimmed = _state.value.query.trim()
        if (trimmed.length < 2) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch { search(trimmed) }
    }

    private suspend fun search(query: String) {
        _state.update { it.copy(searching = true, searchError = null) }
        val language = safe { settings.current().region.language.tag } ?: "en"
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
        nameJob?.cancel()
        _state.update {
            it.copy(
                alarm = it.alarm.copy(latitude = place.latitude, longitude = place.longitude, placeName = place.name),
                placeNameAuto = true,
                query = "",
                results = null,
                searching = false,
                cameraVersion = it.cameraVersion + 1,
            )
        }
        persistDraft()
    }

    fun useCurrentLocation() {
        if (_state.value.locating) return
        viewModelScope.launch {
            _state.update { it.copy(locating = true, locateFailed = false) }
            val fix = safe { locator.currentLocation(LOCATE_TIMEOUT_MILLIS, precise = true) } ?: safe { locator.lastKnown() }
            if (fix == null) {
                _state.update { it.copy(locating = false, locateFailed = true) }
                return@launch
            }
            _state.update {
                it.copy(
                    locating = false,
                    alarm = it.alarm.copy(latitude = fix.latitude, longitude = fix.longitude),
                    cameraVersion = it.cameraVersion + 1,
                )
            }
            persistDraft()
            nameIfAuto(fix)
        }
    }

    fun dismissLocateError() = _state.update { it.copy(locateFailed = false) }

    fun copyTemplateFrom(alarm: Alarm) = update { it.copy(template = Templates.fromAlarm(alarm)) }

    fun useDefaults() = update { it.copy(template = Templates.fromAlarm(_state.value.defaults)) }

    fun save() {
        val current = _state.value
        if (current.saving || !current.loaded) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val alarm = current.alarm.copy(
                label = current.alarm.label.trim(),
                placeName = current.alarm.placeName.trim(),
                radiusMeters = LocationAlarmRules.clampRadius(current.alarm.radiusMeters),
            )
            val saved = safe { repository.upsert(alarm) }
            _state.update { it.copy(saving = false) }
            if (saved != null) {
                savedState.remove<String>(KEY_DRAFT)
                _events.send(LocationEditEvent.Saved)
            }
        }
    }

    fun delete() {
        if (alarmId == 0L) return
        viewModelScope.launch {
            safe { repository.delete(alarmId) }
            savedState.remove<String>(KEY_DRAFT)
            _events.send(LocationEditEvent.Deleted)
        }
    }

    /** Names the place after the map moved, unless the user typed a name. */
    private fun nameIfAuto(at: Coordinates) {
        if (!_state.value.placeNameAuto) return
        nameJob?.cancel()
        nameJob = viewModelScope.launch {
            val language = safe { settings.current().region.language.tag } ?: "en"
            val name = safe { namer.nameFor(at, language) } ?: return@launch
            _state.update { s ->
                if (!s.placeNameAuto || s.alarm.latitude != at.latitude || s.alarm.longitude != at.longitude) s
                else s.copy(alarm = s.alarm.copy(placeName = name))
            }
            persistDraft()
        }
    }

    private fun persistDraft() {
        savedState[KEY_DRAFT] = ModelJson.encodeToString(LocationAlarm.serializer(), _state.value.alarm)
    }

    private suspend fun <T> safe(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val KEY_DRAFT = "location_alarm_draft"
        const val LOCATE_TIMEOUT_MILLIS = 10_000L
    }
}
