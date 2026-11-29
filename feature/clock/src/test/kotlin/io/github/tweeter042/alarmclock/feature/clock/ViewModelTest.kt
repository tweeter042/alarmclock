package io.github.tweeter042.alarmclock.feature.clock

import app.cash.turbine.test
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.entity.WorldClock
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchController
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchViewModel
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeStopwatchRepository
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeTimerRepository
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeWorldClockRepository
import io.github.tweeter042.alarmclock.feature.clock.testing.MainDispatcherRule
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerController
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerEvent
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerViewModel
import io.github.tweeter042.alarmclock.feature.clock.worldclock.CityCatalog
import io.github.tweeter042.alarmclock.feature.clock.worldclock.CityChoice
import io.github.tweeter042.alarmclock.feature.clock.worldclock.WorldClockEvent
import io.github.tweeter042.alarmclock.feature.clock.worldclock.WorldClockOrder
import io.github.tweeter042.alarmclock.feature.clock.worldclock.WorldClockViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private var now = 50_000_000L

    // --- Timers ---------------------------------------------------------------------------

    private val timers = FakeTimerRepository(presets = listOf(TimerPreset(id = 1, label = "Tea", durationMs = 180_000)))
    private val engine = FakeAlarmEngine()
    // Created in the test (after MainDispatcherRule set Dispatchers.Main for viewModelScope).
    private val timerVm by lazy { TimerViewModel(timers, TimerController(timers, engine) { now }) }

    @Test
    fun timerScreenStartsPresetsAndKeepsTheEngineInSync() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { timerVm.state.collect {} }
        timerVm.startPreset(timers.presetsState.value.single())
        advanceUntilIdle()
        val timer = timerVm.state.value.timers.single()
        assertEquals("Tea", timer.label)
        assertEquals(TimerState.RUNNING, timer.state)
        assertEquals(1, timerVm.state.value.runningCount)
        assertEquals(FakeAlarmEngine.Call.Schedule(timer.id, now + 180_000), engine.calls.single())

        timerVm.toggle(timer.id)
        advanceUntilIdle()
        assertEquals(TimerState.PAUSED, timerVm.state.value.timers.single().state)
        assertEquals(0, timerVm.state.value.runningCount)
    }

    @Test
    fun deletingATimerOffersUndo() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { timerVm.state.collect {} }
        timerVm.startNew(60_000)
        advanceUntilIdle()
        val id = timerVm.state.value.timers.single().id
        timerVm.eventFlow.test {
            timerVm.delete(id)
            val deleted = awaitItem() as TimerEvent.Deleted
            advanceUntilIdle()
            assertTrue(timerVm.state.value.timers.isEmpty())
            timerVm.restore(deleted.timer)
            advanceUntilIdle()
            assertEquals(id, timerVm.state.value.timers.single().id)
        }
    }

    @Test
    fun ringingTimersAreListedFirst() {
        val a = io.github.tweeter042.alarmclock.core.model.entity.TimerModel(id = 1, durationMs = 1_000, createdAt = 1)
        val b = a.copy(id = 2, createdAt = 2, state = TimerState.RINGING)
        val c = a.copy(id = 3, createdAt = 3)
        assertEquals(listOf(2L, 1L, 3L), io.github.tweeter042.alarmclock.feature.clock.timer.ringingFirst(listOf(a, b, c)).map { it.id })
    }

    @Test
    fun failuresAreReported() = runTest {
        timers.failUpserts = true
        timerVm.eventFlow.test {
            timerVm.startNew(60_000)
            assertEquals(TimerEvent.Failed, awaitItem())
        }
    }

    @Test
    fun presetsCanBeSavedDeletedAndRestored() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { timerVm.state.collect {} }
        timerVm.savePreset(TimerPreset(label = " Eggs ", durationMs = 420_000))
        advanceUntilIdle()
        assertEquals(listOf("Tea", "Eggs"), timerVm.state.value.presets.map { it.label })
        val eggs = timerVm.state.value.presets.last()
        timerVm.eventFlow.test {
            timerVm.deletePreset(eggs)
            assertEquals(TimerEvent.PresetDeleted(eggs), awaitItem())
        }
        timerVm.restorePreset(eggs)
        advanceUntilIdle()
        assertEquals(2, timerVm.state.value.presets.size)
    }

    // --- Stopwatch ------------------------------------------------------------------------

    @Test
    fun stopwatchStateListsLapsNewestFirst() = runTest {
        val repo = FakeStopwatchRepository()
        val vm = StopwatchViewModel(repo, StopwatchController(repo) { now })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertTrue(vm.state.value.isReset)
        vm.toggle()
        now += 10_000
        vm.lap()
        now += 4_000
        vm.lap()
        now += 6_000
        vm.lap()
        val state = vm.state.value
        assertEquals(listOf(3, 2, 1), state.laps.map { it.number })
        assertEquals(2, state.stats.best)
        assertEquals(1, state.stats.worst)
        vm.reset()
        assertEquals(StopwatchState(), vm.state.value.stopwatch)
    }

    // --- World clock ----------------------------------------------------------------------

    @Test
    fun worldClockAddsEachCityOnceRemovesWithUndoAndReorders() = runTest {
        val repo = FakeWorldClockRepository()
        val vm = WorldClockViewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        val tokyo = CityChoice.of(CityCatalog.byId("tokyo")!!)
        val london = CityChoice.of(CityCatalog.byId("london")!!)
        vm.add(tokyo)
        vm.add(london)
        vm.add(tokyo)
        assertEquals(listOf("tokyo", "london"), vm.state.value.cities.map { it.city?.id })

        val tokyoRow = vm.state.value.cities.first()
        vm.eventFlow.test {
            vm.remove(tokyoRow)
            val removed = awaitItem() as WorldClockEvent.Removed
            assertEquals(listOf("london"), vm.state.value.cities.map { it.city?.id })
            vm.restore(removed.clock)
            assertEquals(listOf("tokyo", "london"), vm.state.value.cities.map { it.city?.id })
        }

        vm.move(vm.state.value.cities.first().clock.id, 1)
        assertEquals(listOf("london", "tokyo"), vm.state.value.cities.map { it.city?.id })
        vm.reorder(vm.state.value.cities.map { it.clock.id }.reversed())
        assertEquals(listOf("tokyo", "london"), vm.state.value.cities.map { it.city?.id })
    }

    @Test
    fun worldClockShowsLegacyAndCustomClocks() = runTest {
        val repo = FakeWorldClockRepository(listOf(WorldClock(id = 1, zoneId = "Asia/Seoul", sortOrder = 0), WorldClock(id = 2, zoneId = "Europe/Paris", label = "Office", sortOrder = 1)))
        val vm = WorldClockViewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertEquals(listOf("Seoul", "Office"), vm.state.value.cities.map { it.name(thai = false) })
    }

    @Test
    fun orderHelpers() {
        assertEquals(listOf(2L, 1L, 3L), WorldClockOrder.move(listOf(1, 2, 3), 1, 1))
        assertEquals(listOf(1L, 2L, 3L), WorldClockOrder.move(listOf(1, 2, 3), 1, -1))
        assertEquals(listOf(2L, 3L, 1L), WorldClockOrder.move(listOf(1, 2, 3), 1, 9))
        assertEquals(listOf(3L, 1L, 2L), WorldClockOrder.moveTo(listOf(1, 2, 3), 2, 0))
        assertEquals(listOf(1L, 2L, 3L), WorldClockOrder.moveTo(listOf(1, 2, 3), 5, 0))
        assertEquals(listOf(1L, 2L), WorldClockOrder.move(listOf(1, 2), 7, 1))
    }
}
