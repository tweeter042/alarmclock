package io.github.tweeter042.alarmclock.feature.clock.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.ui.appGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Pause / Resume / +1 min / Stop on a timer notification. Goes through the same
 * [io.github.tweeter042.alarmclock.feature.clock.timer.TimerController] as the timer screen, so
 * the repository, the alarm engine (schedule / cancel) and the notification stay in sync.
 */
class TimerActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action?.takeIf { it in ACTIONS } ?: return
        val timerId = timerIdOf(intent) ?: return
        runAsync(context, "timer $action") { app, graph ->
            val controller = ClockControllers.timer(app, graph)
            when (action) {
                ACTION_PAUSE -> controller.pause(timerId)
                ACTION_RESUME -> controller.start(timerId)
                ACTION_ADD_MINUTE -> controller.addMinute(timerId)
                ACTION_STOP -> controller.reset(timerId)
            }
        }
    }

    companion object {
        const val ACTION_PAUSE = "io.github.tweeter042.alarmclock.clock.action.TIMER_PAUSE"
        const val ACTION_RESUME = "io.github.tweeter042.alarmclock.clock.action.TIMER_RESUME"
        const val ACTION_ADD_MINUTE = "io.github.tweeter042.alarmclock.clock.action.TIMER_ADD_MINUTE"
        const val ACTION_STOP = "io.github.tweeter042.alarmclock.clock.action.TIMER_STOP"
        private val ACTIONS = listOf(ACTION_PAUSE, ACTION_RESUME, ACTION_ADD_MINUTE, ACTION_STOP)
        private const val SCHEME = "clock-timer"

        /** Explicit intent for [action] on timer [timerId] (the id is in the data URI, so each timer gets its own PendingIntent). */
        fun intent(context: Context, action: String, timerId: Long): Intent =
            Intent(context, TimerActionReceiver::class.java)
                .setAction(action)
                .setData(Uri.fromParts(SCHEME, timerId.toString(), null))

        fun timerIdOf(intent: Intent): Long? =
            intent.data?.takeIf { it.scheme == SCHEME }?.schemeSpecificPart?.toLongOrNull()?.takeIf { it > 0 }

        internal fun requestCode(action: String): Int = REQUEST_BASE + ACTIONS.indexOf(action)

        private const val REQUEST_BASE = 0x0043_4B10
    }
}

/** Pause / Resume / Lap / Reset on the stopwatch notification. */
class StopwatchActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action?.takeIf { it in ACTIONS } ?: return
        runAsync(context, "stopwatch $action") { app, graph ->
            val controller = ClockControllers.stopwatch(app, graph)
            when (action) {
                ACTION_PAUSE -> controller.pause()
                ACTION_RESUME -> controller.start()
                ACTION_LAP -> controller.lap()
                ACTION_RESET -> controller.reset()
            }
        }
    }

    companion object {
        const val ACTION_PAUSE = "io.github.tweeter042.alarmclock.clock.action.STOPWATCH_PAUSE"
        const val ACTION_RESUME = "io.github.tweeter042.alarmclock.clock.action.STOPWATCH_RESUME"
        const val ACTION_LAP = "io.github.tweeter042.alarmclock.clock.action.STOPWATCH_LAP"
        const val ACTION_RESET = "io.github.tweeter042.alarmclock.clock.action.STOPWATCH_RESET"
        private val ACTIONS = listOf(ACTION_PAUSE, ACTION_RESUME, ACTION_LAP, ACTION_RESET)

        fun intent(context: Context, action: String): Intent = Intent(context, StopwatchActionReceiver::class.java).setAction(action)

        internal fun requestCode(action: String): Int = REQUEST_BASE + ACTIONS.indexOf(action)

        private const val REQUEST_BASE = 0x0043_4B20
    }
}

/** Runs [block] in the app scope while keeping the broadcast alive (at most [RECEIVER_TIMEOUT_MILLIS]). */
private fun BroadcastReceiver.runAsync(context: Context, what: String, block: suspend (Context, AppGraph) -> Unit) {
    val app = context.applicationContext
    val graph = try {
        app.appGraph()
    } catch (e: Exception) {
        Log.e(ClockChannels.TAG, "No app graph for $what", e)
        return
    }
    // Null when onReceive is called directly (tests); the work still runs in the app scope.
    val pending: BroadcastReceiver.PendingResult? = goAsync()
    graph.appScope.launch {
        try {
            withTimeout(RECEIVER_TIMEOUT_MILLIS) { block(app, graph) }
        } catch (e: CancellationException) {
            Log.w(ClockChannels.TAG, "$what did not finish in time")
        } catch (e: Exception) {
            Log.e(ClockChannels.TAG, "$what failed", e)
        } finally {
            pending?.finish()
        }
    }
}

private const val RECEIVER_TIMEOUT_MILLIS = 9_000L
