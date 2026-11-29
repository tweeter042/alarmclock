package io.github.tweeter042.alarmclock.feature.widgets.common

import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.repository.TimerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Starts and stops timers from outside the timer screen (widgets, AlarmClock intents), following
 * the engine contract of core:alarm: a RUNNING timer keeps its `endAt` in the repository and is
 * registered with `engine.scheduleTimer(id, endAt)`; stopping one resets it to IDLE and calls
 * `engine.cancelTimer(id)`. The timer notification follows the repository on its own.
 */
class TimerStarter(
    private val timers: TimerRepository,
    private val engine: AlarmEngine,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /**
     * Starts an idle timer with the same length and label if there is one (so repeated voice
     * requests do not pile up timers), otherwise a new timer. Returns the timer id.
     */
    suspend fun startIdenticalOrNew(durationMs: Long, label: String): Long {
        val length = durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        val name = label.trim()
        val idle = timers.observeTimers().first().firstOrNull {
            it.state == TimerState.IDLE && it.durationMs == length && it.label.trim().equals(name, ignoreCase = true)
        }
        return if (idle != null) start(idle) else startNew(length, name)
    }

    /** A new RUNNING timer of [durationMs] (clamped to 1 s … 99:59:59). Returns its id. */
    suspend fun startNew(durationMs: Long, label: String): Long {
        val length = durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        val at = now()
        val timer = TimerModel(
            label = label.trim(),
            durationMs = length,
            state = TimerState.RUNNING,
            endAt = at + length,
            remainingMs = length,
            createdAt = at,
        )
        val id = timers.upsert(timer)
        schedule(id, at + length)
        return id
    }

    /** Timers that are ringing right now. */
    suspend fun ringingTimers(): List<TimerModel> = timers.observeTimers().first().filter { it.state == TimerState.RINGING }

    /** Back to IDLE with the full length; the engine stops its ring. */
    suspend fun stop(timer: TimerModel) {
        timers.upsert(timer.copy(state = TimerState.IDLE, endAt = null, remainingMs = timer.durationMs))
        try {
            engine.cancelTimer(timer.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WidgetLog.e("Timer ${timer.id}: cancel failed", e)
        }
    }

    private suspend fun start(timer: TimerModel): Long {
        val at = now()
        val left = timer.durationMs
        timers.upsert(timer.copy(state = TimerState.RUNNING, endAt = at + left, remainingMs = left))
        schedule(timer.id, at + left)
        return timer.id
    }

    private suspend fun schedule(id: Long, endAt: Long) {
        try {
            engine.scheduleTimer(id, endAt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The engine re-registers RUNNING timers from the repository on every repair.
            WidgetLog.e("Timer $id: scheduling failed; asking the engine to repair", e)
            runCatching { engine.rescheduleAll("widget timer $id schedule failed") }
        }
    }

    companion object {
        const val MIN_DURATION_MS: Long = 1_000L

        /** 99:59:59, the longest timer the timer screen can set. */
        const val MAX_DURATION_MS: Long = (99L * 3600 + 59 * 60 + 59) * 1000
    }
}
