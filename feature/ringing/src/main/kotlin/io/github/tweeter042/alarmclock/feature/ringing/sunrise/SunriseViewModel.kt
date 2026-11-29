package io.github.tweeter042.alarmclock.feature.ringing.sunrise

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingAppearance
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.ui.time.UiClock
import io.github.tweeter042.alarmclock.feature.ringing.logic.SunriseMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.CoroutineContext

/** What the sunrise screen shows. */
@Immutable
data class SunriseUiState(
    val alarmId: Long,
    /** The alarm time: the light is fully up then, and the screen closes. */
    val endAt: Long,
    val startAt: Long,
    val loading: Boolean = true,
    val label: String = "",
    val appearance: RingAppearance? = null,
    val maxBrightnessPercent: Int = 100,
    val warmToCool: Boolean = true,
    /** "Stop sunrise" was tapped: the engine is stopping it, then the screen closes. */
    val stopping: Boolean = false,
    /** The screen closes: the alarm rings, its time has come, the user stopped it or the request is invalid. */
    val finished: Boolean = false,
) {
    fun progress(now: Long): Float = SunriseMath.progress(now, startAt, endAt)

    fun brightness(now: Long): Float = SunriseMath.brightness(progress(now), maxBrightnessPercent)
}

/**
 * The sunrise before alarm [alarmId] rings at [occurrenceAt]: loads the alarm's sunrise settings
 * and closes the screen when a ring of that alarm starts, at the alarm time, or on "Stop sunrise".
 *
 * "Stop sunrise" goes through the engine ([AlarmEngine.stopSunrise]) in [commands] (the
 * application scope), so the stop completes even when the screen is gone.
 */
class SunriseViewModel(
    private val alarms: AlarmRepository,
    private val engine: AlarmEngine,
    alarmId: Long,
    occurrenceAt: Long,
    private val commands: CoroutineScope,
    private val clock: UiClock = UiClock.System,
    private val commandContext: CoroutineContext = Dispatchers.Main.immediate,
) : ViewModel() {

    private val mutableState = MutableStateFlow(initialState(alarmId, occurrenceAt))
    val state: StateFlow<SunriseUiState> = mutableState.asStateFlow()

    private var jobs: List<Job> = emptyList()

    init {
        start()
    }

    /** A new sunrise request (another alarm or occurrence) reached the open screen. */
    fun retarget(alarmId: Long, occurrenceAt: Long) {
        val current = mutableState.value
        if (current.alarmId == alarmId && current.endAt == occurrenceAt && !current.finished) return
        mutableState.value = initialState(alarmId, occurrenceAt)
        start()
    }

    /**
     * "Stop sunrise": the engine removes this sunrise's notification, never starts it again and
     * stops the light ramp (SmartThings); then the screen closes. The alarm still rings at its time.
     * The screen waits at most [STOP_WAIT_MILLIS] for the engine, and closes even if the engine fails.
     */
    fun stop() {
        val target = mutableState.value
        if (target.finished || target.stopping) return
        mutableState.update { if (it.isFor(target)) it.copy(stopping = true) else it }
        val stopping = commands.launch(commandContext) {
            try {
                engine.stopSunrise(target.alarmId, target.endAt)
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                Log.e(TAG, "The engine could not stop the sunrise", t)
            }
        }
        viewModelScope.launch {
            if (withTimeoutOrNull(STOP_WAIT_MILLIS) { stopping.join() } == null) Log.w(TAG, "Stopping the sunrise takes long; closing the screen")
            finish(target)
        }
    }

    private fun initialState(alarmId: Long, occurrenceAt: Long): SunriseUiState {
        val defaults = SunriseConfig()
        val valid = alarmId > 0 && occurrenceAt > 0 && clock.now() < occurrenceAt + STALE_MILLIS
        return SunriseUiState(
            alarmId = alarmId,
            endAt = occurrenceAt,
            startAt = SunriseMath.startAt(occurrenceAt, defaults.durationMinutes),
            maxBrightnessPercent = defaults.maxBrightnessPercent,
            warmToCool = defaults.warmToCool,
            finished = !valid,
        )
    }

    private fun start() {
        jobs.forEach { it.cancel() }
        val target = mutableState.value
        if (target.finished) return
        jobs = listOf(
            viewModelScope.launch { load(target) },
            viewModelScope.launch {
                // A ring of this alarm started: the ring screen takes over.
                engine.activeRing.first { ring ->
                    ring != null && ring.kind == RingKind.ALARM && ring.sourceId == target.alarmId &&
                        (ring.state == RingState.RINGING || ring.state == RingState.MISSION)
                }
                finish(target)
            },
            viewModelScope.launch {
                delay((target.endAt - clock.now()).coerceAtLeast(0L))
                finish(target)
            },
        )
    }

    private suspend fun load(target: SunriseUiState) {
        val alarm: Alarm? = try {
            withTimeoutOrNull(LOAD_TIMEOUT_MILLIS) { alarms.getAlarm(target.alarmId) }
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.w(TAG, "Sunrise alarm could not be loaded; using the default sunrise", t)
            null
        }
        val sunrise = alarm?.sunrise ?: SunriseConfig()
        mutableState.update { current ->
            if (!current.isFor(target)) {
                current
            } else {
                current.copy(
                    loading = false,
                    label = alarm?.label.orEmpty().trim(),
                    appearance = alarm?.appearance,
                    startAt = SunriseMath.startAt(target.endAt, sunrise.durationMinutes),
                    maxBrightnessPercent = sunrise.maxBrightnessPercent,
                    warmToCool = sunrise.warmToCool,
                )
            }
        }
    }

    private fun finish(target: SunriseUiState) {
        mutableState.update { current -> if (current.isFor(target)) current.copy(finished = true) else current }
    }

    /** The same sunrise (alarm and occurrence) as [other]. */
    private fun SunriseUiState.isFor(other: SunriseUiState): Boolean = alarmId == other.alarmId && endAt == other.endAt

    companion object {
        private const val TAG = "AlarmClock/Sunrise"
        private const val LOAD_TIMEOUT_MILLIS = 2_500L

        /** "Stop sunrise" closes the screen once the engine has stopped it, or after this at the latest. */
        internal const val STOP_WAIT_MILLIS = 2_000L

        /** A sunrise request for an alarm time this far in the past is ignored. */
        private const val STALE_MILLIS = 60_000L

        fun factory(graph: AppGraph, alarmId: Long, occurrenceAt: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer { SunriseViewModel(graph.alarms, graph.engine, alarmId, occurrenceAt, graph.appScope) }
        }
    }
}
