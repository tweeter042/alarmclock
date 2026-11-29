package io.github.tweeter042.alarmclock.feature.settings.hub

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.engine.ReliabilityChecker
import io.github.tweeter042.alarmclock.core.model.repository.RoutineRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.feature.settings.reliability.HealthScore
import io.github.tweeter042.alarmclock.feature.settings.reliability.HealthSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class SettingsHubUiState(
    val settings: AppSettings? = null,
    val health: HealthSummary = HealthSummary.Unknown,
    val healthLoading: Boolean = true,
    val isSamsung: Boolean = false,
    /** Morning routine items (enabled ones). */
    val routineItems: Int = 0,
)

/** The settings hub: current values for the row summaries and the health score badge. */
class SettingsHubViewModel(
    private val settings: SettingsRepository,
    private val checker: ReliabilityChecker,
    private val routine: RoutineRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val mutableState = MutableStateFlow(SettingsHubUiState(isSamsung = runCatching { checker.isSamsungDevice() }.getOrDefault(false)))
    val state: StateFlow<SettingsHubUiState> = mutableState.asStateFlow()

    private var checkJob: Job? = null
    private var lastCheckAt = 0L

    init {
        viewModelScope.launch {
            settings.settings.catch { emit(AppSettings()) }.collect { s -> mutableState.update { it.copy(settings = s) } }
        }
        viewModelScope.launch {
            routine.observeItems()
                .catch { emit(emptyList()) }
                .collect { items -> mutableState.update { it.copy(routineItems = items.count { item -> item.enabled }) } }
        }
        checkHealth()
    }

    /** Back on the hub (e.g. from the health check): refresh the score unless it is fresh. */
    fun onResume() {
        if (clock() - lastCheckAt > STALE_MILLIS) checkHealth()
    }

    private fun checkHealth() {
        if (checkJob?.isActive == true) return
        lastCheckAt = clock()
        checkJob = viewModelScope.launch {
            mutableState.update { it.copy(healthLoading = true) }
            val items = try {
                withTimeoutOrNull(TIMEOUT_MILLIS) { checker.check() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AlarmClock/Settings", "Health check failed (${e.javaClass.simpleName})")
                null
            }
            mutableState.update { current ->
                current.copy(healthLoading = false, health = items?.let(HealthScore::of) ?: current.health)
            }
        }
    }

    private companion object {
        const val STALE_MILLIS = 15_000L
        const val TIMEOUT_MILLIS = 45_000L
    }
}
