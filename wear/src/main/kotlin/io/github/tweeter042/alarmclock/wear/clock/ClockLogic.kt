package io.github.tweeter042.alarmclock.wear.clock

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

    /** Remembers [durationMillis] as the newest recent duration (no duplicates). */
    fun recent(recent: List<Long>, durationMillis: Long): List<Long> =
        (listOf(durationMillis) + recent.filterNot { it == durationMillis }).take(MAX_RECENT)
}

/**
 * Stopwatch on the watch. Runs on the elapsed-realtime clock (immune to clock changes); after a
 * reboot (another boot count, elapsed realtime starts again from zero) the wall-clock start is used.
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
        if (state.running) state else state.copy(running = true, startedAtElapsed = now.elapsed, startedAtWall = now.wall, startedBoot = now.boot)

    fun pause(state: StopwatchState, now: StopwatchNow): StopwatchState =
        if (!state.running) state else state.copy(running = false, accumulatedMillis = elapsed(state, now))

    fun lap(state: StopwatchState, now: StopwatchNow): StopwatchState =
        if (!state.running || state.laps.size >= MAX_LAPS) state else state.copy(laps = state.laps + elapsed(state, now))

    fun reset(): StopwatchState = StopwatchState()

    /** Length of each lap (lap i minus lap i-1), oldest first. */
    fun lapDurations(laps: List<Long>): List<Long> = laps.mapIndexed { i, total -> total - (if (i == 0) 0L else laps[i - 1]) }
}
