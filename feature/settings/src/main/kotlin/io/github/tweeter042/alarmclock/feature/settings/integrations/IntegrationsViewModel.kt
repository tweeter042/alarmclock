package io.github.tweeter042.alarmclock.feature.settings.integrations

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository
import io.github.tweeter042.alarmclock.core.model.repository.LocationAlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeConnection
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId

/** The live state behind each row of the integrations hub. */
data class IntegrationsUiState(
    val settings: AppSettings = AppSettings(),
    val weather: WeatherSnapshot? = null,
    val holidaysThisYear: Int? = null,
    val calendarPermission: Boolean = false,
    val calendarRules: Int = 0,
    val calendarRulesOn: Int = 0,
    val locationAlarms: Int = 0,
    val locationAlarmsOn: Int = 0,
    /** As the SmartThings screen shows it: also paused, or refused at the last call (sign in again). */
    val smartThings: SmartHomeConnection = SmartHomeConnection.NOT_SET_UP,
    val watches: List<WearNode> = emptyList(),
    val health: HealthAvailability? = null,
    val healthPermission: Boolean = false,
    val musicApps: List<String> = emptyList(),
)

/** Settings › Integrations: one status line per connected service. */
class IntegrationsViewModel(
    private val settings: SettingsRepository,
    private val weather: WeatherProvider,
    private val holidays: HolidayProvider,
    private val calendar: CalendarSource,
    private val calendarRules: CalendarRuleRepository,
    private val locationAlarms: LocationAlarmRepository,
    private val smartHome: SmartHomeController,
    private val wear: WearBridge,
    private val health: HealthSleepSource,
    private val music: MusicLauncher,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {

    private val mutableState = MutableStateFlow(IntegrationsUiState())
    val state: StateFlow<IntegrationsUiState> = mutableState.asStateFlow()

    /** When [refresh] last ran (declared before init, which runs the first refresh). */
    private var lastRefreshAt = 0L

    init {
        observe(settings.settings) { s, v -> s.copy(settings = v) }
        observe(weather.latest) { s, v -> s.copy(weather = v) }
        observe(calendarRules.observe()) { s, v -> s.copy(calendarRules = v.size, calendarRulesOn = v.count { it.enabled }) }
        observe(locationAlarms.observe()) { s, v -> s.copy(locationAlarms = v.size, locationAlarmsOn = v.count { it.enabled }) }
        observe(smartHome.connection) { s, v -> s.copy(smartThings = v) }
        observe(wear.nodes) { s, v -> s.copy(watches = v) }
        refresh()
    }

    private fun <T> observe(flow: Flow<T>, reduce: (IntegrationsUiState, T) -> IntegrationsUiState) {
        viewModelScope.launch {
            flow.catch { e -> Log.w(TAG, "Integration status unavailable (${e.javaClass.simpleName})") }
                .collect { value -> mutableState.update { reduce(it, value) } }
        }
    }

    /** Back on screen (e.g. from a permission screen): re-read unless that just happened. */
    fun onResume() {
        if (clock() - lastRefreshAt > RESUME_REFRESH_MILLIS) refresh()
    }

    /** Re-reads what has no Flow (permissions, installed apps, …). */
    fun refresh() {
        lastRefreshAt = clock()
        viewModelScope.launch {
            val year = Instant.ofEpochMilli(clock()).atZone(zone()).year
            val holidayCount = safely { holidays.holidaysIn(year).count { it.enabled } }
            val calendar = safely { calendar.hasPermission() } ?: false
            val availability = safely { health.availability() }
            val healthPermission = if (availability == HealthAvailability.AVAILABLE) safely { health.hasPermissions() } ?: false else false
            val music = safely { music.installedTargets().map { it.label } } ?: emptyList()
            mutableState.update {
                it.copy(
                    holidaysThisYear = holidayCount,
                    calendarPermission = calendar,
                    health = availability,
                    healthPermission = healthPermission,
                    musicApps = music,
                )
            }
            safely { wear.refreshNodes() }?.let { nodes -> mutableState.update { it.copy(watches = nodes) } }
        }
    }

    private suspend fun <T> safely(block: suspend () -> T): T? = try {
        withTimeoutOrNull(TIMEOUT_MILLIS) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Integration status unavailable (${e.javaClass.simpleName})")
        null
    }

    private companion object {
        const val TAG = "AlarmClock/Settings"
        const val TIMEOUT_MILLIS = 5_000L
        const val RESUME_REFRESH_MILLIS = 2_000L
    }
}
