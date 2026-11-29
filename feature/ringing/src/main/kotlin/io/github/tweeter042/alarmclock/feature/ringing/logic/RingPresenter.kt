package io.github.tweeter042.alarmclock.feature.ringing.logic

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozePolicy
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings

/** Everything [RingPresenter] maps to the UI. */
data class RingPresenterInput(
    /** `AlarmEngine.observeRings()`: the current ring first, then the waiting and the parked ones. */
    val rings: List<ActiveRing>,
    val session: RingScreenSession,
    val settings: AppSettings,
    /** `WeatherProvider.cached()`, read when the screen opened. */
    val cachedWeather: WeatherSnapshot?,
    val morning: MorningData,
)

/**
 * Maps the engine's rings, the screen's own session and the settings to [RingUiState]. Pure.
 * Which ring the screen is about comes from [RingSelection].
 *
 * Priorities:
 * 1. The sounding ring always wins (whichever ring the intent asked for): the awake-check prompt,
 *    a timer, a mission, or the ringing alarm.
 * 2. Once the user closed the screen, nothing else is shown.
 * 3. "Snoozed until …" right after a snooze.
 * 4. The morning screen for an alarm the user dismissed here (or close, opening the alarm's app,
 *    when it has nothing to show).
 * 5. A snoozed ring the screen was opened for (from its notification), current or not: offer
 *    "Dismiss now".
 * 6. Waiting up to [RingTimings.waitForRingMillis] for the requested ring to appear; then close.
 */
object RingPresenter {

    fun present(input: RingPresenterInput): RingUiState {
        val session = input.session
        val selection = RingSelection.of(input.rings, session.requestedRingId)
        selection.sounding?.let { return sounding(it, input) }
        if (session.closed) return RingUiState.Finished()
        session.snoozeConfirmation?.let { confirmation ->
            return snoozed(confirmation.ring, confirmation.until, confirmation = true)
        }
        session.afterDismiss?.let { request -> return afterDismiss(request, input.rings.ringWithId(request.ring.ringId), input) }
        val requested = selection.requested
        if (requested != null && requested.state == RingState.SNOOZED) {
            return snoozed(requested, requested.snoozedUntil ?: requested.startedAt, confirmation = false)
        }
        val stillArriving = session.requestedRingId != null && requested == null && !session.seenRequested && !session.waitExpired
        return if (stillArriving) RingUiState.Waiting else RingUiState.Finished()
    }

    // --- sounding rings ---------------------------------------------------------------------------

    private fun sounding(ring: ActiveRing, input: RingPresenterInput): RingUiState {
        val header = header(ring)
        val missions = ring.alarm.missions
        return when {
            ring.state == RingState.AWAKE_CHECK -> {
                val seconds = ring.alarm.awakeCheck.responseSeconds.coerceAtLeast(1)
                RingUiState.AwakeCheck(header, deadlineAt = ring.startedAt + seconds * 1_000L, responseSeconds = seconds)
            }
            ring.kind == RingKind.TIMER -> RingUiState.Timer(header, endedAt = ring.occurrenceAt)
            ring.state == RingState.MISSION && missions.isNotEmpty() -> {
                val index = ring.currentMissionIndex.coerceIn(0, missions.lastIndex)
                val mission = missions[index]
                RingUiState.Mission(
                    header = header,
                    index = index,
                    count = missions.size,
                    mission = mission,
                    difficulty = SnoozePolicy.effectiveDifficulty(ring.alarm, mission, ring.snoozeCount),
                    forSnooze = ring.ringId in input.session.missionsForSnooze,
                    snoozeMinutes = SnoozePolicy.nextDurationMinutes(ring.alarm.snooze, ring.snoozeCount),
                )
            }
            else -> RingUiState.Ringing(
                header = header,
                showDate = ring.alarm.appearance.showDate,
                weather = weather(ring, input),
                snooze = snooze(ring),
                dismiss = DismissUi(missions = missions.map { it.type }, slide = ring.alarm.dismiss.slideToDismiss),
            )
        }
    }

