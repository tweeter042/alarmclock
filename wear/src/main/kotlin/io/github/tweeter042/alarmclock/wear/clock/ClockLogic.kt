package io.github.tweeter042.alarmclock.wear.clock

import io.github.tweeter042.alarmclock.shared.wear.WearStopwatchPayload
import io.github.tweeter042.alarmclock.shared.wear.WearTimer
import io.github.tweeter042.alarmclock.shared.wear.WearTimerState
import kotlinx.serialization.Serializable

@Serializable
enum class TimerStatus { RUNNING, PAUSED, RINGING }

/** A countdown timer on the watch (standalone: it rings on the watch even without the phone). */
@Serializable
data class WatchTimer(
    val id: Long,
    val durationMillis: Long,
    val status: TimerStatus,
    /** End time while RUNNING (epoch millis); the end that rang while RINGING. */
    val endAt: Long? = null,
    /** Time left while PAUSED. */
    val remainingMillis: Long = durationMillis,
    val createdAt: Long = 0L,
)

/** Timer state changes (pure). Times are epoch millis. */
object TimerLogic {
    const val MAX_TIMERS = 6
    const val MAX_DURATION_MILLIS = 24L * 60 * 60_000 - 1_000
    const val MAX_RECENT = 4

    fun create(id: Long, durationMillis: Long, now: Long): WatchTimer {
        val duration = durationMillis.coerceIn(1_000L, MAX_DURATION_MILLIS)
        return WatchTimer(id = id, durationMillis = duration, status = TimerStatus.RUNNING, endAt = now + duration, remainingMillis = duration, createdAt = now)
    }

    fun remaining(timer: WatchTimer, now: Long): Long = when (timer.status) {
        TimerStatus.RUNNING -> ((timer.endAt ?: now) - now).coerceAtLeast(0L)
        TimerStatus.PAUSED -> timer.remainingMillis.coerceAtLeast(0L)
        TimerStatus.RINGING -> 0L
    }

    /** 0.0 (just started) … 1.0 (done). */
    fun progress(timer: WatchTimer, now: Long): Float {
        if (timer.durationMillis <= 0L) return 1f
        return (1f - remaining(timer, now).toFloat() / timer.durationMillis).coerceIn(0f, 1f)
    }

    fun pause(timer: WatchTimer, now: Long): WatchTimer =
        if (timer.status != TimerStatus.RUNNING) timer
        else timer.copy(status = TimerStatus.PAUSED, remainingMillis = remaining(timer, now), endAt = null)

    fun resume(timer: WatchTimer, now: Long): WatchTimer =
        if (timer.status != TimerStatus.PAUSED) timer
        else timer.copy(status = TimerStatus.RUNNING, endAt = now + timer.remainingMillis.coerceAtLeast(1_000L))

    /** The end time passed: the timer rings. */
    fun ring(timer: WatchTimer): WatchTimer = timer.copy(status = TimerStatus.RINGING, remainingMillis = 0L)

    /** "+1 minute": while running it adds a minute; a ringing or paused timer runs again. */
    fun extend(timer: WatchTimer, millis: Long, now: Long): WatchTimer = when (timer.status) {
        TimerStatus.RUNNING -> timer.copy(endAt = (timer.endAt ?: now) + millis, durationMillis = timer.durationMillis + millis)
        TimerStatus.PAUSED -> timer.copy(remainingMillis = timer.remainingMillis + millis, durationMillis = timer.durationMillis + millis)
        TimerStatus.RINGING -> timer.copy(status = TimerStatus.RUNNING, endAt = now + millis, remainingMillis = millis, durationMillis = millis)
    }

    /**
     * Back to its full length, paused (the phone's Reset; a watch timer has no idle state). A
     * ringing timer is stopped by its ring instead (see WatchEngine.timerCommand).
     */
    fun reset(timer: WatchTimer): WatchTimer =
        if (timer.status == TimerStatus.RINGING) timer else timer.copy(status = TimerStatus.PAUSED, endAt = null, remainingMillis = timer.durationMillis)

    /** [timer] as the watch publishes it for the phone (WATCH_TIMERS; watch timers have no names). */
    fun toWear(timer: WatchTimer): WearTimer = WearTimer(
        id = timer.id,
        durationMillis = timer.durationMillis,
        state = when (timer.status) {
            TimerStatus.RUNNING -> WearTimerState.RUNNING
            TimerStatus.PAUSED -> WearTimerState.PAUSED
            TimerStatus.RINGING -> WearTimerState.RINGING
        },
        endAt = timer.endAt,
        remainingMillis = timer.remainingMillis,
        createdAt = timer.createdAt,
    )

