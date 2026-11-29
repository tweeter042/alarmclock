package io.github.tweeter042.alarmclock.feature.connected.ui.health

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageType
import io.github.tweeter042.alarmclock.feature.connected.internal.catching
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Load
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class HealthConnectUiState(
    /** Null until checked. */
    val availability: HealthAvailability? = null,
    val permitted: Boolean = false,
    /** The most recent sleep session of the last week (null value = none found). */
    val latest: Load<SleepSessionInfo?> = Load.Idle,
    val samsungHealthInstalled: Boolean = false,
)

/** Minutes per stage of a session, for the summary line (sleep stages only, in a fixed order). */
internal fun stageTotals(session: SleepSessionInfo): List<Pair<SleepStageType, Long>> {
    val order = listOf(SleepStageType.DEEP, SleepStageType.REM, SleepStageType.LIGHT, SleepStageType.SLEEPING, SleepStageType.AWAKE)
    val totals = session.stages.groupBy { it.stage }.mapValues { (_, stages) -> stages.sumOf { it.end - it.start } }
    return order.mapNotNull { type -> totals[type]?.takeIf { it > 0 }?.let { type to it } }
}

/** Settings › Integrations › Health Connect. */
internal class HealthConnectViewModel(
    private val source: HealthSleepSource,
    private val samsungHealthInstalled: () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val mutableState = MutableStateFlow(HealthConnectUiState())
    val state: StateFlow<HealthConnectUiState> = mutableState.asStateFlow()

    init {
        refresh()
    }

    /** Re-checks availability and permission (after returning from Health Connect), then reads the latest sleep. */
    fun refresh() {
        viewModelScope.launch {
            val availability = withContext(io) { catching { source.availability() }.getOrDefault(HealthAvailability.NOT_SUPPORTED) }
            val permitted = availability == HealthAvailability.AVAILABLE && catching { source.hasPermissions() }.getOrDefault(false)
            val samsung = catching { samsungHealthInstalled() }.getOrDefault(false)
            mutableState.update { it.copy(availability = availability, permitted = permitted, samsungHealthInstalled = samsung) }
            if (permitted) loadLatest() else mutableState.update { it.copy(latest = Load.Idle) }
        }
    }

    fun loadLatest() {
        viewModelScope.launch {
            mutableState.update { it.copy(latest = Load.Loading) }
            val now = clock()
            val result = source.sleepSessions(now - WEEK_MILLIS, now)
            mutableState.update { state ->
                state.copy(latest = result.fold({ sessions -> Load.Ready(sessions.maxByOrNull { it.end }) }, { Load.Failed(it) }))
            }
        }
    }

    private companion object {
        const val WEEK_MILLIS = 7L * 24 * 60 * 60 * 1000
    }
}
