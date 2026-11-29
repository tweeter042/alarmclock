package io.github.tweeter042.alarmclock.shared.wear

import kotlinx.serialization.Serializable

/*
 * Timers and the stopwatch shared by phone and watch (paths in WearPaths).
 *
 * Timers: each device stays the owner of the timers it started, so they keep running and ringing
 * with the other device away. The owner publishes all of them as one DataClient item
 * ([WearTimersPayload] at WearPaths.PHONE_TIMERS / WATCH_TIMERS). The other device shows them in
 * its own section ("On phone" / "On watch"), counting down from [WearTimer.endAt], and changes
 * them only by sending a [WearTimerCommand] (WearPaths.MSG_TIMER_COMMAND) to the owner, which
 * applies it like its own buttons (AlarmManager, notifications, ringing stay right) and publishes
 * the result. A timer that finishes rings on its owner only; the other device shows it ringing
 * with Stop and +1 min. Remote timers are "not connected" while the owner is out of reach or its
 * item is stale ([WearTimer.isStaleAt]).
 *
 * Stopwatch: one stopwatch for both devices. Each publishes its copy ([WearStopwatchPayload] at
 * WearPaths.PHONE_STOPWATCH / WATCH_STOPWATCH) after every change; the other takes it over when it
 * is newer ([StopwatchSync.shouldAdopt]: last writer wins by updatedAt, ties go to the phone).
 *
 * Every field has a default where it can, so items of older or newer builds still decode
 * (ModelJson ignores unknown keys and falls back to the default for an unknown enum value).
 */

/** A timer's state as its owner publishes it. */
@Serializable
enum class WearTimerState {
    /** Not running, at its full length (the phone keeps timers that were reset). */
    IDLE,
    RUNNING,
    PAUSED,

    /** Its time is up and it rings on its owner. */
    RINGING,
}

/** One timer of the device that owns it (see [WearTimersPayload]). Times are epoch millis. */
@Serializable
data class WearTimer(
    /** The owner's id (phone and watch ids are separate number ranges: never compare them). */
    val id: Long,
    /** The user's name for it; blank = none (watch timers have none). */
    val label: String = "",
    /** Its length (after "+1 min", the length it runs now). */
    val durationMillis: Long = 0L,
    val state: WearTimerState = WearTimerState.IDLE,
    /** Wall-clock end while RUNNING; the end that rang while RINGING. */
    val endAt: Long? = null,
    /** Time left while PAUSED or IDLE. */
    val remainingMillis: Long = durationMillis,
    val createdAt: Long = 0L,
    /** When its owner last saw it change. */
    val updatedAt: Long = 0L,
) {
    /** Time left at [now]: counts down from [endAt] while running, 0 while ringing. */
    fun remainingAt(now: Long): Long = when (state) {
        WearTimerState.RUNNING -> ((endAt ?: now) - now).coerceAtLeast(0L)
        WearTimerState.RINGING -> 0L
        WearTimerState.PAUSED, WearTimerState.IDLE -> remainingMillis.coerceAtLeast(0L)
    }

    /**
     * A running timer that ended more than [STALE_AFTER_END_MILLIS] ago without its owner saying it
     * rang: the owner is out of touch, so the other device stops counting it down and shows it as
     * not connected.
     */
    fun isStaleAt(now: Long): Boolean = state == WearTimerState.RUNNING && endAt != null && now - endAt > STALE_AFTER_END_MILLIS

    /** The same timer, whenever it was published. */
    fun sameAs(other: WearTimer): Boolean = copy(updatedAt = 0L) == other.copy(updatedAt = 0L)

    companion object {
        const val STALE_AFTER_END_MILLIS = 60_000L
    }
}

