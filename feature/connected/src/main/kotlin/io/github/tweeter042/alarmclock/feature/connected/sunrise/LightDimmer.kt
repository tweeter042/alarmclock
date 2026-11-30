package io.github.tweeter042.alarmclock.feature.connected.sunrise

import android.content.Context
import io.github.tweeter042.alarmclock.feature.connected.ConnectedNotifier
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.guarded
import io.github.tweeter042.alarmclock.feature.connected.internal.isUserUnlockedSafe
import io.github.tweeter042.alarmclock.feature.connected.smartthings.LightReading
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsController
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsCommands
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/** A bedtime dim: these lights, down to [percent] over [minutes]. */
internal data class DimRequest(val deviceIds: List<String>, val percent: Int, val minutes: Int) {
    companion object {
        /** Longer dims are cut to this (the foreground service is meant to be short). */
        const val MAX_MINUTES = 30
    }
}

/** What the bedtime dim needs from SmartThings ([SmartThingsDimBackend] in the app, fakes in tests). */
internal interface DimLightsBackend {
    /** SmartThings is connected and switched on. */
    suspend fun isReady(): Boolean

    /** Capabilities of [deviceIds]; unknown devices are absent. */
    suspend fun capabilitiesOf(deviceIds: List<String>): Map<String, Set<String>>

    /** Each light's switch and brightness now; a light that could not be read maps to its failure. */
    suspend fun read(deviceIds: List<String>): Map<String, Result<LightReading>>

    /** Sets [percent] on [deviceIds] (and nothing else: never switches a light on). Per light: null, or what went wrong. */
    suspend fun setLevel(deviceIds: List<String>, percent: Int): Map<String, Throwable?>
}

/** The bedtime dim on the app's SmartThings controller. */
internal class SmartThingsDimBackend(private val controller: SmartThingsController) : DimLightsBackend {
    override suspend fun isReady(): Boolean = controller.isReady()

    override suspend fun capabilitiesOf(deviceIds: List<String>): Map<String, Set<String>> = controller.capabilitiesOf(deviceIds)

    override suspend fun read(deviceIds: List<String>): Map<String, Result<LightReading>> = controller.lightReadings(deviceIds)

    override suspend fun setLevel(deviceIds: List<String>, percent: Int): Map<String, Throwable?> =
        controller.command(deviceIds) { target -> listOf(SmartThingsCommands.setLevel(percent, target.component(SmartThingsCommands.SWITCH_LEVEL))) }
            .associate { it.deviceId to it.error }
}

/**
 * Sends the steps of a bedtime dim. Before each step it reads the lights again, so a light someone
 * switched off or set by hand is left alone from then on ([DimDecisions]); a light is only ever
 * set lower, never switched on.
 *
 * @param start the lights to dim and the level each was found at.
 */
internal class DimLightCommander(private val lights: DimLightsBackend, start: Map<String, Int>) : LightCommander {
    private val expected = LinkedHashMap(start)
    private val beforeLast = HashMap<String, Int>()

    /** The lights the dim still looks after. */
    val remaining: Set<String> get() = expected.keys.toSet()

    override suspend fun send(step: SunriseStep, last: Boolean): StepResult {
        if (expected.isEmpty()) return StepResult(succeeded = 0, failed = 0)
        val target = step.levelPercent
        val readings = lights.read(expected.keys.toList())
        var succeeded = 0
        var failed = 0
        var firstError: Throwable? = null
        var fatal: SmartThingsException? = null
        fun failure(error: Throwable) {
            failed++
            if (firstError == null) firstError = error
            (error as? SmartThingsException)?.takeIf { it.isAuthProblem }?.let { fatal = it }
        }
        val toDim = ArrayList<String>()
        for ((id, level) in expected.entries.toList()) {
            val result = readings[id]
            val reading = result?.getOrNull()
            if (reading == null) {
                failure(result?.exceptionOrNull() ?: SmartThingsException(SmartThingsException.Kind.NETWORK))
                continue
            }
            when (DimDecisions.move(reading, level, beforeLast[id], target)) {
                DimMove.DIM -> toDim += id
                DimMove.WAIT -> succeeded++
                DimMove.RELEASE -> {
                    expected.remove(id)
                    beforeLast.remove(id)
                }
            }
        }
        if (toDim.isNotEmpty()) {
            val results = lights.setLevel(toDim, target)
            for (id in toDim) {
                val error = if (id in results) results[id] else SmartThingsException(SmartThingsException.Kind.NETWORK)
                if (error != null) {
                    failure(error)
                    continue
                }
                succeeded++
                beforeLast[id] = expected.getValue(id)
                expected[id] = target
            }
        }
        // A credentials problem affects every light: one is enough to stop.
        return StepResult(succeeded, failed, fatal = fatal?.takeIf { succeeded == 0 }, error = firstError)
    }
}

