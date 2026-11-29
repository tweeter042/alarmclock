package io.github.tweeter042.alarmclock.feature.ringing.sunrise

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.tweeter042.alarmclock.core.model.alarm.RingAppearance
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.time.UiClock
import io.github.tweeter042.alarmclock.feature.ringing.logic.SunriseMath
import io.github.tweeter042.alarmclock.feature.ringing.support.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.ringing.support.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples.MINUTE
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples.NOW
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import kotlin.coroutines.EmptyCoroutineContext

class SunriseViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val sunriseAlarm = Samples.alarm.copy(
        sunrise = SunriseConfig(enabled = true, durationMinutes = 20, maxBrightnessPercent = 70, warmToCool = false),
        appearance = RingAppearance(themeId = ThemeId.GLASS),
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(
        alarmId: Long = sunriseAlarm.id,
        occurrenceAt: Long = NOW + 20 * MINUTE,
        engine: FakeAlarmEngine = FakeAlarmEngine(),
        alarms: FakeAlarmRepository = FakeAlarmRepository(listOf(sunriseAlarm)),
    ): SunriseViewModel {
        val clock = object : UiClock {
            override fun now(): Long = NOW + testScheduler.currentTime
            override fun zone(): ZoneId = Samples.ZONE
        }
        val vm = ViewModelProvider(
            store,
            viewModelFactory {
                initializer {
                    SunriseViewModel(alarms, engine, alarmId, occurrenceAt, commands = backgroundScope, clock = clock, commandContext = EmptyCoroutineContext)
                }
            },
        )[SunriseViewModel::class.java]
        runCurrent()
        return vm
    }

    @Test
    fun `loads the alarm's sunrise`() = runTest(dispatcher) {
        val state = viewModel().state.value
        assertFalse(state.loading)
        assertFalse(state.finished)
        assertEquals(NOW, state.startAt)
        assertEquals(NOW + 20 * MINUTE, state.endAt)
        assertEquals(70, state.maxBrightnessPercent)
        assertFalse(state.warmToCool)
        assertEquals("Wake up", state.label)
        assertEquals(ThemeId.GLASS, state.appearance?.themeId)
        assertEquals(0f, state.progress(NOW), 0f)
        assertEquals(0.5f, state.progress(NOW + 10 * MINUTE), 1e-6f)
        assertEquals(SunriseMath.MIN_BRIGHTNESS, state.brightness(NOW), 1e-6f)
        assertEquals(0.7f, state.brightness(NOW + 20 * MINUTE), 1e-6f)
    }

    @Test
    fun `a missing alarm uses the default sunrise`() = runTest(dispatcher) {
        val state = viewModel(alarms = FakeAlarmRepository()).state.value
        assertFalse(state.loading)
        assertFalse(state.finished)
        assertEquals(NOW + 20 * MINUTE - SunriseConfig().durationMinutes * MINUTE, state.startAt)
        assertEquals(100, state.maxBrightnessPercent)
    }

    @Test
    fun `invalid or stale requests close at once`() = runTest(dispatcher) {
        assertTrue(viewModel(alarmId = -1).state.value.finished)
        store.clear()
        assertTrue(viewModel(occurrenceAt = -1).state.value.finished)
        store.clear()
        assertTrue(viewModel(occurrenceAt = NOW - 5 * MINUTE).state.value.finished)
    }

    @Test
    fun `closes when this alarm starts ringing`() = runTest(dispatcher) {
        val engine = FakeAlarmEngine()
        val vm = viewModel(engine = engine)
        engine.ring = Samples.ring(alarm = Samples.alarm.copy(id = 99))
        runCurrent()
        assertFalse("another alarm", vm.state.value.finished)
        engine.ring = Samples.ring(alarm = sunriseAlarm, state = RingState.SNOOZED)
        runCurrent()
        assertFalse("a snoozed ring", vm.state.value.finished)
        engine.ring = Samples.ring(alarm = sunriseAlarm, kind = RingKind.TIMER)
        runCurrent()
        assertFalse("a timer with the same id", vm.state.value.finished)
        engine.ring = Samples.ring(alarm = sunriseAlarm)
        runCurrent()
        assertTrue(vm.state.value.finished)
    }

    @Test
    fun `closes at the alarm time`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceTimeBy(20 * MINUTE - 1_000)
        assertFalse(vm.state.value.finished)
        advanceTimeBy(2_000)
        assertTrue(vm.state.value.finished)
    }

    @Test
    fun `stop asks the engine to stop this sunrise, then closes`() = runTest(dispatcher) {
        val engine = FakeAlarmEngine()
        val vm = viewModel(engine = engine)
        vm.stop()
        assertTrue("stopping", vm.state.value.stopping)
        runCurrent()
        assertEquals(listOf("stopSunrise:${sunriseAlarm.id}@${NOW + 20 * MINUTE}"), engine.calls)
        assertTrue(vm.state.value.finished)
        // Asked once, however often the button is tapped.
        vm.stop()
        runCurrent()
        assertEquals(1, engine.calls.size)
    }

    @Test
    fun `a failing engine still closes the screen`() = runTest(dispatcher) {
        val engine = FakeAlarmEngine().apply { failNext = IllegalStateException("engine busy") }
        val vm = viewModel(engine = engine)
        vm.stop()
        runCurrent()
        assertEquals(1, engine.calls.size)
        assertTrue(vm.state.value.finished)
    }

    @Test
    fun `a stuck engine closes the screen after a moment`() = runTest(dispatcher) {
        val engine = FakeAlarmEngine().apply { hangStopSunrise = true }
        val vm = viewModel(engine = engine)
        vm.stop()
        advanceTimeBy(SunriseViewModel.STOP_WAIT_MILLIS - 100)
        assertFalse(vm.state.value.finished)
        advanceTimeBy(200)
        assertTrue(vm.state.value.finished)
    }

    @Test
    fun `stop closes, a new request starts over`() = runTest(dispatcher) {
        val other = Samples.alarm.copy(id = 8, label = "Gym", sunrise = SunriseConfig(enabled = true, durationMinutes = 10))
        val vm = viewModel(alarms = FakeAlarmRepository(listOf(sunriseAlarm, other)))
        vm.stop()
        runCurrent()
        assertTrue(vm.state.value.finished)
        vm.retarget(8, NOW + 10 * MINUTE)
        runCurrent()
        val state = vm.state.value
        assertFalse(state.finished)
        assertEquals("Gym", state.label)
        assertEquals(NOW, state.startAt)
    }
}
