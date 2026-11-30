package io.github.tweeter042.alarmclock.shell

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.stub.NoOpAlarmEngine
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which rings get the shell's "Ringing" banner, and that reading the engine can never fail it. */
class RingingBannerStateTest {

    private fun ring(state: RingState, kind: RingKind = RingKind.ALARM, label: String = " Work ", prompt: Boolean = false) = ActiveRing(
        ringId = "r1", kind = kind, sourceId = 1L, alarm = Alarm(id = 1L, label = label), occurrenceAt = 1_000L, startedAt = 0L,
        state = state, awakePromptShowing = prompt,
    )

    @Test
    fun ringsThatNeedTheirScreenGetABanner() {
        assertEquals(RingingBannerState("r1", RingingBannerState.Kind.ALARM, "Work", 1_000L), RingingBannerState.of(ring(RingState.RINGING)))
        assertEquals(RingingBannerState.Kind.ALARM, RingingBannerState.of(ring(RingState.MISSION))?.kind)
        assertEquals(RingingBannerState.Kind.ALARM, RingingBannerState.of(ring(RingState.RINGING, kind = RingKind.NAP))?.kind)
        assertEquals(RingingBannerState.Kind.TIMER, RingingBannerState.of(ring(RingState.RINGING, kind = RingKind.TIMER))?.kind)
        assertEquals(RingingBannerState.Kind.AWAKE_CHECK, RingingBannerState.of(ring(RingState.AWAKE_CHECK, prompt = true))?.kind)
    }

    @Test
    fun snoozedWaitingAndFinishedRingsDoNot() {
        assertNull(RingingBannerState.of(null))
        assertNull(RingingBannerState.of(ring(RingState.SNOOZED)))
        assertNull("the awake check is not due yet", RingingBannerState.of(ring(RingState.AWAKE_CHECK, prompt = false)))
        assertNull(RingingBannerState.of(ring(RingState.FINISHED)))
    }

    @Test
    fun theBannerFollowsTheEngine() = runTest {
        val rings = MutableStateFlow<ActiveRing?>(ring(RingState.RINGING))
        val engine = NoOpAlarmEngine(ring = rings)
        assertEquals("r1", RingingBannerState.current { engine }?.ringId)
        assertEquals("r1", RingingBannerState.observe { engine }.first()?.ringId)
        rings.value = ring(RingState.SNOOZED)
        assertNull(RingingBannerState.observe { engine }.first())
    }

    @OptIn(ExperimentalForInheritanceCoroutinesApi::class)
    @Test
    fun anEngineThatFailsGivesNoBannerInsteadOfAnError() = runTest {
        val unreadable: () -> AlarmEngine = { throw IllegalStateException("engine unavailable") }
        assertNull(RingingBannerState.current(unreadable))
        assertEquals(listOf<RingingBannerState?>(null), RingingBannerState.observe(unreadable).toList())

        val failing = object : StateFlow<ActiveRing?> {
            override val value: ActiveRing? get() = throw IllegalStateException("store unreadable")
            override val replayCache: List<ActiveRing?> get() = emptyList()
            override suspend fun collect(collector: FlowCollector<ActiveRing?>): Nothing = throw IllegalStateException("store unreadable")
        }
        val engine = object : AlarmEngine by NoOpAlarmEngine() {
            override val activeRing: StateFlow<ActiveRing?> = failing
        }
        assertNull(RingingBannerState.current { engine })
        assertEquals(listOf<RingingBannerState?>(null), RingingBannerState.observe { engine }.toList())
    }
}
