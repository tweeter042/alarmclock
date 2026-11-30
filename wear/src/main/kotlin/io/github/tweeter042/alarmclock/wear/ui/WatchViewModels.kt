package io.github.tweeter042.alarmclock.wear.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.shared.wear.WearTimer
import io.github.tweeter042.alarmclock.shared.wear.WearTimerAction
import io.github.tweeter042.alarmclock.wear.WatchClock
import io.github.tweeter042.alarmclock.wear.WatchEngine
import io.github.tweeter042.alarmclock.wear.clock.StopwatchState
import io.github.tweeter042.alarmclock.wear.clock.WatchTimer
import io.github.tweeter042.alarmclock.wear.data.LocalNap
import io.github.tweeter042.alarmclock.wear.data.NextAlarms
import io.github.tweeter042.alarmclock.wear.data.NextUp
import io.github.tweeter042.alarmclock.wear.data.PhoneContact
import io.github.tweeter042.alarmclock.wear.data.SmartWakeResult
import io.github.tweeter042.alarmclock.wear.data.SmartWakeSession
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ring.WatchRing
import io.github.tweeter042.alarmclock.wear.schedule.SchedulePlanner
import io.github.tweeter042.alarmclock.wear.sync.NapResult
import io.github.tweeter042.alarmclock.wear.sync.PayloadReducer
import io.github.tweeter042.alarmclock.wear.sync.PhoneCommands
import io.github.tweeter042.alarmclock.wear.sync.PhoneTimers
import io.github.tweeter042.alarmclock.wear.sync.ShownAlarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Emits the time now and then every [periodMillis] (relative times such as "in 7 h"). */
fun tickerFlow(clock: WatchClock, periodMillis: Long = 30_000L): Flow<Long> = flow {
    while (true) {
        emit(clock.now())
        delay(periodMillis)
    }
}

/** A one-off message shown as a dialog. */
enum class HomeMessage { TOGGLE_FAILED, OPEN_FAILED, OPENED_ON_PHONE }

data class HomeUiState(
    val loaded: Boolean = false,
    /** False until the first ALARMS item arrived. */
    val synced: Boolean = false,
    val alarms: List<ShownAlarm> = emptyList(),
    val next: NextUp? = null,
    val use24h: Boolean = true,
    val language: String = WatchState.LANGUAGE_ENGLISH,
    val now: Long = 0L,
    val smartWakeUsed: Boolean = false,
    val message: HomeMessage? = null,
    /** What rings on the watch right now (the way back to its ring screen), if anything. */
    val ringing: WatchRing? = null,
)

/** Home: next alarm, the synced alarms with their switches (optimistic), shortcuts. */
class HomeViewModel(
    private val commands: PhoneCommands,
    states: Flow<WatchState>,
    ticker: Flow<Long>,
    /** Process-wide scope: a request to the phone finishes even if the screen closes. */
    private val work: CoroutineScope,
) : ViewModel() {
    private val message = MutableStateFlow<HomeMessage?>(null)

    val state: StateFlow<HomeUiState> = combine(states, ticker, message) { s, now, msg ->
        HomeUiState(
            loaded = true,
            synced = s.alarms != null,
            alarms = PayloadReducer.shownAlarms(s, now),
            next = NextAlarms.next(s, now),
            use24h = s.use24h,
            language = s.language,
            now = now,
            smartWakeUsed = s.alarms?.alarms.orEmpty().any { it.smartWake && it.enabled },
            message = msg,
            ringing = s.rings.sounding,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), HomeUiState())

    fun toggle(alarmId: Long, enabled: Boolean) {
        work.launch {
            if (!commands.toggleAlarm(alarmId, enabled)) message.value = HomeMessage.TOGGLE_FAILED
        }
    }

    fun openOnPhone() {
        work.launch {
            message.value = if (commands.openOnPhone()) HomeMessage.OPENED_ON_PHONE else HomeMessage.OPEN_FAILED
        }
    }

    fun requestSync() {
        work.launch { commands.requestSync() }
    }

    fun clearMessage() {
        message.value = null
    }
}

data class NapUiState(
    val use24h: Boolean = true,
    val localNap: LocalNap? = null,
    val busy: Boolean = false,
    val result: NapResult? = null,
)

/** Nap: 5/10/20/30 min on the phone, or on the watch when the phone is away. */
class NapViewModel(
    private val engine: WatchEngine,
    private val commands: PhoneCommands,
    states: Flow<WatchState>,
    private val work: CoroutineScope,
) : ViewModel() {
    private val local = MutableStateFlow(NapUiState())

    val state: StateFlow<NapUiState> = combine(states, local) { s, l -> l.copy(use24h = s.use24h, localNap = s.nap) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), NapUiState())

    fun nap(minutes: Int) {
        if (local.value.busy) return
        local.update { it.copy(busy = true) }
        work.launch {
            val result = commands.nap(minutes)
            local.update { it.copy(busy = false, result = result) }
        }
    }

    fun cancelLocalNap() {
        viewModelScope.launch { engine.cancelLocalNap() }
    }

    fun clearResult() = local.update { it.copy(result = null) }
}

