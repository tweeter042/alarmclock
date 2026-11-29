package io.github.tweeter042.alarmclock.feature.clock.timer

import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState

/** What the alarm engine must be told after a timer changed (see [TimerTransitions.engineOps]). */
sealed interface TimerEngineOp {
    /** `engine.scheduleTimer(id, endAt)`. */
    data class Schedule(val endAt: Long) : TimerEngineOp

    /** `engine.cancelTimer(id)`: removes the trigger and stops a ringing timer. */
    data object Cancel : TimerEngineOp
}

/**
 * The timer state machine (pure, unit tested). Durations are milliseconds, times epoch millis.
 *
 * ```
 * IDLE ──start──► RUNNING ──pause──► PAUSED ──resume──► RUNNING
 *   ▲                │ endAt reached: the engine sets RINGING
 *   └──── reset ─────┴──── reset / stop (any state) ─────┘
 * ```
 * The engine contract (core/alarm/README.md): a RUNNING timer keeps its `endAt` in the
 * repository and is scheduled with `scheduleTimer(id, endAt)`; pause, reset and delete call
 * `cancelTimer(id)`. While a timer rings the engine owns it (RINGING, "+1 min", dismiss → IDLE).
 */
object TimerTransitions {
    const val ONE_MINUTE_MS: Long = 60_000L

    /** 99:59:59, the longest timer the keypad can type. */
    const val MAX_DURATION_MS: Long = (99L * 3600 + 59 * 60 + 59) * 1000

    /** A new timer of [durationMs], RUNNING from [now] if [start], else IDLE. Null if the length is not valid. */
    fun create(durationMs: Long, label: String, now: Long, start: Boolean): TimerModel? {
        if (!isValidDuration(durationMs)) return null
        val idle = TimerModel(label = label.trim(), durationMs = durationMs, state = TimerState.IDLE, remainingMs = durationMs, createdAt = now)
        return if (start) start(idle, now) else idle
    }

    fun isValidDuration(durationMs: Long): Boolean = durationMs in 1_000L..MAX_DURATION_MS

    /** IDLE or PAUSED → RUNNING until now + remaining. Null if the timer is already running or ringing. */
    fun start(timer: TimerModel, now: Long): TimerModel? = when (timer.state) {
        TimerState.IDLE, TimerState.PAUSED -> {
            val left = timer.remainingMs.takeIf { it > 0 } ?: timer.durationMs
            timer.copy(state = TimerState.RUNNING, endAt = now + left, remainingMs = left)
        }
        TimerState.RUNNING, TimerState.RINGING -> null
    }

    /** RUNNING → PAUSED, keeping what is left. Null if the timer is not running. */
    fun pause(timer: TimerModel, now: Long): TimerModel? {
        if (timer.state != TimerState.RUNNING) return null
        return timer.copy(state = TimerState.PAUSED, endAt = null, remainingMs = remaining(timer, now))
    }

    /** Any state → IDLE with the full length (also stops a ringing timer). */
    fun reset(timer: TimerModel): TimerModel =
        timer.copy(state = TimerState.IDLE, endAt = null, remainingMs = timer.durationMs)

    /**
     * "+1 min": a running timer ends a minute later, a paused one gets a minute more, a ringing
     * one starts again for one minute (like snoozing it). Null for an idle timer.
     */
    fun addMinute(timer: TimerModel, now: Long): TimerModel? = when (timer.state) {
        TimerState.RUNNING -> {
            val left = (remaining(timer, now) + ONE_MINUTE_MS).coerceAtMost(MAX_DURATION_MS)
            timer.copy(endAt = now + left, remainingMs = left)
        }
        TimerState.PAUSED -> timer.copy(remainingMs = (timer.remainingMs + ONE_MINUTE_MS).coerceAtMost(MAX_DURATION_MS))
        TimerState.RINGING -> timer.copy(state = TimerState.RUNNING, endAt = now + ONE_MINUTE_MS, remainingMs = ONE_MINUTE_MS)
        TimerState.IDLE -> null
    }

    fun rename(timer: TimerModel, label: String): TimerModel = timer.copy(label = label.trim())

    /** Time left at [now] (0 when ringing). */
    fun remaining(timer: TimerModel, now: Long): Long = when (timer.state) {
        TimerState.RUNNING -> ((timer.endAt ?: now) - now).coerceAtLeast(0L)
        TimerState.RINGING -> 0L
        TimerState.PAUSED, TimerState.IDLE -> timer.remainingMs.coerceAtLeast(0L)
    }

    /** How long a ringing timer has been over (0 otherwise). */
    fun overtime(timer: TimerModel, now: Long): Long {
        val endAt = timer.endAt ?: return 0L
        return if (timer.state == TimerState.RINGING) (now - endAt).coerceAtLeast(0L) else 0L
    }

    /**
     * Fraction of the ring still lit (1 = full, 0 = done). After "+1 min" a timer may have more
     * time left than its length; the ring is then full until it is back within its length.
     */
    fun progress(timer: TimerModel, now: Long): Float {
        val left = remaining(timer, now)
        val total = maxOf(timer.durationMs, left)
        if (total <= 0L) return 0f
        return (left.toDouble() / total).toFloat().coerceIn(0f, 1f)
    }

    /**
     * The engine calls that turn [before] into [after] ([after] null = deleted), in order. A
     * ringing timer that runs again is cancelled first (that stops the ring) and then scheduled.
     */
    fun engineOps(before: TimerModel?, after: TimerModel?): List<TimerEngineOp> {
        val wasActive = before != null && (before.state == TimerState.RUNNING || before.state == TimerState.RINGING)
        if (after == null) return if (before != null) listOf(TimerEngineOp.Cancel) else emptyList()
        val endAt = after.endAt
        return when (after.state) {
            TimerState.RUNNING -> when {
                endAt == null -> emptyList()
                before?.state == TimerState.RINGING -> listOf(TimerEngineOp.Cancel, TimerEngineOp.Schedule(endAt))
                before?.state == TimerState.RUNNING && before.endAt == endAt -> emptyList()
                else -> listOf(TimerEngineOp.Schedule(endAt))
            }
            TimerState.PAUSED, TimerState.IDLE -> if (wasActive) listOf(TimerEngineOp.Cancel) else emptyList()
            TimerState.RINGING -> emptyList()
        }
    }
}
