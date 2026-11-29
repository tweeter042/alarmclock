package io.github.tweeter042.alarmclock.wear

import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.shared.wear.StopwatchSync
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingAction
import io.github.tweeter042.alarmclock.shared.wear.WearRingPayload
import io.github.tweeter042.alarmclock.shared.wear.WearRingStopped
import io.github.tweeter042.alarmclock.shared.wear.WearStopwatchPayload
import io.github.tweeter042.alarmclock.shared.wear.WearTimer
import io.github.tweeter042.alarmclock.shared.wear.WearTimerAction
import io.github.tweeter042.alarmclock.shared.wear.WearTimerCommand
import io.github.tweeter042.alarmclock.shared.wear.WearTimerState
import io.github.tweeter042.alarmclock.shared.wear.WearTimersPayload
import io.github.tweeter042.alarmclock.wear.Fixtures.MINUTE
import io.github.tweeter042.alarmclock.wear.clock.StopwatchLogic
import io.github.tweeter042.alarmclock.wear.clock.TimerStatus
import io.github.tweeter042.alarmclock.wear.data.MemoryWatchStore
import io.github.tweeter042.alarmclock.wear.ring.RingOrigin
import io.github.tweeter042.alarmclock.wear.ring.RingRules
import io.github.tweeter042.alarmclock.wear.schedule.TriggerType
import io.github.tweeter042.alarmclock.wear.sync.ItemChange
import io.github.tweeter042.alarmclock.wear.sync.PhoneCommands
import io.github.tweeter042.alarmclock.wear.sync.PhoneTimers
import io.github.tweeter042.alarmclock.wear.sync.SyncedItem
import io.github.tweeter042.alarmclock.wear.sync.WatchSync
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Timers and the stopwatch shared with the phone, end to end through the engine with fakes. */
class ClockSyncEngineTest {
    private val clock = FakeClock()
    private val store = MemoryWatchStore()
    private val phone = FakePhoneLink()
    private val hosts = FakeHosts()
    private val engine = WatchEngine(store, phone, FakeRegistrar(), hosts, clock)
    private val sync = WatchSync(engine, phone)
    private val commands = PhoneCommands(engine, phone)

    private fun publishedTimers() = WearCodec.decode(WearTimersPayload.serializer(), phone.data.getValue(WearPaths.WATCH_TIMERS))

    private fun publishedStopwatch() = WearCodec.decode(WearStopwatchPayload.serializer(), phone.data.getValue(WearPaths.WATCH_STOPWATCH))

    private fun phoneTimersItem(vararg timers: WearTimer, updatedAt: Long = clock.nowMillis) =
        ItemChange(WearPaths.PHONE_TIMERS, WearCodec.encode(WearTimersPayload.serializer(), WearTimersPayload(timers.toList(), updatedAt)))

    private fun phoneStopwatchItem(payload: WearStopwatchPayload) = ItemChange(WearPaths.PHONE_STOPWATCH, WearCodec.encode(WearStopwatchPayload.serializer(), payload))

    private suspend fun command(id: Long, action: WearTimerAction) =
        sync.onMessage(WearPaths.MSG_TIMER_COMMAND, WearCodec.encode(WearTimerCommand.serializer(), WearTimerCommand(id, action, clock.nowMillis)))

    private val pasta = WearTimer(id = 7, label = "Pasta", durationMillis = 10 * MINUTE, state = WearTimerState.RUNNING, endAt = Fixtures.NOW + 6 * MINUTE, remainingMillis = 10 * MINUTE, createdAt = 1)

    // --- publishing the watch's clocks ---------------------------------------------------------------

