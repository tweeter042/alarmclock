package io.github.tweeter042.alarmclock.feature.clock.timer

/** ASCII readouts for the clock faces (they apply the user's numerals themselves). Pure. */
object TimerFormat {
    /**
     * Countdown digits rounded up to the second, so a 5-minute timer starts at "05:00" and shows
     * "00:01" in its last second: "MM:SS" below an hour, "H:MM:SS" from one hour on.
     */
    fun countdown(millis: Long): String {
        val seconds = (millis.coerceAtLeast(0L) + 999L) / 1000L
        return clock(seconds)
    }

    /** Time since a timer ended, rounded down: "-00:12". */
    fun overtime(millis: Long): String = "-" + clock(millis.coerceAtLeast(0L) / 1000L)

    /** Whole seconds shown on a countdown (rounded up), e.g. to recompose only when they change. */
    fun shownSeconds(millis: Long): Long = (millis.coerceAtLeast(0L) + 999L) / 1000L

    private fun clock(totalSeconds: Long): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds / 60 % 60).toInt()
        val s = (totalSeconds % 60).toInt()
        val mmss = "${two(m)}:${two(s)}"
        return if (h > 0) "$h:$mmss" else mmss
    }

    private fun two(value: Int) = value.toString().padStart(2, '0')
}
