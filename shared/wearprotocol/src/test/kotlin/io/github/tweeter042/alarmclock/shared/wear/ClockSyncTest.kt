package io.github.tweeter042.alarmclock.shared.wear

import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import kotlinx.serialization.KSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Timer and stopwatch sync: codec, compatibility and the stopwatch's last-writer-wins rule. */
class ClockSyncTest {

    private val t0 = 1_795_000_000_000L
    private val minute = 60_000L

    private fun <T> roundTrip(value: T, serializer: KSerializer<T>): T = WearCodec.decode(serializer, WearCodec.encode(serializer, value))

    private fun <T> decode(serializer: KSerializer<T>, json: String): T = WearCodec.decode(serializer, json.trimIndent().encodeToByteArray())

    private val pasta = WearTimer(
        id = 7, label = "Pasta", durationMillis = 10 * minute, state = WearTimerState.RUNNING,
        endAt = t0 + 6 * minute, remainingMillis = 10 * minute, createdAt = t0 - 4 * minute, updatedAt = t0 - 4 * minute,
    )
    private val laundry = WearTimer(id = 8, durationMillis = 45 * minute, state = WearTimerState.PAUSED, remainingMillis = 31 * minute, createdAt = t0 - minute)

    // --- codec ---------------------------------------------------------------------------------------

    @Test fun timersCommandsAndTheStopwatchSurviveARoundTrip() {
        val timers = WearTimersPayload(listOf(pasta, laundry, pasta.copy(id = 9, label = "ไข่ต้ม", state = WearTimerState.RINGING)), updatedAt = t0)
        assertEquals(timers, roundTrip(timers, WearTimersPayload.serializer()))

        WearTimerAction.entries.forEach { action ->
            val command = WearTimerCommand(timerId = 7, action = action, sentAt = t0)
            assertEquals(command, roundTrip(command, WearTimerCommand.serializer()))
        }

        val stopwatch = WearStopwatchPayload(running = true, runningSince = t0 - 83_000, accumulatedMillis = 41_230, laps = listOf(21_400, 44_870), updatedAt = t0)
        assertEquals(stopwatch, roundTrip(stopwatch, WearStopwatchPayload.serializer()))
    }

    @Test fun sparseAndNewerItemsStillDecode() {
        // Only the id: everything else has a default.
        assertEquals(WearTimer(id = 3), decode(WearTimer.serializer(), """{"id":3}"""))
        assertEquals(WearTimersPayload(), decode(WearTimersPayload.serializer(), "{}"))
        assertEquals(WearStopwatchPayload(), decode(WearStopwatchPayload.serializer(), "{}"))
        // A newer build's fields are ignored; an unknown state falls back to IDLE instead of losing the item.
        val newer = decode(
            WearTimersPayload.serializer(),
            """{"timers":[{"id":1,"durationMillis":60000,"state":"COUNTING_UP","colour":"red"},{"id":2,"durationMillis":5000,"state":"RINGING","endAt":5}],"updatedAt":9,"owner":"watch"}""",
        )
        assertEquals(listOf(WearTimerState.IDLE, WearTimerState.RINGING), newer.timers.map { it.state })
        assertEquals(60_000L, newer.timers.first().remainingMillis)
    }

    @Test fun anUnknownCommandIsRefusedNotGuessed() {
        val result = runCatching { decode(WearTimerCommand.serializer(), """{"timerId":7,"action":"SELF_DESTRUCT"}""") }
        assertTrue("a command the owner does not know must not run as something else", result.isFailure)
    }

    // --- timers --------------------------------------------------------------------------------------

    @Test fun aRemoteTimerCountsDownFromItsEnd() {
        assertEquals(6 * minute, pasta.remainingAt(t0))
        assertEquals(0L, pasta.remainingAt(t0 + 7 * minute))
        assertEquals(31 * minute, laundry.remainingAt(t0 + 99 * minute))
        assertEquals(0L, pasta.copy(state = WearTimerState.RINGING).remainingAt(t0))
        assertEquals(10 * minute, pasta.copy(state = WearTimerState.IDLE, endAt = null).remainingAt(t0))
    }

