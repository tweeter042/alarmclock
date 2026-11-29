package io.github.tweeter042.alarmclock.feature.clock.stopwatch

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.repository.StopwatchRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class StopwatchUiState(
    val loaded: Boolean = false,
    val stopwatch: StopwatchState = StopwatchState(),
    /** Laps newest first, as listed. */
    val laps: List<Lap> = emptyList(),
    val stats: LapStats = LapStats(null, null),
) {
    val isReset: Boolean get() = StopwatchMath.isReset(stopwatch)

    companion object {
        fun of(state: StopwatchState): StopwatchUiState {
            val laps = StopwatchMath.laps(state)
            return StopwatchUiState(loaded = true, stopwatch = state, laps = laps.asReversed().toList(), stats = StopwatchMath.stats(laps))
        }
    }
}

/** The stopwatch screen: the persisted state (it survives process death) and the controller's actions. */
class StopwatchViewModel(
    repository: StopwatchRepository,
    private val controller: StopwatchController,
) : ViewModel() {

    val state: StateFlow<StopwatchUiState> = repository.state
        .map(StopwatchUiState::of)
        .catch { e ->
            Log.e(TAG, "Stopwatch could not be loaded", e)
            emit(StopwatchUiState(loaded = true))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), StopwatchUiState())

    /** Start / pause / resume. */
    fun toggle() = run { controller.toggle() }

    fun lap() = run { controller.lap() }

    fun reset() = run { controller.reset() }

    private fun run(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Stopwatch action failed", e)
            }
        }
    }

    private companion object {
        const val TAG = "AlarmClock/Stopwatch"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
