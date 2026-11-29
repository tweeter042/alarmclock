package io.github.tweeter042.alarmclock.feature.connected.sunrise

import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** What one step did across the lights. */
internal data class StepResult(
    val succeeded: Int,
    val failed: Int,
    /** A failure no later step can fix (credentials, SmartThings switched off). */
    val fatal: SmartThingsException? = null,
    /** The first failure of this step, if any. */
    val error: Throwable? = null,
)

/** Sends one ramp step to the lights. */
internal fun interface LightCommander {
    /** [last] = the alarm time (non-dimmable lights switch on only then). */
    suspend fun send(step: SunriseStep, last: Boolean): StepResult
}

/** How a sunrise ended. */
internal sealed interface SunriseOutcome {
    /** Reached the maximum (at the alarm time, or early because the alarm started ringing). */
    data object Completed : SunriseOutcome

    /**
     * Stopped: the occurrence no longer rings (dismissed in advance, skipped, disabled, deleted) or
     * the user stopped its sunrise. The lights stay as they are.
     */
    data object NoLongerPending : SunriseOutcome

    /** SmartThings could not be used (credentials, or several steps in a row failed everywhere). */
    data class Failed(val error: Throwable) : SunriseOutcome
}

/**
 * Plays a [SunriseRamp] plan on the lights (pure apart from [commander]; time comes from [clock]
 * and coroutine delays, so tests run it on virtual time).
 *
 * - Waits for each step's time; [finishNow] jumps straight to the last step (the alarm started
 *   ringing early, e.g. smart wake).
 * - Before each step checks [stillPending] (the occurrence may have been dismissed in advance).
 * - Credential problems end the ramp at once; otherwise [MAX_FAILED_STEPS] steps in a row that
 *   reached no light end it. Single failures are skipped (the next step catches up).
 */
internal class SunriseRunner(
    private val commander: LightCommander,
    private val clock: () -> Long,
    private val stillPending: suspend () -> Boolean,
) {
    val finishNow = MutableStateFlow(false)

    suspend fun run(steps: List<SunriseStep>): SunriseOutcome {
        if (steps.isEmpty()) return SunriseOutcome.Completed
        var failedInRow = 0
        var anyReached = false
        var lastError: Throwable = SmartThingsException(SmartThingsException.Kind.NETWORK)
        var index = 0
        while (index < steps.size) {
            val wait = steps[index].at - clock()
            if (wait > 0 && !finishNow.value) {
                withTimeoutOrNull(wait) { finishNow.first { it } }
            }
            if (finishNow.value) index = steps.lastIndex
            if (!stillPending()) return SunriseOutcome.NoLongerPending
            val result = commander.send(steps[index], last = index == steps.lastIndex)
            result.fatal?.let { return SunriseOutcome.Failed(it) }
            result.error?.let { lastError = it }
            if (result.succeeded == 0 && result.failed > 0) {
                failedInRow++
                if (failedInRow >= MAX_FAILED_STEPS) return SunriseOutcome.Failed(lastError)
            } else {
                failedInRow = 0
                anyReached = true
            }
            index++
        }
        return if (anyReached || failedInRow == 0) SunriseOutcome.Completed else SunriseOutcome.Failed(lastError)
    }

    companion object {
        const val MAX_FAILED_STEPS = 3
    }
}
