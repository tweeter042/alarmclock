package io.github.tweeter042.alarmclock.feature.sleep

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTestTagsTest {

    /** UI tests of other modules (the :app shell's Sleep tab check) find the screens by these values. */
    @Test
    fun `the test tags keep their values`() {
        assertEquals("sleep_home_list", SleepTestTags.HOME)
        assertEquals("sleep_calculator_list", SleepTestTags.CALCULATOR)
        assertEquals("sleep_bedtime_list", SleepTestTags.BEDTIME)
        assertEquals("sleep_sounds_list", SleepTestTags.SOUNDS)
        assertEquals("sleep_stats_list", SleepTestTags.STATS)
    }
}
