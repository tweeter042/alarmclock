package io.github.tweeter042.alarmclock.feature.ringing.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.AfterDismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.ButtonAction
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.ui.time.UiClock
import io.github.tweeter042.alarmclock.feature.ringing.logic.Greeting
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingTimings
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingUiState
import io.github.tweeter042.alarmclock.feature.ringing.logic.VolumeKeyAction
import io.github.tweeter042.alarmclock.feature.ringing.support.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.ringing.support.FakeBriefingComposer
import io.github.tweeter042.alarmclock.feature.ringing.support.FakeQuoteProvider
import io.github.tweeter042.alarmclock.feature.ringing.support.FakeRoutineRepository
import io.github.tweeter042.alarmclock.feature.ringing.support.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.ringing.support.FakeWeatherProvider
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import kotlin.coroutines.EmptyCoroutineContext

class RingViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private inner class Harness(
        val scope: TestScope,
        initial: ActiveRing?,
        requested: String? = initial?.ringId,
        val engine: FakeAlarmEngine = FakeAlarmEngine(initial),
        val weather: FakeWeatherProvider = FakeWeatherProvider(),
        val briefing: FakeBriefingComposer = FakeBriefingComposer(),
        val routine: FakeRoutineRepository = FakeRoutineRepository(),
    ) {
        val settings = FakeSettingsRepository()
        private val clock = object : UiClock {
            override fun now(): Long = NOW + scope.testScheduler.currentTime
            override fun zone(): ZoneId = Samples.ZONE
        }
        val vm: RingViewModel = ViewModelProvider(
            store,
            viewModelFactory {
                initializer {
                    RingViewModel(
                        engine = engine,
                        settings = settings,
                        weather = weather,
                        briefing = briefing,
                        quotes = FakeQuoteProvider(),
                        routine = routine,
                        commands = scope.backgroundScope,
                        initialRingId = requested,
                        clock = clock,
                        timings = RingTimings(),
                        io = dispatcher,
                        commandContext = EmptyCoroutineContext,
                    )
                }
            },
        )[RingViewModel::class.java]

        val state: RingUiState
            get() {
                scope.runCurrent()
                return vm.state.value
            }

        /** The engine calls so far, after running everything that is due. */
        val calls: List<String>
            get() {
                scope.runCurrent()
                return engine.calls
            }

        fun publish(ring: ActiveRing?) {
            engine.ring = ring
            scope.runCurrent()
        }

        /** The engine holds [rings], current first. */
        fun publishAll(vararg rings: ActiveRing) {
            engine.publish(rings.toList())
            scope.runCurrent()
        }
    }

    /** An engine that already holds [rings] (current first) when the screen opens. */
    private fun engineWith(vararg rings: ActiveRing) = FakeAlarmEngine().apply { publish(rings.toList()) }

    private inline fun <reified T : RingUiState> RingUiState.expect(): T {
        assertTrue("expected ${T::class.simpleName} but was $this", this is T)
        return this as T
    }

    // --- arriving ---------------------------------------------------------------------------------

    @Test
    fun `waits for the requested ring, then shows it`() = runTest(dispatcher) {
        val h = Harness(this, initial = null, requested = "ring-1")
        assertEquals(RingUiState.Waiting, h.state)
        advanceTimeBy(1_000)
        h.publish(Samples.ring())
        h.state.expect<RingUiState.Ringing>()
    }

    @Test
    fun `closes when the requested ring never appears`() = runTest(dispatcher) {
        val h = Harness(this, initial = null, requested = "ring-1")
        advanceTimeBy(4_900)
        assertEquals(RingUiState.Waiting, h.state)
        advanceTimeBy(200)
        assertEquals(RingUiState.Finished(), h.state)
    }

    @Test
    fun `a new request resets the wait and the closed screen`() = runTest(dispatcher) {
        val h = Harness(this, initial = null, requested = "ring-1")
        advanceTimeBy(6_000)
        assertEquals(RingUiState.Finished(), h.state)
        h.vm.request("ring-2")
        assertEquals(RingUiState.Waiting, h.state)
        h.publish(Samples.ring(ringId = "ring-2"))
        assertEquals("ring-2", h.state.expect<RingUiState.Ringing>().header.ringId)
    }

    // --- snoozing ---------------------------------------------------------------------------------

    @Test
    fun `snooze confirms the new time, then closes`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring())
        h.state.expect<RingUiState.Ringing>()
        h.vm.snooze("ring-1")
        val snoozed = h.state.expect<RingUiState.Snoozed>()
        assertTrue(snoozed.confirmation)
        assertEquals(NOW + 5 * MINUTE, snoozed.until)
        assertEquals(listOf("snooze:ring-1"), h.calls)
        advanceTimeBy(2_400)
        h.state.expect<RingUiState.Snoozed>()
        advanceTimeBy(200)
        assertEquals(RingUiState.Finished(), h.state)
    }

    @Test
    fun `a snooze from elsewhere is confirmed too`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring())
        h.state.expect<RingUiState.Ringing>()
        h.publish(Samples.ring(state = RingState.SNOOZED, snoozeCount = 1, snoozedUntil = NOW + 5 * MINUTE))
        assertTrue(h.state.expect<RingUiState.Snoozed>().confirmation)
    }

    @Test
    fun `opened for a snoozed alarm it stays until the user decides`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring(state = RingState.SNOOZED, snoozeCount = 1, snoozedUntil = NOW + 4 * MINUTE))
        assertFalse(h.state.expect<RingUiState.Snoozed>().confirmation)
        advanceTimeBy(60_000)
        h.state.expect<RingUiState.Snoozed>()
        h.vm.dismiss("ring-1")
        assertEquals(listOf("dismiss:ring-1"), h.calls)
        // A dismissed alarm with the default briefing card shows the morning screen.
        h.state.expect<RingUiState.AfterDismiss>()
    }

    @Test
    fun `a snooze that is not allowed is not sent`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring(snoozeCount = 3))
        h.vm.snooze("ring-1")
        h.state.expect<RingUiState.Ringing>()
        assertTrue(h.calls.isEmpty())
    }

    @Test
    fun `mission-to-snooze runs the missions with a banner, and they snooze`() = runTest(dispatcher) {
        val alarm = Samples.withMissions(Samples.math).let { it.copy(snooze = it.snooze.copy(mode = SnoozeMode.MISSION_TO_SNOOZE)) }
        val h = Harness(this, Samples.ring(alarm = alarm))
        h.vm.snooze("ring-1")
        val mission = h.state.expect<RingUiState.Mission>()
        assertTrue(mission.forSnooze)
        assertEquals(listOf("snooze:ring-1", "startMission:ring-1"), h.calls)

        h.vm.missionSolved("ring-1", 0)
        val snoozed = h.state.expect<RingUiState.Snoozed>()
        assertTrue(snoozed.confirmation)
        assertNull("no morning screen after a snooze", (h.state as? RingUiState.AfterDismiss))
    }

    @Test
    fun `leaving snooze missions forgets the snooze`() = runTest(dispatcher) {
        val alarm = Samples.withMissions(Samples.math).let { it.copy(snooze = it.snooze.copy(mode = SnoozeMode.MISSION_TO_SNOOZE)) }
        val h = Harness(this, Samples.ring(alarm = alarm))
        h.vm.snooze("ring-1")
        assertTrue(h.state.expect<RingUiState.Mission>().forSnooze)
        h.vm.abandonMission("ring-1")
        h.state.expect<RingUiState.Ringing>()
        h.vm.dismiss("ring-1")
        assertFalse(h.state.expect<RingUiState.Mission>().forSnooze)
    }

    // --- dismissing -------------------------------------------------------------------------------

    @Test
    fun `dismiss with missions starts them, the last one dismisses into the morning screen`() = runTest(dispatcher) {
        val alarm = Samples.withMissions(Samples.math, Samples.shake)
        val h = Harness(this, Samples.ring(alarm = alarm))
        h.vm.dismiss("ring-1")
        assertEquals(0, h.state.expect<RingUiState.Mission>().index)
        assertEquals(listOf("startMission:ring-1"), h.calls)

        h.vm.missionInteraction("ring-1")
        h.vm.missionSolved("ring-1", 0)
        assertEquals(1, h.state.expect<RingUiState.Mission>().index)
        // A late, duplicate report of the first mission is ignored.
        h.vm.missionSolved("ring-1", 0)
        h.vm.missionSolved("ring-1", 1)
        assertEquals(
            listOf("startMission:ring-1", "interaction:ring-1", "completeMission:ring-1", "completeMission:ring-1"),
            h.calls,
        )
        val morning = h.state.expect<RingUiState.AfterDismiss>()
        assertEquals(Greeting.MORNING, morning.greeting)
    }

    @Test
    fun `a plain dismissal shows the morning screen with cached data first`() = runTest(dispatcher) {
        val briefing = FakeBriefingComposer(hang = true)
        val h = Harness(this, Samples.ring(alarm = Samples.morningAlarm), briefing = briefing)
        h.vm.dismiss("ring-1")
        val loading = h.state.expect<RingUiState.AfterDismiss>()
        assertTrue(loading.briefing!!.loading)
        assertEquals(Samples.weather, loading.briefing!!.weather?.snapshot)
        assertEquals(Samples.quote, loading.briefing!!.quote)
        assertEquals(listOf(1L, 2L, 3L), loading.routine!!.items.map { it.id })
        assertEquals(Samples.spotify, loading.openApp)
        assertEquals("en", briefing.requests.single().second)

        // The briefing never blocks: after the timeout the card shows what it has.
        advanceTimeBy(8_100)
        val timedOut = h.state.expect<RingUiState.AfterDismiss>()
        assertFalse(timedOut.briefing!!.loading)
        assertNull(timedOut.briefing!!.events)
    }

    @Test
    fun `the composed briefing fills in, the checklist ticks and closing ends the screen`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring(alarm = Samples.morningAlarm))
        h.vm.dismiss("ring-1")
        advanceTimeBy(100)
        val shown = h.state.expect<RingUiState.AfterDismiss>()
        assertEquals(Samples.events, shown.briefing!!.events)
        assertEquals(Samples.headlines, shown.briefing!!.headlines)

        listOf(1L, 2L, 3L).forEach(h.vm::toggleRoutineItem)
        assertTrue(h.state.expect<RingUiState.AfterDismiss>().routine!!.allDone)
        h.vm.toggleRoutineItem(2L)
        assertFalse(h.state.expect<RingUiState.AfterDismiss>().routine!!.allDone)

        h.vm.close()
        assertEquals(RingUiState.Finished(), h.state)
    }

    @Test
    fun `a failing briefing never breaks the morning screen`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring(alarm = Samples.morningAlarm), briefing = FakeBriefingComposer(error = IllegalStateException("offline")))
        h.vm.dismiss("ring-1")
        advanceTimeBy(100)
        val shown = h.state.expect<RingUiState.AfterDismiss>()
        assertFalse(shown.briefing!!.loading)
        assertEquals(Samples.weather, shown.briefing!!.weather?.snapshot)
    }

    @Test
    fun `a dismissal the engine refuses keeps the ring view`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring(alarm = Samples.morningAlarm))
        h.engine.failNext = IllegalStateException("engine busy")
        h.vm.dismiss("ring-1")
        h.state.expect<RingUiState.Ringing>()
        // The ring then ends elsewhere (watch): no morning screen for it.
        h.publish(null)
        assertEquals(RingUiState.Finished(), h.state)
    }

    @Test
    fun `naps, tests, timers and location alarms close after dismissing`() = runTest(dispatcher) {
        for (kind in listOf(RingKind.NAP, RingKind.TEST, RingKind.LOCATION, RingKind.TIMER)) {
            val h = Harness(this, Samples.ring(alarm = Samples.morningAlarm, kind = kind, ringId = "ring-$kind"))
            h.vm.dismiss("ring-$kind")
            assertEquals(kind.name, RingUiState.Finished(), h.state)
            store.clear()
        }
    }

    @Test
    fun `nothing to show after dismissing opens the alarm's app`() = runTest(dispatcher) {
        val appOnly = Samples.alarm.copy(afterDismiss = AfterDismissConfig(openApp = Samples.spotify, showBriefingCard = false))
        val h = Harness(this, Samples.ring(alarm = appOnly))
        h.vm.dismiss("ring-1")
        assertEquals(RingUiState.Finished(openApp = Samples.spotify), h.state)
    }

    @Test
    fun `a queued ring that becomes current is shown before the morning screen`() = runTest(dispatcher) {
        val queued = Samples.ring(ringId = "nap", kind = RingKind.NAP)
        val h = Harness(this, initial = null, requested = "ring-1", engine = engineWith(Samples.ring(alarm = Samples.morningAlarm), queued))
        assertEquals("ring-1", h.state.expect<RingUiState.Ringing>().header.ringId)
        h.vm.dismiss("ring-1")
        assertEquals("nap", h.state.expect<RingUiState.Ringing>().header.ringId)
        h.vm.dismiss("nap")
        assertEquals("ring-1", h.state.expect<RingUiState.AfterDismiss>().header.ringId)
    }

    // --- the engine's other rings -----------------------------------------------------------------

    @Test
    fun `opened for a snoozed ring that is not the current one, it shows and dismisses that ring`() = runTest(dispatcher) {
        val earlier = Samples.ring(ringId = "ring-2", state = RingState.SNOOZED, snoozeCount = 1, snoozedUntil = NOW + 2 * MINUTE)
        val later = Samples.ring(state = RingState.SNOOZED, snoozeCount = 1, snoozedUntil = NOW + 9 * MINUTE)
        val h = Harness(this, initial = null, requested = "ring-1", engine = engineWith(earlier, later))
        val shown = h.state.expect<RingUiState.Snoozed>()
        assertEquals("ring-1", shown.header.ringId)
        assertEquals(NOW + 9 * MINUTE, shown.until)
        assertFalse(shown.confirmation)
        // It stays until the user decides (no waiting for the ring to arrive).
        advanceTimeBy(60_000)
        assertEquals("ring-1", h.state.expect<RingUiState.Snoozed>().header.ringId)

        h.vm.dismiss("ring-1")
        assertEquals(listOf("dismiss:ring-1"), h.calls)
        assertEquals("ring-1", h.state.expect<RingUiState.AfterDismiss>().header.ringId)
        assertEquals("the other alarm stays snoozed", listOf("ring-2"), h.engine.rings.map { it.ringId })
    }

    @Test
    fun `a snoozed ring with missions that is not current runs them as the current ring`() = runTest(dispatcher) {
        val earlier = Samples.ring(ringId = "ring-2", state = RingState.SNOOZED, snoozedUntil = NOW + 2 * MINUTE)
        val later = Samples.ring(alarm = Samples.withMissions(Samples.math), state = RingState.SNOOZED, snoozedUntil = NOW + 9 * MINUTE)
        val h = Harness(this, initial = null, requested = "ring-1", engine = engineWith(earlier, later))
        assertTrue(h.state.expect<RingUiState.Snoozed>().dismissStartsMission)
        h.vm.dismiss("ring-1")
        assertEquals(listOf("startMission:ring-1"), h.calls)
        assertEquals("ring-1", h.state.expect<RingUiState.Mission>().header.ringId)
        assertEquals("ring-1", h.engine.ring?.ringId)
    }

    @Test
    fun `a requested ring that arrives behind the current one is found, and closes the screen when it ends`() = runTest(dispatcher) {
        val current = Samples.ring(ringId = "ring-2", state = RingState.SNOOZED, snoozedUntil = NOW + 2 * MINUTE)
        val h = Harness(this, initial = null, requested = "ring-1", engine = engineWith(current))
        assertEquals(RingUiState.Waiting, h.state)
        advanceTimeBy(1_000)
        h.publishAll(current, Samples.ring(state = RingState.SNOOZED, snoozedUntil = NOW + 9 * MINUTE))
        assertEquals("ring-1", h.state.expect<RingUiState.Snoozed>().header.ringId)
        // Dismissed elsewhere (watch, notification): the other snoozed alarm is not this screen's business.
        h.publishAll(current)
        assertEquals(RingUiState.Finished(), h.state)
    }

    @Test
    fun `a ring that sounds takes the screen over, then the snoozed ring it was opened for returns`() = runTest(dispatcher) {
        val snoozed = Samples.ring(state = RingState.SNOOZED, snoozedUntil = NOW + 9 * MINUTE)
        val h = Harness(this, initial = null, requested = "ring-1", engine = engineWith(snoozed))
        h.state.expect<RingUiState.Snoozed>()
        h.publishAll(Samples.ring(ringId = "nap", kind = RingKind.NAP), snoozed)
        assertEquals("nap", h.state.expect<RingUiState.Ringing>().header.ringId)
        h.vm.dismiss("nap")
        assertEquals(listOf("dismiss:nap"), h.calls)
        assertEquals("ring-1", h.state.expect<RingUiState.Snoozed>().header.ringId)
    }

    @Test
    fun `snoozing while another ring waits shows that ring, and its morning screen still follows`() = runTest(dispatcher) {
        val first = Samples.ring(alarm = Samples.morningAlarm)
        val second = Samples.ring(ringId = "ring-2", alarm = Samples.morningAlarm.copy(id = 8, label = "Gym"))
        val h = Harness(this, initial = null, requested = "ring-1", engine = engineWith(first, second))
        h.vm.snooze("ring-1")
        assertEquals(listOf("snooze:ring-1"), h.calls)
        assertEquals("ring-2", h.state.expect<RingUiState.Ringing>().header.ringId)
        // The first ring's snooze confirmation is obsolete: it never closes the screen under the second ring.
        advanceTimeBy(3_000)
        assertEquals("ring-2", h.state.expect<RingUiState.Ringing>().header.ringId)
        h.vm.dismiss("ring-2")
        assertEquals("ring-2", h.state.expect<RingUiState.AfterDismiss>().header.ringId)
    }

    // --- awake check, timers ----------------------------------------------------------------------

    @Test
    fun `the awake check comes back over the morning screen and returns to it`() = runTest(dispatcher) {
        val alarm = Samples.morningAlarm.copy(awakeCheck = Samples.awakeAlarm.awakeCheck)
        val h = Harness(this, Samples.ring(alarm = alarm))
        h.vm.dismiss("ring-1")
        assertEquals(NOW + 5 * MINUTE, h.state.expect<RingUiState.AfterDismiss>().awakeCheckAt)

        h.publish(Samples.ring(alarm = alarm, state = RingState.AWAKE_CHECK, awakePromptShowing = true, startedAt = NOW + 5 * MINUTE))
        h.state.expect<RingUiState.AwakeCheck>()
        assertEquals(VolumeKeyAction.CONSUME, h.vm.volumeKeyAction())
        h.vm.confirmAwake("ring-1")
        assertTrue("confirmAwake:ring-1" in h.calls)
        assertNull(h.state.expect<RingUiState.AfterDismiss>().awakeCheckAt)
    }

    @Test
    fun `timers add a minute or stop, then close`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring(kind = RingKind.TIMER))
        h.state.expect<RingUiState.Timer>()
        h.vm.snooze("ring-1")
        assertEquals(listOf("snooze:ring-1"), h.calls)
        assertEquals(RingUiState.Finished(), h.state)
    }

    // --- keys and leaving -------------------------------------------------------------------------

    @Test
    fun `volume keys follow the alarm's setting`() = runTest(dispatcher) {
        val snoozeKeys = Samples.alarm.copy(dismiss = Samples.alarm.dismiss.copy(volumeButtons = ButtonAction.SNOOZE))
        val h = Harness(this, Samples.ring(alarm = snoozeKeys))
        val action = h.vm.volumeKeyAction()
        assertEquals(VolumeKeyAction.SNOOZE, action)
        h.vm.onVolumeKey(action)
        assertEquals(listOf("snooze:ring-1"), h.calls)
        h.state.expect<RingUiState.Snoozed>()
        assertEquals(VolumeKeyAction.PASS_THROUGH, h.vm.volumeKeyAction())
    }

    @Test
    fun `a dismiss key with missions starts them`() = runTest(dispatcher) {
        val alarm = Samples.withMissions(Samples.math).let { it.copy(dismiss = it.dismiss.copy(volumeButtons = ButtonAction.DISMISS)) }
        val h = Harness(this, Samples.ring(alarm = alarm))
        h.vm.onVolumeKey(h.vm.volumeKeyAction())
        assertEquals(listOf("startMission:ring-1"), h.calls)
        h.state.expect<RingUiState.Mission>()
    }

    @Test
    fun `leaving the screen leaves the mission, anti-cheat brings it back through the engine`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring(alarm = Samples.antiCheatAlarm, state = RingState.MISSION))
        assertEquals("ring-1", h.vm.onScreenLeft())
        h.state.expect<RingUiState.Ringing>()
        assertEquals(setOf("abandonMission:ring-1", "reannounce:ring-1"), h.calls.toSet())
        assertTrue(h.vm.stillRinging("ring-1"))
    }

    @Test
    fun `every time the display turns on, anti-cheat brings the ringing alarm back`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring(alarm = Samples.antiCheatAlarm))
        assertEquals("ring-1", h.vm.onScreenLeft())
        assertTrue(h.vm.onDisplayOn("ring-1"))
        assertEquals(listOf("reannounce:ring-1", "reannounce:ring-1"), h.calls)
        // Snoozed (watch, flip, timeout): nothing left to bring back.
        h.publish(Samples.ring(alarm = Samples.antiCheatAlarm, state = RingState.SNOOZED, snoozeCount = 1, snoozedUntil = NOW + 5 * MINUTE))
        assertFalse(h.vm.onDisplayOn("ring-1"))
        assertEquals(2, h.calls.size)
    }

    @Test
    fun `anti-cheat leaves timers and the awake check alone, and survives a failing engine`() = runTest(dispatcher) {
        val timer = Harness(this, Samples.ring(alarm = Samples.antiCheatAlarm, kind = RingKind.TIMER, ringId = "timer"))
        assertNull(timer.vm.onScreenLeft())
        assertTrue(timer.calls.isEmpty())
        store.clear()

        val prompt = Samples.ring(alarm = Samples.antiCheatAlarm, ringId = "awake", state = RingState.AWAKE_CHECK, awakePromptShowing = true)
        val awake = Harness(this, prompt)
        assertNull(awake.vm.onScreenLeft())
        assertTrue(awake.calls.isEmpty())
        store.clear()

        val failing = Harness(this, Samples.ring(alarm = Samples.antiCheatAlarm))
        failing.engine.failNext = IllegalStateException("engine gone")
        assertEquals("ring-1", failing.vm.onScreenLeft())
        assertEquals(listOf("reannounce:ring-1"), failing.calls)
    }

    @Test
    fun `without anti-cheat leaving only leaves`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring())
        assertNull(h.vm.onScreenLeft())
        h.state.expect<RingUiState.Ringing>()
        assertTrue(h.calls.isEmpty())
    }

    @Test
    fun `nothing to come back for once the ring is over`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring(alarm = Samples.antiCheatAlarm))
        h.publish(null)
        assertNull(h.vm.onScreenLeft())
        assertFalse(h.vm.stillRinging("ring-1"))
    }

    // --- data -------------------------------------------------------------------------------------

    @Test
    fun `slow cached weather is skipped`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring(), weather = FakeWeatherProvider(hang = true))
        assertNull(h.state.expect<RingUiState.Ringing>().weather)
        advanceTimeBy(2_100)
        assertNull(h.state.expect<RingUiState.Ringing>().weather)
    }

    @Test
    fun `cached weather shows on the ring screen`() = runTest(dispatcher) {
        val h = Harness(this, Samples.ring())
        assertNotNull(h.state.expect<RingUiState.Ringing>().weather)
    }

    @Test
    fun `a checklist that never loads does not hold the morning screen back`() = runTest(dispatcher) {
        val routineOnly = Samples.alarm.copy(afterDismiss = AfterDismissConfig(showMorningRoutine = true, showBriefingCard = false))
        val h = Harness(this, Samples.ring(alarm = routineOnly), routine = FakeRoutineRepository(silent = true))
        h.vm.dismiss("ring-1")
        assertEquals(RingUiState.Waiting, h.state)
        advanceTimeBy(2_100)
        assertEquals(RingUiState.Finished(), h.state)
    }
}
