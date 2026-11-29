package io.github.tweeter042.alarmclock.feature.clock.stopwatch

import androidx.compose.runtime.Immutable
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState

/** One lap: its 1-based [number], its own length and the total time when it was taken. */
@Immutable
data class Lap(val number: Int, val lapMs: Long, val totalMs: Long)

/** The fastest and slowest lap numbers; null when there are fewer than two laps or all are equal. */
@Immutable
data class LapStats(val best: Int?, val worst: Int?)

/** A stopwatch reading split for display: "01:23" / "1:01:23" and the hundredths "45" (ASCII digits). */
@Immutable
data class StopwatchReading(val main: String, val hundredths: String) {
    /** "01:23.45" */
    val text: String get() = "$main.$hundredths"
}

/**
 * Stopwatch state changes, laps and formatting (pure, unit tested). Times are epoch millis. Every
 * change stamps [StopwatchState.updatedAt] with its time: the stopwatch is shared with the Galaxy
 * Watch, and the newer copy wins when the two sync. A call that changes nothing returns the same
 * state (and keeps its time).
 */
object StopwatchMath {
    /** One UI keeps up to 999 laps. */
    const val MAX_LAPS = 999

    fun elapsed(state: StopwatchState, now: Long): Long = state.elapsedAt(now).coerceAtLeast(0L)

    fun isReset(state: StopwatchState): Boolean = !state.running && state.accumulatedMs == 0L && state.laps.isEmpty()

    /** Starts or resumes. */
    fun start(state: StopwatchState, now: Long): StopwatchState =
        if (state.running) state else state.copy(running = true, startedAt = now, updatedAt = now)

    /** Pauses, folding the running segment into the accumulated time. */
    fun pause(state: StopwatchState, now: Long): StopwatchState =
        if (!state.running) state else state.copy(running = false, startedAt = null, accumulatedMs = elapsed(state, now), updatedAt = now)

    /** Records a lap at [now] (only while running, at most [MAX_LAPS]). */
    fun lap(state: StopwatchState, now: Long): StopwatchState {
        if (!state.running || state.laps.size >= MAX_LAPS) return state
        val total = elapsed(state, now)
        // A clock that jumped backwards must not create a lap before the previous one.
        if (total < (state.laps.lastOrNull() ?: 0L)) return state
        return state.copy(laps = state.laps + total, updatedAt = now)
    }

    /** Back to zero, no laps (reset at [now]). */
    fun reset(now: Long): StopwatchState = StopwatchState(updatedAt = now)

    /** Laps in the order taken. */
    fun laps(state: StopwatchState): List<Lap> {
        var previous = 0L
        return state.laps.mapIndexed { index, total ->
            Lap(number = index + 1, lapMs = (total - previous).coerceAtLeast(0L), totalMs = total).also { previous = total }
        }
    }

    /** The lap running now: its number and how long it has lasted so far. */
    fun currentLap(state: StopwatchState, now: Long): Lap {
        val total = elapsed(state, now)
        val last = state.laps.lastOrNull() ?: 0L
        return Lap(number = state.laps.size + 1, lapMs = (total - last).coerceAtLeast(0L), totalMs = total)
    }

    fun stats(laps: List<Lap>): LapStats {
        if (laps.size < 2) return LapStats(null, null)
        val best = laps.minBy { it.lapMs }
        val worst = laps.maxBy { it.lapMs }
        if (best.lapMs == worst.lapMs) return LapStats(null, null)
        return LapStats(best.number, worst.number)
    }

    /** "00:05.23" below an hour, "1:02:03.45" from one hour on (hundredths rounded down). */
    fun reading(elapsedMs: Long): StopwatchReading {
        val ms = elapsedMs.coerceAtLeast(0L)
        val hundredths = (ms / 10 % 100).toInt()
        val totalSeconds = ms / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds / 60 % 60).toInt()
        val seconds = (totalSeconds % 60).toInt()
        val main = if (hours > 0) "$hours:${two(minutes)}:${two(seconds)}" else "${two(minutes)}:${two(seconds)}"
        return StopwatchReading(main, two(hundredths))
    }

    /** "01:23.45" */
    fun format(elapsedMs: Long): String = reading(elapsedMs).text

    /**
     * The text shared by "Share laps": a header line with the total, then one line per lap,
     * newest last. [header] gets the total, [line] the lap number, lap time and total.
     */
    fun shareText(state: StopwatchState, now: Long, header: (String) -> String, line: (Int, String, String) -> String): String =
        buildString {
            append(header(format(elapsed(state, now))))
            laps(state).forEach { lap -> append('\n').append(line(lap.number, format(lap.lapMs), format(lap.totalMs))) }
        }

    private fun two(value: Int) = value.toString().padStart(2, '0')
}