    @Test fun aRunningTimerLongPastItsEndIsStale() {
        val end = pasta.endAt!!
        assertFalse("still running", pasta.isStaleAt(end - 1))
        assertFalse("the owner may be about to say it rings", pasta.isStaleAt(end + WearTimer.STALE_AFTER_END_MILLIS))
        assertTrue(pasta.isStaleAt(end + WearTimer.STALE_AFTER_END_MILLIS + 1))
        assertFalse("ringing is what the owner said", pasta.copy(state = WearTimerState.RINGING).isStaleAt(end + 10 * minute))
        assertFalse(laundry.isStaleAt(t0 + 99 * minute))
    }

    @Test fun publishingKeepsTheTimeOfUnchangedTimers() {
        val first = WearTimersPayload.stamped(listOf(pasta, laundry), previous = null, now = t0)
        assertEquals(listOf(t0, t0), first.timers.map { it.updatedAt })
        assertEquals(t0, first.updatedAt)

        val paused = pasta.copy(state = WearTimerState.PAUSED, endAt = null, remainingMillis = 5 * minute)
        val second = WearTimersPayload.stamped(listOf(paused, laundry), previous = first, now = t0 + minute)
        assertEquals("changed now, unchanged kept", listOf(t0 + minute, t0), second.timers.map { it.updatedAt })
        assertTrue(WearTimersPayload.stamped(emptyList(), second, t0 + 2 * minute).timers.isEmpty())
    }

    // --- phone timer rings on the watch --------------------------------------------------------------

    private fun ring(kind: RingKind, mode: WatchRingMode?) = WearRingPayload(
        ringId = "r", alarmId = 7, occurrenceAt = t0, kind = kind, label = "", startedAt = t0, snoozeAllowed = false,
        snoozeMinutes = 1, missions = emptyList<MissionType>(), vibration = VibrationPattern.BASIC, watchSound = false, watchMode = mode,
    )

    @Test fun aPhoneTimerRingsOnTheWatchOnlyWhenThePhoneReliesOnIt() {
        assertTrue("older phones publish no timers: ring as before", ring(RingKind.TIMER, null).ringsOnWatch())
        assertTrue("the phone stays silent for WATCH_ONLY", ring(RingKind.TIMER, WatchRingMode.WATCH_ONLY).ringsOnWatch())
        assertFalse("shown under On phone instead", ring(RingKind.TIMER, WatchRingMode.PHONE_AND_WATCH).ringsOnWatch())
        assertFalse(ring(RingKind.TIMER, WatchRingMode.PHONE_ONLY).ringsOnWatch())
        RingKind.entries.filter { it != RingKind.TIMER }.forEach { kind ->
            WatchRingMode.entries.forEach { mode -> assertTrue("$kind $mode", ring(kind, mode).ringsOnWatch()) }
        }
    }

    @Test fun aRingFromAnOlderPhoneHasNoWatchMode() {
        val legacy = """
            {"ringId":"r1","alarmId":7,"occurrenceAt":1795000000000,"kind":"TIMER","label":"","startedAt":1795000000000,
            "snoozeAllowed":false,"snoozeMinutes":1,"missions":[],"vibration":"BASIC","watchSound":false}
        """
        val payload = decode(WearRingPayload.serializer(), legacy)
        assertNull(payload.watchMode)
        assertTrue(payload.ringsOnWatch())
        assertEquals(WatchRingMode.PHONE_AND_WATCH, roundTrip(payload.copy(watchMode = WatchRingMode.PHONE_AND_WATCH), WearRingPayload.serializer()).watchMode)
    }

    // --- stopwatch: last writer wins -----------------------------------------------------------------

    private val reset = WearStopwatchPayload()
    private val started = WearStopwatchPayload(running = true, runningSince = t0, updatedAt = t0)
    private val lapped = started.copy(laps = listOf(20_000), updatedAt = t0 + 20_000)

