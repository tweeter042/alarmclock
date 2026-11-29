package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearNapRequest
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingAction
import io.github.tweeter042.alarmclock.shared.wear.WearSmartWakeTrigger
import io.github.tweeter042.alarmclock.shared.wear.WearToggleAlarm
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchMessagesTest {

    private val now = 1_800_000_000_000L
    private val occurrence = now - 20_000L
    private val alarm = Alarm(id = 1, label = "Work")
    private val ring = ActiveRing("ring-1", RingKind.ALARM, sourceId = 1, alarm = alarm, occurrenceAt = occurrence, startedAt = occurrence)

    private fun action(ringId: String? = "ring-1", alarmId: Long = 1, occurrenceAt: Long = occurrence) = WearRingAction(ringId, alarmId, occurrenceAt, now)

    private fun decide(action: WearRingAction, dismiss: Boolean, active: ActiveRing?, next: Long? = null, waited: Boolean = false) =
        WatchMessages.ringAction(action, dismiss, active, next, now, waited)

    @Test
    fun `snooze and dismiss act on the ring the watch names`() {
        assertEquals(WatchDecision.Snooze("ring-1"), decide(action(), dismiss = false, active = ring))
        assertEquals(WatchDecision.Dismiss("ring-1"), decide(action(), dismiss = true, active = ring))
    }

    @Test
    fun `a watch that rang on its own is matched by alarm and occurrence`() {
        assertEquals(WatchDecision.Dismiss("ring-1"), decide(action(ringId = null), dismiss = true, active = ring))
        assertEquals(WatchDecision.Snooze("ring-1"), decide(action(ringId = null), dismiss = false, active = ring))
        // Another occurrence of the same alarm is not this ring.
        assertTrue(decide(action(ringId = null, occurrenceAt = occurrence - 86_400_000L), dismiss = true, active = ring) is WatchDecision.Ignore)
    }

    @Test
    fun `when the phone has not started ringing yet, wait for its ring`() {
        assertEquals(WatchDecision.WaitForRing(1, occurrence), decide(action(ringId = null), dismiss = true, active = null))
        assertEquals(WatchDecision.WaitForRing(1, occurrence), decide(action(), dismiss = false, active = null))
    }

    @Test
    fun `after waiting, a dismiss of a still pending occurrence dismisses it in advance`() {
        assertEquals(
            WatchDecision.DismissUpcoming(1, occurrence),
            decide(action(ringId = null), dismiss = true, active = null, next = occurrence, waited = true),
        )
        // Snooze cannot be done in advance.
        assertTrue(decide(action(ringId = null), dismiss = false, active = null, next = occurrence, waited = true) is WatchDecision.Ignore)
        // The occurrence is not pending any more (already handled): nothing to do.
        assertTrue(decide(action(ringId = null), dismiss = true, active = null, next = occurrence + 86_400_000L, waited = true) is WatchDecision.Ignore)
    }

    @Test
    fun `old messages far from the occurrence are ignored`() {
        val stale = action(ringId = null, occurrenceAt = now - 60 * 60_000L)
        assertTrue(decide(stale, dismiss = true, active = null) is WatchDecision.Ignore)
    }

    @Test
    fun `the watch cannot skip missions it cannot run`() {
        val qr = ring.copy(alarm = alarm.copy(missions = listOf(MissionConfig(MissionType.BARCODE))))
        assertTrue(decide(action(), dismiss = true, active = qr) is WatchDecision.Ignore)
        // Snoozing is still the phone engine's decision.
        assertEquals(WatchDecision.Snooze("ring-1"), decide(action(), dismiss = false, active = qr))
        // Math and shake run on the watch.
        val math = ring.copy(alarm = alarm.copy(missions = listOf(MissionConfig(MissionType.MATH), MissionConfig(MissionType.SHAKE))))
        assertEquals(WatchDecision.Dismiss("ring-1"), decide(action(), dismiss = true, active = math))
    }

    @Test
    fun `snoozed, awake-check and test rings`() {
        assertTrue(decide(action(), dismiss = false, active = ring.copy(state = RingState.SNOOZED)) is WatchDecision.Ignore)
        // Dismissing a snoozed alarm on the watch is fine.
        assertEquals(WatchDecision.Dismiss("ring-1"), decide(action(), dismiss = true, active = ring.copy(state = RingState.SNOOZED)))
        // The awake check is answered on the phone only.
        assertTrue(decide(action(), dismiss = true, active = ring.copy(state = RingState.AWAKE_CHECK)) is WatchDecision.Ignore)
        val test = action(ringId = WatchMessages.TEST_RING_PREFIX + "abc")
        assertTrue(decide(test, dismiss = true, active = ring) is WatchDecision.Ignore)
    }

    @Test
    fun `smart wake rings when the occurrence is pending and inside the window`() {
        val smart = alarm.copy(smartWake = SmartWakeConfig(enabled = true, windowMinutes = 30, source = SmartWakeSource.WATCH))
        val target = now + 10 * 60_000L
        val trigger = WearSmartWakeTrigger(alarmId = 1, occurrenceAt = target, detectedAt = now, reason = "light sleep")
        assertEquals(WatchDecision.SmartWake(1), WatchMessages.smartWake(trigger, smart, active = null, nextOccurrence = target, now = now))

        // Not pending, already ringing, too early, too late, switched off.
        assertTrue(WatchMessages.smartWake(trigger, smart, null, nextOccurrence = target + 86_400_000L, now = now) is WatchDecision.Ignore)
        assertTrue(WatchMessages.smartWake(trigger, smart, ring, target, now) is WatchDecision.Ignore)
        assertTrue(WatchMessages.smartWake(trigger, smart, null, target, now = target - 45 * 60_000L) is WatchDecision.Ignore)
        assertTrue(WatchMessages.smartWake(trigger, smart, null, target, now = target) is WatchDecision.Ignore)
        assertTrue(WatchMessages.smartWake(trigger, smart.copy(smartWake = SmartWakeConfig(enabled = false)), null, target, now) is WatchDecision.Ignore)
        assertTrue(WatchMessages.smartWake(trigger, smart.copy(smartWake = smart.smartWake.copy(source = SmartWakeSource.PHONE)), null, target, now) is WatchDecision.Ignore)
        assertTrue(WatchMessages.smartWake(trigger, null, null, target, now) is WatchDecision.Ignore)
        // A trigger a little before the window (clock skew) is accepted.
        assertEquals(WatchDecision.SmartWake(1), WatchMessages.smartWake(trigger, smart, null, target, now = target - 31 * 60_000L))
    }

    @Test
    fun `toggle and nap`() {
        assertEquals(WatchDecision.SetEnabled(1, false), WatchMessages.toggle(WearToggleAlarm(1, false), alarm))
        assertEquals(WatchDecision.Sync, WatchMessages.toggle(WearToggleAlarm(1, true), alarm))
        assertTrue(WatchMessages.toggle(WearToggleAlarm(9, true), null) is WatchDecision.Ignore)
        assertEquals(WatchDecision.StartNap(20), WatchMessages.nap(WearNapRequest(20)))
        assertEquals(WatchDecision.StartNap(WatchMessages.MAX_NAP_MINUTES), WatchMessages.nap(WearNapRequest(1_000)))
        assertTrue(WatchMessages.nap(WearNapRequest(0)) is WatchDecision.Ignore)
    }

    // --- the handler with a fake engine ---------------------------------------------------------

    @Test
    fun `handler dismisses on the engine with the watch outcome`() = runBlocking {
        val engine = FakeAlarmEngine(ring)
        val handler = WatchMessageHandler({ engine }, FakeAlarmRepository(listOf(alarm)), syncEverything = {}, clock = { now })
        handler.handle(WearPaths.MSG_WATCH_DISMISS, WearCodec.encode(WearRingAction.serializer(), action()))
        handler.handle(WearPaths.MSG_WATCH_SNOOZE, WearCodec.encode(WearRingAction.serializer(), action()))
        assertEquals(
            listOf(FakeAlarmEngine.Call.Dismiss("ring-1", RingOutcome.DISMISSED_ON_WATCH), FakeAlarmEngine.Call.Snooze("ring-1")),
            engine.calls.toList(),
        )
    }

    @Test
    fun `handler waits for the phone ring when the watch was a little early`() = runBlocking {
        val engine = FakeAlarmEngine(null)
        val handler = WatchMessageHandler({ engine }, FakeAlarmRepository(listOf(alarm)), syncEverything = {}, clock = { now }, ringWaitMillis = 5_000L)
        val job = launch { handler.handle(WearPaths.MSG_WATCH_DISMISS, WearCodec.encode(WearRingAction.serializer(), action(ringId = null))) }
        kotlinx.coroutines.delay(100)
        engine.ring.value = ring
        job.join()
        assertEquals(listOf(FakeAlarmEngine.Call.Dismiss("ring-1", RingOutcome.DISMISSED_ON_WATCH)), engine.calls.toList())
    }

    @Test
    fun `handler smart wake, toggle, nap and sync`() = runBlocking {
        val smart = alarm.copy(smartWake = SmartWakeConfig(enabled = true, windowMinutes = 30, source = SmartWakeSource.WATCH))
        val target = now + 5 * 60_000L
        val engine = FakeAlarmEngine(null).apply { occurrences = mapOf(1L to target) }
        val alarms = FakeAlarmRepository(listOf(smart))
        var synced = 0
        val handler = WatchMessageHandler({ engine }, alarms, syncEverything = { synced++ }, clock = { now })

        handler.handle(WearPaths.MSG_SMART_WAKE_TRIGGER, WearCodec.encode(WearSmartWakeTrigger.serializer(), WearSmartWakeTrigger(1, target, now, "movement")))
        handler.handle(WearPaths.MSG_TOGGLE_ALARM, WearCodec.encode(WearToggleAlarm.serializer(), WearToggleAlarm(1, false)))
        handler.handle(WearPaths.MSG_NAP, WearCodec.encode(WearNapRequest.serializer(), WearNapRequest(15)))
        handler.handle(WearPaths.MSG_REQUEST_SYNC, ByteArray(0))
        handler.handle(WearPaths.MSG_WATCH_DISMISS, "not json".encodeToByteArray())
        handler.handle("/alarmclock/msg/unknown", ByteArray(0))

        assertEquals(listOf(FakeAlarmEngine.Call.TriggerNow(RingKind.ALARM, 1), FakeAlarmEngine.Call.Nap(15)), engine.calls.toList())
        assertEquals(listOf(1L to false), alarms.enabledCalls)
        assertEquals(1, synced)
    }
}
