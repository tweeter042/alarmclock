package io.github.tweeter042.alarmclock.feature.clock.remote

import android.content.Context
import android.util.Log
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.repository.StopwatchRepository
import io.github.tweeter042.alarmclock.core.model.repository.TimerRepository
import io.github.tweeter042.alarmclock.core.model.service.PhoneClockControl
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.feature.clock.notification.NotificationPoster
import io.github.tweeter042.alarmclock.feature.clock.notification.SystemStopwatchNotifier
import io.github.tweeter042.alarmclock.feature.clock.notification.SystemTimerNotifier
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchController
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerController
import kotlinx.coroutines.CancellationException

/**
 * The Galaxy Watch's requests for the phone's timers and stopwatch ([PhoneClockControl], wired by
 * :app into feature:connected). They go through [TimerController] and [StopwatchController], the
 * same code as the timer and stopwatch screens and their notification buttons, so the alarm engine
 * schedules, rings and stops the timers and the notifications follow:
 *
 * | Watch | Phone timer |
 * |---|---|
 * | PAUSE | `pause` (Pause) |
 * | RESUME | `start` (Resume / Start) |
 * | ADD_MINUTE | `addMinute` (+1 min, also on a ringing timer) |
 * | RESET | `reset` (Reset) |
 * | STOP | `stop`: only a ringing timer (Stop) |
 * | DELETE | `delete` (no undo) |
 *
 * The watch's stopwatch is taken over with [StopwatchController.adopt] when it is newer. Never
 * throws; a request that does not apply changes nothing.
 */
class ClockRemoteControl internal constructor(
    private val timers: TimerRepository,
    private val newTimerController: () -> TimerController?,
    newStopwatchController: () -> StopwatchController,
) : PhoneClockControl {

    /**
     * The control :app hands to feature:connected. [engine] is a provider because the app graph
     * builds it after the connected services; timer requests that arrive before it exists do
     * nothing. Construction does no I/O.
     */
    constructor(
        context: Context,
        timers: TimerRepository,
        stopwatch: StopwatchRepository,
        settings: SettingsRepository,
        engine: () -> AlarmEngine?,
        now: () -> Long = System::currentTimeMillis,
    ) : this(
        timers = timers,
        newTimerController = { engine()?.let { TimerController(timers, it, SystemTimerNotifier(NotificationPoster(context, settings), now), now) } },
        newStopwatchController = { StopwatchController(stopwatch, SystemStopwatchNotifier(NotificationPoster(context, settings), now), now) },
    )

    private val stopwatch: StopwatchController by lazy(newStopwatchController)

    /** One controller for every watch request (its lock keeps them in order). */
    @Volatile private var timerController: TimerController? = null

    private fun timerController(): TimerController? = timerController ?: newTimerController()?.also { timerController = it }

    override suspend fun applyTimerAction(timerId: Long, action: RemoteTimerAction): Boolean = guarded("Timer $action from the watch") {
        val controller = timerController() ?: run {
            Log.w(TAG, "Timer $action from the watch before the alarm engine exists")
            return@guarded false
        }
        val before = timers.getTimer(timerId) ?: return@guarded false
        val after = when (action) {
            RemoteTimerAction.PAUSE -> controller.pause(timerId)
            RemoteTimerAction.RESUME -> controller.start(timerId)
            RemoteTimerAction.ADD_MINUTE -> controller.addMinute(timerId)
            RemoteTimerAction.RESET -> controller.reset(timerId)
            RemoteTimerAction.STOP -> controller.stop(timerId)
            RemoteTimerAction.DELETE -> return@guarded controller.delete(timerId) != null
        }
        after != null && after != before
    }

    override suspend fun adoptStopwatch(state: StopwatchState): Boolean = guarded("Stopwatch from the watch") { stopwatch.adopt(state) }

    private suspend fun guarded(what: String, block: suspend () -> Boolean): Boolean = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "$what failed", e)
        false
    }

    private companion object {
        const val TAG = "AlarmClock/ClockSync"
    }
}