/** Every timer of one device ([WearPaths.PHONE_TIMERS] or [WearPaths.WATCH_TIMERS]). */
@Serializable
data class WearTimersPayload(
    /** Oldest first. */
    val timers: List<WearTimer> = emptyList(),
    /** When the owner wrote this item. */
    val updatedAt: Long = 0L,
) {
    companion object {
        /**
         * [timers] for publishing at [now]: a timer unchanged since [previous] keeps its
         * [WearTimer.updatedAt], a new or changed one gets [now].
         */
        fun stamped(timers: List<WearTimer>, previous: WearTimersPayload?, now: Long): WearTimersPayload {
            val before = previous?.timers.orEmpty().associateBy { it.id }
            return WearTimersPayload(
                timers = timers.map { timer ->
                    val old = before[timer.id]
                    timer.copy(updatedAt = if (old != null && old.sameAs(timer)) old.updatedAt else now)
                },
                updatedAt = now,
            )
        }
    }
}

/** What the other device asks a timer's owner to do ([WearTimerCommand]). */
@Serializable
enum class WearTimerAction {
    /** RUNNING → PAUSED. */
    PAUSE,

    /** PAUSED (or IDLE) → RUNNING. */
    RESUME,

    /** "+1 min": a running or paused timer gets a minute more, a ringing one runs again for a minute. */
    ADD_MINUTE,

    /** Back to its full length, not running (also stops it ringing). */
    RESET,

    DELETE,

    /** Stops a RINGING timer like its Stop button; ignored in any other state. */
    STOP,
}

/**
 * [WearPaths.MSG_TIMER_COMMAND]: sent to the owner of timer [timerId]. The owner ignores what does
 * not apply (a pause for a timer that is not running, an unknown id). The sender learns the result
 * from the owner's next timers item.
 */
@Serializable
data class WearTimerCommand(
    val timerId: Long,
    val action: WearTimerAction,
    val sentAt: Long = 0L,
)

/**
 * One device's copy of the shared stopwatch ([WearPaths.PHONE_STOPWATCH] / [WearPaths.WATCH_STOPWATCH]).
 * Elapsed time at `t` is [accumulatedMillis] plus, while running, `t - runningSince`.
 */
@Serializable
data class WearStopwatchPayload(
    val running: Boolean = false,
    /** Wall clock (epoch millis) when the current run started; null while paused or reset. */
    val runningSince: Long? = null,
    /** Time counted before the current run. */
    val accumulatedMillis: Long = 0L,
    /** Total elapsed time at each lap, oldest first. */
    val laps: List<Long> = emptyList(),
    /** When it last changed (start, pause, lap, reset) on the device where that happened. 0 = never. */
    val updatedAt: Long = 0L,
) {
    fun elapsedAt(now: Long): Long =
        accumulatedMillis + if (running && runningSince != null) (now - runningSince).coerceAtLeast(0L) else 0L

    /** At zero: not running, nothing counted, no laps. */
    val isReset: Boolean get() = !running && accumulatedMillis == 0L && laps.isEmpty()

    /** The same stopwatch, whenever it changed. */
    fun sameAs(other: WearStopwatchPayload): Boolean = copy(updatedAt = 0L) == other.copy(updatedAt = 0L)
}

/** The rule both devices apply to the other's stopwatch copy. */
object StopwatchSync {
    /**
     * Should the device holding [local] take over [remote], the other device's copy? Last writer
     * wins: the copy changed later ([WearStopwatchPayload.updatedAt]) is taken over, with the same
     * side effects as a change made on this device. On a tie the phone's copy wins, so both devices
     * settle on one stopwatch; an equal copy is never taken over (no ping-pong). [remoteIsPhone] is
     * true on the watch.
     *
     * Copies stored before change times existed both say 0: then the one in use wins over one at
     * zero on both devices, so the first sync after an update never resets a running stopwatch.
     */
    fun shouldAdopt(local: WearStopwatchPayload, remote: WearStopwatchPayload, remoteIsPhone: Boolean): Boolean = when {
        remote.updatedAt > local.updatedAt -> true
        remote.updatedAt < local.updatedAt -> false
        remote.sameAs(local) -> false
        remote.updatedAt == 0L && remote.isReset != local.isReset -> !remote.isReset
        else -> remoteIsPhone
    }
}
