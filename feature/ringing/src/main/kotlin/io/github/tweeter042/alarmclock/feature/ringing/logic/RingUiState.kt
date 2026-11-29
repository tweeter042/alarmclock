package io.github.tweeter042.alarmclock.feature.ringing.logic

import androidx.compose.runtime.Immutable
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.RingAppearance
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit

/** What the ring screen shows. Produced by [RingPresenter] (pure), rendered by `ui/RingScreen`. */
@Immutable
sealed interface RingUiState {

    /** Theme of the ring being shown (alarm theme → ring-screen theme → app theme); null = settings. */
    val appearance: RingAppearance? get() = null

    /** The alarm is sounding: hardware volume keys belong to the ring and back does nothing. */
    val sounding: Boolean get() = false

    /**
     * The full-screen intent arrived before the engine published its ring (a few milliseconds,
     * at most [RingTimings.waitForRingMillis]); also while the morning screen's checklist loads.
     * Only the window background is drawn.
     */
    data object Waiting : RingUiState

    /** Nothing (left) to show: the activity finishes, after opening [openApp] if set. */
    data class Finished(val openApp: OpenAppTarget? = null) : RingUiState

    /** The alarm is ringing: hero clock, date, label, weather, snooze and dismiss. */
    data class Ringing(
        val header: RingHeader,
        val showDate: Boolean,
        val weather: WeatherUi?,
        val snooze: SnoozeUi,
        val dismiss: DismissUi,
    ) : RingUiState {
        override val appearance: RingAppearance get() = header.appearance
        override val sounding: Boolean get() = true
    }

    /** One of the alarm's wake-up missions (sound ducked while the user works on it). */
    data class Mission(
        val header: RingHeader,
        /** 0-based position of [mission] in the alarm's list. */
        val index: Int,
        val count: Int,
        val mission: MissionConfig,
        /** Difficulty after snoozes ([io.github.tweeter042.alarmclock.core.model.alarm.SnoozePolicy.effectiveDifficulty]). */
        val difficulty: MissionDifficulty,
        /** The missions were started to snooze (SnoozeMode.MISSION_TO_SNOOZE), not to dismiss. */
        val forSnooze: Boolean,
        /** Length of the snooze the missions unlock (shown with [forSnooze]). */
        val snoozeMinutes: Int,
    ) : RingUiState {
        override val appearance: RingAppearance get() = header.appearance
        override val sounding: Boolean get() = true
    }

    /** "Are you awake?" after a dismissal; the full alarm returns at [deadlineAt] without an answer. */
    data class AwakeCheck(
        val header: RingHeader,
        val deadlineAt: Long,
        val responseSeconds: Int,
    ) : RingUiState {
        override val appearance: RingAppearance get() = header.appearance
        override val sounding: Boolean get() = true
    }

    /** A timer ended at [endedAt]: "+1 min" or Stop. */
    data class Timer(
        val header: RingHeader,
        val endedAt: Long,
    ) : RingUiState {
        override val appearance: RingAppearance get() = header.appearance
        override val sounding: Boolean get() = true
    }

    /**
     * A snoozed ring. [confirmation] = it was just snoozed while this screen showed it (a short
     * confirmation, then the screen closes); otherwise the screen was opened for a ring that is
     * already snoozed (from its notification) and offers to dismiss it now.
     */
    data class Snoozed(
        val header: RingHeader,
        val until: Long,
        val snoozeCount: Int,
        val confirmation: Boolean,
        /** Dismissing needs the alarm's missions first. */
        val dismissStartsMission: Boolean,
    ) : RingUiState {
        override val appearance: RingAppearance get() = header.appearance
    }

    /** The morning screen after the user dismissed an alarm here. */
    data class AfterDismiss(
        val header: RingHeader,
        val greeting: Greeting,
        /** When the alarm was dismissed (the date shown under the greeting). */
        val dismissedAt: Long,
        /** When the "Are you awake?" check will ask, if one is pending. */
        val awakeCheckAt: Long?,
        val briefing: BriefingUi?,
        val routine: RoutineUi?,
        val openApp: OpenAppTarget?,
    ) : RingUiState {
        override val appearance: RingAppearance get() = header.appearance
    }
}

/** What every ring state shows about the ring itself. */
@Immutable
data class RingHeader(
    val ringId: String,
    val kind: RingKind,
    /** The alarm's label; blank = the UI shows the kind's title ("Alarm", "Nap", …). */
    val label: String,
    val appearance: RingAppearance,
)

/** Why snoozing is not possible. */
enum class SnoozeBlock {
    /** Snooze is turned off for this alarm. */
    OFF,

    /** The maximum number of snoozes is used up. */
    LIMIT_REACHED,
}

@Immutable
data class SnoozeUi(
    val enabled: Boolean,
    val block: SnoozeBlock?,
    /** Length of the next snooze. */
    val minutes: Int,
    /** Snoozes still allowed (including the next one); null = unlimited. */
    val left: Int?,
    /** Snoozing runs the missions first (SnoozeMode.MISSION_TO_SNOOZE). */
    val viaMissions: Boolean,
)

@Immutable
data class DismissUi(
    /** The alarm's missions in order; empty = a plain dismiss. */
    val missions: List<MissionType>,
    /** A slide gesture instead of a tap. */
    val slide: Boolean,
) {
    val startsMission: Boolean get() = missions.isNotEmpty()
}

@Immutable
data class WeatherUi(val snapshot: WeatherSnapshot, val unit: TemperatureUnit)

/** The briefing card of the morning screen. Cached data first; [loading] while the full briefing arrives. */
@Immutable
data class BriefingUi(
    val loading: Boolean,
    val weather: WeatherUi?,
    /** Today's calendar events; null = not known (still loading, or the briefing is unavailable). */
    val events: List<CalendarEvent>?,
    val quote: Quote?,
    val headlines: List<NewsHeadline>,
    /**
     * False when the calendar could not be read (no permission; before the first unlock with
     * nothing cached): empty [events] then mean "not known", not "nothing today".
     */
    val calendarReadable: Boolean = true,
) {
    /** Nothing to show yet or at all. */
    val isEmpty: Boolean get() = weather == null && events == null && quote == null && headlines.isEmpty()
}

@Immutable
data class RoutineUi(val items: List<RoutineItemUi>) {
    val doneCount: Int get() = items.count { it.done }
    val allDone: Boolean get() = items.isNotEmpty() && items.all { it.done }
}

@Immutable
data class RoutineItemUi(val id: Long, val text: String, val done: Boolean)
