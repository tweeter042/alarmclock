package io.github.tweeter042.alarmclock.feature.missions.ui.runner

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.MathOp
import io.github.tweeter042.alarmclock.feature.missions.logic.MathProblem
import io.github.tweeter042.alarmclock.feature.missions.logic.MathProblemGenerator
import io.github.tweeter042.alarmclock.feature.missions.logic.MathToken
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionRules
import io.github.tweeter042.alarmclock.feature.missions.ui.components.FeedbackText
import io.github.tweeter042.alarmclock.feature.missions.ui.components.KeypadScreenLayout
import io.github.tweeter042.alarmclock.feature.missions.ui.components.MissionHeader
import io.github.tweeter042.alarmclock.feature.missions.ui.components.NumericKeypad
import io.github.tweeter042.alarmclock.feature.missions.ui.components.rememberShakeController
import io.github.tweeter042.alarmclock.feature.missions.ui.components.shakeOffset
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Result of submitting an answer. */
internal enum class MathResult { IGNORED, CORRECT, WRONG, COMPLETE }

/**
 * State of the math mission: [total] problems; a wrong answer replaces the problem with a new
 * one. Survives configuration changes ([saver]).
 */
@Stable
internal class MathMissionState(
    val difficulty: MissionDifficulty,
    val total: Int,
    private val generator: MathProblemGenerator = MathProblemGenerator(),
    solved: Int = 0,
    problem: MathProblem? = null,
    input: String = "",
) {
    var solvedCount by mutableIntStateOf(solved)
        private set
    var problem by mutableStateOf(problem ?: generator.next(difficulty))
        private set
    var input by mutableStateOf(input)
        private set
    /** The last submission was wrong (cleared by the next key press). */
    var showWrong by mutableStateOf(false)
        private set
    /** The last submission was right (cleared by the next key press). */
    var showCorrect by mutableStateOf(false)
        private set

    val isComplete: Boolean get() = solvedCount >= total

    fun type(digit: Char) {
        if (!digit.isDigit() || input.length >= MathProblemGenerator.MAX_ANSWER_DIGITS) return
        // A leading zero would only get in the way.
        input = if (input == "0") digit.toString() else input + digit
        showWrong = false
        showCorrect = false
    }

    fun backspace() {
        input = input.dropLast(1)
        showWrong = false
    }

    fun clear() {
        input = ""
        showWrong = false
    }

    fun submit(): MathResult {
        if (input.isEmpty() || isComplete) return MathResult.IGNORED
        val answer = input.toIntOrNull()
        input = ""
        return if (answer == problem.answer) {
            solvedCount++
            showWrong = false
            showCorrect = true
            if (isComplete) {
                MathResult.COMPLETE
            } else {
                problem = generator.nextDifferent(difficulty, problem)
                MathResult.CORRECT
            }
        } else {
            showWrong = true
            showCorrect = false
            problem = generator.nextDifferent(difficulty, problem)
            MathResult.WRONG
        }
    }

    companion object {
        fun saver(difficulty: MissionDifficulty, total: Int): Saver<MathMissionState, Any> = Saver(
            save = { listOf(it.solvedCount, it.input, encode(it.problem)) },
            restore = { saved ->
                val list = saved as List<*>
                MathMissionState(
                    difficulty = difficulty,
                    total = total,
                    solved = list[0] as Int,
                    input = list[1] as String,
                    problem = decode(list[2] as String),
                )
            },
        )

        /** "( 23 * 14 ) + 92 =414" — a compact form for the saved instance state. */
        internal fun encode(problem: MathProblem): String = problem.tokens.joinToString(" ") { t ->
            when (t) {
                is MathToken.Num -> t.value.toString()
                is MathToken.Op -> t.op.name
                MathToken.Open -> "("
                MathToken.Close -> ")"
            }
        } + " =" + problem.answer

        internal fun decode(text: String): MathProblem? = runCatching {
            val (expr, answer) = text.split(" =")
            val tokens = expr.split(" ").map { part ->
                when (part) {
                    "(" -> MathToken.Open
                    ")" -> MathToken.Close
                    else -> part.toIntOrNull()?.let { MathToken.Num(it) } ?: MathToken.Op(MathOp.valueOf(part))
                }
            }
            MathProblem(tokens, answer.toInt())
        }.getOrNull()
    }
}

@Composable
internal fun rememberMathMissionState(difficulty: MissionDifficulty, total: Int): MathMissionState =
    rememberSaveable(difficulty, total, saver = MathMissionState.saver(difficulty, total)) {
        MathMissionState(difficulty, total, MathProblemGenerator(Random(System.nanoTime())))
    }

@Composable
internal fun MathMission(mission: MissionConfig, difficulty: MissionDifficulty, events: MissionEvents, modifier: Modifier = Modifier) {
    val state = rememberMathMissionState(difficulty, MissionRules.count(mission))
    MathMissionContent(state, events, modifier)
}

