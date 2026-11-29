package io.github.tweeter042.alarmclock.feature.clock.stopwatch

import android.util.Log
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.repository.StopwatchRepository
import io.github.tweeter042.alarmclock.feature.clock.notification.StopwatchNotifier
import kotlinx.coroutines.CancellationException

/**
 * Every stopwatch action (screen and notification buttons): an atomic update of the persisted
 * [StopwatchState] (it survives process death) followed by the ongoing notification.
 */
class StopwatchController(
    private val repository: StopwatchRepository,
    private val notifier: StopwatchNotifier = StopwatchNotifier.None,
    private val now: () -> Long = System::currentTimeMillis,
) {
    suspend fun start() = edit { StopwatchMath.start(it, now()) }

    suspend fun pause() = edit { StopwatchMath.pause(it, now()) }

    /** Start / pause button. */
    suspend fun toggle() = edit { if (it.running) StopwatchMath.pause(it, now()) else StopwatchMath.start(it, now()) }

    suspend fun lap() = edit { StopwatchMath.lap(it, now()) }

    suspend fun reset() = edit { StopwatchMath.reset() }

    private suspend fun edit(transform: (StopwatchState) -> StopwatchState): StopwatchState {
        repository.update(transform)
        val state = repository.current()
        try {
            notifier.show(state)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AlarmClock/Stopwatch", "Stopwatch notification update failed", e)
        }
        return state
    }
}