    @Test
    fun `the watch's timers and stopwatch are published for the phone after every change, once`() = runTest {
        engine.startTimer(5 * MINUTE)
        val timer = publishedTimers().timers.single()
        assertEquals(WearTimerState.RUNNING, timer.state)
        assertEquals(Fixtures.NOW + 5 * MINUTE, timer.endAt)
        assertEquals("watch timers have no names", "", timer.label)
        val puts = phone.puts.count { it == WearPaths.WATCH_TIMERS }

        // A change that is not about timers (an alarm reschedule) pushes nothing new.
        engine.reschedule("test")
        assertEquals(puts, phone.puts.count { it == WearPaths.WATCH_TIMERS })

        clock.advance(MINUTE)
        engine.pauseTimer(timer.id)
        val paused = publishedTimers().timers.single()
        assertEquals(WearTimerState.PAUSED, paused.state)
        assertEquals(4 * MINUTE, paused.remainingMillis)
        assertEquals(clock.nowMillis, paused.updatedAt)

        engine.stopwatchStart()
        assertEquals(WearStopwatchPayload(running = true, runningSince = clock.nowMillis, updatedAt = clock.nowMillis), publishedStopwatch())
        clock.advance(3_000L)
        engine.stopwatchLap()
        assertEquals(listOf(3_000L), publishedStopwatch().laps)
    }

    @Test
    fun `a timer the watch rings is published ringing and gone once stopped`() = runTest {
        engine.startTimer(MINUTE)
        val id = store.value.timers.single().id
        clock.advance(MINUTE)
        engine.triggerFired(TriggerType.TIMER, id, clock.nowMillis)
        assertEquals(WearTimerState.RINGING, publishedTimers().timers.single().state)
        assertTrue(hosts.ringing!!.anyRinging)
        val ring = store.value.rings.sounding!!
        engine.dismiss(ring.seq)
        assertTrue("dismissed on its owner: gone on the phone too", publishedTimers().timers.isEmpty())
    }

    // --- the phone's requests for watch timers ---------------------------------------------------------

    @Test
    fun `the phone's requests act like the watch's own buttons`() = runTest {
        engine.startTimer(5 * MINUTE)
        val id = store.value.timers.single().id
        clock.advance(MINUTE)

        command(id, WearTimerAction.PAUSE)
        assertEquals(TimerStatus.PAUSED, store.value.timers.single().status)
        command(id, WearTimerAction.PAUSE)
        assertEquals(TimerStatus.PAUSED, store.value.timers.single().status)

        command(id, WearTimerAction.ADD_MINUTE)
        assertEquals(5 * MINUTE, store.value.timers.single().remainingMillis)
        command(id, WearTimerAction.RESUME)
        assertEquals(TimerStatus.RUNNING, store.value.timers.single().status)
        assertEquals(clock.nowMillis + 5 * MINUTE, store.value.timers.single().endAt)

        command(id, WearTimerAction.STOP)
        assertEquals("Stop only stops a ringing timer", TimerStatus.RUNNING, store.value.timers.single().status)

        command(id, WearTimerAction.RESET)
        val reset = store.value.timers.single()
        assertEquals(TimerStatus.PAUSED, reset.status)
        assertEquals(reset.durationMillis, reset.remainingMillis)
        assertEquals(WearTimerState.PAUSED, publishedTimers().timers.single().state)

        command(id, WearTimerAction.DELETE)
        assertTrue(store.value.timers.isEmpty())
        assertTrue(publishedTimers().timers.isEmpty())
        command(99, WearTimerAction.STOP)
    }

    @Test
    fun `a ringing watch timer is stopped or given a minute from the phone like on its ring screen`() = runTest {
        engine.startTimer(MINUTE)
        val id = store.value.timers.single().id
        clock.advance(MINUTE)
        engine.triggerFired(TriggerType.TIMER, id, clock.nowMillis)
        assertEquals(RingOrigin.LOCAL_TIMER, store.value.rings.sounding!!.origin)

        command(id, WearTimerAction.ADD_MINUTE)
        assertNull("the ring ends", store.value.rings.sounding)
        assertEquals(TimerStatus.RUNNING, store.value.timers.single().status)
        assertEquals(clock.nowMillis + MINUTE, store.value.timers.single().endAt)

        clock.advance(MINUTE)
        engine.triggerFired(TriggerType.TIMER, id, clock.nowMillis)
        assertTrue(hosts.ringing!!.anyRinging)
        command(id, WearTimerAction.STOP)
        assertNull(store.value.rings.sounding)
        assertTrue("stopped like on the ring screen: the timer is done", store.value.timers.isEmpty())
        assertTrue("a watch timer never tells the phone it rings", WearPaths.MSG_WATCH_RINGING !in phone.paths)
    }

