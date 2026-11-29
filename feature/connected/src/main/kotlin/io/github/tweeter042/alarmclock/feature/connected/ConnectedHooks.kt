package io.github.tweeter042.alarmclock.feature.connected

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.PreAlarmEvent
import io.github.tweeter042.alarmclock.core.model.alarm.PreAlarmKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngineHooks
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.guarded
import io.github.tweeter042.alarmclock.feature.connected.internal.guardedRun
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** What the hooks drive (the real bridge and lights in the app, fakes in tests). */
internal interface ConnectedTargets {
    suspend fun watchRingStarted(ring: ActiveRing)
    suspend fun watchRingSnoozed(ring: ActiveRing)
    suspend fun watchRingStopped(ring: ActiveRing, outcome: RingOutcome)
    suspend fun watchSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long)
    fun syncWatchAlarms(alarms: List<Alarm>, next: NextAlarm?)
    suspend fun beginSunrise(alarm: Alarm, occurrenceAt: Long)
    fun sunriseRingStarted(alarmId: Long)
    fun stopSunrise(alarmId: Long)
    /** The user stopped the sunrise of this occurrence: stop its light ramp, lights stay as they are. */
    fun sunriseStopped(alarmId: Long, occurrenceAt: Long)
    fun sceneFailed(error: Throwable)
}

/**
 * The connected side effects of engine events (wired by the app into the engine's hooks):
 *
 * - ring started → the watch rings too, the alarm's "on ring" SmartThings scene runs, sunrise
 *   lights jump to full brightness;
 * - snoozed → the watch snoozes; resumed → the watch rings again;
 * - dismissed (also when an awake check follows) / finished → the watch stops, the "on dismiss"
 *   scene runs (dismissed by the user only), the sunrise ramp stops;
 * - SUNRISE_START → sunrise lights; SMART_WAKE_START → the watch starts watching for light sleep;
 * - "Stop sunrise" (AlarmEngine.stopSunrise) → that occurrence's light ramp stops where it is (the
 *   lights are not switched off; the alarm still rings);
 * - every reschedule → the watch gets the new schedule.
 *
 * Every call is bounded by [CALL_TIMEOUT_MILLIS] (below the engine's own hook timeout) and never
 * throws: a failing integration can never touch the ring.
 */
