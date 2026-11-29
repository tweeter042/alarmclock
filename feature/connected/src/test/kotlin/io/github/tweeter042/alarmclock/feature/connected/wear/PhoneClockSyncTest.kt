package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.repository.StopwatchRepository
import io.github.tweeter042.alarmclock.core.model.repository.TimerRepository
import io.github.tweeter042.alarmclock.core.model.service.PhoneClockControl
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.core.model.service.WatchTimers
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.WatchSettings
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearStopwatchPayload
import io.github.tweeter042.alarmclock.shared.wear.WearTimer
import io.github.tweeter042.alarmclock.shared.wear.WearTimerAction
import io.github.tweeter042.alarmclock.shared.wear.WearTimerCommand
import io.github.tweeter042.alarmclock.shared.wear.WearTimerState
import io.github.tweeter042.alarmclock.shared.wear.WearTimersPayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** The phone side of the timer and stopwatch sync against a fake Data Layer and a fake clock feature. */
class PhoneClockSyncTest {

    private var now = 1_800_000_000_000L
    private val minute = 60_000L
    private val watch = WearNode("watch-1", "Galaxy Watch5", nearby = true)

    private class FakeLayer : WearDataLayer {
        val data = LinkedHashMap<String, ByteArray>()
        val puts = CopyOnWriteArrayList<String>()
        val deletes = CopyOnWriteArrayList<String>()
        val messages = CopyOnWriteArrayList<Triple<String, String, ByteArray>>()
        var items: Map<String, List<WearDataItem>> = emptyMap()
        var reachable: Set<String> = setOf("watch-1")
        override suspend fun watchNodes(): List<WearNode> = reachable.map { WearNode(it, it, nearby = true) }
        override suspend fun connectedNodes(): List<WearNode> = watchNodes()
        override suspend fun putData(path: String, data: ByteArray) {
            puts += path
            this.data[path] = data
        }
        override suspend fun deleteData(path: String) {
            deletes += path
            data.remove(path)
        }
        override suspend fun sendMessage(nodeId: String, path: String, data: ByteArray) {
            check(nodeId in reachable) { "not reachable" }
            messages += Triple(nodeId, path, data)
        }
        override fun watchChanges(): Flow<Unit> = emptyFlow()
        override suspend fun dataItems(path: String): List<WearDataItem> = items[path].orEmpty()
    }

    private class Timers(initial: List<TimerModel> = emptyList()) : TimerRepository {
        val state = MutableStateFlow(initial)
        override fun observeTimers(): Flow<List<TimerModel>> = state
        override suspend fun getTimer(id: Long): TimerModel? = state.value.firstOrNull { it.id == id }
        override suspend fun upsert(timer: TimerModel): Long {
            state.update { list -> list.filter { it.id != timer.id } + timer }
            return timer.id
        }
        override suspend fun delete(id: Long) = state.update { list -> list.filter { it.id != id } }
        override fun observePresets(): Flow<List<TimerPreset>> = MutableStateFlow(emptyList())
        override suspend fun upsertPreset(preset: TimerPreset): Long = 0L
        override suspend fun deletePreset(id: Long) = Unit
    }

    private class Stopwatch(initial: StopwatchState = StopwatchState()) : StopwatchRepository {
        val flow = MutableStateFlow(initial)
        override val state: Flow<StopwatchState> get() = flow
        override suspend fun current(): StopwatchState = flow.value
        override suspend fun update(transform: (StopwatchState) -> StopwatchState) = flow.update(transform)
    }

    /** feature:clock as feature:connected sees it: records the watch's requests, takes over stopwatches. */
    private class Control(private val stopwatch: Stopwatch) : PhoneClockControl {
        val requests = CopyOnWriteArrayList<Pair<Long, RemoteTimerAction>>()
        val adopted = CopyOnWriteArrayList<StopwatchState>()
        override suspend fun applyTimerAction(timerId: Long, action: RemoteTimerAction): Boolean {
            requests += timerId to action
            return true
        }
        override suspend fun adoptStopwatch(state: StopwatchState): Boolean {
            adopted += state
            stopwatch.flow.value = state
            return true
        }
    }

    private val settings = FakeSettingsRepository(AppSettings())
    private val layer = FakeLayer()
    private val timers = Timers()
    private val stopwatch = Stopwatch()
    private val control = Control(stopwatch)
    private val nodes = MutableStateFlow(listOf(watch))

