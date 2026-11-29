package io.github.tweeter042.alarmclock.feature.missions.ui.runner

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.CardFill
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.MemoryAttempt
import io.github.tweeter042.alarmclock.feature.missions.logic.MemorySequenceGenerator
import io.github.tweeter042.alarmclock.feature.missions.logic.MemorySpec
import io.github.tweeter042.alarmclock.feature.missions.logic.MemoryTap
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionRules
import io.github.tweeter042.alarmclock.feature.missions.ui.components.FeedbackText
import io.github.tweeter042.alarmclock.feature.missions.ui.components.MissionHeader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/** What the memory board is doing. */
internal enum class MemoryPhase {
    /** The sequence is being flashed; taps are ignored. */
    SHOWING,
    /** The user repeats the sequence. */
    INPUT,
    /** A wrong tile was tapped; a new sequence of the same length follows. */
    WRONG,
    /** The round was repeated correctly; the next (longer) one follows. */
    ROUND_DONE,
}

/**
 * State of the memory mission: [total] rounds; round r flashes [MemorySpec.lengthOfRound] tiles.
 */
@Stable
internal class MemoryMissionState(
    val spec: MemorySpec,
    val total: Int,
    private val generator: MemorySequenceGenerator = MemorySequenceGenerator(),
    rounds: Int = 0,
    sequence: List<Int>? = null,
    phase: MemoryPhase = MemoryPhase.SHOWING,
) {
    var roundsDone by mutableIntStateOf(rounds)
        private set
    var attempt by mutableStateOf(MemoryAttempt(sequence ?: generator.next(spec.cellCount, spec.lengthOfRound(rounds))))
        private set
    var phase by mutableStateOf(phase)
        internal set
    /** The tile lit right now (sequence playback or tap feedback). */
    var litCell by mutableStateOf<Int?>(null)
        internal set
    var wrongCell by mutableStateOf<Int?>(null)
        private set
    /** Incremented to play the sequence again. */
    var playback by mutableIntStateOf(0)
        private set

    val isComplete: Boolean get() = roundsDone >= total

    fun tap(cell: Int): MemoryTap? {
        if (phase != MemoryPhase.INPUT) return null
        val (result, next) = attempt.tap(cell)
        when (result) {
            MemoryTap.CORRECT -> attempt = next
            MemoryTap.COMPLETE -> {
                attempt = next
                roundsDone++
                phase = MemoryPhase.ROUND_DONE
            }
            MemoryTap.WRONG -> {
                wrongCell = cell
                phase = MemoryPhase.WRONG
            }
        }
        return result
    }

    /** After a wrong tap or a finished round: a fresh sequence (longer after a finished round). */
    fun nextSequence() {
        wrongCell = null
        attempt = MemoryAttempt(generator.next(spec.cellCount, spec.lengthOfRound(roundsDone)))
        phase = MemoryPhase.SHOWING
        playback++
    }

    /** Shows the current sequence again (the user's input so far is discarded). */
    fun replay() {
        if (phase != MemoryPhase.INPUT) return
        attempt = attempt.copy(entered = 0)
        phase = MemoryPhase.SHOWING
        playback++
    }

    companion object {
        fun saver(spec: MemorySpec, total: Int): Saver<MemoryMissionState, Any> = Saver(
            save = { listOf(it.roundsDone, ArrayList(it.attempt.sequence)) },
            restore = { saved ->
                val list = saved as List<*>
                MemoryMissionState(spec, total, rounds = list[0] as Int, sequence = (list[1] as List<*>).filterIsInstance<Int>())
            },
        )
    }
}

@Composable
internal fun rememberMemoryMissionState(difficulty: MissionDifficulty, total: Int): MemoryMissionState {
    val spec = MemorySpec.of(difficulty)
    return rememberSaveable(difficulty, total, saver = MemoryMissionState.saver(spec, total)) {
        MemoryMissionState(spec, total, MemorySequenceGenerator(Random(System.nanoTime())))
    }
}

@Composable
internal fun MemoryMission(mission: MissionConfig, difficulty: MissionDifficulty, events: MissionEvents, modifier: Modifier = Modifier) {
    val state = rememberMemoryMissionState(difficulty, MissionRules.count(mission))
    val haptics = rememberAppHaptics()
    val reduceMotion = AppTheme.motion.reduceMotion

    // Plays the sequence whenever a new one starts (or the user asks to see it again).
    LaunchedEffect(state.playback, state.attempt.sequence) {
        if (state.phase != MemoryPhase.SHOWING) return@LaunchedEffect
        // With reduce motion tiles change instantly, so give each one a little longer.
        val extra = if (reduceMotion) REDUCED_MOTION_EXTRA_MILLIS else 0L
        delay(LEAD_IN_MILLIS)
        for (cell in state.attempt.sequence) {
            state.litCell = cell
            delay(state.spec.flashMillis + extra)
            state.litCell = null
            delay(state.spec.gapMillis)
        }
        state.phase = MemoryPhase.INPUT
    }
    LaunchedEffect(state.phase) {
        when (state.phase) {
            MemoryPhase.WRONG -> {
                delay(WRONG_PAUSE_MILLIS)
                state.nextSequence()
            }
            MemoryPhase.ROUND_DONE -> {
                if (state.isComplete) {
                    events.onSolved()
                } else {
                    delay(ROUND_PAUSE_MILLIS)
                    state.nextSequence()
                }
            }
            else -> Unit
        }
    }
    val scope = rememberCoroutineScope()
    MemoryMissionContent(
        state = state,
        onTap = { cell ->
            events.onInteraction()
            when (state.tap(cell)) {
                MemoryTap.CORRECT, MemoryTap.COMPLETE -> {
                    haptics.tick()
                    scope.launch {
                        state.litCell = cell
                        delay(TAP_FLASH_MILLIS)
                        if (state.litCell == cell) state.litCell = null
                    }
                }
                MemoryTap.WRONG -> haptics.reject()
                null -> Unit
            }
        },
        onReplay = {
            events.onInteraction()
            state.replay()
        },
        modifier = modifier,
    )
}

