package io.github.tweeter042.alarmclock.feature.sleep.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SleepSoundPlayer
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundPlaybackState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Health Connect's "last night" on the Sleep tab. */
sealed interface LastNightState {
    data object Loading : LastNightState
    /** Health Connect is there but needs permission (or installing/updating): show "Connect". */
    data object NotConnected : LastNightState
    /** No Health Connect on this phone. */
    data object Unavailable : LastNightState
    data object NoData : LastNightState
    data object Error : LastNightState
    data class Ready(val night: NightSummary) : LastNightState
}

data class SleepUiState(
    val loaded: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val nextAlarm: NextAlarm? = null,
    /** The saved alarm behind [nextAlarm] (for its Smart wake settings). */
    val nextAlarmConfig: Alarm? = null,
    val watches: List<WearNode> = emptyList(),
    val lastNight: LastNightState = LastNightState.Loading,
    val playback: SoundPlaybackState = SoundPlaybackState(),
)

/** The Sleep tab: settings, next alarm, the watch, Health Connect's last night and the sound player. */
class SleepViewModel(
    settings: SettingsRepository,
    engine: AlarmEngine,
    alarms: AlarmRepository,
    private val health: HealthSleepSource,
    wear: WearBridge,
    private val player: SleepSoundPlayer?,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val lastNight = MutableStateFlow<LastNightState>(LastNightState.Loading)
    private var loadJob: Job? = null

    /** The next alarm together with its saved configuration (always consistent with each other). */
    private val nextWithConfig: Flow<Pair<NextAlarm?, Alarm?>> = engine.nextAlarm.flatMapLatest { next ->
        if (next != null && next.kind == RingKind.ALARM && next.sourceId > 0) {
            alarms.observeAlarm(next.sourceId).map { next to it }.catch { e -> if (e is CancellationException) throw e else emit(next to null) }
        } else {
            flowOf(next to null)
        }
    }

    private val watches: Flow<List<WearNode>> = wear.nodes
        .onStart { emit(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e else emit(emptyList()) }

    private val alarmPart = combine(nextWithConfig, watches) { (next, config), nodes -> Triple(next, config, nodes) }

    val state: StateFlow<SleepUiState> = combine(
        settings.settings.catch { e -> if (e is CancellationException) throw e else emit(AppSettings()) },
        alarmPart,
        lastNight,
        player?.state ?: flowOf(SoundPlaybackState()),
    ) { s, (next, config, nodes), night, playback ->
        SleepUiState(
            loaded = true,
            settings = s,
            nextAlarm = next,
            nextAlarmConfig = config,
            watches = nodes,
            lastNight = night,
            playback = playback,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SleepUiState())

    init {
        refreshLastNight()
    }

    /** Reloads last night from Health Connect (on start and whenever the screen resumes). */
    fun refreshLastNight() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            val result = try {
                withContext(io) { loadLastNight() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SleepTrace.w("Last night could not be read", e)
                LastNightState.Error
            }
            lastNight.value = result
        }
    }

    fun stopSound() {
        player?.stop()
    }

    override fun onCleared() {
        player?.close()
    }

    private suspend fun loadLastNight(): LastNightState = when (health.availability()) {
        HealthAvailability.NOT_SUPPORTED -> LastNightState.Unavailable
        HealthAvailability.NOT_INSTALLED, HealthAvailability.UPDATE_REQUIRED -> LastNightState.NotConnected
        HealthAvailability.AVAILABLE -> if (!health.hasPermissions()) {
            LastNightState.NotConnected
        } else {
            val now = clock()
            val range = LastNight.queryRange(now)
            health.sleepSessions(range.first, range.last).fold(
                onSuccess = { sessions -> LastNight.pick(sessions, now)?.let { LastNightState.Ready(it) } ?: LastNightState.NoData },
                onFailure = { LastNightState.Error },
            )
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
