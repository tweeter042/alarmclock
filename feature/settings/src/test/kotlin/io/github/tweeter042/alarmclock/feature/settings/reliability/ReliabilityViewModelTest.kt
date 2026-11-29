package io.github.tweeter042.alarmclock.feature.settings.reliability

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.core.model.engine.IntegrityReport
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeReliabilityChecker
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.settings.testing.MainDispatcherRule
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleHealth
import io.github.tweeter042.alarmclock.feature.settings.testing.TestTime
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReliabilityViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val main = MainDispatcherRule(dispatcher)

    private val checker = FakeReliabilityChecker(items = SampleHealth.mixed)
    private val engine = FakeAlarmEngine()
    private val settings = FakeSettingsRepository()
    private var now = TestTime.NOW_MILLIS

    private fun vm(loadIntegrity: Boolean = true) = ReliabilityViewModel(checker, engine, settings, clock = { now }, loadIntegrity = loadIntegrity)

    @Test
    fun theCheckRunsOnOpenAndFillsTheSummary() = runTest(dispatcher) {
        val vm = vm()
        assertTrue(vm.state.value.loading)
        runCurrent()
        val state = vm.state.value
        assertFalse(state.loading)
        assertEquals(SampleHealth.mixed, state.items)
        assertEquals(HealthScore.of(SampleHealth.mixed), state.summary)
        assertEquals(TestTime.NOW_MILLIS, state.checkedAt)
        assertTrue(state.isSamsung)
        assertEquals(engine.report, state.integrity)
        assertEquals(listOf(false), engine.integrityCalls)
    }

    @Test
    fun resumingRightAfterOpeningDoesNotCheckTwice() = runTest(dispatcher) {
        val vm = vm()
        runCurrent()
        vm.onResume()
        runCurrent()
        assertEquals(1, checker.checks)
        now += 10_000L
        vm.onResume()
        runCurrent()
        assertEquals(2, checker.checks)
    }

    @Test
    fun aFailedCheckKeepsThePreviousItems() = runTest(dispatcher) {
        val vm = vm()
        runCurrent()
        checker.failNext = true
        vm.refresh()
        runCurrent()
        assertEquals(SampleHealth.mixed, vm.state.value.items)
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun confirmingASamsungSettingUpdatesAtOnce() = runTest(dispatcher) {
        val vm = vm()
        runCurrent()
        vm.setManualConfirmed(HealthItemId.SAMSUNG_NEVER_SLEEPING, true)
        assertEquals(HealthStatus.MANUAL_CONFIRMED, vm.state.value.item(HealthItemId.SAMSUNG_NEVER_SLEEPING)?.status)
        runCurrent()
        assertEquals(listOf(HealthItemId.SAMSUNG_NEVER_SLEEPING to true), checker.confirmations)
        assertEquals(2, vm.state.value.summary.unconfirmed)
        vm.setManualConfirmed(HealthItemId.SAMSUNG_NEVER_SLEEPING, false)
        runCurrent()
        assertEquals(HealthStatus.MANUAL_UNCONFIRMED, vm.state.value.item(HealthItemId.SAMSUNG_NEVER_SLEEPING)?.status)
    }

    @Test
    fun repairReportsWhatItDid() = runTest(dispatcher) {
        val vm = vm()
        runCurrent()
        vm.repair()
        runCurrent()
        assertEquals(RepairResult.NOTHING_MISSING, vm.state.value.repairResult)
        assertEquals(true, engine.integrityCalls.last())
        vm.consumeRepairResult()
        engine.report = IntegrityReport(3, 1, listOf(5L, 6L), repaired = true, systemNextAlarmMatches = true, checkedAt = 1L)
        vm.repair()
        runCurrent()
        assertEquals(RepairResult.REPAIRED, vm.state.value.repairResult)
        assertEquals(listOf(5L, 6L), vm.state.value.integrity?.missingSourceIds)
    }

    @Test
    fun testAlarmRingsThenAsksAndStoresTheAnswer() = runTest(dispatcher) {
        val vm = vm()
        runCurrent()
        vm.startTest("Test alarm")
        runCurrent()
        val (alarm, delay) = engine.testRings.single()
        assertEquals("Test alarm", alarm.label)
        assertEquals(TestAlarmFlow.DELAY_SECONDS, delay)
        assertEquals(TestAlarmState.Scheduled(now + 10_000L), vm.state.value.test)

        engine.ring.value = ActiveRing("r1", RingKind.TEST, 0, Alarm(), 0, 0)
        runCurrent()
        assertEquals(TestAlarmState.Ringing("r1"), vm.state.value.test)
        engine.ring.value = null
        runCurrent()
        assertEquals(TestAlarmState.AskResult(observedRing = true), vm.state.value.test)

        now += 60_000L
        vm.answerTest(rang = true)
        runCurrent()
        assertEquals(TestAlarmState.Idle, vm.state.value.test)
        assertEquals(true, settings.state.value.reliability.lastTestOk)
        assertEquals(now, settings.state.value.reliability.lastTestAt)
    }

    @Test
    fun aTestThatNeverRingsIsAskedAboutAfterTheGraceTime() = runTest(dispatcher) {
        val vm = vm(loadIntegrity = false)
        runCurrent()
        vm.startTest("Test alarm")
        runCurrent()
        now += 10_000L + TestAlarmFlow.GRACE_MILLIS
        advanceTimeBy(6_000L)
        runCurrent()
        assertEquals(TestAlarmState.AskResult(observedRing = false), vm.state.value.test)
        vm.answerTest(rang = false)
        runCurrent()
        assertEquals(false, settings.state.value.reliability.lastTestOk)
    }

    @Test
    fun aTestThatCannotBeScheduledIsReported() = runTest(dispatcher) {
        engine.failTestRing = true
        val vm = vm(loadIntegrity = false)
        runCurrent()
        vm.startTest("Test alarm")
        runCurrent()
        assertTrue(vm.state.value.testError)
        assertEquals(TestAlarmState.Idle, vm.state.value.test)
        vm.consumeTestError()
        assertFalse(vm.state.value.testError)
    }

    @Test
    fun cancellingATestStopsWaiting() = runTest(dispatcher) {
        val vm = vm(loadIntegrity = false)
        runCurrent()
        vm.startTest("Test alarm")
        runCurrent()
        vm.cancelTest()
        engine.ring.value = ActiveRing("r1", RingKind.TEST, 0, Alarm(), 0, 0)
        runCurrent()
        assertEquals(TestAlarmState.Idle, vm.state.value.test)
        assertNull(settings.state.value.reliability.lastTestOk)
    }

    @Test
    fun protectionSettingsAreStored() = runTest(dispatcher) {
        val vm = vm(loadIntegrity = false)
        runCurrent()
        vm.setGuardService(true)
        vm.setUpcomingNotice(30)
        vm.setMissedAlarmNotice(false)
        vm.setRebootGrace(60)
        runCurrent()
        val reliability = settings.state.value.reliability
        assertTrue(reliability.guardServiceEnabled)
        assertEquals(30, reliability.upcomingNoticeMinutes)
        assertFalse(reliability.missedAlarmNotice)
        assertEquals(60, reliability.rebootGraceMinutes)
        assertEquals(reliability, vm.state.value.reliability)
        // The guard is checked again shortly after it was switched.
        advanceTimeBy(2_000L)
        runCurrent()
        assertEquals(2, checker.checks)
    }
}
