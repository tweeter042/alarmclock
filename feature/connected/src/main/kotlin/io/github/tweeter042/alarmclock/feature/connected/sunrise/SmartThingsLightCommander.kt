package io.github.tweeter042.alarmclock.feature.connected.sunrise

import io.github.tweeter042.alarmclock.feature.connected.smartthings.DeviceCommandResult
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsController
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsCommands
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.StDevice
import kotlinx.serialization.json.JsonObject

/**
 * The commands of one ramp step for one light (pure).
 *
 * - The first step that reaches a light also switches it on (some bulbs ignore setLevel while off).
 * - Brightness only for dimmable lights (unknown capabilities count as dimmable); a light that
 *   only switches on and off is switched on at the alarm time, never half an hour early.
 * - Colour temperature only for lights known to support it (unless it failed for them before).
 */
internal object SunriseCommands {
    fun forStep(
        step: SunriseStep,
        last: Boolean,
        capabilities: Set<String>?,
        alreadyOn: Boolean,
        colourAllowed: Boolean,
        component: (String) -> String = { StDevice.MAIN },
    ): List<JsonObject> {
        val dimmable = capabilities?.contains(SmartThingsCommands.SWITCH_LEVEL) ?: true
        if (!dimmable) {
            return if (last && !alreadyOn) listOf(SmartThingsCommands.switch(true, component(SmartThingsCommands.SWITCH))) else emptyList()
        }
        return buildList {
            if (!alreadyOn) add(SmartThingsCommands.switch(true, component(SmartThingsCommands.SWITCH)))
            add(SmartThingsCommands.setLevel(step.levelPercent, component(SmartThingsCommands.SWITCH_LEVEL)))
            val kelvin = step.kelvin
            if (kelvin != null && colourAllowed && capabilities?.contains(SmartThingsCommands.COLOR_TEMPERATURE) == true) {
                add(SmartThingsCommands.setColorTemperature(kelvin, component(SmartThingsCommands.COLOR_TEMPERATURE)))
            }
        }
    }
}

/** Sends ramp steps to SmartThings lights, remembering which are on and which refuse colour. */
internal class SmartThingsLightCommander(
    private val controller: SmartThingsController,
    private val deviceIds: List<String>,
    private val capabilities: Map<String, Set<String>>,
) : LightCommander {
    private val switchedOn = HashSet<String>()
    private val noColour = HashSet<String>()

    override suspend fun send(step: SunriseStep, last: Boolean): StepResult {
        val results: List<DeviceCommandResult> = controller.command(deviceIds) { target ->
            SunriseCommands.forStep(
                step = step,
                last = last,
                capabilities = capabilities[target.id] ?: target.info?.capabilityIds,
                alreadyOn = target.id in switchedOn,
                colourAllowed = target.id !in noColour,
                component = target::component,
            )
        }
        var succeeded = 0
        var failed = 0
        var firstError: Throwable? = null
        var fatal: SmartThingsException? = null
        for (result in results) {
            val error = result.error
            if (error == null) {
                succeeded++
                switchedOn += result.deviceId
                continue
            }
            failed++
            if (firstError == null) firstError = error
            val st = error as? SmartThingsException
            if (st?.kind == SmartThingsException.Kind.UNSUPPORTED_COMMAND) noColour += result.deviceId
            if (st?.isAuthProblem == true) fatal = st
        }
        // A credentials problem affects every light: one is enough to stop.
        return StepResult(succeeded, failed, fatal = fatal?.takeIf { succeeded == 0 }, error = firstError)
    }
}
