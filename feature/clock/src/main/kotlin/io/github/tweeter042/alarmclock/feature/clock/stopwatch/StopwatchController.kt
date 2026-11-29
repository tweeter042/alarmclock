package io.github.tweeter042.alarmclock.feature.clock.stopwatch

import android.util.Log
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.repository.StopwatchRepository
import io.github.tweeter042.alarmclock.feature.clock.notification.StopwatchNotifier
import kotlinx.coroutines.CancellationException

/**
 * Every stopwatch action (screen, notification buttons and the Galaxy Watch): an atomic update of
 * the persisted [StopwatchState] (it survives process death) followed by the ongoing notification.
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

    suspend fun reset() = edit { StopwatchMath.reset(now()) }

    /**
     * Takes over [remote], the Galaxy Watch's copy of the shared stopwatch, if it changed later than
     * the phone's ([StopwatchState.updatedAt]) — or the phone's was never used since change times
     * exist (at zero, no time) — decided atomically with the stored state, with the same
     * notification as a change made here. Returns true when it was taken over.
     */
    suspend fun adopt(remote: StopwatchState): Boolean {
        var adopted = false
        repository.update { current ->
            val unused = current.updatedAt == 0L && StopwatchMath.isReset(current)
            adopted = remote != current && (remote.updatedAt > current.updatedAt || unused)
            if (adopted) remote else current
        }
        if (adopted) notify(repository.current())
        return adopted
    }

    private suspend fun edit(transform: (StopwatchState) -> StopwatchState): StopwatchState {
        repository.update(transform)
        val state = repository.current()
        notify(state)
        return state
    }

    private suspend fun notify(state: StopwatchState) {
        try {
            notifier.show(state)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AlarmClock/Stopwatch", "Stopwatch notification update failed", e)
        }
    }
}
