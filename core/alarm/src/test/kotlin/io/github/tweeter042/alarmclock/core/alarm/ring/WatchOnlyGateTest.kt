package io.github.tweeter042.alarmclock.core.alarm.ring

import io.github.tweeter042.alarmclock.core.alarm.EngineClock
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** The WATCH_ONLY silence: policy table plus the gate with a fake bridge, in virtual time. */
class WatchOnlyGateTest {

    private val t0 = 1_795_000_000_000L

    // --- policy -------------------------------------------------------------------------------------

    @Test fun bridgesThatDoNotConfirmKeepTheFullWindow() {
        assertEquals(t0 + 60_000, WatchOnlyPolicy.silentUntil(startedAt = t0, now = t0, confirming = false, reportedAt = null))
        assertEquals(t0 + 60_000, WatchOnlyPolicy.silentUntil(t0, t0 + 59_000, confirming = false, reportedAt = null))
        assertNull(WatchOnlyPolicy.silentUntil(t0, t0 + 60_000, confirming = false, reportedAt = null))
    }

    @Test fun confirmingBridgesWaitFifteenSecondsForTheWatch() {
        assertEquals(t0 + 15_000, WatchOnlyPolicy.silentUntil(t0, t0, confirming = true, reportedAt = null))
        assertEquals(t0 + 15_000, WatchOnlyPolicy.silentUntil(t0, t0 + 14_999, confirming = true, reportedAt = null))
        assertNull("no report within 15 s: ring", WatchOnlyPolicy.silentUntil(t0, t0 + 15_000, confirming = true, reportedAt = null))
        assertEquals("confirmed: the full window", t0 + 60_000, WatchOnlyPolicy.silentUntil(t0, t0 + 2_000, confirming = true, reportedAt = t0 + 2_000))
        assertEquals(t0 + 60_000, WatchOnlyPolicy.silentUntil(t0, t0 + 30_000, confirming = true, reportedAt = t0 + 3_000))
        assertNull("never longer than 60 s", WatchOnlyPolicy.silentUntil(t0, t0 + 60_000, confirming = true, reportedAt = t0 + 3_000))
    }

    @Test fun onlyReportsOfThisSessionCount() {
        assertTrue("the watch's own schedule a moment early", WatchOnlyPolicy.confirms(reportedAt = t0 - 5_000, startedAt = t0))
        assertFalse("the session before a snooze", WatchOnlyPolicy.confirms(reportedAt = t0 - 65_000, startedAt = t0))
        assertFalse(WatchOnlyPolicy.confirms(reportedAt = null, startedAt = t0))
        assertNull(WatchOnlyPolicy.silentUntil(t0, t0 + 20_000, confirming = true, reportedAt = t0 - 65_000))
    }

    // --- gate ---------------------------------------------------------------------------------------

    private class SchedulerClock(private val scheduler: TestCoroutineScheduler, private val base: Long) : EngineClock {
        override fun now(): Long = base + scheduler.currentTime
        override fun zone(): ZoneId = ZoneId.of("Asia/Bangkok")
    }

