package io.github.tweeter042.alarmclock.feature.sleep

/**
 * Test tags of the sleep screens, for UI tests here and in other modules (the :app shell checks
 * that the Sleep tab shows [HOME]). Each tag is on the screen's scrolling list, the `LazyColumn`
 * under the large title, so a test can find the screen and scroll it
 * (`onNodeWithTag(SleepTestTags.HOME).performScrollToNode(…)`).
 *
 * The values are stable: other modules' tests rely on them, so never rename one.
 */
object SleepTestTags {
    /** The Sleep tab (`SleepRoute`): tonight, last night and the sleep tools. */
    const val HOME = "sleep_home_list"

    /** The wake-up calculator (`WakeCalculatorRoute`). */
    const val CALCULATOR = "sleep_calculator_list"

    /** The bedtime settings (`BedtimeSettingsRoute`). */
    const val BEDTIME = "sleep_bedtime_list"

    /** The sleep sounds (`SleepSoundsRoute`). */
    const val SOUNDS = "sleep_sounds_list"

    /** The sleep stats (`SleepStatsRoute`). */
    const val STATS = "sleep_stats_list"
}