@Composable
internal fun MathMissionContent(state: MathMissionState, events: MissionEvents, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val haptics = rememberAppHaptics()
    val scope = rememberCoroutineScope()
    val shake = rememberShakeController()
    val reduceMotion = tokens.motion.reduceMotion
    val number: (Int) -> String = { formatters.time.number(it) }

    val title = pluralStringResource(R.plurals.mission_math_title, state.total, number(state.total))
    val current = (state.solvedCount + 1).coerceAtMost(state.total)
    val progressLabel = stringResource(R.string.mission_math_progress, number(current), number(state.total))
    val plus = stringResource(R.string.mission_math_plus)
    val minus = stringResource(R.string.mission_math_minus)
    val times = stringResource(R.string.mission_math_times)
    val spoken = state.problem.spoken(word = { op -> if (op == MathOp.PLUS) plus else if (op == MathOp.MINUS) minus else times }, number = number)
    val problemDescription = stringResource(R.string.mission_math_problem_description, spoken)
    val answerDescription = if (state.input.isEmpty()) {
        stringResource(R.string.mission_math_answer_empty)
    } else {
        stringResource(R.string.mission_math_answer_description, formatters.time.localize(state.input))
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val verticalPadding = tokens.spacing.md
        // Height for the content inside the padding; unbounded if a parent scrolls.
        val viewport = if (constraints.hasBoundedHeight) maxHeight - verticalPadding * 2 else Dp.Infinity
        KeypadScreenLayout(
            viewport = viewport,
            modifier = Modifier
                .fillMaxWidth()
                // Only scrolls when even medium keys do not fit; it then starts at the keypad.
                .verticalScroll(rememberScrollState(), reverseScrolling = true)
                .padding(horizontal = tokens.spacing.screen, vertical = verticalPadding),
            header = {
                MissionHeader(
                    icon = AppIcons.Math,
                    title = title,
                    progressLabel = progressLabel,
                    progress = state.solvedCount.toFloat() / state.total,
                )
            },
            question = {
                Column {
                    AppCard(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = problemDescription }) {
                        Text(
                            // The no-break space keeps "=" on the line of the last number.
                            text = state.problem.display(number) + "\u00A0=",
                            style = tokens.typography.displaySmall,
                            color = tokens.colors.onCard,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = tokens.typography.displaySmall.fontSize, stepSize = 1.sp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(tokens.spacing.md))
                    AnswerDisplay(
                        text = formatters.time.localize(state.input),
                        wrong = state.showWrong,
                        description = answerDescription,
                        modifier = Modifier.shakeOffset(shake),
                    )
                    Spacer(Modifier.height(tokens.spacing.sm))
                    FeedbackText(
                        text = when {
                            state.showWrong -> stringResource(R.string.mission_math_wrong)
                            state.showCorrect -> stringResource(R.string.mission_math_correct)
                            else -> null
                        },
                        error = state.showWrong,
                    )
                }
            },
            keypad = { keySize ->
                NumericKeypad(
                    onDigit = {
                        haptics.click()
                        events.onInteraction()
                        state.type(it)
                    },
                    onBackspace = {
                        haptics.click()
                        events.onInteraction()
                        state.backspace()
                    },
                    onClear = {
                        events.onInteraction()
                        state.clear()
                    },
                    onSubmit = {
                        events.onInteraction()
                        when (state.submit()) {
                            MathResult.WRONG -> {
                                haptics.reject()
                                scope.launch { shake.shake(reduceMotion) }
                            }
                            MathResult.CORRECT -> haptics.confirm()
                            MathResult.COMPLETE -> events.onSolved()
                            MathResult.IGNORED -> Unit
                        }
                    },
                    submitEnabled = state.input.isNotEmpty(),
                    backspaceEnabled = state.input.isNotEmpty(),
                    keySize = keySize,
                )
            },
        )
    }
}

/** The typed answer in a big field; error-coloured after a wrong answer. */
@Composable
private fun AnswerDisplay(text: String, wrong: Boolean, description: String, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val line = if (wrong) c.error else c.primary
    val width = if (tokens.border.outlineFilledControls) tokens.border.width else 2.dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .themedContainer(
                tokens.shapes.field,
                SolidColor(if (c.card.alpha < 1f) c.card else c.surface),
                ContainerBorder(width, line),
                if (tokens.border.outlineFilledControls) tokens.smallShadow else ShadowSpec.None,
            )
            .clearAndSetSemantics { contentDescription = description }
            .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.ifEmpty { "?" },
            style = tokens.typography.displayMedium,
            color = if (text.isEmpty()) c.onSurfaceVariant.copy(alpha = 0.5f) else if (wrong) c.error else c.onSurface,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = tokens.typography.displayMedium.fontSize, stepSize = 1.sp),
        )
    }
}
