package io.github.tweeter042.alarmclock.feature.ringing.logic

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.ButtonAction
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeKeyPolicyTest {

    private fun Alarm.keys(action: ButtonAction) = copy(dismiss = dismiss.copy(volumeButtons = action))

    private fun resolve(alarm: Alarm, state: RingState = RingState.RINGING, kind: RingKind = RingKind.ALARM, snoozeCount: Int = 0, prompt: Boolean = false) =
        VolumeKeyPolicy.resolve(Samples.ring(alarm = alarm, state = state, kind = kind, snoozeCount = snoozeCount, awakePromptShowing = prompt))

    @Test
    fun `not ringing passes the keys through`() {
        assertEquals(VolumeKeyAction.PASS_THROUGH, VolumeKeyPolicy.resolve(null))
        assertEquals(VolumeKeyAction.PASS_THROUGH, resolve(Samples.alarm, RingState.SNOOZED))
        assertEquals(VolumeKeyAction.PASS_THROUGH, resolve(Samples.alarm, RingState.AWAKE_CHECK))
        assertEquals(VolumeKeyAction.PASS_THROUGH, resolve(Samples.alarm, RingState.FINISHED))
        assertFalse(VolumeKeyAction.PASS_THROUGH.consumes)
    }

    @Test
    fun `snooze, dismiss or nothing while ringing, the volume never changes`() {
        assertEquals(VolumeKeyAction.SNOOZE, resolve(Samples.alarm.keys(ButtonAction.SNOOZE)))
        assertEquals(VolumeKeyAction.DISMISS, resolve(Samples.alarm.keys(ButtonAction.DISMISS)))
        assertEquals(VolumeKeyAction.CONSUME, resolve(Samples.alarm.keys(ButtonAction.NONE)))
        VolumeKeyAction.entries.filter { it != VolumeKeyAction.PASS_THROUGH }.forEach { assertTrue(it.name, it.consumes) }
    }

    @Test
    fun `dismiss with missions starts them`() {
        assertEquals(VolumeKeyAction.START_MISSION, resolve(Samples.withMissions(Samples.math).keys(ButtonAction.DISMISS)))
    }

    @Test
    fun `snooze that is not allowed does nothing, mission-to-snooze starts the missions`() {
        val used = Samples.alarm.keys(ButtonAction.SNOOZE)
        assertEquals(VolumeKeyAction.CONSUME, resolve(used, snoozeCount = 3))
        assertEquals(VolumeKeyAction.CONSUME, resolve(used.copy(snooze = SnoozeConfig(enabled = false))))

        val toSnooze = Samples.withMissions(Samples.math).keys(ButtonAction.SNOOZE).let { it.copy(snooze = it.snooze.copy(mode = SnoozeMode.MISSION_TO_SNOOZE)) }
        assertEquals(VolumeKeyAction.SNOOZE_WITH_MISSIONS, resolve(toSnooze))
        assertEquals(VolumeKeyAction.CONSUME, resolve(toSnooze, snoozeCount = 3))
        // Missions only for dismissing: snooze stays a plain snooze.
        assertEquals(VolumeKeyAction.SNOOZE, resolve(Samples.withMissions(Samples.math).keys(ButtonAction.SNOOZE)))
    }

    @Test
    fun `missions and the awake prompt swallow the keys`() {
        val alarm = Samples.withMissions(Samples.math).keys(ButtonAction.SNOOZE)
        assertEquals(VolumeKeyAction.CONSUME, resolve(alarm, RingState.MISSION))
        assertEquals(VolumeKeyAction.CONSUME, resolve(Samples.alarm.keys(ButtonAction.DISMISS), RingState.AWAKE_CHECK, prompt = true))
    }

    @Test
    fun `timers add a minute or stop`() {
        assertEquals(VolumeKeyAction.SNOOZE, resolve(Samples.alarm.keys(ButtonAction.SNOOZE), kind = RingKind.TIMER))
        assertEquals(VolumeKeyAction.DISMISS, resolve(Samples.alarm.keys(ButtonAction.DISMISS), kind = RingKind.TIMER))
        assertEquals(VolumeKeyAction.CONSUME, resolve(Samples.alarm.keys(ButtonAction.NONE), kind = RingKind.TIMER))
        // A timer's snooze is "+1 minute" whatever the snooze limit.
        assertEquals(VolumeKeyAction.SNOOZE, resolve(Samples.alarm.keys(ButtonAction.SNOOZE), kind = RingKind.TIMER, snoozeCount = 9))
    }
}
