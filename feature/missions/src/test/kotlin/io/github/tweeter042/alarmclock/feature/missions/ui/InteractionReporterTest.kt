package io.github.tweeter042.alarmclock.feature.missions.ui

import io.github.tweeter042.alarmclock.feature.missions.ui.runner.InteractionReporter
import org.junit.Assert.assertEquals
import org.junit.Test

class InteractionReporterTest {
    @Test
    fun continuousInputIsReportedAtMostOncePerInterval() {
        var now = 0L
        var reports = 0
        val reporter = InteractionReporter(minIntervalMillis = 400, clock = { now }) { reports++ }
        reporter.interaction()
        repeat(10) {
            now += 30
            reporter.interaction()
        }
        assertEquals(1, reports)
        now += 400
        reporter.interaction()
        assertEquals(2, reports)
    }
}