    private class FakeBridge(
        private val confirms: Boolean,
        var nearby: Boolean = true,
        var failing: Boolean = false,
    ) : WearBridge {
        val reports = MutableSharedFlow<String>(extraBufferCapacity = 16)
        var lookups = 0
        override val confirmsRinging: Boolean get() = confirms
        override fun watchRinging(): Flow<String> = reports
        override val nodes: Flow<List<WearNode>> = flowOf(emptyList())
        override suspend fun refreshNodes(): List<WearNode> {
            lookups++
            if (failing) error("Wear OS services unavailable")
            return listOf(WearNode("node", "Galaxy Watch5", nearby))
        }
        override suspend fun syncAlarms(alarms: List<Alarm>, next: NextAlarm?) = Unit
        override suspend fun syncAppearance(themeId: ThemeId, paletteId: String, dark: Boolean) = Unit
        override suspend fun ringStarted(ring: ActiveRing) = Unit
        override suspend fun ringSnoozed(ringId: String, until: Long) = Unit
        override suspend fun ringStopped(ringId: String, outcome: RingOutcome) = Unit
        override suspend fun startSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long) = Unit
    }

    private class Harness(scope: TestScope, base: Long) {
        val clock = SchedulerClock(scope.testScheduler, base)
        val confirmations = WatchConfirmations(clock, scope.backgroundScope)
        val gate = WatchOnlyGate(clock, confirmations, io = StandardTestDispatcher(scope.testScheduler))
        /** (millis since the test start, silent) for every onSilent call. */
        val silence = mutableListOf<Pair<Long, Boolean>>()
        private val start = clock.now()

        suspend fun hold(ring: ActiveRing, wear: WearBridge?, watchSync: Boolean = true) {
            gate.hold(ring, wear, watchSync) { silent -> silence += (clock.now() - start) to silent }
        }
    }

    private fun watchOnly(startedAt: Long, ringId: String = "r1", mode: WatchRingMode = WatchRingMode.WATCH_ONLY) = ActiveRing(
        ringId = ringId,
        kind = RingKind.ALARM,
        sourceId = 1,
        alarm = Alarm(id = 1, watch = WatchConfig(mode = mode)),
        occurrenceAt = startedAt,
        startedAt = startedAt,
    )

    @Test fun withoutAConfirmationThePhoneRingsAfterFifteenSeconds() = runTest {
        val h = Harness(this, t0)
        h.hold(watchOnly(startedAt = t0), FakeBridge(confirms = true))
        assertEquals(listOf(0L to true, 15_000L to false), h.silence)
    }

    @Test fun aConfirmedRingKeepsThePhoneSilentForAMinute() = runTest {
        val h = Harness(this, t0)
        val bridge = FakeBridge(confirms = true)
        backgroundScope.launch {
            delay(5_000)
            bridge.reports.emit("other-ring")
            delay(2_000)
            bridge.reports.emit("r1")
        }
        h.hold(watchOnly(startedAt = t0), bridge)
        assertEquals(listOf(0L to true, 60_000L to false), h.silence)
        assertEquals(t0 + 7_000, h.confirmations.reportedAt("r1"))
        assertEquals(t0 + 5_000, h.confirmations.reportedAt("other-ring"))
    }

    @Test fun aLateConfirmationDoesNotSilenceThePhoneAgain() = runTest {
        val h = Harness(this, t0)
        val bridge = FakeBridge(confirms = true)
        backgroundScope.launch {
            delay(20_000)
            bridge.reports.emit("r1")
        }
        h.hold(watchOnly(startedAt = t0), bridge)
        assertEquals(listOf(0L to true, 15_000L to false), h.silence)
    }

    @Test fun bridgesThatDoNotConfirmKeepTodaysBehaviour() = runTest {
        val h = Harness(this, t0)
        val bridge = FakeBridge(confirms = false)
        h.hold(watchOnly(startedAt = t0), bridge)
        assertEquals(listOf(0L to true, 60_000L to false), h.silence)
        assertEquals("reports of a bridge that does not confirm are not collected", 0, bridge.reports.subscriptionCount.value)
    }

    @Test fun theReportOfAnEarlyWatchCountsButNotOneOfAnEarlierSession() = runTest {
        val h = Harness(this, t0)
        h.confirmations.record("r1") // the watch's own alarm fired 3 s before the phone's
        delay(3_000)
        h.hold(watchOnly(startedAt = h.clock.now()), FakeBridge(confirms = true))
        assertEquals(listOf(3_000L to true, 63_000L to false), h.silence)

        // Snoozed; the ring starts again later: the old report does not confirm the new session.
        delay(10_000)
        h.silence.clear()
        h.hold(watchOnly(startedAt = h.clock.now()), FakeBridge(confirms = true))
        assertEquals(listOf(73_000L to true, 88_000L to false), h.silence)
    }

    @Test fun aRingSessionThatStartsLateUsesWhatIsAlreadyKnown() = runTest {
        val h = Harness(this, t0)
        h.confirmations.record("r1")
        delay(20_000) // the ring service comes back 20 s into the ring (process restart)
        h.hold(watchOnly(startedAt = t0), FakeBridge(confirms = true))
        assertEquals("confirmed before: silent until the minute is over", listOf(20_000L to true, 60_000L to false), h.silence)

        h.silence.clear()
        val unconfirmed = watchOnly(startedAt = h.clock.now(), ringId = "r2")
        delay(20_000)
        h.hold(unconfirmed, FakeBridge(confirms = true))
        assertTrue("past the 15 s without a report: rings at once, no silence at all", h.silence.isEmpty())
    }

    @Test fun thePhoneRingsAtOnceWhenTheWatchCannotTakeOver() = runTest {
        val h = Harness(this, t0)
        h.hold(watchOnly(startedAt = t0), FakeBridge(confirms = true, nearby = false))
        h.hold(watchOnly(startedAt = t0), FakeBridge(confirms = true, failing = true))
        h.hold(watchOnly(startedAt = t0), null)
        h.hold(watchOnly(startedAt = t0 - 60_000), FakeBridge(confirms = false))
        val phoneAndWatch = FakeBridge(confirms = false)
        h.hold(watchOnly(startedAt = t0, mode = WatchRingMode.PHONE_AND_WATCH), phoneAndWatch)
        assertTrue(h.silence.isEmpty())
        assertEquals("other modes never ask the watch", 0, phoneAndWatch.lookups)
        assertEquals("no virtual time passed", t0, h.clock.now())
    }

    @Test fun withWatchSyncOffThePhoneRingsAtOnce() = runTest {
        // Sync off: the bridge still sees the paired watch and confirms rings, but tells it nothing.
        val h = Harness(this, t0)
        val bridge = FakeBridge(confirms = true)
        h.hold(watchOnly(startedAt = t0), bridge, watchSync = false)
        assertTrue("no silent window: the watch cannot ring", h.silence.isEmpty())
        assertEquals(0, bridge.lookups)
        assertEquals("no virtual time passed", t0, h.clock.now())
    }
}
