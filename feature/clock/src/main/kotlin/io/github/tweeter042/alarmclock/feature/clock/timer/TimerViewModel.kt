package io.github.tweeter042.alarmclock.feature.clock.timer

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.repository.TimerRepository
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.core.model.service.WatchTimers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class TimerUiState(
    val loaded: Boolean = false,
    val timers: List<TimerModel> = emptyList(),
    val presets: List<TimerPreset> = emptyList(),
    /** The Galaxy Watch's own timers ("On watch"), ringing ones first. */
    val watch: WatchTimers = WatchTimers(),
) {
    val runningCount: Int get() = timers.count { it.state == TimerState.RUNNING }
    val hasTimers: Boolean get() = timers.isNotEmpty()
    val hasWatchTimers: Boolean get() = watch.timers.isNotEmpty()
}

/** Timers in creation order, except that ringing ones come first (they need the user now). */
internal fun ringingFirst(timers: List<TimerModel>): List<TimerModel> =
    timers.sortedBy { if (it.state == TimerState.RINGING) 0 else 1 }

sealed interface TimerEvent {
    data class Deleted(val timer: TimerModel) : TimerEvent
    data class PresetDeleted(val preset: TimerPreset) : TimerEvent
    data object Failed : TimerEvent

    /** A request for a watch timer reached no watch. */
    data object WatchUnreachable : TimerEvent
}

/**
 * The timer screen: timers and presets from the repository, every action through [TimerController].
 * The Galaxy Watch's own timers come from [watchTimers]; their buttons ask the watch, which owns
 * them ([sendToWatch], false when no watch got the request).
 */
class TimerViewModel(
    private val timers: TimerRepository,
    private val controller: TimerController,
    watchTimers: Flow<WatchTimers> = flowOf(WatchTimers()),
    private val sendToWatch: suspend (timerId: Long, action: RemoteTimerAction) -> Boolean = { _, _ -> false },
) : ViewModel() {

    private val events = Channel<TimerEvent>(Channel.BUFFERED)
    val eventFlow: Flow<TimerEvent> = events.receiveAsFlow()

    /** Never holds the screen back: empty until the bridge answers, empty again if it fails. */
    private val watch: Flow<WatchTimers> = watchTimers
        .onStart { emit(WatchTimers()) }
        .catch { e ->
            Log.w(TAG, "Watch timers unavailable", e)
            emit(WatchTimers())
        }
        .map { it.copy(timers = ringingFirst(it.timers)) }

    val state: StateFlow<TimerUiState> = combine(timers.observeTimers(), timers.observePresets(), watch) { list, presets, watch ->
        TimerUiState(loaded = true, timers = ringingFirst(list), presets = presets.sortedWith(compareBy({ it.sortOrder }, { it.id })), watch = watch)
    }
        .catch { e ->
            Log.e(TAG, "Timers could not be loaded", e)
            emit(TimerUiState(loaded = true))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), TimerUiState())

    /** Starts a new timer of [durationMs]. */
    fun startNew(durationMs: Long, label: String = "") = run { controller.create(durationMs, label) ?: throw IllegalArgumentException("invalid length") }

    fun startPreset(preset: TimerPreset) = startNew(preset.durationMs, preset.label)

    /** Start / pause / resume button. */
    fun toggle(id: Long) = run { controller.toggle(id) }

    fun reset(id: Long) = run { controller.reset(id) }

    fun addMinute(id: Long) = run { controller.addMinute(id) }

    fun rename(id: Long, label: String) = run { controller.rename(id, label) }

    fun delete(id: Long) = run { controller.delete(id)?.let { events.send(TimerEvent.Deleted(it)) } }

    fun restore(timer: TimerModel) = run { controller.restore(timer) }

    fun savePreset(preset: TimerPreset) = run {
        require(TimerTransitions.isValidDuration(preset.durationMs)) { "invalid preset length" }
        timers.upsertPreset(preset.copy(label = preset.label.trim()))
    }

    fun deletePreset(preset: TimerPreset) = run {
        timers.deletePreset(preset.id)
        events.send(TimerEvent.PresetDeleted(preset))
    }

    fun restorePreset(preset: TimerPreset) = run { timers.upsertPreset(preset) }

    /** A button of watch timer [timer]: the watch applies it (and shows the result through [watchTimers]). */
    fun watchAction(timer: TimerModel, action: RemoteTimerAction) = run {
        if (!sendToWatch(timer.id, action)) events.send(TimerEvent.WatchUnreachable)
    }

    private fun run(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Timer action failed", e)
                events.send(TimerEvent.Failed)
            }
        }
    }

    private companion object {
        const val TAG = "AlarmClock/Timer"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