/**
 * Bedtime lights (`SmartHomeController.dimSlowly`): the chosen SmartThings lights that are on dim
 * slowly to the target, a step every 30 seconds ([DimRamp]), inside [DimLightsService] (a short
 * foreground service, so the network stays reachable while the phone dozes); the app process runs
 * it if the service cannot start. Only lights that are on and brighter than the target are touched:
 * nothing is switched on or made brighter, and a light someone switches off or sets by hand
 * meanwhile is left alone. Stop (the notification) leaves the lights where they are. Credential
 * problems end it at once, three failed steps in a row too, as for the sunrise; then a
 * `conn_smart_home` notice says the lights did not dim. Nothing here touches alarms.
 */
internal class LightDimmer(
    private val context: Context,
    private val lights: DimLightsBackend,
    private val notifier: ConnectedNotifier,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val startService: (Context, DimRequest) -> Boolean = { c, request -> DimLightsService.start(c, request) },
) {
    private val running = AtomicReference<Job?>(null)

    /**
     * Starts dimming [request] and returns at once: the foreground service runs [run]; if it cannot
     * start, the app process does (best effort). A failure only if SmartThings cannot be used now.
     */
    suspend fun begin(request: DimRequest): Result<Unit> {
        if (request.deviceIds.isEmpty()) return Result.success(Unit)
        if (!context.isUserUnlockedSafe()) {
            ConnLog.i(ConnLog.SUNRISE, "Phone not unlocked since boot: no SmartThings credentials to dim the lights")
            return Result.failure(SmartThingsException(SmartThingsException.Kind.NOT_CONFIGURED))
        }
        if (!lights.isReady()) return Result.failure(SmartThingsException(SmartThingsException.Kind.NOT_CONFIGURED))
        val started = runCatching { startService(context, request) }.getOrDefault(false)
        if (!started) {
            ConnLog.w(ConnLog.SUNRISE, "Dimming service not started; dimming in the app process")
            scope.launch { run(request) }
        }
        return Result.success(Unit)
    }

    /** Dims the lights of [request] to the end (called by the service). A newer dim replaces a running one. */
    suspend fun run(request: DimRequest): SunriseOutcome {
        val job = currentCoroutineContext()[Job]
        running.getAndSet(job)?.takeIf { it !== job }?.cancel()
        return try {
            dim(request).also { outcome ->
                ConnLog.i(ConnLog.SUNRISE, "Bedtime dim ended: ${outcome.javaClass.simpleName}")
                if (outcome is SunriseOutcome.Failed) notifier.showFailure(ConnectedNotifier.Failure.BEDTIME_LIGHTS, outcome.error)
            }
        } catch (e: CancellationException) {
            ConnLog.i(ConnLog.SUNRISE, "Bedtime dim stopped")
            throw e
        } finally {
            running.compareAndSet(job, null)
        }
    }

    /** Stop: no further changes, the lights stay where they are. */
    fun stop() {
        running.get()?.cancel()
    }

    private suspend fun dim(request: DimRequest): SunriseOutcome {
        val target = request.percent.coerceIn(1, 100)
        val ids = request.deviceIds.distinct()
        val capabilities = guarded(ConnLog.SUNRISE, "Reading light capabilities", CAPABILITIES_TIMEOUT_MILLIS) {
            lights.capabilitiesOf(ids)
        }.orEmpty()
        // Unknown capabilities count as dimmable (the device list may be out of reach); on/off-only lights are left alone.
        val dimmable = ids.filter { capabilities[it]?.contains(SmartThingsCommands.SWITCH_LEVEL) ?: true }
        if (dimmable.isEmpty()) return SunriseOutcome.Completed
        val readings = guarded(ConnLog.SUNRISE, "Reading the lights", READ_TIMEOUT_MILLIS) { lights.read(dimmable) }.orEmpty()
        val start = dimmable.mapNotNull { id ->
            val reading = readings[id]?.getOrNull() ?: return@mapNotNull null
            val level = reading.levelPercent?.takeIf { reading.isOn && it > target } ?: return@mapNotNull null
            id to level
        }.toMap()
        if (start.isEmpty()) {
            // None could be read: SmartThings did not answer. Otherwise every light is off or dim already.
            if (dimmable.none { readings[it]?.isSuccess == true }) {
                val error = dimmable.firstNotNullOfOrNull { readings[it]?.exceptionOrNull() } ?: SmartThingsException(SmartThingsException.Kind.NETWORK)
                return SunriseOutcome.Failed(error)
            }
            return SunriseOutcome.Completed
        }
        val steps = DimRamp.plan(clock(), start.values.max(), target, request.minutes * MINUTE_MILLIS)
        val commander = DimLightCommander(lights, start)
        val runner = SunriseRunner(commander, clock, stillPending = { commander.remaining.isNotEmpty() })
        ConnLog.i(ConnLog.SUNRISE, "Bedtime dim started: ${start.size} lights, ${steps.size} steps")
        return when (val outcome = runner.run(steps)) {
            // Every light was switched off or set by hand: done, nothing went wrong.
            SunriseOutcome.NoLongerPending -> SunriseOutcome.Completed
            else -> outcome
        }
    }

    private companion object {
        const val MINUTE_MILLIS = 60_000L
        const val CAPABILITIES_TIMEOUT_MILLIS = 20_000L
        const val READ_TIMEOUT_MILLIS = 20_000L
    }
}
