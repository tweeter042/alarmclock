package io.github.tweeter042.alarmclock.feature.widgets.model

import java.time.Instant
import java.time.ZoneId

/**
 * When widgets must be redrawn without any data change (pure, unit tested): the "in 7 h 23 min"
 * countdown changing its text, the date (and words like "Tomorrow") at midnight, a timer running
 * out, and — only with Thai numerals, where the launcher's TextClock cannot be used — the clock
 * at every minute.
 */
object WidgetTicks {
    private const val MINUTE = 60_000L
    private const val DAY_MINUTES = 24 * 60L

    /** Every tick lands a little after the moment it is for, so the redraw sees the new value. */
    const val MARGIN_MILLIS = 250L

    /** Never sooner than this (no busy loops at a boundary). */
    private const val MIN_DELAY_MILLIS = 1_000L

    /**
     * The next moment the countdown text for [triggerAt] changes, as `DurationFormatter.until`
     * shows it: whole minutes rounded up, minutes dropped from one day on, "in less than a
     * minute" in the last minute. Null once [triggerAt] has passed.
     */
    fun nextCountdownChange(triggerAt: Long, now: Long): Long? {
        val remaining = triggerAt - now
        if (remaining <= 0L) return null
        if (remaining < MINUTE) return triggerAt
        val minutes = (remaining + MINUTE - 1) / MINUTE
        val nextMinutes = when {
            minutes >= DAY_MINUTES -> 60 * (minutes / 60) - 1
            minutes == 1L -> 0L
            else -> minutes - 1
        }
        // The text changes when the remaining time drops to nextMinutes (below one minute for 0).
        return if (nextMinutes == 0L) triggerAt - MINUTE + 1 else triggerAt - nextMinutes * MINUTE
    }

    fun nextMidnight(now: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun nextMinute(now: Long): Long = (now / MINUTE + 1) * MINUTE

    /**
     * The earliest of the needed redraws (plus [MARGIN_MILLIS]), or null when no widget needs one.
     *
     * @param countdownTo trigger time shown with a countdown (a next-alarm widget exists).
     * @param dates a widget shows dates or day words (refresh at midnight).
     * @param timerEnd earliest end of a running timer shown on a widget.
     * @param everyMinute a clock is drawn by the app instead of the launcher.
     */
    fun nextTick(now: Long, zone: ZoneId, countdownTo: Long?, dates: Boolean, timerEnd: Long?, everyMinute: Boolean): Long? {
        val candidates = buildList {
            countdownTo?.let { nextCountdownChange(it, now) }?.let(::add)
            if (dates) add(nextMidnight(now, zone))
            timerEnd?.takeIf { it > now }?.let(::add)
            if (everyMinute) add(nextMinute(now))
        }
        val first = candidates.minOrNull() ?: return null
        return maxOf(first + MARGIN_MILLIS, now + MIN_DELAY_MILLIS)
    }
}
