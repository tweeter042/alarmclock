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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the sunrise needs from SmartThings ([SmartThingsSunriseBackend] in the app, fakes in tests). */
internal interface SunriseLightsBackend {
    /** SmartThings is connected and switched on. */
    suspend fun isReady(): Boolean

    /** Capabilities of [deviceIds]; unknown devices are absent. */
    suspend fun capabilitiesOf(deviceIds: List<String>): Map<String, Set<String>>

    /** Sends the ramp steps to [deviceIds]. */
    fun commander(deviceIds: List<String>, capabilities: Map<String, Set<String>>): LightCommander
}

/** The sunrise on the app's SmartThings controller. */
internal class SmartThingsSunriseBackend(private val controller: SmartThingsController) : SunriseLightsBackend {
    override suspend fun isReady(): Boolean = controller.isReady()

    override suspend fun capabilitiesOf(deviceIds: List<String>): Map<String, Set<String>> = controller.capabilitiesOf(deviceIds)

    override fun commander(deviceIds: List<String>, capabilities: Map<String, Set<String>>): LightCommander =
        SmartThingsLightCommander(controller, deviceIds, capabilities)
}

/**
 * Sunrise lights: on SUNRISE_START the SmartThings lights of the alarm brighten from 1 % to the
 * maximum over the sunrise duration (and from warm to daylight white), finishing at the alarm
 * time. Runs inside [SunriseLightsService] (a short foreground service, so the network is
 * reachable in Doze); falls back to the app process if the service cannot start.
 *
 * Never touches ringing: it only talks to SmartThings, stops when the ring ends, the occurrence
 * is no longer pending, the user stops the sunrise ([stopOccurrence]) or SmartThings fails (then a
 * notice tells the user). Stopping never switches the lights off: they stay as they are.
 */
internal class SunriseLights(
    private val context: Context,
    private val lights: SunriseLightsBackend,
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

    /** Occurrences (alarm id to occurrence) whose sunrise the user stopped: their ramp never runs again. */
    private val stopped = MutableStateFlow<Set<Pair<Long, Long>>>(emptySet())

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
        if (!lights.isReady()) {
            // Paused or disconnected by the user: nothing to report.
            ConnLog.i(ConnLog.SUNRISE, "SmartThings not connected: sunrise lights skipped")
            return
        }
        if (sessions.value.containsKey(alarm.id)) return
        if (isStopped(alarm.id, occurrenceAt)) {
            ConnLog.i(ConnLog.SUNRISE, "Sunrise stopped by the user: lights left as they are")
            return
        }
        val started = runCatching { startService(context, alarm, occurrenceAt) }.getOrDefault(false)
        if (!started) {
            ConnLog.w(ConnLog.SUNRISE, "Sunrise service not started; running in the app process")
            scope.launch { run(alarm.id, occurrenceAt) }
        }
    }

    /** Runs the ramp of [alarmId]'s occurrence to the end (called by the service). */
    suspend fun run(alarmId: Long, occurrenceAt: Long): SunriseOutcome {
        if (isStopped(alarmId, occurrenceAt)) return SunriseOutcome.NoLongerPending
        val alarm = guarded(ConnLog.SUNRISE, "Loading the alarm", LOAD_TIMEOUT_MILLIS) { alarms.getAlarm(alarmId) }
            ?: return SunriseOutcome.NoLongerPending
        if (!wantsLights(alarm)) return SunriseOutcome.NoLongerPending
        val config = alarm.sunrise
        val ids = config.lightDeviceIds.distinct()
        val capabilities = guarded(ConnLog.SUNRISE, "Reading light capabilities", CAPABILITIES_TIMEOUT_MILLIS) {
            lights.capabilitiesOf(ids)
        }.orEmpty()
        val steps = SunriseRamp.planFor(clock(), occurrenceAt, config.durationMinutes, config.maxBrightnessPercent, config.warmToCool)
        val runner = SunriseRunner(
            commander = lights.commander(ids, capabilities),
            clock = clock,
            stillPending = { stillPending(alarmId, occurrenceAt) },
        )
        val session = Session(alarmId, occurrenceAt, runner, currentCoroutineContext()[Job])
        sessions.update { it + (alarmId to session) }
        activeIds.value = sessions.value.keys
        // Checked after registering: a stop either sees this session or is seen here.
        if (isStopped(alarmId, occurrenceAt)) {
            sessions.update { current -> if (current[alarmId] === session) current - alarmId else current }
            activeIds.value = sessions.value.keys
            return SunriseOutcome.NoLongerPending
        }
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
     * "Stop sunrise" for [alarmId]'s occurrence at [occurrenceAt] (AlarmEngineHooks.onSunriseStopped):
     * its ramp stops now — and never starts again for that occurrence, even if it was still
     * starting — leaving the lights at their current level. Other occurrences are not touched. The
     * foreground service stops with its last ramp.
     */
    fun stopOccurrence(alarmId: Long, occurrenceAt: Long) {
        val now = clock()
        stopped.update { current -> current.filterTo(HashSet()) { (_, at) -> now - at < STOPPED_KEEP_MILLIS } + (alarmId to occurrenceAt) }
        val session = sessions.value[alarmId]?.takeIf { it.occurrenceAt == occurrenceAt }
        ConnLog.i(ConnLog.SUNRISE, if (session != null) "Sunrise stopped by the user: lights left as they are" else "Sunrise stopped before its lights started")
        session?.job?.cancel()
    }

    private fun isStopped(alarmId: Long, occurrenceAt: Long): Boolean = (alarmId to occurrenceAt) in stopped.value

    /**
     * Keeps going while the occurrence still rings: its ring is active, or the engine still has it
     * as the alarm's next occurrence. A slow or missing engine never stops the lights.
     */
    private suspend fun stillPending(alarmId: Long, occurrenceAt: Long): Boolean {
        if (isStopped(alarmId, occurrenceAt)) return false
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

        /** A stopped occurrence is forgotten this long after its alarm time (it cannot start again by then). */
        const val STOPPED_KEEP_MILLIS = 24L * 60 * 60 * 1000
    }
}