@Composable
internal fun MemoryMissionContent(
    state: MemoryMissionState,
    onTap: (Int) -> Unit,
    onReplay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val n: (Int) -> String = { formatters.time.number(it) }
    val status = when (state.phase) {
        MemoryPhase.SHOWING -> stringResource(R.string.mission_memory_watch)
        MemoryPhase.INPUT -> pluralStringResource(R.plurals.mission_memory_your_turn, state.attempt.remaining, n(state.attempt.remaining))
        MemoryPhase.WRONG -> stringResource(R.string.mission_memory_wrong)
        MemoryPhase.ROUND_DONE -> stringResource(R.string.mission_memory_round_done)
    }
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MissionHeader(
            icon = AppIcons.Memory,
            title = stringResource(R.string.mission_memory_title),
            progressLabel = stringResource(R.string.mission_memory_progress, n((state.roundsDone + 1).coerceAtMost(state.total)), n(state.total)),
            progress = state.roundsDone.toFloat() / state.total,
        )
        Spacer(Modifier.height(tokens.spacing.md))
        // Status and board sit just above the button; the board shrinks to fit a short window.
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FeedbackText(text = status, error = state.phase == MemoryPhase.WRONG)
            Spacer(Modifier.height(tokens.spacing.lg))
            BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight, MAX_BOARD_SIZE)
                MemoryBoard(state, onTap, Modifier.size(side))
            }
        }
        Spacer(Modifier.height(tokens.spacing.lg))
        AppButton(
            text = stringResource(R.string.mission_memory_replay),
            onClick = onReplay,
            enabled = state.phase == MemoryPhase.INPUT,
            variant = AppButtonVariant.Secondary,
            size = AppButtonSize.Large,
            leadingIcon = AppIcons.Refresh,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MemoryBoard(state: MemoryMissionState, onTap: (Int) -> Unit, modifier: Modifier) {
    val size = state.spec.gridSize
    val gap = AppTheme.spacing.sm
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        for (row in 0 until size) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (col in 0 until size) {
                    val cell = row * size + col
                    MemoryTile(
                        row = row,
                        col = col,
                        lit = state.litCell == cell,
                        wrong = state.wrongCell == cell,
                        enabled = state.phase == MemoryPhase.INPUT,
                        onClick = { onTap(cell) },
                        modifier = Modifier.weight(1f).aspectRatio(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryTile(row: Int, col: Int, lit: Boolean, wrong: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val idle = when {
        tokens.traits.cardFill == CardFill.Frosted -> c.card
        tokens.border.outlineFilledControls -> c.surface
        else -> c.surfaceVariant
    }
    val fill by animateColorAsState(
        targetValue = when {
            wrong -> c.error
            lit -> c.primary
            else -> idle
        },
        animationSpec = tokens.motion.fade(),
        label = "tile",
    )
    val border = when {
        tokens.border.outlineFilledControls -> ContainerBorder(tokens.border.width, tokens.border.color)
        lit || wrong -> null
        else -> ContainerBorder(1.dp, c.outline.copy(alpha = 0.6f))
    }
    val shadow = if (lit && tokens.shadow is ShadowSpec.Glow) tokens.shadow else if (tokens.border.outlineFilledControls) tokens.smallShadow else ShadowSpec.None
    val formatters = rememberUiFormatters()
    val description = stringResource(R.string.mission_memory_tile, formatters.time.number(row + 1), formatters.time.number(col + 1))
    // TalkBack hears which tile lights up while the pattern plays.
    val litState = if (lit) stringResource(R.string.mission_memory_tile_lit) else ""
    Box(
        modifier
            .themedContainer(tokens.shapes.medium, SolidColor(fill), border, shadow)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = description
                stateDescription = litState
            },
    )
}

/** The board is never wider than this (tablets, landscape). */
private val MAX_BOARD_SIZE = 440.dp

private const val LEAD_IN_MILLIS = 600L
private const val REDUCED_MOTION_EXTRA_MILLIS = 150L
private const val TAP_FLASH_MILLIS = 180L
private const val WRONG_PAUSE_MILLIS = 1_100L
private const val ROUND_PAUSE_MILLIS = 700L
