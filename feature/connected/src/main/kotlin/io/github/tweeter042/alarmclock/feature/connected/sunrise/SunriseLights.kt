package io.github.tweeter042.alarmclock.feature.connected.sunrise

import android.content.Context
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.feature.connected.ConnectedNotifier
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.guarded
import io.github.tweeter042.alarmclock.feature.connected.internal.isUserUnlockedSafe
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsController
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Sunrise lights: on SUNRISE_START the SmartThings lights of the alarm brighten from 1 % to the
 * maximum over the sunrise duration (and from warm to daylight white), finishing at the alarm
 * time. Runs inside [SunriseLightsService] (a short foreground service, so the network is
 * reachable in Doze); falls back to the app process if the service cannot start.
 *
 * Never touches ringing: it only talks to SmartThings, stops when the ring ends, the occurrence
 * is no longer pending, or SmartThings fails (then a notice tells the user).
 */
internal class SunriseLights(
    private val context: Context,
    private val controller: SmartThingsController,
    private val alarms: AlarmRepository,
    private val engine: () -> AlarmEngine?,
    private val notifier: ConnectedNotifier,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val startService: (Context, Alarm, Long) -> Boolean = { c, alarm, at ->
        SunriseLightsService.start(c, alarm.id, at, alarm.sunrise.lightDeviceIds.distinct().size)
    },
) {
    private class Session(val alarmId: Long, val occurrenceAt: Long, val runner: SunriseRunner, val job: Job?)

    private val sessions = MutableStateFlow<Map<Long, Session>>(emptyMap())

    /** Alarm ids whose lights are brightening right now. */
    val active: StateFlow<Set<Long>> get() = activeIds.asStateFlow()
    private val activeIds = MutableStateFlow<Set<Long>>(emptySet())

    /** True if [alarm] wants lights (and has some). */
    fun wantsLights(alarm: Alarm): Boolean =
        alarm.sunrise.enabled && alarm.sunrise.useLights && alarm.sunrise.lightDeviceIds.isNotEmpty()

    /**
     * Called by the SUNRISE_START hook: starts the foreground service (returns at once). If the
     * service cannot be started, the ramp runs in the app process (best effort).
     */
    suspend fun begin(alarm: Alarm, occurrenceAt: Long) {
        if (!wantsLights(alarm)) return
        if (!context.isUserUnlockedSafe()) {
            ConnLog.i(ConnLog.SUNRISE, "Phone not unlocked since boot: no SmartThings credentials for the sunrise lights")
            return
        }
        if (!controller.isReady()) {
            ConnLog.i(ConnLog.SUNRISE, "SmartThings not connected: sunrise lights skipped")
            notifier.showFailure(ConnectedNotifier.Failure.SUNRISE_LIGHTS, SmartThingsException(SmartThingsException.Kind.NOT_CONFIGURED))
            return
        }
        if (sessions.value.containsKey(alarm.id)) return
        val started = runCatching { startService(context, alarm, occurrenceAt) }.getOrDefault(false)
        if (!started) {
            ConnLog.w(ConnLog.SUNRISE, "Sunrise service not started; running in the app process")
            scope.launch { run(alarm.id, occurrenceAt) }
        }
    }

    /** Runs the ramp of [alarmId]'s occurrence to the end (called by the service). */
    suspend fun run(alarmId: Long, occurrenceAt: Long): SunriseOutcome {
        val alarm = guarded(ConnLog.SUNRISE, "Loading the alarm", LOAD_TIMEOUT_MILLIS) { alarms.getAlarm(alarmId) }
            ?: return SunriseOutcome.NoLongerPending
        if (!wantsLights(alarm)) return SunriseOutcome.NoLongerPending
        val config = alarm.sunrise
        val ids = config.lightDeviceIds.distinct()
        val capabilities = guarded(ConnLog.SUNRISE, "Reading light capabilities", CAPABILITIES_TIMEOUT_MILLIS) {
            controller.capabilitiesOf(ids)
        }.orEmpty()
        val steps = SunriseRamp.planFor(clock(), occurrenceAt, config.durationMinutes, config.maxBrightnessPercent, config.warmToCool)
        val runner = SunriseRunner(
            commander = SmartThingsLightCommander(controller, ids, capabilities),
            clock = clock,
            stillPending = { stillPending(alarmId, occurrenceAt) },
        )
        val session = Session(alarmId, occurrenceAt, runner, currentCoroutineContext()[Job])
        sessions.update { it + (alarmId to session) }
        activeIds.value = sessions.value.keys
        ConnLog.i(ConnLog.SUNRISE, "Sunrise lights started: ${ids.size} lights, ${steps.size} steps")
        return try {
            runner.run(steps).also { outcome ->
                ConnLog.i(ConnLog.SUNRISE, "Sunrise lights ended: ${outcome.javaClass.simpleName}")
                if (outcome is SunriseOutcome.Failed) notifier.showFailure(ConnectedNotifier.Failure.SUNRISE_LIGHTS, outcome.error)
            }
        } catch (e: CancellationException) {
            ConnLog.i(ConnLog.SUNRISE, "Sunrise lights stopped")
            throw e
        } finally {
            sessions.update { current -> if (current[alarmId] === session) current - alarmId else current }
            activeIds.value = sessions.value.keys
        }
    }

    /** The alarm started ringing: lights go to the maximum now. */
    fun ringStarted(alarmId: Long) {
        sessions.value[alarmId]?.runner?.finishNow?.value = true
    }

    /** The ring ended (or the user tapped Stop): no further changes, the lights stay as they are. */
    fun stop(alarmId: Long) {
        sessions.value[alarmId]?.job?.cancel()
    }

    fun stopAll() {
        sessions.value.values.forEach { it.job?.cancel() }
    }

    /**
     * Keeps going while the occurrence still rings: its ring is active, or the engine still has it
     * as the alarm's next occurrence. A slow or missing engine never stops the lights.
     */
    private suspend fun stillPending(alarmId: Long, occurrenceAt: Long): Boolean {
        val engine = runCatching { engine() }.getOrNull() ?: return true
        val ring = engine.activeRing.value
        if (ring != null && ring.kind == RingKind.ALARM && ring.sourceId == alarmId && ring.occurrenceAt == occurrenceAt) return true
        val next = guarded(ConnLog.SUNRISE, "Checking the occurrence", LOAD_TIMEOUT_MILLIS) { Wrapped(engine.nextOccurrenceOf(alarmId)) }
            ?: return true
        return next.value == occurrenceAt || (next.value == null && clock() >= occurrenceAt)
    }

    private class Wrapped(val value: Long?)

    private companion object {
        const val LOAD_TIMEOUT_MILLIS = 5_000L
        const val CAPABILITIES_TIMEOUT_MILLIS = 20_000L
    }
}
