package io.github.tweeter042.alarmclock.feature.ringing.logic

import androidx.compose.runtime.Immutable
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.service.Briefing
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.entity.MorningRoutineItem

/** Timings of the ring screen (overridable in tests). */
data class RingTimings(
    /** How long a full-screen intent waits for the engine to publish its ring. */
    val waitForRingMillis: Long = 5_000L,
    /** How long "Snoozed until …" stays on screen after a snooze. */
    val snoozeConfirmationMillis: Long = 2_500L,
    /** The same with a screen reader, so the confirmation can be heard in full. */
    val snoozeConfirmationAccessibleMillis: Long = 7_000L,
    /** The morning briefing never blocks the screen: after this it shows what it has. */
    val briefingTimeoutMillis: Long = 8_000L,
    /** Cached data (weather, checklist) that takes longer than this is skipped. */
    val cacheTimeoutMillis: Long = 2_000L,
)

/**
 * What the ring screen remembers on top of the engine's state (owned by the ViewModel, so it
 * survives configuration changes). Pure data; [RingPresenter] maps it to the UI.
 */
@Immutable
data class RingScreenSession(
    /** The ring the last (full-screen) intent asked for. */
    val requestedRingId: String? = null,
    /** The engine has published [requestedRingId] at least once since it was requested. */
    val seenRequested: Boolean = false,
    /** [RingTimings.waitForRingMillis] passed without the requested ring appearing. */
    val waitExpired: Boolean = false,
    /** Rings whose missions were started to snooze (SnoozeMode.MISSION_TO_SNOOZE). */
    val missionsForSnooze: Set<String> = emptySet(),
    /** A ring that was just snoozed while shown here: "Snoozed until …" is confirmed briefly. */
    val snoozeConfirmation: SnoozeConfirmation? = null,
    /** The user dismissed an alarm here and it wants the morning screen. */
    val afterDismiss: AfterDismissRequest? = null,
    /** The user closed the screen (Close, All done, Keep snoozing). */
    val closed: Boolean = false,
)

/** [ring] as it was snoozed; it rings again at [until]. */
@Immutable
data class SnoozeConfirmation(val ring: ActiveRing, val until: Long)

/** [ring] was dismissed by the user at [dismissedAt] ([hourOfDay] local) and wants the morning screen. */
@Immutable
data class AfterDismissRequest(val ring: ActiveRing, val dismissedAt: Long, val hourOfDay: Int)

/** Data of the morning screen, loaded by the ViewModel (cached data first, never blocking). */
@Immutable
data class MorningData(
    /** Enabled checklist items in order; null = still loading. */
    val routineItems: List<MorningRoutineItem>? = null,
    /** Ids of the checklist items ticked off this morning. */
    val ticked: Set<Long> = emptySet(),
    /** The composed briefing, once it arrived. */
    val briefing: Briefing? = null,
    val briefingLoading: Boolean = false,
    /** Quote of the day (instant, offline) until the briefing brings its own. */
    val quote: Quote? = null,
)

/** The alarm sounds and wants the screen: RINGING, MISSION, or an awake-check prompt that is due. */
val ActiveRing.isSounding: Boolean
    get() = state == RingState.RINGING || state == RingState.MISSION ||
        (state == RingState.AWAKE_CHECK && awakePromptShowing)

/** Rings that end in the morning screen when the user dismisses them (not naps, tests, timers or location alarms). */
object AfterDismissPolicy {
    fun qualifies(ring: ActiveRing): Boolean = ring.kind == RingKind.ALARM || ring.kind == RingKind.CALENDAR
}
