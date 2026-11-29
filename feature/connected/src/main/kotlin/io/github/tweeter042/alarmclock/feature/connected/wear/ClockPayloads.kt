package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.shared.wear.WearStopwatchPayload
import io.github.tweeter042.alarmclock.shared.wear.WearTimer
import io.github.tweeter042.alarmclock.shared.wear.WearTimerAction
import io.github.tweeter042.alarmclock.shared.wear.WearTimerState
import io.github.tweeter042.alarmclock.shared.wear.WearTimersPayload

/** Phone timers and stopwatch ⇄ the watch protocol's clock payloads (pure, unit tested). */
internal object ClockPayloads {

    /** Every phone timer for the watch (oldest first), each stamped with when it last changed. */
    fun timers(timers: List<TimerModel>, previous: WearTimersPayload?, now: Long): WearTimersPayload =
        WearTimersPayload.stamped(timers.sortedWith(compareBy({ it.createdAt }, { it.id })).map(::timer), previous, now)

    fun timer(timer: TimerModel): WearTimer = WearTimer(
        id = timer.id,
        label = timer.label,
        durationMillis = timer.durationMs,
        state = when (timer.state) {
            TimerState.IDLE -> WearTimerState.IDLE
            TimerState.RUNNING -> WearTimerState.RUNNING
            TimerState.PAUSED -> WearTimerState.PAUSED
            TimerState.RINGING -> WearTimerState.RINGING
        },
        endAt = timer.endAt,
        remainingMillis = timer.remainingMs,
        createdAt = timer.createdAt,
    )

    /** A watch timer as the phone's timer screen shows it under "On watch" (only the shown fields matter). */
    fun watchTimer(timer: WearTimer): TimerModel = TimerModel(
        id = timer.id,
        label = timer.label,
        durationMs = timer.durationMillis,
        state = when (timer.state) {
            WearTimerState.IDLE -> TimerState.IDLE
            WearTimerState.RUNNING -> TimerState.RUNNING
            WearTimerState.PAUSED -> TimerState.PAUSED
            WearTimerState.RINGING -> TimerState.RINGING
        },
        endAt = timer.endAt,
        remainingMs = timer.remainingMillis,
        createdAt = timer.createdAt,
    )

    fun stopwatch(state: StopwatchState): WearStopwatchPayload = WearStopwatchPayload(
        running = state.running,
        runningSince = state.startedAt.takeIf { state.running },
        accumulatedMillis = state.accumulatedMs,
        laps = state.laps,
        updatedAt = state.updatedAt,
    )

    /** The watch's stopwatch as the phone stores it (a running one without a start counts from its change). */
    fun stopwatchState(payload: WearStopwatchPayload): StopwatchState = StopwatchState(
        running = payload.running,
        startedAt = if (payload.running) payload.runningSince ?: payload.updatedAt else null,
        accumulatedMs = payload.accumulatedMillis.coerceAtLeast(0L),
        laps = payload.laps,
        updatedAt = payload.updatedAt,
    )

    fun action(action: WearTimerAction): RemoteTimerAction = when (action) {
        WearTimerAction.PAUSE -> RemoteTimerAction.PAUSE
        WearTimerAction.RESUME -> RemoteTimerAction.RESUME
        WearTimerAction.ADD_MINUTE -> RemoteTimerAction.ADD_MINUTE
        WearTimerAction.RESET -> RemoteTimerAction.RESET
        WearTimerAction.DELETE -> RemoteTimerAction.DELETE
        WearTimerAction.STOP -> RemoteTimerAction.STOP
    }

    fun wearAction(action: RemoteTimerAction): WearTimerAction = when (action) {
        RemoteTimerAction.PAUSE -> WearTimerAction.PAUSE
        RemoteTimerAction.RESUME -> WearTimerAction.RESUME
        RemoteTimerAction.ADD_MINUTE -> WearTimerAction.ADD_MINUTE
        RemoteTimerAction.RESET -> WearTimerAction.RESET
        RemoteTimerAction.DELETE -> WearTimerAction.DELETE
        RemoteTimerAction.STOP -> WearTimerAction.STOP
    }
}
