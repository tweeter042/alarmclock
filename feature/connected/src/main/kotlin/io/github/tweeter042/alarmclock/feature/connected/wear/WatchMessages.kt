package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.shared.wear.WATCH_SUPPORTED_MISSIONS
import io.github.tweeter042.alarmclock.shared.wear.WearNapRequest
import io.github.tweeter042.alarmclock.shared.wear.WearRingAction
import io.github.tweeter042.alarmclock.shared.wear.WearSmartWakeTrigger
import io.github.tweeter042.alarmclock.shared.wear.WearToggleAlarm
import kotlin.math.abs

/** What the phone does with a message from the watch. */
internal sealed interface WatchDecision {
    data class Snooze(val ringId: String) : WatchDecision
    data class Dismiss(val ringId: String) : WatchDecision

    /** The watch rang and was dismissed before the phone started: don't ring this occurrence. */
    data class DismissUpcoming(val alarmId: Long, val occurrenceAt: Long) : WatchDecision

    /** The phone's ring for this occurrence may start any second (clocks differ a little): wait for it. */
    data class WaitForRing(val alarmId: Long, val occurrenceAt: Long) : WatchDecision

    data class SmartWake(val alarmId: Long) : WatchDecision
    data class SetEnabled(val alarmId: Long, val enabled: Boolean) : WatchDecision
    data class StartNap(val minutes: Int) : WatchDecision
    data object Sync : WatchDecision
    data class Ignore(val reason: String) : WatchDecision
}

/**
 * Decisions for watch → phone messages (pure, unit tested). The engine stays the single source of
 * truth: the watch can only snooze or dismiss a ring the phone knows, never skip missions the
 * watch cannot run, and smart wake only takes over an occurrence that is still pending.
 */
internal object WatchMessages {

    /** Ring ids of the "test vibration" ring the phone sends; actions on it are ignored. */
    const val TEST_RING_PREFIX = "watch-test-"

    /** How far apart the watch's and the phone's ring of the same occurrence may start. */
    const val RING_MATCH_WINDOW_MILLIS: Long = 2 * 60_000L

    /** Smart-wake triggers this long before the window starts are still accepted (clock skew). */
    const val SMART_WAKE_GRACE_MILLIS: Long = 2 * 60_000L

    const val MAX_NAP_MINUTES = 180

    /**
     * WATCH_SNOOZE / WATCH_DISMISS. [active] is the engine's current ring; [nextOccurrence] the
     * alarm's next pending occurrence; [waited] is true once the handler already waited for the
     * phone's ring to appear.
     */
    fun ringAction(
        action: WearRingAction,
        dismiss: Boolean,
        active: ActiveRing?,
        nextOccurrence: Long?,
        now: Long,
        waited: Boolean,
    ): WatchDecision {
        if (action.ringId?.startsWith(TEST_RING_PREFIX) == true) return WatchDecision.Ignore("test ring")
        val ring = active?.takeIf { a ->
            (action.ringId != null && a.ringId == action.ringId) ||
                (a.sourceId == action.alarmId && a.occurrenceAt == action.occurrenceAt && a.kind != RingKind.TIMER && a.kind != RingKind.TEST)
        }
        if (ring != null) return actOn(ring, dismiss)

        val near = abs(action.occurrenceAt - now) <= RING_MATCH_WINDOW_MILLIS
        if (!waited && near) return WatchDecision.WaitForRing(action.alarmId, action.occurrenceAt)
        if (dismiss && action.ringId == null && near && nextOccurrence == action.occurrenceAt) {
            return WatchDecision.DismissUpcoming(action.alarmId, action.occurrenceAt)
        }
        return WatchDecision.Ignore("no matching ring")
    }

    private fun actOn(ring: ActiveRing, dismiss: Boolean): WatchDecision = when {
        ring.state == RingState.FINISHED -> WatchDecision.Ignore("ring finished")
        // Already dismissed on the phone; the awake check is the phone's business.
        ring.state == RingState.AWAKE_CHECK -> WatchDecision.Ignore("awake check")
        dismiss && !watchCanDismiss(ring.alarm) -> WatchDecision.Ignore("missions only on the phone")
        dismiss -> WatchDecision.Dismiss(ring.ringId)
        ring.state == RingState.SNOOZED -> WatchDecision.Ignore("already snoozed")
        else -> WatchDecision.Snooze(ring.ringId)
    }

    /** The watch may dismiss when it can run every mission itself (math, shake) or there are none. */
    fun watchCanDismiss(alarm: Alarm): Boolean = alarm.missions.all { it.type in WATCH_SUPPORTED_MISSIONS }

    /** SMART_WAKE_TRIGGER: ring now, if the occurrence is still pending and inside its window. */
    fun smartWake(trigger: WearSmartWakeTrigger, alarm: Alarm?, active: ActiveRing?, nextOccurrence: Long?, now: Long): WatchDecision {
        if (alarm == null) return WatchDecision.Ignore("unknown alarm")
        if (!alarm.enabled) return WatchDecision.Ignore("alarm off")
        if (!alarm.smartWake.enabled || alarm.smartWake.source != SmartWakeSource.WATCH) return WatchDecision.Ignore("smart wake off")
        if (active != null && active.kind == RingKind.ALARM && active.sourceId == alarm.id) return WatchDecision.Ignore("already ringing")
        if (nextOccurrence == null || nextOccurrence != trigger.occurrenceAt) return WatchDecision.Ignore("occurrence not pending")
        val windowStart = trigger.occurrenceAt - alarm.smartWake.windowMinutes.coerceAtLeast(0) * 60_000L
        if (now < windowStart - SMART_WAKE_GRACE_MILLIS) return WatchDecision.Ignore("before the window")
        if (now >= trigger.occurrenceAt) return WatchDecision.Ignore("alarm time reached")
        return WatchDecision.SmartWake(alarm.id)
    }

    fun toggle(request: WearToggleAlarm, alarm: Alarm?): WatchDecision = when {
        alarm == null -> WatchDecision.Ignore("unknown alarm")
        alarm.enabled == request.enabled -> WatchDecision.Sync
        else -> WatchDecision.SetEnabled(alarm.id, request.enabled)
    }

    fun nap(request: WearNapRequest): WatchDecision =
        if (request.minutes <= 0) WatchDecision.Ignore("invalid nap") else WatchDecision.StartNap(request.minutes.coerceAtMost(MAX_NAP_MINUTES))
}
