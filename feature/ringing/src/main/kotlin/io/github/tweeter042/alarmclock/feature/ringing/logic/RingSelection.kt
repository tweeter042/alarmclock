package io.github.tweeter042.alarmclock.feature.ringing.logic

import androidx.compose.runtime.Immutable
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing

/**
 * Which of the engine's rings the ring screen is about. Pure.
 *
 * The engine holds every ring (`AlarmEngine.observeRings()`): the current ring first — the one that
 * sounds, or, when none does, the parked ring that is due first — then the rings waiting for the
 * speaker, then the parked ones (snoozed, awake check pending) by due time. The screen
 * - always shows the ring that sounds, whichever ring its intent named, so a queued ring that
 *   becomes current after a dismissal is shown next;
 * - otherwise shows the ring it was opened for wherever that ring is in the list, e.g. the later
 *   of two snoozed alarms opened from its "Snoozed" notification.
 */
@Immutable
data class RingSelection(
    /**
     * The ring that sounds now. Only the current ring can: a ring waiting for the speaker may be
     * RINGING already, but it is queued behind the current one and not heard yet.
     */
    val sounding: ActiveRing?,
    /** The ring the screen was opened for, as the engine holds it now (current or not, any state); null when unknown or over. */
    val requested: ActiveRing?,
) {
    companion object {
        /** [rings] as `AlarmEngine.observeRings()` emits them (current first); [requestedRingId] from the screen's intent. */
        fun of(rings: List<ActiveRing>, requestedRingId: String?): RingSelection = RingSelection(
            sounding = rings.firstOrNull()?.takeIf { it.isSounding },
            requested = rings.ringWithId(requestedRingId),
        )
    }
}

/** [ringId] among the engine's rings, or null. */
internal fun List<ActiveRing>.ringWithId(ringId: String?): ActiveRing? =
    if (ringId == null) null else firstOrNull { it.ringId == ringId }