    private fun TestScope.sync(): PhoneClockSync = PhoneClockSync(
        dataLayer = layer,
        settings = settings,
        timers = timers,
        stopwatch = stopwatch,
        control = { control },
        watchNodes = { nodes },
        refreshNodes = { nodes.value },
        scope = backgroundScope,
        clock = { now },
    )

    /**
     * Lets the sync's background work run (it publishes after its debounce). advanceUntilIdle()
     * would stop before it: only background coroutines are left.
     */
    private fun TestScope.settle() {
        advanceTimeBy(PhoneClockSync.PUBLISH_DEBOUNCE_MILLIS * 2)
        runCurrent()
    }

    private fun syncOn(on: Boolean) = settings.state.update { it.copy(watch = WatchSettings(syncEnabled = on)) }

    private fun publishedTimers() = WearCodec.decode(WearTimersPayload.serializer(), layer.data.getValue(WearPaths.PHONE_TIMERS))

    private fun publishedStopwatch() = WearCodec.decode(WearStopwatchPayload.serializer(), layer.data.getValue(WearPaths.PHONE_STOPWATCH))

    private fun item(path: String, data: ByteArray?, node: String = "watch-1") = WearDataItem(path, node, data)

    private fun watchTimersItem(vararg timers: WearTimer, updatedAt: Long = now, node: String = "watch-1") =
        item(WearPaths.WATCH_TIMERS, WearCodec.encode(WearTimersPayload.serializer(), WearTimersPayload(timers.toList(), updatedAt)), node)

    private fun watchStopwatchItem(payload: WearStopwatchPayload) = item(WearPaths.WATCH_STOPWATCH, WearCodec.encode(WearStopwatchPayload.serializer(), payload))

    private val pasta = TimerModel(id = 5, label = "Pasta", durationMs = 10 * minute, state = TimerState.RUNNING, endAt = now + 6 * minute, remainingMs = 10 * minute, createdAt = 1)
    private val tea = WearTimer(id = 1, durationMillis = 3 * minute, state = WearTimerState.RUNNING, endAt = now + 2 * minute, remainingMillis = 3 * minute, createdAt = 2)
    private val eggs = WearTimer(id = 2, durationMillis = 7 * minute, state = WearTimerState.RINGING, endAt = now - 10_000, remainingMillis = 0, createdAt = 1)

    // --- publishing the phone's clocks -----------------------------------------------------------

    @Test
    fun `the phone's timers and stopwatch are published after every change, once`() = runTest {
        sync().start()
        timers.state.value = listOf(pasta)
        stopwatch.flow.value = StopwatchState(running = true, startedAt = now, updatedAt = now)
        settle()
        val first = publishedTimers().timers.single()
        assertEquals(WearTimer(5, "Pasta", 10 * minute, WearTimerState.RUNNING, now + 6 * minute, 10 * minute, createdAt = 1, updatedAt = now), first)
        assertEquals(WearStopwatchPayload(running = true, runningSince = now, updatedAt = now), publishedStopwatch())
        val puts = layer.puts.size

        // The same timers again (another emission of the repository): nothing to push.
        timers.state.value = listOf(pasta.copy())
        settle()
        assertEquals(puts, layer.puts.size)

        // The engine rings it: the watch must see it ringing.
        now += 6 * minute
        timers.state.value = listOf(pasta.copy(state = TimerState.RINGING, remainingMs = 0))
        settle()
        val ringing = publishedTimers().timers.single()
        assertEquals(WearTimerState.RINGING, ringing.state)
        assertEquals("the end that rang", pasta.endAt, ringing.endAt)
        assertEquals(now, ringing.updatedAt)

        // A lap on the phone.
        stopwatch.flow.value = stopwatch.flow.value.copy(laps = listOf(5_000), updatedAt = now)
        settle()
        assertEquals(listOf(5_000L), publishedStopwatch().laps)
        assertEquals(now, publishedStopwatch().updatedAt)
    }

    @Test
    fun `a watch coming into reach gets the phone's clocks again`() = runTest {
        nodes.value = emptyList()
        sync().start()
        timers.state.value = listOf(pasta)
        settle()
        val puts = layer.puts.count { it == WearPaths.PHONE_TIMERS }
        nodes.value = listOf(watch)
        settle()
        assertEquals(puts + 1, layer.puts.count { it == WearPaths.PHONE_TIMERS })
        assertTrue(WearPaths.PHONE_STOPWATCH in layer.puts)
    }

