package io.github.tweeter042.alarmclock.feature.clock.notification

import android.content.Context
import android.util.Log
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Keeps the timer and stopwatch notifications in line with the repositories, whoever changed
 * them: the engine (a timer that rings and is given "+1 min" runs again), the watch, widgets, a
 * restored backup, or a process that was restarted after a reboot (notifications do not survive
 * one). The screens and notification buttons update their notifications themselves; this covers
 * everything else.
 *
 * Start it once per process from the Application (after the user unlocked the phone):
 * ```
 * ClockNotificationSync(this, appGraph).start()
 * ```
 */
class ClockNotificationSync(
    context: Context,
    private val graph: AppGraph,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val poster = NotificationPoster(context, graph.settings)
    private val timerNotifier = SystemTimerNotifier(poster, now)
    private val stopwatchNotifier = SystemStopwatchNotifier(poster, now)

    /** Observes timers and the stopwatch until [scope] ends. */
    fun start(scope: CoroutineScope = graph.appScope): Job = scope.launch {
        launch { syncTimers() }
        launch { syncStopwatch() }
    }

    private suspend fun syncTimers() {
        val shown = HashMap<Long, String>()
        var first = true
        graph.timers.observeTimers()
            .catch { e -> Log.e(ClockChannels.TAG, "Timers unavailable for notifications", e) }
            .collect { timers ->
                val at = now()
                if (first) {
                    // Notifications of timers deleted while the app was not running.
                    val known = timers.map { ClockChannels.timerNotificationId(it.id) }.toSet()
                    (poster.activeIds(ClockChannels.TAG_TIMER) - known).forEach { poster.cancel(ClockChannels.TAG_TIMER, it) }
                }
                (shown.keys - timers.map { it.id }.toSet()).forEach { id ->
                    shown.remove(id)
                    guarded { timerNotifier.cancel(id) }
                }
                timers.forEach { timer ->
                    val signature = timerSignature(timer, at)
                    if (first || signature != shown[timer.id]) {
                        guarded { timerNotifier.show(timer) }
                        if (signature == null) shown.remove(timer.id) else shown[timer.id] = signature
                    }
                }
                first = false
            }
    }

    private suspend fun syncStopwatch() {
        var shown: String? = null
        var first = true
        graph.stopwatch.state
            .catch { e -> Log.e(ClockChannels.TAG, "Stopwatch unavailable for notifications", e) }
            .collect { state ->
                val signature = stopwatchSignature(state)
                if (first || signature != shown) {
                    guarded { stopwatchNotifier.show(state) }
                    shown = signature
                }
                first = false
            }
    }

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(ClockChannels.TAG, "Notification sync step failed", e)
        }
    }

    internal companion object {
        /** What a timer's notification shows; null when it shows none. Equal signatures = nothing to update. */
        fun timerSignature(timer: TimerModel, now: Long): String? = when {
            timer.state == TimerState.RUNNING && (timer.endAt ?: 0L) > now -> "run:${timer.endAt}:${timer.label}:${timer.durationMs}"
            timer.state == TimerState.PAUSED -> "pause:${timer.remainingMs}:${timer.label}:${timer.durationMs}"
            else -> null
        }

        fun stopwatchSignature(state: StopwatchState): String? = when {
            StopwatchMath.isReset(state) -> null
            state.running -> "run:${state.startedAt}:${state.accumulatedMs}:${state.laps.size}"
            else -> "pause:${state.accumulatedMs}:${state.laps.size}"
        }
    }
}
