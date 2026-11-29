package io.github.tweeter042.alarmclock.feature.clock.worldclock

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.entity.WorldClock
import io.github.tweeter042.alarmclock.core.model.repository.WorldClockRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class WorldClockUiState(
    val loaded: Boolean = false,
    /** The saved clocks in the user's order. */
    val cities: List<ResolvedCity> = emptyList(),
)

sealed interface WorldClockEvent {
    data class Removed(val clock: WorldClock, val city: ResolvedCity) : WorldClockEvent
}

/** Moving clocks around (pure, unit tested). */
object WorldClockOrder {
    /** [ids] with [id] moved by [delta] places (clamped to the list). */
    fun move(ids: List<Long>, id: Long, delta: Int): List<Long> {
        val from = ids.indexOf(id)
        if (from < 0) return ids
        return moveTo(ids, from, (from + delta).coerceIn(0, ids.lastIndex))
    }

    /** [ids] with the item at [from] moved to [to]. */
    fun moveTo(ids: List<Long>, from: Int, to: Int): List<Long> {
        if (from !in ids.indices || to !in ids.indices || from == to) return ids
        return ids.toMutableList().apply { add(to, removeAt(from)) }
    }
}

/** The world clock list: add, remove (with undo) and reorder. */
class WorldClockViewModel(private val repository: WorldClockRepository) : ViewModel() {

    private val events = Channel<WorldClockEvent>(Channel.BUFFERED)
    val eventFlow: Flow<WorldClockEvent> = events.receiveAsFlow()

    val state: StateFlow<WorldClockUiState> = repository.observe()
        .map { clocks -> WorldClockUiState(loaded = true, cities = clocks.sortedWith(compareBy({ it.sortOrder }, { it.id })).map(ResolvedCity::of)) }
        .catch { e ->
            Log.e(TAG, "World clocks could not be loaded", e)
            emit(WorldClockUiState(loaded = true))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), WorldClockUiState())

    /** Adds [choice] at the end, unless it is already in the list. */
    fun add(choice: CityChoice) = run {
        if (state.value.cities.none(choice::isShownBy)) repository.upsert(choice.toWorldClock())
    }

    fun remove(city: ResolvedCity) = run {
        repository.delete(city.clock.id)
        events.send(WorldClockEvent.Removed(city.clock, city))
    }

    /** Undo of [remove]: the clock comes back with its id and place. */
    fun restore(clock: WorldClock) = run { repository.upsert(clock) }

    fun move(id: Long, delta: Int) = run {
        val ids = state.value.cities.map { it.clock.id }
        val moved = WorldClockOrder.move(ids, id, delta)
        if (moved != ids) repository.reorder(moved)
    }

    /** Persists the order after a drag. */
    fun reorder(ids: List<Long>) = run {
        if (ids != state.value.cities.map { it.clock.id }) repository.reorder(ids)
    }

    private fun run(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "World clock action failed", e)
            }
        }
    }

    private companion object {
        const val TAG = "AlarmClock/WorldClock"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