    /** Remembers [durationMillis] as the newest recent duration (no duplicates). */
    fun recent(recent: List<Long>, durationMillis: Long): List<Long> =
        (listOf(durationMillis) + recent.filterNot { it == durationMillis }).take(MAX_RECENT)
}

/**
 * Stopwatch on the watch. Runs on the elapsed-realtime clock (immune to clock changes); after a
 * reboot (another boot count, elapsed realtime starts again from zero) the wall-clock start is used.
 *
 * It is shared with the phone: every change is stamped ([updatedAt], wall clock) and published
 * (WATCH_STOPWATCH); the phone's newer copy is taken over ([StopwatchLogic.fromWear]).
 */
@Serializable
data class StopwatchState(
    val running: Boolean = false,
    val startedAtElapsed: Long = 0L,
    val startedAtWall: Long = 0L,
    /** Settings.Global.BOOT_COUNT when the current run started. */
    val startedBoot: Int = 0,
    /** Time counted before the current run. */
    val accumulatedMillis: Long = 0L,
    /** Total time at each lap, oldest first. */
    val laps: List<Long> = emptyList(),
    /** When it last changed (start, pause, lap, reset), here or on the phone (wall clock). 0 = never. */
    val updatedAt: Long = 0L,
) {
    val isReset: Boolean get() = !running && accumulatedMillis == 0L && laps.isEmpty()
}

/** "Now" on the three clocks the stopwatch uses. */
data class StopwatchNow(val elapsed: Long, val wall: Long, val boot: Int)

object StopwatchLogic {
    const val MAX_LAPS = 99

    fun elapsed(state: StopwatchState, now: StopwatchNow): Long {
        if (!state.running) return state.accumulatedMillis
        val sameBoot = now.boot == state.startedBoot && now.elapsed >= state.startedAtElapsed
        val run = if (sameBoot) now.elapsed - state.startedAtElapsed else now.wall - state.startedAtWall
        return state.accumulatedMillis + run.coerceAtLeast(0L)
    }

    fun start(state: StopwatchState, now: StopwatchNow): StopwatchState =
        if (state.running) {
            state
        } else {
            state.copy(running = true, startedAtElapsed = now.elapsed, startedAtWall = now.wall, startedBoot = now.boot, updatedAt = now.wall)
        }

    fun pause(state: StopwatchState, now: StopwatchNow): StopwatchState =
        if (!state.running) state else state.copy(running = false, accumulatedMillis = elapsed(state, now), updatedAt = now.wall)

    fun lap(state: StopwatchState, now: StopwatchNow): StopwatchState =
        if (!state.running || state.laps.size >= MAX_LAPS) state else state.copy(laps = state.laps + elapsed(state, now), updatedAt = now.wall)

    /** Back to zero, no laps (reset at [now]). */
    fun reset(now: StopwatchNow): StopwatchState = StopwatchState(updatedAt = now.wall)

    /** [state] as the watch publishes it for the phone (WATCH_STOPWATCH): wall-clock start of the run. */
    fun toWear(state: StopwatchState): WearStopwatchPayload = WearStopwatchPayload(
        running = state.running,
        runningSince = if (state.running) state.startedAtWall else null,
        accumulatedMillis = state.accumulatedMillis,
        laps = state.laps,
        updatedAt = state.updatedAt,
    )

    /**
     * The phone's stopwatch [payload] taken over at [now]: the run's wall-clock start becomes this
     * boot's elapsed-realtime start, so it keeps counting like a run started here.
     */
    fun fromWear(payload: WearStopwatchPayload, now: StopwatchNow): StopwatchState {
        if (!payload.running) {
            return StopwatchState(accumulatedMillis = payload.accumulatedMillis.coerceAtLeast(0L), laps = payload.laps, updatedAt = payload.updatedAt)
        }
        val since = payload.runningSince ?: payload.updatedAt
        return StopwatchState(
            running = true,
            startedAtElapsed = now.elapsed - (now.wall - since),
            startedAtWall = since,
            startedBoot = now.boot,
            accumulatedMillis = payload.accumulatedMillis.coerceAtLeast(0L),
            laps = payload.laps,
            updatedAt = payload.updatedAt,
        )
    }

    /** Length of each lap (lap i minus lap i-1), oldest first. */
    fun lapDurations(laps: List<Long>): List<Long> = laps.mapIndexed { i, total -> total - (if (i == 0) 0L else laps[i - 1]) }
}
