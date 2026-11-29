package io.github.tweeter042.alarmclock.feature.missions.ui.runner

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import io.github.tweeter042.alarmclock.core.designsystem.component.ProgressRing
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.SafetyEscape
import io.github.tweeter042.alarmclock.feature.missions.ui.components.StuckBanner
import io.github.tweeter042.alarmclock.feature.missions.ui.components.observePresses
import kotlinx.coroutines.delay

/**
 * What a mission body may report to the host: user activity (throttled), completion and the
 * request to switch to the safety math mission.
 */
@Immutable
internal class MissionEvents(
    /** Any touch or sensor progress; cheap to call often. */
    val onInteraction: () -> Unit,
    /** The mission is complete. */
    val onSolved: () -> Unit,
    /** Replace this mission with [SafetyEscape.fallbackMission]. */
    val onSwitchToMath: () -> Unit,
)

/** Calls [report] at most once per [minIntervalMillis] for continuous input (drawing, sensors). */
internal class InteractionReporter(
    private val minIntervalMillis: Long = 400L,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val report: () -> Unit,
) {
    private var last = Long.MIN_VALUE / 2

    fun interaction() {
        val now = clock()
        if (now - last >= minIntervalMillis) {
            last = now
            report()
        }
    }
}

/**
 * Runs one mission: the safety escape (switch to EXPERT math when stuck for five minutes or when
 * the mission cannot run here), touch reporting, and exactly one [onSolved] per completion.
 *
 * If the host keeps showing the runner after a completion (for example the next mission of the
 * alarm has the same settings and the host did not key its composable), the mission starts over
 * after a short pause so the user is never left on a finished screen.
 */
@Composable
internal fun MissionRunnerHost(
    mission: MissionConfig,
    difficulty: MissionDifficulty,
    onInteraction: () -> Unit,
    onSolved: () -> Unit,
    modifier: Modifier = Modifier,
    clock: () -> Long = SystemClock::elapsedRealtime,
) {
    val currentOnInteraction by rememberUpdatedState(onInteraction)
    val currentOnSolved by rememberUpdatedState(onSolved)
    val reporter = remember(clock) { InteractionReporter(clock = clock) { currentOnInteraction() } }
    var generation by rememberSaveable(mission, difficulty) { mutableIntStateOf(0) }

    key(mission, difficulty, generation) {
        MissionSession(
            mission = mission,
            difficulty = difficulty,
            reporter = reporter,
            clock = clock,
            onSolvedOnce = { currentOnSolved() },
            onRestart = { generation++ },
            modifier = modifier,
        )
    }
}

@Composable
private fun MissionSession(
    mission: MissionConfig,
    difficulty: MissionDifficulty,
    reporter: InteractionReporter,
    clock: () -> Long,
    onSolvedOnce: () -> Unit,
    onRestart: () -> Unit,
    modifier: Modifier,
) {
    var escaped by rememberSaveable { mutableStateOf(false) }
    var solved by rememberSaveable { mutableStateOf(false) }
    var reported by rememberSaveable { mutableStateOf(false) }
    val startedAt = rememberSaveable { clock() }
    var stuck by remember { mutableStateOf(false) }
    val haptics = rememberAppHaptics()

    val active = if (escaped) SafetyEscape.fallbackMission else mission
    val activeDifficulty = if (escaped) SafetyEscape.fallbackMission.difficulty else difficulty

    LaunchedEffect(escaped) {
        if (escaped || active.type == MissionType.MATH) return@LaunchedEffect
        delay(SafetyEscape.remainingUntilStuck(clock() - startedAt))
        stuck = true
    }
    LaunchedEffect(solved) {
        if (!solved) return@LaunchedEffect
        if (!reported) {
            reported = true
            haptics.confirm()
            onSolvedOnce()
        }
        delay(RESTART_AFTER_MILLIS)
        onRestart()
    }

    val events = remember(reporter) {
        MissionEvents(
            onInteraction = reporter::interaction,
            onSolved = { solved = true },
            onSwitchToMath = {
                reporter.interaction()
                escaped = true
            },
        )
    }

    Box(modifier.fillMaxSize().observePresses { reporter.interaction() }) {
        Column(Modifier.fillMaxSize()) {
            if (stuck && !escaped && active.type != MissionType.MATH) {
                StuckBanner(
                    onSwitchToMath = events.onSwitchToMath,
                    modifier = Modifier.padding(horizontal = AppTheme.spacing.screen, vertical = AppTheme.spacing.sm),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (!solved) MissionBody(active, activeDifficulty, events)
            }
        }
        AnimatedVisibility(
            visible = solved,
            enter = fadeIn(AppTheme.motion.fade()) + scaleIn(AppTheme.motion.spec(), initialScale = 0.9f),
            exit = fadeOut(AppTheme.motion.fade()),
            modifier = Modifier.align(Alignment.Center),
        ) {
            SolvedBadge()
        }
    }
}

/** Dispatches to the mission of [mission]'s type. */
@Composable
internal fun MissionBody(mission: MissionConfig, difficulty: MissionDifficulty, events: MissionEvents, modifier: Modifier = Modifier) {
    when (mission.type) {
        MissionType.MATH -> MathMission(mission, difficulty, events, modifier)
        MissionType.SHAKE -> ShakeMission(mission, difficulty, events, modifier)
        MissionType.BARCODE -> BarcodeMission(mission, events, modifier)
        MissionType.PHOTO -> PhotoMission(mission, difficulty, events, modifier)
        MissionType.STEPS -> StepsMission(mission, difficulty, events, modifier)
        MissionType.TYPING -> TypingMission(mission, difficulty, events, modifier)
        MissionType.MEMORY -> MemoryMission(mission, difficulty, events, modifier)
        MissionType.HANDWRITING -> HandwritingMission(mission, difficulty, events, modifier)
    }
}

/** A big check in a full ring: "Done!". */
@Composable
internal fun SolvedBadge(modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    Column(
        modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ProgressRing(progress = 1f, size = tokens.spacing.xxxl * 4) {
            Icon(
                AppIcons.Check,
                contentDescription = null,
                tint = tokens.colors.primary,
                modifier = Modifier.fillMaxSize(0.45f),
            )
        }
        Spacer(Modifier.height(tokens.spacing.lg))
        Text(
            stringResource(R.string.mission_solved),
            style = tokens.typography.headlineMedium,
            color = tokens.colors.onBackground,
            textAlign = TextAlign.Center,
        )
    }
}

/** After a completion the runner waits this long before starting over (see [MissionRunnerHost]). */
private const val RESTART_AFTER_MILLIS = 2_500L