    // --- watch sync off --------------------------------------------------------------------------

    @Test
    fun `watch sync off removes the phone's clocks and ignores the watch`() = runTest {
        val sync = sync()
        sync.start()
        timers.state.value = listOf(pasta)
        settle()
        sync.onItems(listOf(watchTimersItem(tea)))
        assertEquals(1, sync.watchTimers().first().timers.size)

        syncOn(false)
        settle()
        assertTrue(WearPaths.PHONE_TIMERS in layer.deletes)
        assertTrue(WearPaths.PHONE_STOPWATCH in layer.deletes)
        assertNull(layer.data[WearPaths.PHONE_TIMERS])
        val puts = layer.puts.size
        timers.state.value = listOf(pasta.copy(state = TimerState.PAUSED, endAt = null))
        settle()
        assertEquals("nothing is published while off", puts, layer.puts.size)

        assertEquals(WatchTimers(), sync.watchTimers().first())
        assertFalse(sync.sendTimerAction(1, RemoteTimerAction.PAUSE))
        assertTrue(layer.messages.isEmpty())
        assertFalse(sync.applyWatchRequest(5, RemoteTimerAction.PAUSE))
        sync.onItems(listOf(watchStopwatchItem(WearStopwatchPayload(running = true, runningSince = now, updatedAt = now + 1))))
        assertTrue(control.requests.isEmpty())
        assertTrue(control.adopted.isEmpty())

        // Back on: published again and the watch's items are read back.
        layer.items = mapOf(WearPaths.WATCH_TIMERS to listOf(watchTimersItem(tea, eggs)))
        syncOn(true)
        settle()
        assertEquals(WearTimerState.PAUSED, publishedTimers().timers.single().state)
        assertEquals(2, sync.watchTimers().first().timers.size)
    }

    // --- the watch's timers on the phone -----------------------------------------------------------

    @Test
    fun `the watch's timers show on the phone, connected while that watch is in reach`() = runTest {
        val sync = sync()
        sync.onItems(listOf(watchTimersItem(tea, eggs)))
        val shown = sync.watchTimers().first()
        assertTrue(shown.connected)
        assertEquals(listOf(1L, 2L), shown.timers.map { it.id })
        assertEquals(TimerModel(id = 1, durationMs = 3 * minute, state = TimerState.RUNNING, endAt = now + 2 * minute, remainingMs = 3 * minute, createdAt = 2), shown.timers.first())
        assertEquals(TimerState.RINGING, shown.timers.last().state)

        nodes.value = emptyList()
        assertFalse("out of reach: not counted down", sync.watchTimers().first().connected)

        // Another watch's older item does not replace it; the watch deleting its item clears it.
        sync.onItems(listOf(watchTimersItem(updatedAt = now - minute, node = "watch-2")))
        assertEquals(2, sync.watchTimers().first().timers.size)
        sync.onItems(listOf(item(WearPaths.WATCH_TIMERS, null)))
        assertEquals(WatchTimers(), sync.watchTimers().first())
    }

    @Test
    fun `the timer screen's requests go to the watch that owns the timers`() = runTest {
        val sync = sync()
        assertFalse("no watch timers yet", sync.sendTimerAction(1, RemoteTimerAction.PAUSE))
        sync.onItems(listOf(watchTimersItem(tea, eggs)))
        assertTrue(sync.sendTimerAction(2, RemoteTimerAction.STOP))
        val (node, path, data) = layer.messages.single()
        assertEquals("watch-1", node)
        assertEquals(WearPaths.MSG_TIMER_COMMAND, path)
        assertEquals(WearTimerCommand(2, WearTimerAction.STOP, now), WearCodec.decode(WearTimerCommand.serializer(), data))

        layer.reachable = emptySet()
        assertFalse("the watch is away: the screen says so", sync.sendTimerAction(1, RemoteTimerAction.ADD_MINUTE))
    }

    // --- from the watch ----------------------------------------------------------------------------

    @Test
    fun `the watch's requests for phone timers go to the clock feature`() = runTest {
        val sync = sync()
        assertTrue(sync.applyWatchRequest(5, RemoteTimerAction.ADD_MINUTE))
        assertTrue(sync.applyWatchRequest(5, RemoteTimerAction.STOP))
        assertEquals(listOf(5L to RemoteTimerAction.ADD_MINUTE, 5L to RemoteTimerAction.STOP), control.requests.toList())
    }

