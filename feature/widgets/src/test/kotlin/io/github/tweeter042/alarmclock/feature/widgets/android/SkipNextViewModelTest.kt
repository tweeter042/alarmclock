package io.github.tweeter042.alarmclock.feature.widgets.android

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.widgets.model.SkipAction
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestClock
import io.github.tweeter042.alarmclock.feature.widgets.tile.SkipNextUiState
import io.github.tweeter042.alarmclock.feature.widgets.tile.SkipNextViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class SkipNextViewModelTest {
    private val clock = TestClock()
    private val alarms = FakeAlarmRepository()
    private val engine = FakeAlarmEngine(alarms, clock)

    @Before
    fun main() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun reset() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = SkipNextViewModel(alarms, engine, now = { clock.now }, zone = { clock.zone })

    @Test
    fun `shows the next alarm and skips it on confirm`() = runTest {
        alarms.upsert(Alarm(id = 1, time = AlarmTime(7, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        val at = clock.at(LocalDate.of(2026, 11, 30), 7, 0)
        engine.next.value = NextAlarm(RingKind.ALARM, 1, at, "")
        val vm = viewModel()
        val ready = vm.state.first { it is SkipNextUiState.Ready } as SkipNextUiState.Ready
        assertEquals(SkipAction.SKIP, ready.display.skip)
        vm.confirm(ready.display, "done")
        val done = vm.done.first { it != null }!!
        assertTrue(done.skipped)
        assertEquals("done", done.text)
        assertEquals(at, alarms.getAlarm(1)!!.skippedOccurrenceAt)
    }

    @Test
    fun `nothing to skip closes`() = runTest {
        engine.next.value = NextAlarm(RingKind.NAP, 5, clock.now + 60_000L, "")
        assertEquals(SkipNextUiState.Nothing, viewModel().state.first { it != SkipNextUiState.Loading })
    }
}