    /** The snooze button: enabled, or disabled with the reason. */
    fun snooze(ring: ActiveRing): SnoozeUi {
        val config = ring.alarm.snooze
        val block = when {
            !config.enabled -> SnoozeBlock.OFF
            config.maxCount > 0 && ring.snoozeCount >= config.maxCount -> SnoozeBlock.LIMIT_REACHED
            else -> null
        }
        return SnoozeUi(
            enabled = block == null,
            block = block,
            minutes = SnoozePolicy.nextDurationMinutes(config, ring.snoozeCount),
            left = if (config.enabled && config.maxCount > 0) (config.maxCount - ring.snoozeCount).coerceAtLeast(0) else null,
            viaMissions = SnoozePolicy.missionsRequiredToSnooze(ring.alarm),
        )
    }

    private fun weather(ring: ActiveRing, input: RingPresenterInput): WeatherUi? {
        val snapshot = input.cachedWeather ?: return null
        if (!ring.alarm.appearance.showWeather || !input.settings.weather.enabled) return null
        return WeatherUi(snapshot, input.settings.region.temperatureUnit)
    }

    // --- snoozed ------------------------------------------------------------------------------

    private fun snoozed(ring: ActiveRing, until: Long, confirmation: Boolean): RingUiState.Snoozed =
        RingUiState.Snoozed(
            header = header(ring),
            until = until,
            snoozeCount = ring.snoozeCount,
            confirmation = confirmation,
            dismissStartsMission = ring.hasMissions && ring.kind != RingKind.TIMER,
        )

    // --- the morning screen ---------------------------------------------------------------------

    /** [live]: the dismissed ring as the engine holds it now (its awake check), or null once it is over. */
    private fun afterDismiss(request: AfterDismissRequest, live: ActiveRing?, input: RingPresenterInput): RingUiState {
        val ring = request.ring
        val config = ring.alarm.afterDismiss
        val morning = input.morning
        val settings = input.settings

        val routineWanted = config.showMorningRoutine && settings.morning.routineEnabled
        val items = morning.routineItems
        // The checklist decides whether there is anything to show: wait for it (it loads in milliseconds).
        if (routineWanted && items == null) return RingUiState.Waiting
        val routine = if (routineWanted && !items.isNullOrEmpty()) {
            RoutineUi(items.map { RoutineItemUi(it.id, it.text, done = it.id in morning.ticked) })
        } else {
            null
        }

        val briefing = if (config.showBriefingCard) briefing(input) else null
        if (routine == null && briefing == null) return RingUiState.Finished(openApp = config.openApp)

        val awakeCheckAt = live
            ?.takeIf { it.state == RingState.AWAKE_CHECK && !it.awakePromptShowing }
            ?.awakeCheckDueAt
        return RingUiState.AfterDismiss(
            header = header(ring),
            greeting = Greeting.forHour(request.hourOfDay),
            dismissedAt = request.dismissedAt,
            awakeCheckAt = awakeCheckAt,
            briefing = briefing,
            routine = routine,
            openApp = config.openApp,
        )
    }

    private fun briefing(input: RingPresenterInput): BriefingUi {
        val settings = input.settings
        val composed = input.morning.briefing
        val snapshot = composed?.weather ?: input.cachedWeather?.takeIf { settings.weather.enabled }
        val quote = composed?.quote ?: input.morning.quote?.takeIf { settings.morning.quotesEnabled }
        return BriefingUi(
            loading = input.morning.briefingLoading,
            weather = snapshot?.let { WeatherUi(it, settings.region.temperatureUnit) },
            events = composed?.events,
            quote = quote,
            headlines = composed?.headlines.orEmpty(),
            calendarReadable = composed?.eventsAvailable ?: true,
        )
    }

    private fun header(ring: ActiveRing) = RingHeader(
        ringId = ring.ringId,
        kind = ring.kind,
        label = ring.label.trim(),
        appearance = ring.alarm.appearance,
    )
}