data class TimersUiState(
    /** False until the stored state was read. */
    val loaded: Boolean = false,
    val timers: List<WatchTimer> = emptyList(),
    val recent: List<Long> = emptyList(),
    val now: Long = 0L,
    val use24h: Boolean = true,
    val canAdd: Boolean = true,
    /** The phone's own timers ("On phone"), ringing ones first; empty while the phone publishes none. */
    val phoneTimers: List<WearTimer> = emptyList(),
    /** The phone is in reach: its timers count down and take requests. */
    val phoneConnected: Boolean = true,
    /** A request for a phone timer reached no phone (shown once). */
    val phoneUnreachable: Boolean = false,
) {
    fun phoneTimer(id: Long): WearTimer? = phoneTimers.firstOrNull { it.id == id }

    /** Phone timer [timer] counts down and takes requests now (connected and not out of touch). */
    fun live(timer: WearTimer): Boolean = phoneConnected && !timer.isStaleAt(now)
}

/**
 * Timers: the watch's own (started, paused, deleted here; they ring here) and the phone's under
 * "On phone", whose buttons are requests to the phone ([commands], sent in [work] so they finish
 * when the screen closes).
 */
class TimersViewModel(
    private val engine: WatchEngine,
    states: Flow<WatchState>,
    ticker: Flow<Long>,
    private val commands: PhoneCommands? = null,
    private val work: CoroutineScope? = null,
) : ViewModel() {
    private val unreachable = MutableStateFlow(false)

    val state: StateFlow<TimersUiState> = combine(states, ticker, unreachable) { s, now, failed ->
        TimersUiState(
            loaded = true,
            timers = s.timers.sortedBy { it.createdAt },
            recent = s.recentTimerMillis,
            now = now,
            use24h = s.use24h,
            canAdd = s.timers.size < io.github.tweeter042.alarmclock.wear.clock.TimerLogic.MAX_TIMERS,
            phoneTimers = PhoneTimers.shown(s),
            phoneConnected = s.phoneConnected,
            phoneUnreachable = failed,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), TimersUiState())

    fun start(durationMillis: Long) = launch { engine.startTimer(durationMillis) }

    fun pause(id: Long) = launch { engine.pauseTimer(id) }

    fun resume(id: Long) = launch { engine.resumeTimer(id) }

    fun delete(id: Long) = launch { engine.deleteTimer(id) }

    fun addMinute(id: Long) = launch { engine.extendTimer(id) }

    /** A button of phone timer [id]: asks the phone, which owns it (the result arrives with its timers). */
    fun phoneAction(id: Long, action: WearTimerAction) {
        val commands = commands ?: return
        (work ?: viewModelScope).launch {
            if (!commands.phoneTimer(id, action)) unreachable.value = true
        }
    }

    fun clearPhoneUnreachable() {
        unreachable.value = false
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}

class StopwatchViewModel(private val engine: WatchEngine, states: Flow<WatchState>) : ViewModel() {
    val state: StateFlow<StopwatchState> = states.map { it.stopwatch }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), StopwatchState())

    fun startOrPause() {
        viewModelScope.launch { if (state.value.running) engine.stopwatchPause() else engine.stopwatchStart() }
    }

    fun lapOrReset() {
        viewModelScope.launch { if (state.value.running) engine.stopwatchLap() else engine.stopwatchReset() }
    }
}

data class InfoUiState(
    val phone: PhoneContact = PhoneContact(),
    val checking: Boolean = false,
    val lastSyncAt: Long? = null,
    val watchAlarms: Int = 0,
    val smartWake: SmartWakeSession? = null,
    val lastSmartWake: SmartWakeResult? = null,
    val smartWakeUsed: Boolean = false,
    val use24h: Boolean = true,
    val language: String = WatchState.LANGUAGE_ENGLISH,
    val now: Long = 0L,
    val syncResult: Boolean? = null,
)

class InfoViewModel(
    private val commands: PhoneCommands,
    states: Flow<WatchState>,
    ticker: Flow<Long>,
    private val work: CoroutineScope,
) : ViewModel() {
    private val checking = MutableStateFlow(false)
    private val syncResult = MutableStateFlow<Boolean?>(null)

    val state: StateFlow<InfoUiState> = combine(states, ticker, checking, syncResult) { s, now, busy, sync ->
        InfoUiState(
            phone = s.phone,
            checking = busy,
            lastSyncAt = s.alarmsReceivedAt?.takeIf { s.alarms != null },
            watchAlarms = s.alarms?.alarms.orEmpty().count(SchedulePlanner::owns),
            smartWake = s.smartWake,
            lastSmartWake = s.lastSmartWake,
            smartWakeUsed = s.alarms?.alarms.orEmpty().any { it.smartWake && it.enabled },
            use24h = s.use24h,
            language = s.language,
            now = now,
            syncResult = sync,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), InfoUiState())

    fun checkPhone() {
        if (checking.value) return
        checking.value = true
        viewModelScope.launch {
            commands.checkPhone()
            checking.value = false
        }
    }

    fun syncNow() {
        work.launch { syncResult.value = commands.requestSync() }
    }

    fun clearSyncResult() {
        syncResult.value = null
    }
}