    @Test
    fun `the watch's stopwatch is taken over only when it is newer`() = runTest {
        val sync = sync()
        stopwatch.flow.value = StopwatchState(running = true, startedAt = now - 9_000, laps = listOf(3_000), updatedAt = now - 5_000)

        // Older than the phone's last change.
        sync.onItems(listOf(watchStopwatchItem(WearStopwatchPayload(running = false, accumulatedMillis = 1_000, updatedAt = now - 6_000))))
        // A tie with a different stopwatch: the phone's wins.
        sync.onItems(listOf(watchStopwatchItem(WearStopwatchPayload(running = false, accumulatedMillis = 2_000, updatedAt = now - 5_000))))
        assertTrue(control.adopted.isEmpty())

        // Paused on the watch later: taken over, exactly as the watch has it.
        sync.onItems(listOf(watchStopwatchItem(WearStopwatchPayload(running = false, accumulatedMillis = 9_000, laps = listOf(3_000), updatedAt = now))))
        assertEquals(listOf(StopwatchState(running = false, startedAt = null, accumulatedMs = 9_000, laps = listOf(3_000), updatedAt = now)), control.adopted.toList())

        // Started on the watch: running since the watch's start.
        sync.onItems(listOf(watchStopwatchItem(WearStopwatchPayload(running = true, runningSince = now + 1_000, accumulatedMillis = 9_000, laps = listOf(3_000), updatedAt = now + 1_000))))
        assertEquals(StopwatchState(running = true, startedAt = now + 1_000, accumulatedMs = 9_000, laps = listOf(3_000), updatedAt = now + 1_000), control.adopted.last())
        // Its echo (the phone republishing what it took over) changes nothing.
        sync.onItems(listOf(watchStopwatchItem(ClockPayloads.stopwatch(stopwatch.flow.value))))
        assertEquals(2, control.adopted.size)
    }

    @Test
    fun `at start the phone reads what the watch published while it was away`() = runTest {
        layer.items = mapOf(
            WearPaths.WATCH_TIMERS to listOf(watchTimersItem(tea)),
            WearPaths.WATCH_STOPWATCH to listOf(watchStopwatchItem(WearStopwatchPayload(running = true, runningSince = now, updatedAt = now))),
        )
        val sync = sync()
        sync.start()
        settle()
        assertEquals(listOf(1L), sync.watchTimers().first().timers.map { it.id })
        assertEquals(now, control.adopted.single().startedAt)
    }

    @Test
    fun `malformed items from the watch are ignored`() = runTest {
        val sync = sync()
        sync.onItems(listOf(item(WearPaths.WATCH_TIMERS, "not json".encodeToByteArray()), item(WearPaths.WATCH_STOPWATCH, byteArrayOf(1, 2))))
        assertEquals(WatchTimers(), sync.watchTimers().first())
        assertTrue(control.adopted.isEmpty())
    }

    // --- mapping ---------------------------------------------------------------------------------

    @Test
    fun `phone clocks map to the protocol and back`() {
        TimerState.entries.forEach { state ->
            val timer = pasta.copy(state = state)
            val wear = ClockPayloads.timer(timer)
            assertEquals(state.name, wear.state.name)
            assertEquals(timer.copy(sound = TimerModel(durationMs = 1).sound, vibrate = true), ClockPayloads.watchTimer(wear))
        }
        RemoteTimerAction.entries.forEach { assertEquals(it, ClockPayloads.action(ClockPayloads.wearAction(it))) }
        val running = StopwatchState(running = true, startedAt = now, accumulatedMs = 4_000, laps = listOf(1_000, 3_000), updatedAt = now + 1)
        assertEquals(running, ClockPayloads.stopwatchState(ClockPayloads.stopwatch(running)))
        val paused = StopwatchState(running = false, startedAt = null, accumulatedMs = 4_000, updatedAt = now)
        assertEquals(paused, ClockPayloads.stopwatchState(ClockPayloads.stopwatch(paused)))
        assertEquals("the phone's oldest timer first", listOf(2L, 5L), ClockPayloads.timers(listOf(pasta, pasta.copy(id = 2, createdAt = 0)), null, now).timers.map { it.id })
    }
}