    // --- the phone's timers ------------------------------------------------------------------------

    @Test
    fun `the phone's timers are kept for On phone, newest item wins, removed with sync off`() = runTest {
        val idle = pasta.copy(id = 8, state = WearTimerState.IDLE, endAt = null)
        val ringing = pasta.copy(id = 9, state = WearTimerState.RINGING, createdAt = 5)
        sync.onItems(listOf(phoneTimersItem(pasta, idle, ringing)))
        assertEquals(listOf(pasta, idle, ringing), store.value.phoneTimers!!.timers)
        // Ringing first; idle ones (stopped or reset on the phone) are not shown on the watch.
        assertEquals(listOf(ringing, pasta), PhoneTimers.shown(store.value))
        sync.onItems(listOf(phoneTimersItem(pasta)))

        // An item read back after a newer one changes nothing.
        sync.onItems(listOf(phoneTimersItem(updatedAt = clock.nowMillis - 1)))
        assertEquals(listOf(pasta), store.value.phoneTimers!!.timers)

        sync.onItems(listOf(ItemChange(WearPaths.PHONE_TIMERS, null)))
        assertNull(store.value.phoneTimers)
        assertTrue(PhoneTimers.shown(store.value).isEmpty())
    }

    @Test
    fun `a phone timer that is up is shown with one alert, not rung, unless the phone relies on the watch`() = runTest {
        val ringing = pasta.copy(state = WearTimerState.RINGING, endAt = clock.nowMillis)
        sync.onItems(listOf(phoneTimersItem(ringing)))
        assertEquals(listOf(ringing), PhoneTimers.alerts(store.value))

        // The phone's RING_STARTED for it: shown under "On phone", the watch does not ring it.
        val started = Fixtures.ring(7L, ringing.endAt!!, ringId = "t7", kind = RingKind.TIMER).copy(watchMode = WatchRingMode.PHONE_AND_WATCH)
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), started))
        assertTrue(store.value.rings.active.isEmpty())
        assertTrue("no ringing confirmation: the phone rings", WearPaths.MSG_WATCH_RINGING !in phone.paths)

        // WATCH_ONLY: the phone stays silent, so the watch rings it — and no second alert.
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), started.copy(watchMode = WatchRingMode.WATCH_ONLY)))
        assertTrue(store.value.rings.anyRinging)
        assertTrue(WearPaths.MSG_WATCH_RINGING in phone.paths)
        assertTrue(PhoneTimers.alerts(store.value).isEmpty())
    }

    @Test
    fun `a phone timer the watch rang is not alerted again once it is stopped, here or on the phone`() = runTest {
        val ringing = pasta.copy(state = WearTimerState.RINGING, endAt = clock.nowMillis)
        val started = Fixtures.ring(7L, ringing.endAt!!, ringId = "t7", kind = RingKind.TIMER).copy(watchMode = WatchRingMode.WATCH_ONLY)
        sync.onItems(listOf(phoneTimersItem(ringing)))
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), started))
        assertTrue(PhoneTimers.alerts(store.value).isEmpty())

        // Stop on the watch: the phone's item still says "up" until its update arrives — no "Time's up" buzz.
        engine.dismiss(store.value.rings.sounding!!.seq)
        assertTrue(store.value.rings.active.isEmpty())
        assertTrue(PhoneTimers.alerts(store.value).isEmpty())

        // The same timer up again later (a new end) is a new ring: alerted as usual.
        sync.onItems(listOf(phoneTimersItem(ringing.copy(endAt = clock.nowMillis + 2 * MINUTE), updatedAt = clock.nowMillis + 1)))
        assertEquals(listOf(7L), PhoneTimers.alerts(store.value).map { it.id })
    }

    @Test
    fun `a phone timer the watch rang and the phone stopped is not alerted while its item catches up`() = runTest {
        val ringing = pasta.copy(state = WearTimerState.RINGING, endAt = clock.nowMillis)
        val started = Fixtures.ring(7L, ringing.endAt!!, ringId = "t7", kind = RingKind.TIMER).copy(watchMode = WatchRingMode.WATCH_ONLY)
        sync.onItems(listOf(phoneTimersItem(ringing)))
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), started))
        sync.onMessage(
            WearPaths.MSG_RING_STOPPED,
            WearCodec.encode(WearRingStopped.serializer(), WearRingStopped("t7", 7L, ringing.endAt!!, RingOutcome.DISMISSED)),
        )
        assertTrue(store.value.rings.active.isEmpty())
        assertTrue(PhoneTimers.alerts(store.value).isEmpty())
    }

    @Test
    fun `+1 min on a phone timer the watch rings goes to the phone, and the timer rings again when it is up`() = runTest {
        val end = clock.nowMillis
        val started = Fixtures.ring(7L, end, ringId = "t7", kind = RingKind.TIMER).copy(watchMode = WatchRingMode.WATCH_ONLY)
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), started))
        val ring = store.value.rings.sounding!!
        assertTrue("the ring screen and notification offer +1 min", RingRules.canSnooze(ring))

        engine.snooze(ring.seq)
        val (path, data) = phone.sent.last()
        assertEquals(WearPaths.MSG_WATCH_SNOOZE, path)
        assertEquals("t7", WearCodec.decode(WearRingAction.serializer(), data).ringId)
        assertEquals(clock.nowMillis + MINUTE, store.value.rings.bySeq(ring.seq)!!.snoozedUntil)

        // The phone runs the timer for a minute more: that ring is over ...
        sync.onMessage(WearPaths.MSG_RING_STOPPED, WearCodec.encode(WearRingStopped.serializer(), WearRingStopped("t7", 7L, end, RingOutcome.DISMISSED)))
        assertTrue(store.value.rings.active.isEmpty())
        // ... and when it is up again, the watch rings it once more.
        clock.advance(MINUTE)
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), started.copy(ringId = "t7b", occurrenceAt = clock.nowMillis, startedAt = clock.nowMillis)))
        assertEquals("t7b", store.value.rings.sounding!!.ringId)
        assertEquals(1, store.value.rings.active.size)
    }

    @Test
    fun `a phone timer up again replaces what is left of its earlier ring`() = runTest {
        val end = clock.nowMillis
        val started = Fixtures.ring(7L, end, ringId = "t7", kind = RingKind.TIMER).copy(watchMode = WatchRingMode.WATCH_ONLY)
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), started))
        engine.snooze(store.value.rings.sounding!!.seq)

        // The phone's RING_STOPPED for it never arrived; a minute later the timer is up again.
        clock.advance(MINUTE)
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), started.copy(ringId = "t7b", occurrenceAt = clock.nowMillis, startedAt = clock.nowMillis)))
        assertEquals("one timer, one ring", listOf("t7b"), store.value.rings.active.map { it.ringId })
    }

    @Test
    fun `an older phone's timer rings on the watch as before`() = runTest {
        val legacy = Fixtures.ring(7L, clock.nowMillis, ringId = "t7", kind = RingKind.TIMER)
        assertNull(legacy.watchMode)
        sync.onMessage(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), legacy))
        assertTrue(store.value.rings.anyRinging)
    }

    @Test
    fun `no alert while the phone is out of reach`() = runTest {
        sync.onItems(listOf(phoneTimersItem(pasta.copy(state = WearTimerState.RINGING))))
        engine.recordPhone(reachable = false, name = null)
        assertFalse(store.value.phoneConnected)
        assertTrue(PhoneTimers.alerts(store.value).isEmpty())
        assertFalse(PhoneTimers.live(store.value, pasta, clock.nowMillis))
        engine.recordPhone(reachable = true, name = null)
        assertEquals(1, PhoneTimers.alerts(store.value).size)
        assertTrue(PhoneTimers.live(store.value, pasta, clock.nowMillis))
        assertFalse("long past its end without news", PhoneTimers.live(store.value, pasta, pasta.endAt!! + WearTimer.STALE_AFTER_END_MILLIS + 1))
    }

    @Test
    fun `phone timer buttons are requests to the phone`() = runTest {
        assertTrue(commands.phoneTimer(7, WearTimerAction.STOP))
        val (path, data) = phone.sent.single()
        assertEquals(WearPaths.MSG_TIMER_COMMAND, path)
        assertEquals(WearTimerCommand(7, WearTimerAction.STOP, clock.nowMillis), WearCodec.decode(WearTimerCommand.serializer(), data))
        phone.reachable = false
        assertFalse(commands.phoneTimer(7, WearTimerAction.ADD_MINUTE))
        assertFalse(store.value.phoneConnected)
    }

    // --- the shared stopwatch: last writer wins ------------------------------------------------------

    @Test
    fun `the phone's newer stopwatch is taken over, an older one is not, ties go to the phone`() = runTest {
        engine.stopwatchStart()
        val mine = store.value.stopwatch
        val start = clock.nowMillis

        // Older than the watch's start: ignored.
        sync.onItems(listOf(phoneStopwatchItem(WearStopwatchPayload(accumulatedMillis = 1_000L, updatedAt = start - 1))))
        assertEquals(mine, store.value.stopwatch)

        // A lap on the phone later: taken over, counting on from the same start.
        clock.advance(5_000L)
        val lapped = WearStopwatchPayload(running = true, runningSince = start, laps = listOf(4_000L), updatedAt = clock.nowMillis)
        sync.onItems(listOf(phoneStopwatchItem(lapped)))
        assertEquals(listOf(4_000L), store.value.stopwatch.laps)
        assertEquals(5_000L, StopwatchLogic.elapsed(store.value.stopwatch, clock.stopwatchNow()))
        // What the watch publishes now is the phone's stopwatch: the phone keeps it (no ping-pong).
        assertFalse(StopwatchSync.shouldAdopt(local = lapped, remote = publishedStopwatch(), remoteIsPhone = false))
        assertEquals(lapped, publishedStopwatch())

        // The same moment on both: the phone's wins.
        val tie = lapped.copy(laps = listOf(4_500L))
        sync.onItems(listOf(phoneStopwatchItem(tie)))
        assertEquals(listOf(4_500L), store.value.stopwatch.laps)

        // Reset on the phone.
        clock.advance(1_000L)
        sync.onItems(listOf(phoneStopwatchItem(WearStopwatchPayload(updatedAt = clock.nowMillis))))
        assertTrue(store.value.stopwatch.isReset)
    }

    @Test
    fun `starting on the watch wins over an older phone stopwatch`() = runTest {
        sync.onItems(listOf(phoneStopwatchItem(WearStopwatchPayload(accumulatedMillis = 9_000L, updatedAt = clock.nowMillis))))
        assertEquals(9_000L, store.value.stopwatch.accumulatedMillis)
        clock.advance(2_000L)
        engine.stopwatchReset()
        engine.stopwatchStart()
        assertTrue(store.value.stopwatch.running)
        assertEquals(0L, store.value.stopwatch.accumulatedMillis)
        assertEquals(WearStopwatchPayload(running = true, runningSince = clock.nowMillis, updatedAt = clock.nowMillis), publishedStopwatch())
    }

    // --- catching up ---------------------------------------------------------------------------------

    @Test
    fun `catching up reads the phone's timers and stopwatch`() = runTest {
        phone.items = listOf(
            SyncedItem(WearPaths.PHONE_TIMERS, WearCodec.encode(WearTimersPayload.serializer(), WearTimersPayload(listOf(pasta), clock.nowMillis))),
            SyncedItem(WearPaths.PHONE_STOPWATCH, WearCodec.encode(WearStopwatchPayload.serializer(), WearStopwatchPayload(running = true, runningSince = clock.nowMillis, updatedAt = clock.nowMillis))),
        )
        sync.catchUp()
        assertEquals(listOf(pasta), store.value.phoneTimers!!.timers)
        assertTrue(store.value.stopwatch.running)
    }
}
