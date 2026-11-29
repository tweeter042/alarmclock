package io.github.tweeter042.alarmclock.feature.alarms.model

/** The quick nap lengths and the limits of a custom nap (pure; unit tested). */
object NapOptions {
    /** Chips of the nap sheet, in minutes. */
    val PRESETS: List<Int> = listOf(5, 10, 15, 20, 30, 45, 60)

    /** A custom nap may be 1 minute … 12 hours (the engine itself accepts up to a day). */
    const val MIN_MINUTES = 1
    const val MAX_MINUTES = 12 * 60

    /** Initial value of the custom-nap wheels. */
    const val DEFAULT_CUSTOM_MINUTES = 25

    fun isValid(minutes: Int): Boolean = minutes in MIN_MINUTES..MAX_MINUTES

    /** Whole minutes from the duration wheels (which report milliseconds). */
    fun minutesOf(durationMillis: Long): Int = (durationMillis / 60_000L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    /** When a nap of [minutes] started at [nowMillis] rings. */
    fun ringsAt(nowMillis: Long, minutes: Int): Long = nowMillis + minutes.coerceIn(MIN_MINUTES, MAX_MINUTES) * 60_000L
}
