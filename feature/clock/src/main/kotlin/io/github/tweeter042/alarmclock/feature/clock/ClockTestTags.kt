package io.github.tweeter042.alarmclock.feature.clock

/** Test tags of the clock screens (app shell tests and screenshots find the screens by these). */
object ClockTestTags {
    const val WORLD_CLOCK = "clock:world"
    const val WORLD_LIST = "clock:world:list"
    const val TIMER = "clock:timer"
    const val TIMER_LIST = "clock:timer:list"
    const val STOPWATCH = "clock:stopwatch"
    const val STOPWATCH_LIST = "clock:stopwatch:list"
    const val BEDSIDE = "clock:bedside"
    const val BEDSIDE_CONTROLS = "clock:bedside:controls"
    const val CITY_SEARCH = "clock:world:search"

    fun city(id: Long) = "clock:city:$id"
    fun timer(id: Long) = "clock:timer:$id"
}
