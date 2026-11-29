package io.github.tweeter042.alarmclock.feature.ringing.logic

/** The greeting of the morning screen, by the hour the alarm was dismissed. */
enum class Greeting {
    /** 04:00–11:59 */
    MORNING,

    /** 12:00–16:59 */
    AFTERNOON,

    /** 17:00–21:59 */
    EVENING,

    /** 22:00–03:59: a plain "Hello" (night-shift wake-ups; "good night" would be a farewell). */
    NIGHT,
    ;

    companion object {
        fun forHour(hourOfDay: Int): Greeting = when (Math.floorMod(hourOfDay, 24)) {
            in 4..11 -> MORNING
            in 12..16 -> AFTERNOON
            in 17..21 -> EVENING
            else -> NIGHT
        }
    }
}
