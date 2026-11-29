package io.github.tweeter042.alarmclock.feature.ringing.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozePolicy
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.RoutineRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.BriefingComposer
import io.github.tweeter042.alarmclock.core.model.service.QuoteProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.ui.time.UiClock
import io.github.tweeter042.alarmclock.feature.ringing.logic.AfterDismissPolicy
import io.github.tweeter042.alarmclock.feature.ringing.logic.AfterDismissRequest
import io.github.tweeter042.alarmclock.feature.ringing.logic.MorningData
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingPresenter
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingPresenterInput
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingScreenSession
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingTimings
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingUiState
import io.github.tweeter042.alarmclock.feature.ringing.logic.SnoozeConfirmation
import io.github.tweeter042.alarmclock.feature.ringing.logic.VolumeKeyAction
import io.github.tweeter042.alarmclock.feature.ringing.logic.VolumeKeyPolicy
import io.github.tweeter042.alarmclock.feature.ringing.logic.isSounding
import io.github.tweeter042.alarmclock.feature.ringing.logic.ringWithId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext

/**
 * The ring screen's state holder: follows every ring the engine holds ([AlarmEngine.observeRings]:
 * the sounding ring always, otherwise the ring the screen was opened for, current or not), keeps
 * what the screen itself has to remember ([RingScreenSession]), loads the morning screen's data
 * and sends the user's answers to the engine. [state] is computed by the pure [RingPresenter].
 *
 * Engine commands run in [commands] (the application scope) so that a dismissal still completes
 * when the screen closes right after it. Every integration call (weather, briefing, quotes,
 * checklist) is bounded by a timeout and can never break the ring screen.
 *
 * @param initialRingId the ring the launching intent asked for (EXTRA_RING_ID).
 */
