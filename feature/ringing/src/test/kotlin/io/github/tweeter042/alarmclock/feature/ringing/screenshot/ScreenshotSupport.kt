package io.github.tweeter042.alarmclock.feature.ringing.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.DismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.entity.MorningRoutineItem
import io.github.tweeter042.alarmclock.core.model.service.Briefing
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.ProvideAppEnvironment
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.ringing.logic.AfterDismissRequest
import io.github.tweeter042.alarmclock.feature.ringing.logic.MorningData
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingPresenter
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingPresenterInput
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingScreenSession
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingUiState
import io.github.tweeter042.alarmclock.feature.ringing.logic.SnoozeConfirmation
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples.MINUTE
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples.NOW
import io.github.tweeter042.alarmclock.feature.ringing.support.TestAppGraph
import io.github.tweeter042.alarmclock.feature.ringing.ui.RingActions
import io.github.tweeter042.alarmclock.feature.ringing.ui.RingScreen

internal const val OUT = "build/screenshots-out"

/** Light where the theme has a light mode (Terminal, Neon and AMOLED are dark-only). */
internal fun defaultDark(themeId: ThemeId): Boolean = !ThemeCatalog.theme(themeId).supportsLight

/**
 * The environment of a ring screenshot: graph, settings, formatters, a clock frozen at
 * [Samples.NOW] and the theme. Reduce motion keeps infinite animations from stalling the test.
 */
@Composable
internal fun RingScreenshotHost(
    themeId: ThemeId,
    dark: Boolean,
    region: RegionSettings = RegionSettings(),
    accessibility: AccessibilitySettings = AccessibilitySettings(reduceMotion = true),
    nowMillis: Long = NOW,
    content: @Composable () -> Unit,
) {
    val settings = AppSettings(appearance = AppearanceSettings(themeId = themeId), region = region, accessibility = accessibility)
    ProvideAppEnvironment(TestAppGraph(), settings) {
        CompositionLocalProvider(LocalUiClock provides FixedUiClock(nowMillis, Samples.ZONE)) {
            AlarmClockTheme(settings.appearance, settings.accessibility, forceDark = dark) {
                ThemedBackground { content() }
            }
        }
    }
}

/** Captures the ring screen in [state] to `build/screenshots-out/<name>.png`. */
internal fun captureRing(
    name: String,
    state: RingUiState,
    themeId: ThemeId = ThemeId.MINIMAL,
    dark: Boolean = defaultDark(themeId),
    region: RegionSettings = RegionSettings(),
    accessibility: AccessibilitySettings = AccessibilitySettings(reduceMotion = true),
    deviceLocked: Boolean = false,
    nowMillis: Long = NOW,
) {
    captureRoboImage("$OUT/$name.png") {
        RingScreenshotHost(themeId, dark, region, accessibility, nowMillis) {
            RingScreen(state, RingActions(), deviceLocked)
        }
    }
}

/** Sample states, produced by the real presenter. */
internal object States {

    private val shown = RingScreenSession(requestedRingId = "ring-1", seenRequested = true)

    private fun present(
        active: ActiveRing?,
        session: RingScreenSession = shown,
        morning: MorningData = MorningData(routineItems = emptyList()),
    ): RingUiState = RingPresenter.present(RingPresenterInput(listOfNotNull(active), session, AppSettings(), Samples.weather, morning))

    fun ringing(alarm: Alarm = Samples.alarm, snoozeCount: Int = 1, kind: RingKind = RingKind.ALARM) =
        present(Samples.ring(alarm = alarm, snoozeCount = snoozeCount, kind = kind))

    /** Two missions, slide to dismiss, and snoozing needs the missions too. */
    fun ringingWithMissions(label: String = "Wake up") = ringing(
        alarm = Samples.withMissions(Samples.math, Samples.shake).let {
            it.copy(label = label, dismiss = DismissConfig(slideToDismiss = true), snooze = it.snooze.copy(mode = SnoozeMode.MISSION_TO_SNOOZE))
        },
        snoozeCount = 0,
    )

    fun snoozeUsedUp(label: String = "Wake up") = ringing(alarm = Samples.alarm.copy(label = label), snoozeCount = 3)

    fun mission(forSnooze: Boolean = false, label: String = "Wake up") = present(
        Samples.ring(alarm = Samples.withMissions(Samples.math, Samples.shake).copy(label = label), state = RingState.MISSION),
        session = if (forSnooze) shown.copy(missionsForSnooze = setOf("ring-1")) else shown,
    )

    fun awake(label: String = "Wake up") = present(
        Samples.ring(
            alarm = Samples.awakeAlarm.copy(label = label),
            state = RingState.AWAKE_CHECK,
            awakePromptShowing = true,
            // 25 s into the 90 s answer window.
            startedAt = NOW - 25_000L,
        ),
    )

    fun timer(label: String = "Pasta") = present(
        Samples.ring(alarm = Samples.alarm.copy(label = label), kind = RingKind.TIMER, occurrenceAt = NOW - 42_000L),
    )

    fun snoozed(confirmation: Boolean, label: String = "Wake up"): RingUiState {
        val ring = Samples.ring(alarm = Samples.alarm.copy(label = label), state = RingState.SNOOZED, snoozeCount = 2, snoozedUntil = NOW + 5 * MINUTE)
        val session = if (confirmation) shown.copy(snoozeConfirmation = SnoozeConfirmation(ring, NOW + 5 * MINUTE)) else shown
        return present(ring, session)
    }

    fun morning(
        briefing: Briefing = Samples.briefing,
        routine: List<MorningRoutineItem> = Samples.routine.filter { it.enabled }.sortedBy { it.sortOrder },
        ticked: Set<Long> = setOf(1L),
        awake: Boolean = false,
        label: String = "Wake up",
    ): RingUiState {
        val alarm = Samples.morningAlarm.copy(label = label).let { if (awake) it.copy(awakeCheck = Samples.awakeAlarm.awakeCheck) else it }
        val active = if (awake) Samples.ring(alarm = alarm, state = RingState.AWAKE_CHECK, awakeCheckDueAt = NOW + 5 * MINUTE) else null
        return present(
            active,
            session = shown.copy(afterDismiss = AfterDismissRequest(Samples.ring(alarm = alarm), NOW, 6)),
            morning = MorningData(routineItems = routine, ticked = ticked, briefing = briefing),
        )
    }
}
