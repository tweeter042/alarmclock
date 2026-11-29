package io.github.tweeter042.alarmclock.feature.clock.notification

import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel

/** Shows or removes a timer's ongoing notification (implemented with the system notifications). */
interface TimerNotifier {
    /** Posts the notification [timer] needs in its state (running / paused), or removes it. */
    suspend fun show(timer: TimerModel)

    suspend fun cancel(timerId: Long)

    /** No notifications (tests, previews). */
    object None : TimerNotifier {
        override suspend fun show(timer: TimerModel) = Unit
        override suspend fun cancel(timerId: Long) = Unit
    }
}

/** Shows or removes the stopwatch notification. */
interface StopwatchNotifier {
    /** Running or paused: posts the notification; reset: removes it. */
    suspend fun show(state: StopwatchState)

    object None : StopwatchNotifier {
        override suspend fun show(state: StopwatchState) = Unit
    }
}
