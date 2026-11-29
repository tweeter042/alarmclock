package io.github.tweeter042.alarmclock.feature.settings.reliability

import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleHealth
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleHealth.item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthScoreTest {

    @Test
    fun noItemsIsUnknown() {
        assertEquals(HealthSummary.Unknown, HealthScore.of(emptyList()))
        assertEquals(HealthLevel.UNKNOWN, HealthScore.of(listOf(item(HealthItemId.GUARD_SERVICE, HealthStatus.NOT_APPLICABLE))).level)
    }

    @Test
    fun everythingFineScoresHundred() {
        val summary = HealthScore.of(SampleHealth.allGood)
        assertEquals(100, summary.score)
        assertEquals(HealthLevel.GOOD, summary.level)
        assertEquals(0, summary.problems)
        assertEquals(0, summary.unconfirmed)
    }

    @Test
    fun requiredItemsWeighThreeTimesAndWarningsHalf() {
        val items = listOf(
            item(HealthItemId.NOTIFICATIONS, HealthStatus.OK, required = true), // 3 of 3
            item(HealthItemId.EXACT_ALARMS, HealthStatus.ERROR, required = true), // 0 of 3
            item(HealthItemId.DND_ACCESS, HealthStatus.WARNING, required = false), // 0.5 of 1
            item(HealthItemId.WATCH_APP, HealthStatus.OK, required = false), // 1 of 1
            item(HealthItemId.GUARD_SERVICE, HealthStatus.NOT_APPLICABLE, required = false), // ignored
        )
        val summary = HealthScore.of(items)
        // (3 + 0 + 0.5 + 1) / 8 = 56.25 %
        assertEquals(56, summary.score)
        assertEquals(4, summary.applicable)
        assertEquals(2, summary.problems)
        assertEquals(1, summary.criticalProblems)
        assertEquals(HealthLevel.CRITICAL, summary.level)
    }

    @Test
    fun unconfirmedSamsungSettingsNeedAttentionButAreNotCritical() {
        val items = SampleHealth.allGood.map {
            if (it.id == HealthItemId.SAMSUNG_NEVER_SLEEPING) it.copy(status = HealthStatus.MANUAL_UNCONFIRMED) else it
        }
        val summary = HealthScore.of(items)
        assertEquals(HealthLevel.ATTENTION, summary.level)
        assertEquals(1, summary.unconfirmed)
        assertEquals(0, summary.criticalProblems)
        assertTrue(summary.score in 1..99)
    }

    @Test
    fun anOptionalErrorIsNotCritical() {
        val items = SampleHealth.allGood.map { if (it.id == HealthItemId.TEST_ALARM) it.copy(status = HealthStatus.ERROR) else it }
        assertEquals(HealthLevel.ATTENTION, HealthScore.of(items).level)
    }

    @Test
    fun theSampleFirstRunIsCriticalBecauseBatteryOptimisationIsOn() {
        val summary = HealthScore.of(SampleHealth.mixed)
        assertEquals(HealthLevel.CRITICAL, summary.level)
        assertEquals(1, summary.criticalProblems)
        assertEquals(3, summary.unconfirmed)
    }

    @Test
    fun orderPutsCriticalItemsFirstAndHidesWhatDoesNotApply() {
        val ordered = HealthScore.ordered(SampleHealth.critical)
        assertEquals(
            listOf(HealthItemId.NOTIFICATIONS, HealthItemId.EXACT_ALARMS, HealthItemId.BATTERY_UNRESTRICTED),
            ordered.take(3).map { it.id },
        )
        assertFalse(ordered.any { it.status == HealthStatus.NOT_APPLICABLE })
        // Unconfirmed Samsung settings come before warnings, fine items last.
        val unconfirmed = ordered.indexOfFirst { it.status == HealthStatus.MANUAL_UNCONFIRMED }
        val warning = ordered.indexOfFirst { it.status == HealthStatus.WARNING }
        val ok = ordered.indexOfFirst { it.status == HealthStatus.OK }
        assertTrue(unconfirmed < warning)
        assertTrue(warning < ok)
    }

    @Test
    fun problemStatuses() {
        assertTrue(HealthScore.isProblem(HealthStatus.ERROR))
        assertTrue(HealthScore.isProblem(HealthStatus.WARNING))
        assertTrue(HealthScore.isProblem(HealthStatus.MANUAL_UNCONFIRMED))
        assertFalse(HealthScore.isProblem(HealthStatus.OK))
        assertFalse(HealthScore.isProblem(HealthStatus.MANUAL_CONFIRMED))
        assertFalse(HealthScore.isProblem(HealthStatus.NOT_APPLICABLE))
    }
}
