package io.github.tweeter042.alarmclock.feature.clock.timer

import android.util.Log
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.repository.TimerRepository
import io.github.tweeter042.alarmclock.feature.clock.notification.TimerNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Every timer action of the app (timer screen, notification buttons and the Galaxy Watch): applies
 * [TimerTransitions], saves the timer and keeps the alarm engine in sync — RUNNING timers are
 * scheduled with `engine.scheduleTimer(id, endAt)`, pause / reset / delete call
 * `engine.cancelTimer(id)` — then updates the timer's ongoing notification.
 *
 * Actions on a timer that is gone, or that do not apply to its state, do nothing.
 */
class TimerController(
    private val timers: TimerRepository,
    private val engine: AlarmEngine,
    private val notifier: TimerNotifier = TimerNotifier.None,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    /** Creates a timer of [durationMs] (running unless [start] is false). Returns its id, or null for an invalid length. */
    suspend fun create(durationMs: Long, label: String = "", start: Boolean = true): Long? = mutex.withLock {
        val timer = TimerTransitions.create(durationMs, label, now(), start) ?: return@withLock null
        val id = timers.upsert(timer)
        apply(null, timer.copy(id = id))
        id
    }

    /** IDLE / PAUSED → RUNNING. */
    suspend fun start(id: Long): TimerModel? = edit(id) { TimerTransitions.start(it, now()) }

    suspend fun pause(id: Long): TimerModel? = edit(id) { TimerTransitions.pause(it, now()) }

    /** Pause a running timer, otherwise start it. */
    suspend fun toggle(id: Long): TimerModel? = edit(id) {
        val at = now()
        if (it.state == TimerState.RUNNING) TimerTransitions.pause(it, at) else TimerTransitions.start(it, at)
    }

    /** Back to the full length (also stops a ringing timer). */
    suspend fun reset(id: Long): TimerModel? = edit(id) { TimerTransitions.reset(it) }

    /** Stop on a ringing timer: back to its full length. A timer that is not ringing is left alone. */
    suspend fun stop(id: Long): TimerModel? = edit(id) { if (it.state == TimerState.RINGING) TimerTransitions.reset(it) else null }

    suspend fun addMinute(id: Long): TimerModel? = edit(id) { TimerTransitions.addMinute(it, now()) }

    suspend fun rename(id: Long, label: String): TimerModel? = edit(id) { TimerTransitions.rename(it, label) }

    /** Deletes the timer (stopping it) and returns it for "Undo". */
    suspend fun delete(id: Long): TimerModel? = mutex.withLock {
        val before = timers.getTimer(id) ?: return@withLock null
        timers.delete(id)
        apply(before, null)
        before
    }

    /**
     * Undo of [delete]: the timer comes back with its id and place. A running timer keeps running
     * if its end is still ahead; one that would have ended (or was ringing) comes back reset.
     */
    suspend fun restore(timer: TimerModel): Long = mutex.withLock {
        val at = now()
        val endAt = timer.endAt
        val revived = when (timer.state) {
            TimerState.RUNNING -> if (endAt != null && endAt > at) timer.copy(remainingMs = endAt - at) else TimerTransitions.reset(timer)
            TimerState.RINGING -> TimerTransitions.reset(timer)
            TimerState.PAUSED, TimerState.IDLE -> timer
        }
        val id = timers.upsert(revived)
        apply(null, revived.copy(id = id))
        id
    }

    private suspend fun edit(id: Long, transform: (TimerModel) -> TimerModel?): TimerModel? = mutex.withLock {
        val before = timers.getTimer(id) ?: return@withLock null
        val after = transform(before) ?: return@withLock before
        if (after == before) return@withLock before
        timers.upsert(after)
        apply(before, after)
        after
    }

    /** Engine calls first (they decide whether the timer rings), then the notification. */
    private suspend fun apply(before: TimerModel?, after: TimerModel?) {
        val id = after?.id ?: before?.id ?: return
        for (op in TimerTransitions.engineOps(before, after)) {
            try {
                when (op) {
                    is TimerEngineOp.Schedule -> engine.scheduleTimer(id, op.endAt)
                    TimerEngineOp.Cancel -> engine.cancelTimer(id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The engine re-registers RUNNING timers from the repository on every repair.
                Log.e(TAG, "Timer $id: ${op.javaClass.simpleName} failed; asking the engine to repair", e)
                runCatching { engine.rescheduleAll("timer $id ${op.javaClass.simpleName} failed") }
            }
        }
        try {
            if (after == null) notifier.cancel(id) else notifier.show(after)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Timer $id: notification update failed", e)
        }
    }

    private companion object {
        const val TAG = "AlarmClock/Timer"
    }
}
