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
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearNapRequest
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingAction
import io.github.tweeter042.alarmclock.shared.wear.WearSmartWakeTrigger
import io.github.tweeter042.alarmclock.shared.wear.WearTimerAction
import io.github.tweeter042.alarmclock.shared.wear.WearTimerCommand
import io.github.tweeter042.alarmclock.shared.wear.WearToggleAlarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class WatchMessagesTest {

    private val now = 1_800_000_000_000L
    private val occurrence = now - 20_000L
    private val alarm = Alarm(id = 1, label = "Work")
    private val ring = ActiveRing("ring-1", RingKind.ALARM, sourceId = 1, alarm = alarm, occurrenceAt = occurrence, startedAt = occurrence)

    private fun action(ringId: String? = "ring-1", alarmId: Long = 1, occurrenceAt: Long = occurrence) = WearRingAction(ringId, alarmId, occurrenceAt, now)

    private fun decide(action: WearRingAction, dismiss: Boolean, active: ActiveRing?, next: Long? = null, waited: Boolean = false) =
        WatchMessages.ringAction(action, dismiss, listOfNotNull(active), next, now, waited)

    private val reports = CopyOnWriteArrayList<String>()

    private fun handler(
        engine: FakeAlarmEngine,
        alarms: FakeAlarmRepository = FakeAlarmRepository(listOf(alarm)),
        scope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined),
        ringWaitMillis: Long = WatchMessageHandler.RING_WAIT_MILLIS,
        sync: suspend () -> Unit = {},
        defaults: Alarm = Alarm(),
    ) = WatchMessageHandler(
        { engine }, alarms, syncEverything = sync, reportRinging = { reports += it }, scope = scope, clock = { now },
        ringWaitMillis = ringWaitMillis, alarmDefaults = { defaults },
    )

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
        // A test ring ("Test alarm") the watch rings too is stopped from the watch like any ring.
        val test = ring.copy(ringId = "test-1", kind = RingKind.TEST)
        assertEquals(WatchDecision.Dismiss("test-1"), decide(action(ringId = "test-1"), dismiss = true, active = test))
        // … but a watch alarm of the same id and time is not that test ring.
        assertTrue(decide(action(ringId = null), dismiss = true, active = test, waited = true) is WatchDecision.Ignore)
    }

    @Test
    fun `a ring that is not the current one is found among all the engine's rings`() {
        val current = ActiveRing("ring-2", RingKind.ALARM, sourceId = 2, alarm = alarm.copy(id = 2), occurrenceAt = occurrence, startedAt = occurrence)
        val parked = ring.copy(state = RingState.SNOOZED, snoozedUntil = now + 300_000L)
        val rings = listOf(current, parked)
        assertEquals(WatchDecision.Dismiss("ring-1"), WatchMessages.ringAction(action(), dismiss = true, rings, null, now, waited = false))
        assertEquals(WatchDecision.Dismiss("ring-1"), WatchMessages.ringAction(action(ringId = null), dismiss = true, rings, null, now, waited = false))
        assertEquals(WatchDecision.Snooze("ring-2"), WatchMessages.ringAction(action(ringId = "ring-2", alarmId = 2), dismiss = false, rings, null, now, waited = false))
    }

    // --- the watch rings: confirmations for WATCH_ONLY ---------------------------------------------

    @Test
    fun `a ringing report with the phone's ring id confirms that ring`() {
        assertEquals(WatchDecision.Ringing("ring-1"), WatchMessages.ringing(action(), emptyList(), now, waited = false))
    }

    @Test
    fun `a ringing report from the watch's own schedule names the phone ring of that occurrence`() {
        assertEquals(WatchDecision.Ringing("ring-1"), WatchMessages.ringing(action(ringId = null), listOf(ring), now, waited = false))
        // A snoozed phone ring rings again with the watch's own snooze.
        assertEquals(WatchDecision.Ringing("ring-1"), WatchMessages.ringing(action(ringId = null), listOf(ring.copy(state = RingState.SNOOZED)), now, waited = false))
        // Not the alarm's other occurrence, not a timer or a finished ring of the same id.
        val other = ring.copy(occurrenceAt = occurrence - 86_400_000L)
        val timer = ring.copy(ringId = "timer", kind = RingKind.TIMER)
        val finished = ring.copy(state = RingState.FINISHED)
        assertTrue(WatchMessages.ringing(action(ringId = null), listOf(other, timer, finished), now, waited = true) is WatchDecision.Ignore)
    }

    @Test
    fun `a ringing report a little before the phone's ring waits for it, an old one is ignored`() {
        assertEquals(WatchDecision.WaitForRing(1, occurrence), WatchMessages.ringing(action(ringId = null), emptyList(), now, waited = false))
        assertTrue(WatchMessages.ringing(action(ringId = null), emptyList(), now, waited = true) is WatchDecision.Ignore)
        val stale = action(ringId = null, occurrenceAt = now - 60 * 60_000L)
        assertTrue(WatchMessages.ringing(stale, emptyList(), now, waited = false) is WatchDecision.Ignore)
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
        assertTrue(WatchMessages.smartWake(trigger, null, null, target, now) is WatchDecision.Ignore)
        // An alarm saved with the old phone source uses the watch too.
        assertEquals(WatchDecision.SmartWake(1), WatchMessages.smartWake(trigger, smart.copy(smartWake = smart.smartWake.copy(source = SmartWakeSource.PHONE)), null, target, now))
        // A trigger a little before the window (clock skew) is accepted.
        assertEquals(WatchDecision.SmartWake(1), WatchMessages.smartWake(trigger, smart, null, target, now = target - 31 * 60_000L))
    }

    @Test
    fun `toggle and nap`() {
        assertEquals(WatchDecision.SetEnabled(1, false), WatchMessages.toggle(WearToggleAlarm(1, false), alarm))
        assertEquals(WatchDecision.Sync, WatchMessages.toggle(WearToggleAlarm(1, true), alarm))
        assertTrue(WatchMessages.toggle(WearToggleAlarm(9, true), null) is WatchDecision.Ignore)
        assertEquals(WatchDecision.StartNap(20), WatchMessages.nap(WearNapRequest(20)))
        assertEquals(WatchDecision.StartNap(20, ringOnWatch = true), WatchMessages.nap(WearNapRequest(20, ringOnWatch = true)))
        assertEquals(WatchDecision.StartNap(WatchMessages.MAX_NAP_MINUTES), WatchMessages.nap(WearNapRequest(1_000)))
        assertTrue(WatchMessages.nap(WearNapRequest(0)) is WatchDecision.Ignore)
    }

    @Test
    fun `a nap the watch rings too is never phone-only`() {
        val phoneOnly = Alarm(label = "Default label", watch = WatchConfig(WatchRingMode.PHONE_ONLY, watchSound = true))
        // Phone-only defaults: the phone would never tell the watch, which rang its backup instead.
        val template = WatchMessages.napTemplate(ringOnWatch = true, defaults = phoneOnly)!!
        assertEquals(WatchRingMode.PHONE_AND_WATCH, template.watch.mode)
        assertEquals(phoneOnly.copy(label = "", watch = phoneOnly.watch.copy(mode = WatchRingMode.PHONE_AND_WATCH)), template)
        // Defaults that reach the watch anyway are left to the engine, as is every older watch's nap.
        assertEquals(null, WatchMessages.napTemplate(ringOnWatch = true, defaults = phoneOnly.copy(watch = WatchConfig(WatchRingMode.WATCH_ONLY))))
        assertEquals(null, WatchMessages.napTemplate(ringOnWatch = true, defaults = Alarm()))
        assertEquals(null, WatchMessages.napTemplate(ringOnWatch = false, defaults = phoneOnly))
    }

    // --- the handler with a fake engine ---------------------------------------------------------

    @Test
    fun `handler dismisses on the engine with the watch outcome`() = runBlocking {
        val engine = FakeAlarmEngine(ring)
        val handler = handler(engine)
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
        val handler = handler(engine, ringWaitMillis = 5_000L)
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
        val handler = handler(engine, alarms, sync = { synced++ })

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

    @Test
    fun `handler starts a nap the watch rings too on phone and watch, even with phone-only defaults`() = runBlocking {
        val engine = FakeAlarmEngine(null)
        val handler = handler(engine, defaults = Alarm(watch = WatchConfig(WatchRingMode.PHONE_ONLY)))
        handler.handle(WearPaths.MSG_NAP, WearCodec.encode(WearNapRequest.serializer(), WearNapRequest(20, ringOnWatch = true)))
        // An older watch's request keeps the defaults (the engine's own template).
        handler.handle(WearPaths.MSG_NAP, WearCodec.encode(WearNapRequest.serializer(), WearNapRequest(10)))
        assertEquals(
            listOf(FakeAlarmEngine.Call.Nap(20, WatchRingMode.PHONE_AND_WATCH), FakeAlarmEngine.Call.Nap(10, null)),
            engine.calls.toList(),
        )
    }

    @Test
    fun `handler reports the rings the watch confirms`() = runBlocking {
        val engine = FakeAlarmEngine(ring)
        val handler = handler(engine)
        handler.handle(WearPaths.MSG_WATCH_RINGING, WearCodec.encode(WearRingAction.serializer(), action()))
        handler.handle(WearPaths.MSG_WATCH_RINGING, WearCodec.encode(WearRingAction.serializer(), action(ringId = null)))
        handler.handle(WearPaths.MSG_WATCH_RINGING, "not json".encodeToByteArray())
        assertEquals(listOf("ring-1", "ring-1"), reports.toList())
        // Confirming changes nothing on the engine.
        assertTrue(engine.calls.isEmpty())
    }

    @Test
    fun `a watch that rang first is reported once the phone's ring starts, without holding up other messages`() = runBlocking {
        val engine = FakeAlarmEngine(null)
        val waits = CoroutineScope(Dispatchers.Default)
        val handler = handler(engine, scope = waits, ringWaitMillis = 5_000L)
        // Returns at once although the phone ring has not started yet.
        withTimeout(1_000L) { handler.handle(WearPaths.MSG_WATCH_RINGING, WearCodec.encode(WearRingAction.serializer(), action(ringId = null))) }
        assertTrue(reports.isEmpty())
        engine.ring.value = ring
        withTimeout(3_000L) { while (reports.isEmpty()) kotlinx.coroutines.delay(10) }
        assertEquals(listOf("ring-1"), reports.toList())
        waits.cancel()
    }

    @Test
    fun `a timer request from the watch goes to the phone's timers, nothing else`() = runBlocking {
        val engine = FakeAlarmEngine(ring)
        val requests = CopyOnWriteArrayList<Pair<Long, RemoteTimerAction>>()
        val handler = WatchMessageHandler({ engine }, FakeAlarmRepository(listOf(alarm)), syncEverything = {}, reportRinging = {}, scope = CoroutineScope(Dispatchers.Unconfined), clock = { now }) { id, action ->
            requests += id to action
            true
        }
        WearTimerAction.entries.forEach { action ->
            handler.handle(WearPaths.MSG_TIMER_COMMAND, WearCodec.encode(WearTimerCommand.serializer(), WearTimerCommand(7, action, now)))
        }
        handler.handle(WearPaths.MSG_TIMER_COMMAND, WearCodec.encode(WearTimerCommand.serializer(), WearTimerCommand(0, WearTimerAction.DELETE, now)))
        handler.handle(WearPaths.MSG_TIMER_COMMAND, """{"timerId":7,"action":"EXPLODE"}""".encodeToByteArray())
        assertEquals(
            listOf(RemoteTimerAction.PAUSE, RemoteTimerAction.RESUME, RemoteTimerAction.ADD_MINUTE, RemoteTimerAction.RESET, RemoteTimerAction.DELETE, RemoteTimerAction.STOP).map { 7L to it },
            requests.toList(),
        )
        // Timers are not rings: the engine's rings are left alone.
        assertTrue(engine.calls.isEmpty())
        assertEquals(WatchDecision.Ignore("unknown timer"), WatchMessages.timerCommand(WearTimerCommand(-1, WearTimerAction.STOP)))
    }

    @Test
    fun `a ringing report for a phone ring that never starts confirms nothing`() = runBlocking {
        val engine = FakeAlarmEngine(null)
        val waits = CoroutineScope(Dispatchers.Default)
        val handler = handler(engine, scope = waits, ringWaitMillis = 200L)
        handler.handle(WearPaths.MSG_WATCH_RINGING, WearCodec.encode(WearRingAction.serializer(), action(ringId = null)))
        kotlinx.coroutines.delay(600L)
        assertTrue(reports.isEmpty())
        waits.cancel()
    }
}
