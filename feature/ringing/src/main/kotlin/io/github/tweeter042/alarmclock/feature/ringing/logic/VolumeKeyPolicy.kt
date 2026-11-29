package io.github.tweeter042.alarmclock.feature.ringing.logic

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.ButtonAction
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozePolicy

/** What a hardware volume key does on the ring screen. */
enum class VolumeKeyAction {
    /** Not ringing: the key changes the volume as usual. */
    PASS_THROUGH,

    /** Ringing: the key is swallowed (the alarm volume must not change) and does nothing else. */
    CONSUME,

    SNOOZE,

    /** SnoozeMode.MISSION_TO_SNOOZE: start the missions that snooze the alarm. */
    SNOOZE_WITH_MISSIONS,

    DISMISS,

    /** Dismissing needs the missions: open them. */
    START_MISSION,
    ;

    /** The key event must not reach the system (no volume change). */
    val consumes: Boolean get() = this != PASS_THROUGH
}

/**
 * Maps `alarm.dismiss.volumeButtons` to an action for the ring that is sounding (pure).
 *
 * - Only a RINGING ring reacts; during missions and the awake check the keys are swallowed
 *   (a press while shaking the phone must not snooze it).
 * - SNOOZE when snoozing is no longer allowed does nothing; with MISSION_TO_SNOOZE it starts
 *   the missions. DISMISS with missions starts them (missions cannot be skipped).
 * - Timers: SNOOZE adds a minute, DISMISS stops them.
 */
object VolumeKeyPolicy {

    fun resolve(ring: ActiveRing?): VolumeKeyAction {
        if (ring == null || !ring.isSounding) return VolumeKeyAction.PASS_THROUGH
        if (ring.state != RingState.RINGING) return VolumeKeyAction.CONSUME
        val action = ring.alarm.dismiss.volumeButtons
        if (ring.kind == RingKind.TIMER) {
            return when (action) {
                ButtonAction.NONE -> VolumeKeyAction.CONSUME
                ButtonAction.SNOOZE -> VolumeKeyAction.SNOOZE
                ButtonAction.DISMISS -> VolumeKeyAction.DISMISS
            }
        }
        return when (action) {
            ButtonAction.NONE -> VolumeKeyAction.CONSUME
            ButtonAction.SNOOZE -> when {
                !SnoozePolicy.canSnooze(ring.alarm.snooze, ring.snoozeCount) -> VolumeKeyAction.CONSUME
                SnoozePolicy.missionsRequiredToSnooze(ring.alarm) -> VolumeKeyAction.SNOOZE_WITH_MISSIONS
                else -> VolumeKeyAction.SNOOZE
            }
            ButtonAction.DISMISS -> if (ring.hasMissions) VolumeKeyAction.START_MISSION else VolumeKeyAction.DISMISS
        }
    }
}
