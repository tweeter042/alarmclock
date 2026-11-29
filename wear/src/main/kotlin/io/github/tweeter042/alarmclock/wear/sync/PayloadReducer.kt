package io.github.tweeter042.alarmclock.wear.sync

import io.github.tweeter042.alarmclock.shared.wear.WearAlarm
import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.wear.data.PendingToggle
import io.github.tweeter042.alarmclock.wear.data.WatchState

/** An alarm as the watch shows it: the synced alarm with a switch flipped on the watch applied. */
data class ShownAlarm(val alarm: WearAlarm, val enabled: Boolean, val pending: Boolean)

/**
 * Applies the phone's state items to the watch state (pure, unit tested).
 * - ALARMS replaces the alarms unless it is older than what the watch has (a stale item read back
 *   from the Data Layer after a newer message); switches flipped on the watch stay flipped until the
 *   phone confirms them or [TOGGLE_TIMEOUT_MILLIS] passes.
 * - APPEARANCE replaces the palette; a deleted item means "default palette".
 */
object PayloadReducer {
    /** A switch flipped on the watch that the phone did not confirm in this time snaps back. */
    const val TOGGLE_TIMEOUT_MILLIS = 30_000L

    fun applyAlarms(state: WatchState, payload: WearAlarmsPayload, now: Long): WatchState {
        val current = state.alarms
        if (current != null && payload.generatedAt < current.generatedAt) return state
        val pending = state.pendingToggles.filter { toggle ->
            val alarm = payload.alarms.firstOrNull { it.id == toggle.alarmId } ?: return@filter false
            // Kept while the phone has not caught up yet (and not for too long).
            alarm.enabled != toggle.enabled && payload.generatedAt < toggle.requestedAt && now - toggle.requestedAt < TOGGLE_TIMEOUT_MILLIS
        }
        val focus = state.tileFocus?.takeIf { f -> payload.alarms.any { it.id == f.alarmId } }
        return state.copy(
            alarms = payload,
            alarmsReceivedAt = now,
            pendingToggles = pending,
            tileFocus = focus,
            phone = state.phone.copy(lastHeardAt = now),
        )
    }

    /** The phone removed the ALARMS item (watch sync switched off): the watch owns nothing any more. */
    fun removeAlarms(state: WatchState, now: Long): WatchState =
        state.copy(alarms = null, alarmsReceivedAt = now, pendingToggles = emptyList(), tileFocus = null, phone = state.phone.copy(lastHeardAt = now))

    fun applyAppearance(state: WatchState, payload: WearAppearancePayload?, now: Long): WatchState =
        state.copy(appearance = payload, phone = state.phone.copy(lastHeardAt = now))

    fun withPendingToggle(state: WatchState, alarmId: Long, enabled: Boolean, now: Long): WatchState =
        state.copy(pendingToggles = state.pendingToggles.filterNot { it.alarmId == alarmId } + PendingToggle(alarmId, enabled, now))

    fun withoutPendingToggle(state: WatchState, alarmId: Long): WatchState =
        state.copy(pendingToggles = state.pendingToggles.filterNot { it.alarmId == alarmId })

    /** Alarms in display order (time of day, as the phone sorted them) with pending switches applied. */
    fun shownAlarms(state: WatchState, now: Long): List<ShownAlarm> {
        val pending = state.pendingToggles.filter { now - it.requestedAt < TOGGLE_TIMEOUT_MILLIS }.associateBy { it.alarmId }
        return state.alarms?.alarms.orEmpty().map { alarm ->
            val toggle = pending[alarm.id]
            ShownAlarm(alarm, enabled = toggle?.enabled ?: alarm.enabled, pending = toggle != null && toggle.enabled != alarm.enabled)
        }
    }
}