class ConnectedHooks internal constructor(
    private val smartHome: SmartHomeController,
    private val targets: ConnectedTargets,
) : AlarmEngineHooks {

    /** Rings whose stop was already reported (at the awake check), per ring id. */
    private val stopReported = ConcurrentHashMap.newKeySet<String>()

    /** Rings whose "on dismiss" scene already ran. */
    private val dismissSceneRan = ConcurrentHashMap.newKeySet<String>()

    override suspend fun onPreAlarm(event: PreAlarmEvent, alarm: Alarm) = guard("onPreAlarm") {
        when (event.kind) {
            PreAlarmKind.SUNRISE_START -> guardedRun(ConnLog.HOOKS, "Sunrise lights", CALL_TIMEOUT_MILLIS) {
                targets.beginSunrise(alarm, event.occurrenceAt)
            }
            PreAlarmKind.SMART_WAKE_START -> if (alarm.smartWake.enabled && alarm.smartWake.source == SmartWakeSource.WATCH) {
                val windowStart = event.occurrenceAt - alarm.smartWake.windowMinutes.coerceAtLeast(0) * 60_000L
                guardedRun(ConnLog.HOOKS, "Smart wake on the watch", CALL_TIMEOUT_MILLIS) {
                    targets.watchSmartWake(alarm.id, event.occurrenceAt, windowStart)
                }
            }
            else -> Unit
        }
    }

    override suspend fun onRingStarted(ring: ActiveRing) = guard("onRingStarted") {
        stopReported.remove(ring.ringId)
        if (ring.kind == RingKind.ALARM) targets.sunriseRingStarted(ring.sourceId)
        coroutineScope {
            launch { guardedRun(ConnLog.HOOKS, "Watch ring", CALL_TIMEOUT_MILLIS) { targets.watchRingStarted(ring) } }
            val scene = ring.alarm.smartHome.onRingSceneId
            if (scene != null && runsScenes(ring)) launch { runScene(scene) }
        }
    }

    override suspend fun onRingUpdated(ring: ActiveRing) = guard("onRingUpdated") {
        when (ring.state) {
            RingState.SNOOZED -> guardedRun(ConnLog.HOOKS, "Watch snooze", CALL_TIMEOUT_MILLIS) { targets.watchRingSnoozed(ring) }
            RingState.RINGING -> {
                // Snooze over, the awake check rang again or missions were left: the watch rings (again).
                stopReported.remove(ring.ringId)
                guardedRun(ConnLog.HOOKS, "Watch ring", CALL_TIMEOUT_MILLIS) { targets.watchRingStarted(ring) }
            }
            // Dismissed; the "Are you awake?" check follows later. The alarm itself is over.
            RingState.AWAKE_CHECK -> if (!ring.awakePromptShowing && stopReported.add(ring.ringId)) ended(ring, RingOutcome.DISMISSED)
            RingState.MISSION, RingState.FINISHED -> Unit
        }
    }

    override suspend fun onRingFinished(ring: ActiveRing, outcome: RingOutcome) = guard("onRingFinished") {
        try {
            if (stopReported.add(ring.ringId)) ended(ring, outcome)
            if (ring.kind == RingKind.ALARM) targets.stopSunrise(ring.sourceId)
        } finally {
            stopReported.remove(ring.ringId)
            dismissSceneRan.remove(ring.ringId)
        }
    }

    override suspend fun onScheduleChanged(next: NextAlarm?, alarms: List<Alarm>) = guard("onScheduleChanged") {
        targets.syncWatchAlarms(alarms, next)
    }

    override suspend fun onSunriseStopped(alarmId: Long, occurrenceAt: Long) = guard("onSunriseStopped") {
        targets.sunriseStopped(alarmId, occurrenceAt)
    }

    private suspend fun ended(ring: ActiveRing, outcome: RingOutcome) {
        if (ring.kind == RingKind.ALARM) targets.stopSunrise(ring.sourceId)
        coroutineScope {
            launch { guardedRun(ConnLog.HOOKS, "Watch stop", CALL_TIMEOUT_MILLIS) { targets.watchRingStopped(ring, outcome) } }
            val scene = ring.alarm.smartHome.onDismissSceneId
            val byUser = outcome == RingOutcome.DISMISSED || outcome == RingOutcome.DISMISSED_ON_WATCH
            if (scene != null && byUser && runsScenes(ring) && dismissSceneRan.add(ring.ringId)) launch { runScene(scene) }
        }
    }

    /** Scenes belong to real alarms, not to previews or timers. */
    private fun runsScenes(ring: ActiveRing): Boolean = ring.kind != RingKind.TEST && ring.kind != RingKind.TIMER

    private suspend fun runScene(sceneId: String) {
        val result = guarded(ConnLog.HOOKS, "SmartThings scene", CALL_TIMEOUT_MILLIS) { smartHome.runScene(sceneId) }
        val error = when {
            result == null -> SmartThingsException(SmartThingsException.Kind.NETWORK)
            result.isFailure -> result.exceptionOrNull()
            else -> null
        } ?: return
        // A paused or disconnected SmartThings is the user's choice: no notice for that.
        if ((error as? SmartThingsException)?.kind == SmartThingsException.Kind.NOT_CONFIGURED) return
        targets.sceneFailed(error)
    }

    private suspend inline fun guard(name: String, block: () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            ConnLog.e(ConnLog.HOOKS, "$name failed", t)
        }
    }

    internal companion object {
        /** Below the engine's hook timeouts (8 s for pre-alarm events, 10 s otherwise). */
        const val CALL_TIMEOUT_MILLIS = 7_000L
    }
}
