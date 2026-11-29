package io.github.tweeter042.alarmclock.feature.ringing.logic

import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples.MINUTE
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RingSelectionTest {

    private val ringing = Samples.ring(ringId = "a")
    private val mission = Samples.ring(ringId = "a", alarm = Samples.withMissions(Samples.math), state = RingState.MISSION)
    private val waiting = Samples.ring(ringId = "w", kind = RingKind.NAP)
    private val snoozedEarly = Samples.ring(ringId = "s1", state = RingState.SNOOZED, snoozedUntil = NOW + 2 * MINUTE)
    private val snoozedLate = Samples.ring(ringId = "s2", state = RingState.SNOOZED, snoozedUntil = NOW + 9 * MINUTE)
    private val awakePending = Samples.ring(ringId = "c", state = RingState.AWAKE_CHECK, awakeCheckDueAt = NOW + 5 * MINUTE)
    private val awakePrompt = Samples.ring(ringId = "c", state = RingState.AWAKE_CHECK, awakePromptShowing = true)

    @Test
    fun `nothing rings, nothing is selected`() {
        assertEquals(RingSelection(sounding = null, requested = null), RingSelection.of(emptyList(), "a"))
        assertEquals(RingSelection(sounding = null, requested = null), RingSelection.of(emptyList(), null))
    }

    @Test
    fun `the current ring is selected while it sounds, whichever ring was requested`() {
        assertEquals(ringing, RingSelection.of(listOf(ringing, snoozedLate), "s2").sounding)
        assertEquals(mission, RingSelection.of(listOf(mission), null).sounding)
        assertEquals(awakePrompt, RingSelection.of(listOf(awakePrompt), "other").sounding)
    }

    @Test
    fun `a ring waiting for the speaker never counts as sounding`() {
        val selection = RingSelection.of(listOf(ringing, waiting), "w")
        assertEquals(ringing, selection.sounding)
        assertEquals("the waiting ring is still known", waiting, selection.requested)
    }

    @Test
    fun `a parked current ring does not sound`() {
        assertNull(RingSelection.of(listOf(snoozedEarly, snoozedLate), "s1").sounding)
        assertNull(RingSelection.of(listOf(awakePending), "c").sounding)
    }

    @Test
    fun `the requested ring is found wherever the engine holds it`() {
        val rings = listOf(snoozedEarly, snoozedLate, awakePending)
        assertEquals(snoozedEarly, RingSelection.of(rings, "s1").requested)
        assertEquals(snoozedLate, RingSelection.of(rings, "s2").requested)
        assertEquals(awakePending, RingSelection.of(rings, "c").requested)
    }

    @Test
    fun `an unknown or missing request selects no requested ring`() {
        val rings = listOf(ringing, snoozedLate)
        assertNull(RingSelection.of(rings, "gone").requested)
        assertNull(RingSelection.of(rings, null).requested)
        assertEquals("the sounding ring still is", ringing, RingSelection.of(rings, "gone").sounding)
    }
}