class RingViewModel(
    private val engine: AlarmEngine,
    settings: SettingsRepository,
    private val weather: WeatherProvider,
    private val briefing: BriefingComposer,
    private val quotes: QuoteProvider,
    routine: RoutineRepository,
    private val commands: CoroutineScope,
    initialRingId: String?,
    private val clock: UiClock = UiClock.System,
    private val timings: RingTimings = RingTimings(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val commandContext: CoroutineContext = Dispatchers.Main.immediate,
) : ViewModel() {

    /**
     * The engine's rings, current first. Starts from what the engine knows synchronously (the
     * current ring and the requested one), so that the very first [state] agrees with the session.
     * Should the engine's list ever fail, the screen falls back to the current ring alone.
     */
    private val rings: StateFlow<List<ActiveRing>>

    // The request is part of the very first state: [state] starts collecting during construction
    // and must never see "nothing requested" (that would close the screen at once).
    private val session: MutableStateFlow<RingScreenSession>

    init {
        val known = knownRings(initialRingId)
        session = MutableStateFlow(
            RingScreenSession(requestedRingId = initialRingId, seenRequested = known.ringWithId(initialRingId) != null),
        )
        rings = flow { emitAll(engine.observeRings()) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "The engine's rings are unavailable; following the current ring", error)
                emitAll(engine.activeRing.map { listOfNotNull(it) })
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, known)
    }

    private val morning = MutableStateFlow(MorningData())
    private val cachedWeather = MutableStateFlow<WeatherSnapshot?>(null)

    private val settingsState: StateFlow<AppSettings> = settings.settings
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Settings unavailable; using defaults", error)
            emit(AppSettings())
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    /** What the screen shows. */
    val state: StateFlow<RingUiState> = combine(rings, session, settingsState, cachedWeather, morning) { all, s, st, w, m ->
        RingPresenter.present(RingPresenterInput(all, s, st, w, m))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RingUiState.Waiting)

    /** A screen reader is on: confirmations stay long enough to be heard. Set by the activity. */
    var screenReaderOn: Boolean = false

    private var lastSeen: List<ActiveRing> = emptyList()
    private var waitJob: Job? = null
    private var confirmationJob: Job? = null
    private var morningJobs: List<Job> = emptyList()
    /** (ring id, mission index) whose completion was sent to the engine; guards against double reports. */
    private val solving = AtomicReference<Pair<String, Int>?>(null)

    init {
        if (initialRingId != null && !session.value.seenRequested) waitFor(initialRingId)
        viewModelScope.launch { rings.collect(::observe) }
        viewModelScope.launch { loadCachedWeather() }
        observeRoutine(routine)
    }

    // --- requests -------------------------------------------------------------------------------

    /** A (new) intent asked for [ringId]. Repeating the current request changes nothing. */
    fun request(ringId: String?) {
        val current = session.value
        if (ringId != null && ringId == current.requestedRingId && !current.closed) return
        waitJob?.cancel()
        // Seen only once the rings the presenter works with have it (they may lag the engine a moment).
        val seen = rings.value.ringWithId(ringId) != null
        session.update { it.copy(requestedRingId = ringId, seenRequested = seen, waitExpired = false, closed = false) }
        if (ringId != null && !seen) waitFor(ringId)
    }

    /** What the engine knows synchronously: the current ring, and [ringId] if that is another ring. */
    private fun knownRings(ringId: String?): List<ActiveRing> {
        val current = engine.activeRing.value
        val requested = ringId?.takeIf { it != current?.ringId }?.let(engine::ring)
        return listOfNotNull(current, requested)
    }

    /** Gives the engine [RingTimings.waitForRingMillis] to publish [ringId]. */
    private fun waitFor(ringId: String) {
        waitJob?.cancel()
        waitJob = viewModelScope.launch {
            delay(timings.waitForRingMillis)
            session.update { s -> if (s.requestedRingId == ringId && !s.seenRequested) s.copy(waitExpired = true) else s }
        }
    }

    // --- engine state ---------------------------------------------------------------------------

    /** What the engine's rings did since the last emission (by ring id, wherever each ring is in the list). */
    private fun observe(all: List<ActiveRing>) {
        val previous = lastSeen
        lastSeen = all
        solving.get()?.let { (id, index) ->
            val ring = all.ringWithId(id)
            if (ring == null || ring.state != RingState.MISSION || ring.currentMissionIndex != index) solving.set(null)
        }
        // The ring that sounded is the one this screen showed (a sounding ring always is).
        val shown = previous.firstOrNull()?.takeIf { it.isSounding }
        val now = clock.now()
        updateSession { s ->
            var next = s
            if (!s.seenRequested && all.ringWithId(s.requestedRingId) != null) next = next.copy(seenRequested = true)
            for (ring in all) {
                val before = previous.ringWithId(ring.ringId) ?: continue
                // Missions left (back, idle timeout): a pending "snooze after the missions" is gone.
                if (before.state == RingState.MISSION && ring.state == RingState.RINGING) {
                    next = next.copy(missionsForSnooze = next.missionsForSnooze - ring.ringId)
                }
                // The ring shown here was snoozed (button, volume key, watch, flip, ring timeout, missions).
                if (before.ringId == shown?.ringId && ring.state == RingState.SNOOZED) {
                    next = withSnoozeConfirmation(next, ring, ring.snoozedUntil ?: now)
                }
            }
            next
        }
    }

    /**
     * Updates the session; a newly added snooze confirmation closes the screen after a moment.
     * While another ring sounds (it takes the screen over), a snooze confirmation is obsolete.
     */
    private fun updateSession(transform: (RingScreenSession) -> RingScreenSession) {
        val before = session.value.snoozeConfirmation
        session.update { s ->
            val next = transform(s)
            val confirmed = next.snoozeConfirmation?.ring?.ringId
            val sounding = engine.activeRing.value?.takeIf { it.isSounding }?.ringId
            if (confirmed != null && sounding != null && sounding != confirmed) next.copy(snoozeConfirmation = null) else next
        }
        val after = session.value.snoozeConfirmation
        if (after != null && after.ring.ringId != before?.ring?.ringId) expireConfirmation(after.ring.ringId)
    }

    private fun expireConfirmation(ringId: String) {
        confirmationJob?.cancel()
        confirmationJob = viewModelScope.launch {
            delay(if (screenReaderOn) timings.snoozeConfirmationAccessibleMillis else timings.snoozeConfirmationMillis)
            session.update { current ->
                if (current.snoozeConfirmation?.ring?.ringId != ringId) {
                    current
                } else {
                    // Close unless the morning screen of an earlier dismissal is still waiting.
                    current.copy(snoozeConfirmation = null, closed = current.closed || current.afterDismiss == null)
                }
            }
        }
    }

    // --- ringing --------------------------------------------------------------------------------

    /** Snooze; with SnoozeMode.MISSION_TO_SNOOZE the engine refuses and the missions start instead. Timers: +1 minute. */
    fun snooze(ringId: String) {
        val ring = engine.ring(ringId)?.takeIf { it.state == RingState.RINGING } ?: return
        if (ring.kind == RingKind.TIMER) {
            command("add a minute") { engine.snooze(ringId) }
            return
        }
        if (!SnoozePolicy.canSnooze(ring.alarm.snooze, ring.snoozeCount)) return
        command("snooze") {
            if (engine.snooze(ringId)) {
                val snoozed = engine.ring(ringId)?.takeIf { it.state == RingState.SNOOZED }
                val until = snoozed?.snoozedUntil
                    ?: (clock.now() + SnoozePolicy.nextDurationMinutes(ring.alarm.snooze, ring.snoozeCount) * MINUTE)
                val shown = snoozed ?: ring.copy(state = RingState.SNOOZED, snoozeCount = ring.snoozeCount + 1, snoozedUntil = until)
                updateSession { withSnoozeConfirmation(it, shown, until) }
            } else if (SnoozePolicy.missionsRequiredToSnooze(ring.alarm)) {
                engine.startMission(ringId)
                session.update { it.copy(missionsForSnooze = it.missionsForSnooze + ringId) }
            }
        }
    }

    /**
     * Dismiss (ringing or snoozed ring, current or not). Alarms with missions start them instead;
     * the last completed mission dismisses. Timers stop.
     */
    fun dismiss(ringId: String) {
        val ring = engine.ring(ringId) ?: return
        when {
            ring.kind == RingKind.TIMER -> command("stop the timer") { engine.dismiss(ringId) }
            ring.state != RingState.RINGING && ring.state != RingState.SNOOZED -> Unit
            ring.hasMissions -> command("start the missions") { engine.startMission(ringId) }
            else -> {
                val request = prepareMorning(ring)
                command("dismiss", onFailure = { forgetMorning(request) }) { engine.dismiss(ringId) }
            }
        }
    }

    fun confirmAwake(ringId: String) {
        engine.ring(ringId)?.takeIf { it.state == RingState.AWAKE_CHECK } ?: return
        command("confirm awake") { engine.confirmAwake(ringId) }
    }

    // --- missions -------------------------------------------------------------------------------

    fun missionInteraction(ringId: String) {
        try {
            engine.onMissionInteraction(ringId)
        } catch (t: Throwable) {
            Log.w(TAG, "Mission interaction not delivered", t)
        }
    }

    /** The mission at [index] was solved; the last one dismisses (or snoozes, for snooze missions). */
    fun missionSolved(ringId: String, index: Int) {
        val ring = engine.ring(ringId)?.takeIf { it.state == RingState.MISSION } ?: return
        val missions = ring.alarm.missions
        if (missions.isEmpty() || index != ring.currentMissionIndex.coerceIn(0, missions.lastIndex)) return
        val key = ringId to index
        if (solving.getAndSet(key) == key) return
        val last = index >= missions.lastIndex
        val request = if (last && ringId !in session.value.missionsForSnooze) prepareMorning(ring) else null
        command("complete the mission", onFailure = {
            solving.compareAndSet(key, null)
            forgetMorning(request)
        }) { engine.completeMission(ringId) }
    }

    /** Back from a mission to the ring view (full volume again). */
    fun abandonMission(ringId: String) {
        engine.ring(ringId)?.takeIf { it.state == RingState.MISSION } ?: return
        session.update { it.copy(missionsForSnooze = it.missionsForSnooze - ringId) }
        command("leave the mission") { engine.abandonMission(ringId) }
    }

    // --- hardware keys and leaving --------------------------------------------------------------

    /** What a volume key does right now. */
    fun volumeKeyAction(): VolumeKeyAction = VolumeKeyPolicy.resolve(engine.activeRing.value)

    fun onVolumeKey(action: VolumeKeyAction) {
        val ring = engine.activeRing.value ?: return
        when (action) {
            VolumeKeyAction.SNOOZE, VolumeKeyAction.SNOOZE_WITH_MISSIONS -> snooze(ring.ringId)
            VolumeKeyAction.DISMISS, VolumeKeyAction.START_MISSION -> dismiss(ring.ringId)
            VolumeKeyAction.PASS_THROUGH, VolumeKeyAction.CONSUME -> Unit
        }
    }

    /**
     * The screen is no longer visible while the display is on (Home, Recents, another app): a
     * running mission is left (full volume again; anti-cheat restarts the missions). With
     * anti-cheat the engine brings the screen back at once ([AlarmEngine.reannounceRing]: its ring
     * notification is posted anew, and its full-screen intent opens this screen while the phone is
     * locked, or shows a heads-up while it is in use). Returns that ring's id, which the screen
     * keeps bringing back every time the display turns on ([onDisplayOn]), or null.
     */
    fun onScreenLeft(): String? {
        val ring = engine.activeRing.value?.takeIf { it.isSounding } ?: return null
        if (ring.state == RingState.MISSION) abandonMission(ring.ringId)
        val antiCheat = ring.alarm.dismiss.antiCheat && ring.kind != RingKind.TIMER && ring.state != RingState.AWAKE_CHECK
        if (!antiCheat) return null
        reannounce(ring.ringId)
        return ring.ringId
    }

    /**
     * The display turned on while the screen was away: anti-cheat brings [ringId] back again if it
     * still rings. Returns false once there is nothing left to bring back.
     */
    fun onDisplayOn(ringId: String): Boolean {
        if (!stillRinging(ringId)) return false
        reannounce(ringId)
        return true
    }

    /** True while [ringId] still rings or runs its missions (anti-cheat keeps bringing it back). */
    fun stillRinging(ringId: String): Boolean =
        engine.activeRing.value?.let { it.ringId == ringId && (it.state == RingState.RINGING || it.state == RingState.MISSION) } == true

    /** Non-blocking; the alarm keeps ringing whatever happens here. */
    private fun reannounce(ringId: String) {
        try {
            engine.reannounceRing(ringId)
        } catch (t: Throwable) {
            Log.w(TAG, "The ring screen could not be brought back", t)
        }
    }

    // --- morning screen -------------------------------------------------------------------------

    fun toggleRoutineItem(itemId: Long) {
        morning.update { it.copy(ticked = if (itemId in it.ticked) it.ticked - itemId else it.ticked + itemId) }
    }

    /** Close, All done, Keep snoozing. */
    fun close() {
        session.update { it.copy(closed = true) }
    }

    private fun prepareMorning(ring: ActiveRing): AfterDismissRequest? {
        if (!AfterDismissPolicy.qualifies(ring)) return null
        val now = clock.now()
        val request = AfterDismissRequest(ring, now, Instant.ofEpochMilli(now).atZone(clock.zone()).hour)
        session.update { it.copy(afterDismiss = request) }
        loadMorning(ring, now)
        return request
    }

    private fun forgetMorning(request: AfterDismissRequest?) {
        if (request == null) return
        session.update { s -> if (s.afterDismiss === request) s.copy(afterDismiss = null) else s }
    }

    private fun loadMorning(ring: ActiveRing, now: Long) {
        morningJobs.forEach { it.cancel() }
        val settings = settingsState.value
        val language = settings.region.language.tag
        val jobs = mutableListOf<Job>()
        if (settings.morning.quotesEnabled) {
            jobs += viewModelScope.launch {
                val today = Instant.ofEpochMilli(now).atZone(clock.zone()).toLocalDate()
                val quote = guarded("quote of the day") {
                    withTimeoutOrNull(timings.cacheTimeoutMillis) { withContext(io) { quotes.quoteOfTheDay(today, language) } }
                }
                if (quote != null) morning.update { it.copy(quote = quote) }
            }
        }
        if (ring.alarm.afterDismiss.showBriefingCard) {
            morning.update { it.copy(briefingLoading = true) }
            jobs += viewModelScope.launch {
                try {
                    val composed = guarded("briefing") {
                        withTimeoutOrNull(timings.briefingTimeoutMillis) { withContext(io) { briefing.compose(ring.alarm, now, language) } }
                    }
                    morning.update { it.copy(briefing = composed ?: it.briefing) }
                } finally {
                    morning.update { it.copy(briefingLoading = false) }
                }
            }
        }
        morningJobs = jobs
    }

    // --- cached data ----------------------------------------------------------------------------

    private suspend fun loadCachedWeather() {
        cachedWeather.value = guarded("cached weather") {
            withTimeoutOrNull(timings.cacheTimeoutMillis) { withContext(io) { weather.cached() } }
        }
    }

    private fun observeRoutine(repository: RoutineRepository) {
        viewModelScope.launch {
            val fallback = launch {
                delay(timings.cacheTimeoutMillis)
                morning.update { if (it.routineItems == null) it.copy(routineItems = emptyList()) else it }
            }
            repository.observeItems()
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Morning routine unavailable", error)
                    emit(emptyList())
                }
                .collect { items ->
                    fallback.cancel()
                    val enabled = items.filter { it.enabled }.sortedWith(compareBy({ it.sortOrder }, { it.id }))
                    morning.update { it.copy(routineItems = enabled) }
                }
        }
    }

    // --- helpers --------------------------------------------------------------------------------

    private fun command(what: String, onFailure: () -> Unit = {}, block: suspend () -> Unit) {
        commands.launch(commandContext) {
            try {
                block()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                Log.e(TAG, "Could not $what", t)
                onFailure()
            }
        }
    }

    private suspend fun <T> guarded(what: String, block: suspend () -> T?): T? = try {
        block()
    } catch (c: CancellationException) {
        throw c
    } catch (t: Throwable) {
        Log.w(TAG, "Could not load the $what", t)
        null
    }

    companion object {
        private const val TAG = "AlarmClock/Ring"
        private const val MINUTE = 60_000L

        /** [ring] was snoozed until [until]: confirm it (once) and forget its snooze missions. */
        internal fun withSnoozeConfirmation(s: RingScreenSession, ring: ActiveRing, until: Long): RingScreenSession {
            if (s.snoozeConfirmation?.ring?.ringId == ring.ringId) return s
            return s.copy(snoozeConfirmation = SnoozeConfirmation(ring, until), missionsForSnooze = s.missionsForSnooze - ring.ringId)
        }

        fun factory(graph: AppGraph, initialRingId: String?): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                RingViewModel(
                    engine = graph.engine,
                    settings = graph.settings,
                    weather = graph.weather,
                    briefing = graph.briefing,
                    quotes = graph.quotes,
                    routine = graph.routine,
                    commands = graph.appScope,
                    initialRingId = initialRingId,
                )
            }
        }
    }
}
