package io.github.tweeter042.alarmclock.wear

import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearNapRequest
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingAction
import io.github.tweeter042.alarmclock.shared.wear.WearRingPayload
import io.github.tweeter042.alarmclock.shared.wear.WearRingStopped
import io.github.tweeter042.alarmclock.shared.wear.WearSmartWakeTrigger
import io.github.tweeter042.alarmclock.shared.wear.WearTestVibration
import io.github.tweeter042.alarmclock.shared.wear.WearToggleAlarm
import io.github.tweeter042.alarmclock.shared.wear.WearMission
import io.github.tweeter042.alarmclock.wear.Fixtures.MINUTE
import io.github.tweeter042.alarmclock.wear.clock.TimerStatus
import io.github.tweeter042.alarmclock.wear.data.LocalNap
import io.github.tweeter042.alarmclock.wear.data.MemoryWatchStore
import io.github.tweeter042.alarmclock.wear.data.SmartWakeReason
import io.github.tweeter042.alarmclock.wear.ring.DismissMode
import io.github.tweeter042.alarmclock.wear.ring.HandledBy
import io.github.tweeter042.alarmclock.wear.ring.RingDecisions
import io.github.tweeter042.alarmclock.wear.ring.RingKey
import io.github.tweeter042.alarmclock.wear.ring.RingOrigin
import io.github.tweeter042.alarmclock.wear.ring.RingPhase
import io.github.tweeter042.alarmclock.wear.ring.RingRules
import io.github.tweeter042.alarmclock.wear.schedule.SmartWakeTarget
import io.github.tweeter042.alarmclock.wear.schedule.TriggerType
import io.github.tweeter042.alarmclock.wear.sync.ItemChange
import io.github.tweeter042.alarmclock.wear.sync.NapResult
import io.github.tweeter042.alarmclock.wear.sync.PhoneCommands
import io.github.tweeter042.alarmclock.wear.sync.WatchSync
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchEngineTest {
    private val clock = FakeClock()
    private val store = MemoryWatchStore()
    private val phone = FakePhoneLink()
    private val registrar = FakeRegistrar()
    private val hosts = FakeHosts()
    private val engine = WatchEngine(store, phone, registrar, hosts, clock)
    private val sync = WatchSync(engine, phone)
    private val commands = PhoneCommands(engine, phone)
    private val six = Fixtures.tomorrowAt(6, 30)

    private fun alarmsItem(payload: WearAlarmsPayload) = ItemChange(WearPaths.ALARMS, WearCodec.encode(WearAlarmsPayload.serializer(), payload))

    private inline fun <reified T> lastSent(path: String, serializer: kotlinx.serialization.KSerializer<T>): T =
        WearCodec.decode(serializer, phone.sent.last { it.first == path }.second)

    /** The phone syncs with the watch (its ALARMS item is there; it removes it when watch sync is off). */
    private suspend fun syncedWithPhone() = sync.onItems(listOf(alarmsItem(Fixtures.payload())))

    @Test
    fun `synced alarms are registered and re-registered when they change`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L), Fixtures.alarm(2L, 7, 0, mode = WatchRingMode.PHONE_ONLY)))))
        assertEquals(listOf(TriggerType.ALARM to 1L), registrar.registered.map { it.type to it.id })
        assertEquals(registrar.registered, store.value.scheduled)
        assertTrue(hosts.surfaceRefreshes > 0)

        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L, enabled = false), generatedAt = Fixtures.NOW + 1_000L))))
        assertTrue(registrar.registered.isEmpty())
        assertEquals(listOf(1L), registrar.cancelled.map { it.id })
    }

    @Test
    fun `deleting the alarms item (watch sync off) cancels everything`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L)))))
        sync.onItems(listOf(ItemChange(WearPaths.ALARMS, null)))
        assertNull(store.value.alarms)
        assertTrue(registrar.registered.isEmpty())
    }

    @Test
    fun `the phone language and palette are applied`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(language = "th"))))
        assertEquals(listOf("th"), hosts.languages)
        val palette = ThemeCatalog.palette(ThemeId.NEON, null).dark
        val appearance = WearAppearancePayload(ThemeId.NEON, "cyberpunk", true, palette)
        sync.onItems(listOf(ItemChange(WearPaths.APPEARANCE, WearCodec.encode(WearAppearancePayload.serializer(), appearance))))
        assertEquals(appearance, store.value.appearance)
        sync.onItems(listOf(ItemChange(WearPaths.APPEARANCE, null)))
        assertNull(store.value.appearance)
    }

    @Test
    fun `malformed data from the phone is ignored`() = runTest {
        sync.onItems(listOf(ItemChange(WearPaths.ALARMS, "not json".encodeToByteArray())))
        sync.onMessage(WearPaths.MSG_RING_STARTED, byteArrayOf(1, 2, 3))
        assertNull(store.value.alarms)
        assertTrue(store.value.rings.active.isEmpty())
    }

    @Test
    fun `the watch alarm rings, tells the phone, and the phone's ring of it is the same ring`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L)))))
        clock.nowMillis = six
        engine.triggerFired(TriggerType.ALARM, 1L, six)
        val ring = store.value.rings.sounding!!
        assertEquals(RingOrigin.SCHEDULE, ring.origin)
        assertTrue(hosts.ringing!!.anyRinging)
        val ringing = lastSent(WearPaths.MSG_WATCH_RINGING, WearRingAction.serializer())
        assertEquals(WearRingAction(null, 1L, six, six), ringing)

        clock.advance(2_000L)
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), Fixtures.ring(1L, six, ringId = "abc")))
        assertEquals(1, store.value.rings.active.size)
        assertEquals("abc", store.value.rings.sounding!!.ringId)

        clock.advance(30_000L)
        engine.dismiss(ring.seq)
        assertNull(store.value.rings.sounding)
        assertEquals(WearRingAction("abc", 1L, six, clock.nowMillis), lastSent(WearPaths.MSG_WATCH_DISMISS, WearRingAction.serializer()))
        assertEquals(HandledBy.WATCH_DISMISS, store.value.rings.handled.single().by)
        assertFalse(hosts.ringing!!.anyRinging)
    }

    @Test
    fun `a stale trigger for an occurrence the phone moved does not ring`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L, next = six + 5 * MINUTE)))))
        clock.nowMillis = six
        engine.triggerFired(TriggerType.ALARM, 1L, six)
        assertNull(store.value.rings.sounding)
    }

    @Test
    fun `RING_STOPPED from the phone stops the watch`() = runTest {
        clock.nowMillis = six
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), Fixtures.ring(1L, six, ringId = "abc")))
        assertEquals(RingOrigin.PHONE, store.value.rings.sounding!!.origin)
        sync.onMessage(WearPaths.MSG_RING_STOPPED, WearCodec.encode(WearRingStopped.serializer(), WearRingStopped("abc", 1L, six, RingOutcome.DISMISSED)))
        assertNull(store.value.rings.sounding)
    }

    @Test
    fun `a snooze on the watch re-registers the ring and rings again at its end`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L)))))
        clock.nowMillis = six
        engine.triggerFired(TriggerType.ALARM, 1L, six)
        val seq = store.value.rings.sounding!!.seq
        engine.snooze(seq)
        assertEquals(RingPhase.SNOOZED, store.value.rings.bySeq(seq)!!.phase)
        assertTrue(phone.paths.contains(WearPaths.MSG_WATCH_SNOOZE))
        val snooze = registrar.registered.single { it.type == TriggerType.SNOOZE }
        assertEquals(six + 5 * MINUTE, snooze.at)

        clock.nowMillis = snooze.at
        engine.triggerFired(TriggerType.SNOOZE, seq, six)
        assertEquals(RingPhase.RINGING, store.value.rings.bySeq(seq)!!.phase)
    }

    @Test
    fun `a snoozed alarm with a math mission cannot be dismissed from its notification`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L, missions = listOf(MissionType.MATH))))))
        clock.nowMillis = six
        engine.triggerFired(TriggerType.ALARM, 1L, six)
        val seq = store.value.rings.sounding!!.seq
        engine.snooze(seq)
        val sent = phone.paths.size

        // The "Snoozed until…" notification's Dismiss (RingActionReceiver): refused, the phone hears nothing.
        clock.advance(MINUTE)
        engine.dismiss(seq)
        assertEquals(RingPhase.SNOOZED, store.value.rings.bySeq(seq)!!.phase)
        assertEquals(sent, phone.paths.size)
        assertTrue(registrar.registered.any { it.type == TriggerType.SNOOZE && it.id == seq })

        // It rings again and the ring screen dismisses it after the mission.
        clock.nowMillis = registrar.registered.single { it.type == TriggerType.SNOOZE }.at
        engine.triggerFired(TriggerType.SNOOZE, seq, six)
        engine.dismissAfterMissions(seq)
        assertTrue(store.value.rings.active.isEmpty())
        assertEquals(WearPaths.MSG_WATCH_DISMISS, phone.paths.last())
    }

    @Test
    fun `missed occurrences ring right away at boot`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L)))))
        clock.nowMillis = six + 3 * MINUTE
        engine.systemEvent("BOOT_COMPLETED")
        assertEquals(1L, store.value.rings.sounding!!.alarmId)
    }

    @Test
    fun `a switch flipped on the watch is sent to the phone, or snaps back without it`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L), generatedAt = Fixtures.NOW - 10_000L))))
        assertTrue(commands.toggleAlarm(1L, enabled = false))
        assertEquals(WearToggleAlarm(1L, false), lastSent(WearPaths.MSG_TOGGLE_ALARM, WearToggleAlarm.serializer()))
        assertEquals(1, store.value.pendingToggles.size)

        phone.reachable = false
        assertFalse(commands.toggleAlarm(1L, enabled = true))
        assertTrue(store.value.pendingToggles.isEmpty())
        assertEquals(false, store.value.phone.reachable)
    }

    @Test
    fun `a nap goes to the phone, or rings on the watch when the phone is away`() = runTest {
        syncedWithPhone()
        assertEquals(NapResult.OnPhone(20), commands.nap(20))
        // The watch rings it too: the phone must not make it phone-only.
        assertEquals(WearNapRequest(20, ringOnWatch = true), lastSent(WearPaths.MSG_NAP, WearNapRequest.serializer()))
        // A backup on the watch, a moment after the nap's end.
        val backup = store.value.nap!!
        assertTrue(backup.phoneNap)
        assertEquals(Fixtures.NOW + 20 * MINUTE, backup.until)
        assertEquals(backup.until + LocalNap.PHONE_NAP_GRACE_MILLIS, registrar.registered.single { it.type == TriggerType.NAP }.at)

        phone.reachable = false
        val result = commands.nap(10) as NapResult.OnWatch
        assertEquals(Fixtures.NOW + 10 * MINUTE, result.until)
        assertEquals(result.until, registrar.registered.single { it.type == TriggerType.NAP }.at)

        clock.nowMillis = result.until
        engine.triggerFired(TriggerType.NAP, 0L, result.until)
        val ring = store.value.rings.sounding!!
        assertEquals(RingOrigin.LOCAL_NAP, ring.origin)
        engine.dismiss(ring.seq)
        assertNull(store.value.nap)
        // A watch nap is the watch's business: nothing is sent for it.
        assertFalse(phone.paths.contains(WearPaths.MSG_WATCH_DISMISS))
    }

    @Test
    fun `a nap set on the phone rings on the watch when the phone's ring never comes`() = runTest {
        syncedWithPhone()
        // "Nap 20 min" on the tile next to the phone, then out of Bluetooth range (or the phone dies).
        commands.nap(20)
        val backup = store.value.nap!!
        clock.nowMillis = backup.until
        engine.reschedule("the nap's end")
        assertNull("the phone's ring comes first", store.value.rings.sounding)

        clock.nowMillis = backup.ringsAt
        engine.triggerFired(TriggerType.NAP, RingKey.LOCAL_NAP_ID, backup.until)
        val ring = store.value.rings.sounding!!
        assertEquals(RingOrigin.LOCAL_NAP, ring.origin)
        engine.dismiss(ring.seq)
        assertNull(store.value.nap)
        assertTrue(store.value.rings.active.isEmpty())
    }

    @Test
    fun `the phone's ring of the nap replaces the backup, so the nap rings once`() = runTest {
        syncedWithPhone()
        commands.nap(20)
        val backup = store.value.nap!!
        // The phone timed it from its own clock, a moment apart.
        val phoneEnd = backup.until - 1_500L
        clock.nowMillis = phoneEnd
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), Fixtures.ring(phoneEnd, phoneEnd, ringId = "nap-1", kind = RingKind.NAP)))
        assertNull(store.value.nap)
        assertTrue(registrar.registered.none { it.type == TriggerType.NAP })
        assertEquals(RingOrigin.PHONE, store.value.rings.sounding!!.origin)
        assertEquals("nap-1", lastSent(WearPaths.MSG_WATCH_RINGING, WearRingAction.serializer()).ringId)

        // A stale backup alarm that fires anyway rings nothing more.
        clock.nowMillis = backup.ringsAt
        engine.triggerFired(TriggerType.NAP, RingKey.LOCAL_NAP_ID, backup.until)
        assertEquals(1, store.value.rings.active.size)
    }

    @Test
    fun `a phone nap stopped on the phone before its ring reached the watch is not rung by the backup`() = runTest {
        syncedWithPhone()
        commands.nap(20)
        val backup = store.value.nap!!
        val phoneEnd = backup.until + 2_000L
        clock.nowMillis = phoneEnd + 30_000L
        sync.onMessage(WearPaths.MSG_RING_STOPPED, WearCodec.encode(WearRingStopped.serializer(), WearRingStopped("nap-1", phoneEnd, phoneEnd, RingOutcome.DISMISSED)))
        assertNull(store.value.nap)
        assertTrue(registrar.registered.none { it.type == TriggerType.NAP })

        // An alarm's stop at that time is not the nap's.
        commands.nap(20)
        val next = store.value.nap!!
        sync.onMessage(WearPaths.MSG_RING_STOPPED, WearCodec.encode(WearRingStopped.serializer(), WearRingStopped("a-1", 1L, next.until, RingOutcome.DISMISSED)))
        assertEquals(next, store.value.nap)
    }

    @Test
    fun `a late phone ring of the nap takes over the backup's ring`() = runTest {
        syncedWithPhone()
        commands.nap(20)
        val backup = store.value.nap!!
        clock.nowMillis = backup.ringsAt
        engine.triggerFired(TriggerType.NAP, RingKey.LOCAL_NAP_ID, backup.until)
        assertEquals(RingOrigin.LOCAL_NAP, store.value.rings.sounding!!.origin)

        // The phone comes back into reach while its nap still rings: one ring, the phone's.
        clock.advance(MINUTE)
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), Fixtures.ring(backup.until, backup.until, ringId = "nap-1", kind = RingKind.NAP)))
        assertEquals(listOf(RingOrigin.PHONE), store.value.rings.active.map { it.origin })
        assertNull(store.value.nap)
    }

    @Test
    fun `the watch's own nap is not taken for a phone nap`() = runTest {
        syncedWithPhone()
        phone.reachable = false
        val own = commands.nap(20) as NapResult.OnWatch
        phone.reachable = true
        clock.nowMillis = own.until
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), Fixtures.ring(own.until, own.until, ringId = "nap-9", kind = RingKind.NAP)))
        assertEquals(own.until, store.value.nap!!.until)
        assertFalse(store.value.nap!!.phoneNap)
    }

    @Test
    fun `with watch sync off a nap is the watch's alone, so it rings once`() = runTest {
        // Sync was on, then switched off on the phone (Settings › Galaxy Watch): it removes its ALARMS item.
        syncedWithPhone()
        sync.onItems(listOf(ItemChange(WearPaths.ALARMS, null)))
        val result = commands.nap(20) as NapResult.OnWatch
        assertEquals(Fixtures.NOW + 20 * MINUTE, result.until)
        // The phone would set the nap but never tell the watch it rings: nothing is sent, no backup.
        assertFalse(phone.paths.contains(WearPaths.MSG_NAP))
        assertFalse(store.value.nap!!.phoneNap)
        assertEquals(result.until, registrar.registered.single { it.type == TriggerType.NAP }.at)

        clock.nowMillis = result.until
        engine.triggerFired(TriggerType.NAP, RingKey.LOCAL_NAP_ID, result.until)
        assertEquals(RingOrigin.LOCAL_NAP, store.value.rings.sounding!!.origin)
    }

    @Test
    fun `the backup of a phone nap does not ring hours late when the watch comes back on`() = runTest {
        syncedWithPhone()
        commands.nap(30)
        val backup = store.value.nap!!
        // The watch's battery dies; the phone rings its nap and it is dismissed there. At 19:00 the
        // watch is charged and turned on again.
        clock.nowMillis = backup.until + 5 * 60 * MINUTE
        engine.systemEvent("boot")
        assertTrue(store.value.rings.active.isEmpty())
        assertNull("the Nap screen shows no stale nap", store.value.nap)
        assertTrue(registrar.registered.none { it.type == TriggerType.NAP })
        // Even a stale registration that fires rings nothing.
        engine.triggerFired(TriggerType.NAP, RingKey.LOCAL_NAP_ID, backup.until)
        assertTrue(store.value.rings.active.isEmpty())
    }

    @Test
    fun `the backup of a phone nap still rings when the watch is back within minutes`() = runTest {
        syncedWithPhone()
        commands.nap(20)
        val backup = store.value.nap!!
        clock.nowMillis = backup.ringsAt + 5 * MINUTE
        engine.systemEvent("boot")
        assertEquals(RingOrigin.LOCAL_NAP, store.value.rings.sounding!!.origin)
    }

    @Test
    fun `a backup that rang and snoozed itself still gives way to the phone's late ring`() = runTest {
        syncedWithPhone()
        commands.nap(20)
        val backup = store.value.nap!!
        clock.nowMillis = backup.ringsAt
        engine.triggerFired(TriggerType.NAP, RingKey.LOCAL_NAP_ID, backup.until)
        val ring = store.value.rings.sounding!!
        // Nobody answers: it snoozes itself after its ring time, more than 10 minutes after its time.
        clock.nowMillis = RingDecisions.autoTimeoutAt(ring)
        engine.autoTimeout(ring.seq)
        assertEquals(RingPhase.SNOOZED, store.value.rings.bySeq(ring.seq)!!.phase)
        assertEquals("kept for the phone's ring", backup, store.value.nap)

        // The phone comes back into reach while its nap rings: one ring, the phone's.
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), Fixtures.ring(backup.until, backup.until, ringId = "nap-1", kind = RingKind.NAP)))
        assertEquals(listOf(RingOrigin.PHONE), store.value.rings.active.map { it.origin })
        assertNull(store.value.nap)
    }

    @Test
    fun `a ring notification swiped away comes back only while its ring sounds`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L)))))
        clock.nowMillis = six
        engine.triggerFired(TriggerType.ALARM, 1L, six)
        val first = store.value.rings.sounding!!
        // Wear OS 5 / 6 let the user swipe it away while the watch vibrates: it is posted again.
        assertTrue(engine.ringNotificationRemoved(first.seq))
        assertEquals(listOf(first.seq), hosts.reposts)

        // A second ring waits behind the first, which is dismissed: the ring service shows the
        // second and removes the first one's notification itself, which never brings it back.
        clock.advance(1_000L)
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), Fixtures.ring(2L, six, ringId = "r2")))
        val second = store.value.rings.active.single { it.ringId == "r2" }
        assertFalse("not shown while it waits", engine.ringNotificationRemoved(second.seq))
        engine.dismiss(first.seq)
        assertEquals(second.seq, store.value.rings.sounding!!.seq)
        assertFalse(engine.ringNotificationRemoved(first.seq))
        assertTrue(engine.ringNotificationRemoved(second.seq))

        // Snoozed, then over: the ring service took it away; nothing comes back.
        engine.snooze(second.seq)
        assertFalse(engine.ringNotificationRemoved(second.seq))
        engine.dismiss(second.seq)
        assertFalse(engine.ringNotificationRemoved(second.seq))
        assertEquals(listOf(first.seq, second.seq), hosts.reposts)
    }

    @Test
    fun `timers ring on the watch, add a minute and go away when stopped`() = runTest {
        engine.startTimer(3 * MINUTE)
        val timer = store.value.timers.single()
        assertEquals(timer.endAt, registrar.registered.single { it.type == TriggerType.TIMER }.at)
        assertEquals(listOf(3 * MINUTE), store.value.recentTimerMillis)

        clock.nowMillis = timer.endAt!!
        engine.triggerFired(TriggerType.TIMER, timer.id, timer.endAt!!)
        assertEquals(TimerStatus.RINGING, store.value.timers.single().status)
        val ring = store.value.rings.sounding!!
        assertEquals(RingOrigin.LOCAL_TIMER, ring.origin)

        engine.snooze(ring.seq)
        val extended = store.value.timers.single()
        assertEquals(TimerStatus.RUNNING, extended.status)
        assertEquals(clock.nowMillis + MINUTE, extended.endAt)
        assertNull(store.value.rings.sounding)

        clock.nowMillis = extended.endAt!!
        engine.triggerFired(TriggerType.TIMER, timer.id, extended.endAt!!)
        engine.dismiss(store.value.rings.sounding!!.seq)
        assertTrue(store.value.timers.isEmpty())
    }

    @Test
    fun `smart wake rings the watch and tells the phone once light sleep is found`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L, smartWake = true, window = 30)))))
        val target = SmartWakeTarget(1L, six, six - 30 * MINUTE)
        clock.nowMillis = six - 30 * MINUTE
        engine.triggerFired(TriggerType.SMART_WAKE, 1L, six)
        assertEquals(listOf(target), hosts.smartWakes)
        assertTrue(engine.smartWakeStarted(target, heartRate = true))
        assertEquals(1L, store.value.smartWake!!.alarmId)

        clock.nowMillis = six - 12 * MINUTE
        assertTrue(engine.smartWakeHeartbeat(target))
        engine.smartWakeDetected(target, SmartWakeReason.MOVEMENT)
        val ring = store.value.rings.sounding!!
        assertEquals(RingOrigin.SMART_WAKE, ring.origin)
        assertEquals(six, ring.occurrenceAt)
        val trigger = lastSent(WearPaths.MSG_SMART_WAKE_TRIGGER, WearSmartWakeTrigger.serializer())
        assertEquals(WearSmartWakeTrigger(1L, six, clock.nowMillis, "movement"), trigger)
        assertNull(store.value.smartWake)
        assertEquals(SmartWakeReason.MOVEMENT, store.value.lastSmartWake!!.reason)
        // The regular alarm of that occurrence no longer rings separately.
        assertTrue(registrar.registered.none { it.type == TriggerType.ALARM })
    }

    @Test
    fun `smart wake for a phone-only alarm only tells the phone`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L, mode = WatchRingMode.PHONE_ONLY, smartWake = true)))))
        val target = SmartWakeTarget(1L, six, six - 30 * MINUTE)
        clock.nowMillis = six - 20 * MINUTE
        assertTrue(engine.smartWakeStarted(target, heartRate = false))
        engine.smartWakeDetected(target, SmartWakeReason.HEART_RATE)
        assertNull(store.value.rings.sounding)
        assertTrue(phone.paths.contains(WearPaths.MSG_SMART_WAKE_TRIGGER))
    }

    @Test
    fun `smart wake stops when the alarm changes`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L, smartWake = true)))))
        val target = SmartWakeTarget(1L, six, six - 30 * MINUTE)
        clock.nowMillis = six - 20 * MINUTE
        assertTrue(engine.smartWakeStarted(target, heartRate = false))
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L, enabled = false, smartWake = true), generatedAt = Fixtures.NOW + 5_000L))))
        assertFalse(engine.smartWakeHeartbeat(target))
        engine.smartWakeEnded(target)
        assertNull(store.value.smartWake)
    }

    @Test
    fun `tile presses are handled once`() = runTest {
        assertTrue(engine.claimTileClick("nap/123"))
        assertFalse(engine.claimTileClick("nap/123"))
        assertTrue(engine.claimTileClick("nap/456"))
    }

    // --- the integration with the phone -----------------------------------------------------------

    private val week = (0L..4L).map { Fixtures.dayAt(it) } + Fixtures.dayAt(7) + Fixtures.dayAt(8)

    @Test
    fun `a repeating alarm keeps ringing on the watch for days while the phone is away`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L, upcoming = week)))))
        assertEquals(week, registrar.registered.filter { it.type == TriggerType.ALARM }.map { it.occurrenceAt })
        phone.reachable = false

        // Monday and Tuesday ring and are dismissed on the watch alone.
        week.take(2).forEach { occurrence ->
            clock.nowMillis = occurrence
            engine.triggerFired(TriggerType.ALARM, 1L, occurrence)
            val ring = store.value.rings.sounding!!
            assertEquals(occurrence, ring.occurrenceAt)
            clock.advance(MINUTE)
            engine.dismiss(ring.seq)
            assertNull(store.value.rings.sounding)
        }
        // The rest of the week is still registered (nothing past, nothing twice).
        assertEquals(week.drop(2), registrar.registered.filter { it.type == TriggerType.ALARM }.map { it.occurrenceAt })
    }

    @Test
    fun `a new schedule from the phone replaces the occurrences`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L, upcoming = week)))))
        val moved = week.map { it + 15 * MINUTE }
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L, next = moved.first(), upcoming = moved), generatedAt = Fixtures.NOW + 1_000L))))
        assertEquals(moved, registrar.registered.filter { it.type == TriggerType.ALARM }.map { it.occurrenceAt })
        assertEquals(week.toSet(), registrar.cancelled.filter { it.type == TriggerType.ALARM }.map { it.occurrenceAt }.toSet())
        // A trigger of the old schedule that fires anyway does not ring.
        clock.nowMillis = week.first()
        engine.triggerFired(TriggerType.ALARM, 1L, week.first())
        assertNull(store.value.rings.sounding)
    }

    @Test
    fun `an occurrence the phone already rang does not ring again on the watch`() = runTest {
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L, upcoming = week)))))
        val monday = week.first()
        // The phone rang Monday a little early (smart wake) and it was dismissed there.
        clock.nowMillis = monday - 20 * MINUTE
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), Fixtures.ring(1L, monday, ringId = "abc", startedAt = clock.nowMillis)))
        sync.onMessage(WearPaths.MSG_RING_STOPPED, WearCodec.encode(WearRingStopped.serializer(), WearRingStopped("abc", 1L, monday, RingOutcome.DISMISSED)))
        assertFalse(registrar.registered.any { it.type == TriggerType.ALARM && it.occurrenceAt == monday })
        clock.nowMillis = monday
        engine.triggerFired(TriggerType.ALARM, 1L, monday)
        assertNull(store.value.rings.sounding)
        // Tuesday still rings.
        assertTrue(registrar.registered.any { it.type == TriggerType.ALARM && it.occurrenceAt == week[1] })
    }

    @Test
    fun `the watch tells the phone when it rings the phone's ring, and only then`() = runTest {
        clock.nowMillis = six
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), Fixtures.ring(1L, six, ringId = "abc")))
        assertEquals(WearRingAction("abc", 1L, six, six), lastSent(WearPaths.MSG_WATCH_RINGING, WearRingAction.serializer()))
        val confirmations = phone.paths.count { it == WearPaths.MSG_WATCH_RINGING }

        // The watch snoozes; the phone's RING_STARTED that crossed it is answered with the snooze, not a ring.
        clock.advance(10_000L)
        engine.snooze(store.value.rings.sounding!!.seq)
        clock.advance(5_000L)
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), Fixtures.ring(1L, six, ringId = "abc")))
        assertEquals(confirmations, phone.paths.count { it == WearPaths.MSG_WATCH_RINGING })
        assertEquals(WearPaths.MSG_WATCH_SNOOZE, phone.paths.last())
    }

    @Test
    fun `the watch mission settings and the automatic action come from the phone`() = runTest {
        val alarm = Fixtures.alarm(1L, missions = listOf(MissionType.MATH), upcoming = week).copy(
            missionConfigs = listOf(WearMission(MissionType.MATH, MissionDifficulty.EXPERT, 6)),
            autoAction = AutoAction.DISMISS,
        )
        sync.onItems(listOf(alarmsItem(Fixtures.payload(alarm))))
        clock.nowMillis = week.first()
        engine.triggerFired(TriggerType.ALARM, 1L, week.first())
        val ring = store.value.rings.sounding!!
        assertEquals(DismissMode.WatchMissions(listOf(WearMission(MissionType.MATH, MissionDifficulty.EXPERT, 6))), RingRules.dismissMode(ring, phoneReachable = true))
        // Nobody answers: it stops (no snooze), like the phone.
        clock.nowMillis = RingDecisions.autoTimeoutAt(ring)
        engine.autoTimeout(ring.seq)
        assertTrue(store.value.rings.active.isEmpty())
        assertEquals(HandledBy.AUTO_SILENCE, store.value.rings.handled.single().by)
    }

    @Test
    fun `the test vibration buzzes without a ring, but never over a ringing alarm`() = runTest {
        val test = WearTestVibration(label = "ทดสอบการปลุก", sentAt = Fixtures.NOW)
        sync.onItems(listOf(alarmsItem(Fixtures.payload(Fixtures.alarm(1L), language = "th"))))
        sync.onMessage(WearPaths.MSG_TEST_VIBRATION, WearCodec.encode(WearTestVibration.serializer(), test))
        assertEquals(listOf(test to "th"), hosts.tests)
        assertTrue(store.value.rings.active.isEmpty())
        assertTrue(phone.paths.isEmpty())

        clock.nowMillis = six
        engine.triggerFired(TriggerType.ALARM, 1L, six)
        sync.onMessage(WearPaths.MSG_TEST_VIBRATION, WearCodec.encode(WearTestVibration.serializer(), test))
        assertEquals(1, hosts.tests.size)
        // Malformed: ignored.
        sync.onMessage(WearPaths.MSG_TEST_VIBRATION, byteArrayOf(9))
        assertEquals(1, hosts.tests.size)
    }

    @Test
    fun `the old test ring from the phone no longer exists, a test alarm rings like a ring`() = runTest {
        clock.nowMillis = six
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), Fixtures.ring(0L, six, ringId = "t-1", kind = io.github.tweeter042.alarmclock.core.model.alarm.RingKind.TEST)))
        val ring = store.value.rings.sounding!!
        assertEquals(RingOrigin.PHONE, ring.origin)
        engine.dismiss(ring.seq)
        assertEquals("t-1", lastSent(WearPaths.MSG_WATCH_DISMISS, WearRingAction.serializer()).ringId)
    }
}
