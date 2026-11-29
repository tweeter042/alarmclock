package io.github.tweeter042.alarmclock.feature.sleep.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.repository.EventLogRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeSchedule.DAY_MILLIS
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId

/** Health Connect as the stats screen sees it. */
enum class HealthLink { CONNECTED, NOT_CONNECTED, UNAVAILABLE }

data class StatsUiState(
    val loaded: Boolean = false,
    val period: StatsPeriod = StatsPeriod.WEEK,
    val stats: SleepStats? = null,
    val health: HealthLink = HealthLink.NOT_CONNECTED,
    val bedtimeEnabled: Boolean = false,
)

/** Sleep stats for the last 7 or 30 days from Health Connect, sleep logs and the alarm event log. */
class SleepStatsViewModel(
    settings: SettingsRepository,
    private val events: EventLogRepository,
    private val health: HealthSleepSource,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val period = MutableStateFlow(StatsPeriod.WEEK)

    /** Bumped to re-read Health Connect (screen resumed, e.g. after granting access). */
    private val refreshes = MutableStateFlow(0)

    private class HealthData(val link: HealthLink, val sessions: List<SleepSessionInfo>)

    val state: StateFlow<StatsUiState> = combine(period, refreshes) { p, _ -> p }
        .flatMapLatest { p ->
            val z = zone()
            val today = Instant.ofEpochMilli(clock()).atZone(z).toLocalDate()
            val range = SleepStatsCalculator.queryRange(p, today, z)
            combine(
                settings.settings.catch { e -> if (e is CancellationException) throw e else emit(AppSettings()) },
                events.observeBetween(range.first, range.last).catch { e -> if (e is CancellationException) throw e else emit(emptyList()) },
                events.observeSleepLogs(range.first, range.last + DAY_MILLIS).catch { e -> if (e is CancellationException) throw e else emit(emptyList()) },
                healthData(range),
            ) { s, ringEvents, logs, healthData ->
                StatsUiState(
                    loaded = true,
                    period = p,
                    stats = SleepStatsCalculator.compute(p, today, z, s.bedtime.sleepGoalMinutes, healthData.sessions, logs, ringEvents),
                    health = healthData.link,
                    bedtimeEnabled = s.bedtime.enabled,
                )
            }
        }
        .flowOn(io)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    fun selectPeriod(value: StatsPeriod) {
        period.value = value
    }

    fun refresh() {
        refreshes.value++
    }

    /** One read of Health Connect per period/refresh (bounded, so a hanging provider never blocks the stats). */
    private fun healthData(range: LongRange): Flow<HealthData> = flow {
        emit(withTimeoutOrNull(HEALTH_TIMEOUT_MILLIS) { readHealth(range) } ?: HealthData(HealthLink.NOT_CONNECTED, emptyList()))
    }

    private suspend fun readHealth(range: LongRange): HealthData = try {
        when (health.availability()) {
            HealthAvailability.NOT_SUPPORTED -> HealthData(HealthLink.UNAVAILABLE, emptyList())
            HealthAvailability.NOT_INSTALLED, HealthAvailability.UPDATE_REQUIRED -> HealthData(HealthLink.NOT_CONNECTED, emptyList())
            HealthAvailability.AVAILABLE -> if (health.hasPermissions()) {
                HealthData(HealthLink.CONNECTED, health.sleepSessions(range.first, range.last).getOrElse { emptyList() })
            } else {
                HealthData(HealthLink.NOT_CONNECTED, emptyList())
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SleepTrace.w("Health Connect sleep could not be read", e)
        HealthData(HealthLink.NOT_CONNECTED, emptyList())
    }

    private companion object {
        const val HEALTH_TIMEOUT_MILLIS = 8_000L
    }
}