    @Test fun theNewerStopwatchWinsOnBothDevices() {
        // Start on the watch: the phone (reset, never changed) takes it over.
        assertTrue(StopwatchSync.shouldAdopt(local = reset, remote = started, remoteIsPhone = false))
        // A lap on the phone: the watch takes it over …
        assertTrue(StopwatchSync.shouldAdopt(local = started, remote = lapped, remoteIsPhone = true))
        // … and the watch's older copy never overwrites it on the phone.
        assertFalse(StopwatchSync.shouldAdopt(local = lapped, remote = started, remoteIsPhone = false))
        assertFalse(StopwatchSync.shouldAdopt(local = lapped, remote = started, remoteIsPhone = true))
    }

    @Test fun aTieGoesToThePhoneAndEqualCopiesAreLeftAlone() {
        val phone = started.copy(laps = listOf(1_000))
        val watch = started.copy(laps = listOf(2_000))
        assertTrue("the watch gives way", StopwatchSync.shouldAdopt(local = watch, remote = phone, remoteIsPhone = true))
        assertFalse("the phone keeps its own", StopwatchSync.shouldAdopt(local = phone, remote = watch, remoteIsPhone = false))
        // Taken over: the echo of the same stopwatch changes nothing on either side.
        assertFalse(StopwatchSync.shouldAdopt(local = phone, remote = phone.copy(), remoteIsPhone = true))
        assertFalse(StopwatchSync.shouldAdopt(local = phone, remote = phone.copy(), remoteIsPhone = false))
        assertFalse("two untouched stopwatches", StopwatchSync.shouldAdopt(reset, WearStopwatchPayload(), remoteIsPhone = true))
    }

    @Test fun afterAnUpdateTheStopwatchInUseWinsOnBothDevices() {
        // Both copies were stored before change times existed (0): one is running, one at zero.
        val inUse = WearStopwatchPayload(running = true, runningSince = t0, accumulatedMillis = 5_000)
        val untouched = WearStopwatchPayload()
        assertTrue(untouched.isReset)
        assertFalse(inUse.isReset)
        // Running on the watch, untouched on the phone: the watch keeps it, the phone takes it over.
        assertFalse(StopwatchSync.shouldAdopt(local = inUse, remote = untouched, remoteIsPhone = true))
        assertTrue(StopwatchSync.shouldAdopt(local = untouched, remote = inUse, remoteIsPhone = false))
        // Running on the phone, untouched on the watch: the same, the other way round.
        assertTrue(StopwatchSync.shouldAdopt(local = untouched, remote = inUse, remoteIsPhone = true))
        assertFalse(StopwatchSync.shouldAdopt(local = inUse, remote = untouched, remoteIsPhone = false))
        // Both in use: the phone's wins as for any tie.
        val other = inUse.copy(laps = listOf(1_000))
        assertTrue(StopwatchSync.shouldAdopt(local = inUse, remote = other, remoteIsPhone = true))
        assertFalse(StopwatchSync.shouldAdopt(local = other, remote = inUse, remoteIsPhone = false))
    }

    @Test fun elapsedTimeCountsTheRunningSegment() {
        val paused = WearStopwatchPayload(running = false, accumulatedMillis = 41_230, laps = listOf(21_400))
        assertEquals(41_230L, paused.elapsedAt(t0))
        val running = paused.copy(running = true, runningSince = t0 - 83_000)
        assertEquals(124_230L, running.elapsedAt(t0))
        assertEquals("a clock behind the start never counts backwards", 41_230L, running.elapsedAt(t0 - 100_000))
    }

    @Test fun clockPathsAreUniqueAndCoveredByTheListenerFilters() {
        val items = listOf(WearPaths.ALARMS, WearPaths.APPEARANCE, WearPaths.PHONE_TIMERS, WearPaths.PHONE_STOPWATCH, WearPaths.WATCH_TIMERS, WearPaths.WATCH_STOPWATCH)
        assertEquals(items.size, items.toSet().size)
        // Both listener services filter on the /alarmclock prefix; no item path may look like a message.
        (items + WearPaths.MSG_TIMER_COMMAND).forEach { assertTrue(it, it.startsWith("/alarmclock/")) }
        items.forEach { assertFalse(it, it.startsWith("/alarmclock/msg/")) }
    }
}
