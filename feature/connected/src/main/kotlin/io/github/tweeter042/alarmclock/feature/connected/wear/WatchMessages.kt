package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.shared.wear.WATCH_SUPPORTED_MISSIONS
import io.github.tweeter042.alarmclock.shared.wear.WearNapRequest
import io.github.tweeter042.alarmclock.shared.wear.WearRingAction
import io.github.tweeter042.alarmclock.shared.wear.WearSmartWakeTrigger
import io.github.tweeter042.alarmclock.shared.wear.WearTimerCommand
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

    /** The watch rings phone ring [ringId] (WATCH_ONLY: the phone may stay silent). */
    data class Ringing(val ringId: String) : WatchDecision

    /** The watch's request for one of the phone's timers (MSG_TIMER_COMMAND). */
    data class TimerAction(val timerId: Long, val action: RemoteTimerAction) : WatchDecision

    data class SmartWake(val alarmId: Long) : WatchDecision
    data class SetEnabled(val alarmId: Long, val enabled: Boolean) : WatchDecision
    /** A nap of [minutes]; [ringOnWatch]: the watch rings it too (never phone-only, see [WatchMessages.napTemplate]). */
    data class StartNap(val minutes: Int, val ringOnWatch: Boolean = false) : WatchDecision
    data object Sync : WatchDecision
    data class Ignore(val reason: String) : WatchDecision
}

/**
 * Decisions for watch → phone messages (pure, unit tested). The engine stays the single source of
 * truth: the watch can only snooze or dismiss a ring the phone knows, never skip missions the
 * watch cannot run, and smart wake only takes over an occurrence that is still pending.
 */
internal object WatchMessages {

    /** How far apart the watch's and the phone's ring of the same occurrence may start. */
    const val RING_MATCH_WINDOW_MILLIS: Long = 2 * 60_000L

    /** Smart-wake triggers this long before the window starts are still accepted (clock skew). */
    const val SMART_WAKE_GRACE_MILLIS: Long = 2 * 60_000L

    const val MAX_NAP_MINUTES = 180

    /**
     * WATCH_SNOOZE / WATCH_DISMISS. [rings] are every ring the engine holds (current first);
     * [nextOccurrence] the alarm's next pending occurrence; [waited] is true once the handler
     * already waited for the phone's ring to appear.
     */
    fun ringAction(
        action: WearRingAction,
        dismiss: Boolean,
        rings: List<ActiveRing>,
        nextOccurrence: Long?,
        now: Long,
        waited: Boolean,
    ): WatchDecision {
        val ring = matching(action, rings)
        if (ring != null) return actOn(ring, dismiss)

        val near = abs(action.occurrenceAt - now) <= RING_MATCH_WINDOW_MILLIS
        if (!waited && near) return WatchDecision.WaitForRing(action.alarmId, action.occurrenceAt)
        if (dismiss && action.ringId == null && near && nextOccurrence == action.occurrenceAt) {
            return WatchDecision.DismissUpcoming(action.alarmId, action.occurrenceAt)
        }
        return WatchDecision.Ignore("no matching ring")
    }

    /**
     * The phone ring a snooze or dismiss from the watch is about: the one with its ring id, else
     * (the watch rang on its own) the ring of that alarm and occurrence — not a timer or test ring
     * that happens to share the id.
     */
    fun matching(action: WearRingAction, rings: List<ActiveRing>): ActiveRing? =
        action.ringId?.let { id -> rings.firstOrNull { it.ringId == id } }
            ?: rings.firstOrNull { it.sourceId == action.alarmId && it.occurrenceAt == action.occurrenceAt && it.kind != RingKind.TIMER && it.kind != RingKind.TEST }

    private fun actOn(ring: ActiveRing, dismiss: Boolean): WatchDecision = when {
        ring.state == RingState.FINISHED -> WatchDecision.Ignore("ring finished")
        // Already dismissed on the phone; the awake check is the phone's business.
        ring.state == RingState.AWAKE_CHECK -> WatchDecision.Ignore("awake check")
        dismiss && !watchCanDismiss(ring.alarm) -> WatchDecision.Ignore("missions only on the phone")
        dismiss -> WatchDecision.Dismiss(ring.ringId)
        ring.state == RingState.SNOOZED -> WatchDecision.Ignore("already snoozed")
        else -> WatchDecision.Snooze(ring.ringId)
    }

    /**
     * WATCH_RINGING: the phone ring the watch reports ringing. A report with the phone's ring id is
     * taken as it is; one without (the watch rang from its own schedule or snooze) names the phone
     * ring of that alarm and occurrence among [rings] (every ring the engine holds), waiting for it
     * when it may start any second. Only the phone ring the watch really rings is reported, so the
     * phone never stays silent for a ring the watch does not sound.
     */
    fun ringing(action: WearRingAction, rings: List<ActiveRing>, now: Long, waited: Boolean): WatchDecision {
        action.ringId?.takeIf { it.isNotBlank() }?.let { return WatchDecision.Ringing(it) }
        val ring = rings.firstOrNull { it.kind == RingKind.ALARM && it.sourceId == action.alarmId && it.occurrenceAt == action.occurrenceAt && it.state != RingState.FINISHED }
        if (ring != null) return WatchDecision.Ringing(ring.ringId)
        val near = abs(action.occurrenceAt - now) <= RING_MATCH_WINDOW_MILLIS
        if (!waited && near) return WatchDecision.WaitForRing(action.alarmId, action.occurrenceAt)
        return WatchDecision.Ignore("no phone ring to confirm")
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
        if (request.minutes <= 0) WatchDecision.Ignore("invalid nap") else WatchDecision.StartNap(request.minutes.coerceAtMost(MAX_NAP_MINUTES), request.ringOnWatch)

    /**
     * What a nap the watch asked for rings like: null (the engine takes the alarm [defaults]) unless
     * the watch rings it too ([ringOnWatch]: it keeps a backup) and the defaults are phone-only —
     * then the defaults on phone and watch, so the phone's RING_STARTED reaches the watch and the
     * watch rings the phone's ring instead of its backup a moment later.
     */
    fun napTemplate(ringOnWatch: Boolean, defaults: Alarm?): Alarm? {
        if (!ringOnWatch || defaults == null || defaults.watch.mode != WatchRingMode.PHONE_ONLY) return null
        return defaults.copy(label = "", watch = defaults.watch.copy(mode = WatchRingMode.PHONE_AND_WATCH))
    }

    /**
     * MSG_TIMER_COMMAND: a request for a phone timer, applied like the timer screen's buttons
     * (PhoneClockControl), which ignores what does not apply to the timer's state.
     */
    fun timerCommand(command: WearTimerCommand): WatchDecision =
        if (command.timerId <= 0L) WatchDecision.Ignore("unknown timer") else WatchDecision.TimerAction(command.timerId, ClockPayloads.action(command.action))
}
