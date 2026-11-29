package io.github.tweeter042.alarmclock.feature.missions.ui.runner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.HandwritingWords
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionLanguage
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionRules
import io.github.tweeter042.alarmclock.feature.missions.platform.InkLanguage
import io.github.tweeter042.alarmclock.feature.missions.platform.InkPoint
import io.github.tweeter042.alarmclock.feature.missions.platform.InkRecognizerSession
import io.github.tweeter042.alarmclock.feature.missions.platform.InkStroke
import io.github.tweeter042.alarmclock.feature.missions.platform.MissionPlatform
import io.github.tweeter042.alarmclock.feature.missions.platform.rememberMissionPlatform
import io.github.tweeter042.alarmclock.feature.missions.ui.components.FeedbackText
import io.github.tweeter042.alarmclock.feature.missions.ui.components.MissionHeader
import io.github.tweeter042.alarmclock.feature.missions.ui.currentMissionLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

/** Whether handwriting can be used right now. */
internal enum class InkAvailability { CHECKING, READY, LOCKED, NOT_DOWNLOADED, FAILED }

internal enum class InkResult { WRONG, WORD_DONE, COMPLETE }

/** State of the handwriting mission: [total] words, strokes of the current attempt. */
@Stable
internal class HandwritingMissionState(
    val language: MissionLanguage,
    val difficulty: MissionDifficulty,
    val total: Int,
    private val random: Random = Random.Default,
    completed: Int = 0,
    word: String? = null,
) {
    private val used = mutableListOf<String>()
    var completed by mutableIntStateOf(completed)
        private set
    var word by mutableStateOf(word ?: pick())
        private set
    val strokes = mutableStateListOf<InkStroke>()
    /** Points of the stroke being drawn. */
    val current = mutableStateListOf<InkPoint>()
    /** Bumped when a stroke ends, is undone or cleared (restarts the auto-check timer). */
    var strokeVersion by mutableIntStateOf(0)
        private set
    /** What the recognizer read last time, when it was not the word. */
    var misread by mutableStateOf<String?>(null)
    var checking by mutableStateOf(false)
    /** A finger touched the canvas while only the S Pen is allowed. */
    var fingerRejected by mutableStateOf(false)

    val isComplete: Boolean get() = completed >= total
    val isEmpty: Boolean get() = strokes.isEmpty() && current.isEmpty()
    val isDrawing: Boolean get() = current.isNotEmpty()

    init {
        used += this.word
    }

    fun start(point: InkPoint) {
        current.clear()
        current += point
        misread = null
        fingerRejected = false
    }

    fun extend(point: InkPoint) {
        if (current.isNotEmpty()) current += point
    }

    fun end() {
        if (current.isNotEmpty()) strokes += InkStroke(current.toList())
        current.clear()
        strokeVersion++
    }

    fun undo() {
        if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex)
        misread = null
        strokeVersion++
    }

    fun clear() {
        strokes.clear()
        current.clear()
        misread = null
        strokeVersion++
    }

    /** Checks the recognizer's [candidates] against the word. */
    fun accept(candidates: List<String>): InkResult {
        if (HandwritingWords.matches(candidates, word)) {
            completed++
            strokes.clear()
            misread = null
            strokeVersion++
            if (isComplete) return InkResult.COMPLETE
            word = pick()
            used += word
            return InkResult.WORD_DONE
        }
        misread = candidates.firstOrNull()?.takeIf { it.isNotBlank() } ?: ""
        return InkResult.WRONG
    }

    private fun pick(): String = HandwritingWords.pick(language, difficulty, random, used)

    companion object {
        fun saver(language: MissionLanguage, difficulty: MissionDifficulty, total: Int): Saver<HandwritingMissionState, Any> = Saver(
            save = { listOf(it.completed, it.word) },
            restore = { saved ->
                val list = saved as List<*>
                HandwritingMissionState(language, difficulty, total, completed = list[0] as Int, word = list[1] as String)
            },
        )
    }
}

/**
 * HANDWRITING (S Pen): write the shown word on a canvas; ML Kit Digital Ink reads it with the
 * model of the app language. With "S Pen only" finger touches are ignored. When the model is not
 * downloaded (or the phone has not been unlocked since a restart) the mission becomes a typing
 * mission automatically — the user is never locked out.
 */
@Composable
internal fun HandwritingMission(mission: MissionConfig, difficulty: MissionDifficulty, events: MissionEvents, modifier: Modifier = Modifier) {
    val platform = rememberMissionPlatform()
    val language = currentMissionLanguage()
    val inkLanguage = InkLanguage.of(language)
    var availability by rememberSaveable(inkLanguage) { mutableStateOf(InkAvailability.CHECKING) }
    LaunchedEffect(inkLanguage) {
        if (availability != InkAvailability.CHECKING) return@LaunchedEffect
        availability = when {
            !platform.device.isUserUnlocked() -> InkAvailability.LOCKED
            else -> try {
                when (withTimeoutOrNull(MODEL_CHECK_TIMEOUT_MILLIS) { platform.handwriting.isDownloaded(inkLanguage) }) {
                    true -> InkAvailability.READY
                    false -> InkAvailability.NOT_DOWNLOADED
                    null -> InkAvailability.FAILED
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                InkAvailability.FAILED
            }
        }
    }
    when (availability) {
        InkAvailability.CHECKING -> LoadingState(modifier.fillMaxSize(), message = stringResource(R.string.mission_ink_checking))
        InkAvailability.READY -> HandwritingReady(
            platform = platform,
            mission = mission,
            difficulty = difficulty,
            language = language,
            inkLanguage = inkLanguage,
            events = events,
            onBroken = { availability = InkAvailability.FAILED },
            modifier = modifier,
        )
        else -> TypingMission(
            mission = mission.copy(type = MissionType.TYPING),
            difficulty = difficulty,
            events = events,
            notice = stringResource(
                when (availability) {
                    InkAvailability.LOCKED -> R.string.mission_ink_fallback_locked
                    InkAvailability.NOT_DOWNLOADED -> R.string.mission_ink_fallback_model
                    else -> R.string.mission_ink_fallback_error
                },
            ),
            modifier = modifier,
        )
    }
}

@Composable
private fun HandwritingReady(
    platform: MissionPlatform,
    mission: MissionConfig,
    difficulty: MissionDifficulty,
    language: MissionLanguage,
    inkLanguage: InkLanguage,
    events: MissionEvents,
    onBroken: () -> Unit,
    modifier: Modifier,
) {
    val currentOnBroken by rememberUpdatedState(onBroken)
    val session: InkRecognizerSession? = remember(inkLanguage) {
        runCatching { platform.handwriting.openRecognizer(inkLanguage) }.getOrNull()
    }
    if (session == null) {
        LaunchedEffect(Unit) { currentOnBroken() }
        return
    }
    DisposableEffect(session) { onDispose { session.close() } }

    val total = MissionRules.count(mission)
    val state = rememberSaveable(language, difficulty, total, saver = HandwritingMissionState.saver(language, difficulty, total)) {
        HandwritingMissionState(language, difficulty, total, Random(System.nanoTime()))
    }
    val haptics = rememberAppHaptics()
    val scope = rememberCoroutineScope()
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var failures by remember { mutableIntStateOf(0) }

    suspend fun check() {
        if (state.isEmpty || state.checking) return
        state.checking = true
        try {
            val candidates = session.recognize(state.strokes.toList(), canvasSize.width.toFloat(), canvasSize.height.toFloat())
            when (state.accept(candidates)) {
                InkResult.COMPLETE -> events.onSolved()
                InkResult.WORD_DONE -> haptics.confirm()
                InkResult.WRONG -> haptics.reject()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (++failures >= MAX_RECOGNITION_FAILURES) currentOnBroken()
        } finally {
            state.checking = false
        }
    }

    // Reads the word by itself once the user pauses (not while a new stroke is being drawn).
    LaunchedEffect(state.strokeVersion) {
        if (state.isEmpty || state.isDrawing) return@LaunchedEffect
        delay(AUTO_CHECK_MILLIS)
        if (!state.isDrawing) check()
    }

    HandwritingMissionContent(
        state = state,
        stylusOnly = mission.stylusOnly,
        onInteraction = events.onInteraction,
        onCheck = { scope.launch { check() } },
        onCanvasSize = { canvasSize = it },
        modifier = modifier,
    )
}

@Composable
internal fun HandwritingMissionContent(
    state: HandwritingMissionState,
    stylusOnly: Boolean,
    onInteraction: () -> Unit,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
    onCanvasSize: (IntSize) -> Unit = {},
) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val n: (Int) -> String = { formatters.time.number(it) }
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.md),
    ) {
        MissionHeader(
            icon = AppIcons.Handwriting,
            title = pluralStringResource(R.plurals.mission_ink_title, state.total, n(state.total)),
            progressLabel = stringResource(R.string.mission_ink_progress, n((state.completed + 1).coerceAtMost(state.total)), n(state.total)),
            progress = state.completed.toFloat() / state.total,
        )
        Spacer(Modifier.height(tokens.spacing.md))
        val wordDescription = stringResource(R.string.mission_ink_word_description, state.word)
        AppCard(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = wordDescription }) {
            Text(
                text = stringResource(if (stylusOnly) R.string.mission_ink_write_pen else R.string.mission_ink_write),
                style = tokens.typography.labelLarge,
                color = tokens.colors.onSurfaceVariant,
            )
            Text(
                text = state.word,
                style = tokens.typography.displaySmall,
                color = tokens.colors.onCard,
                textAlign = TextAlign.Center,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = tokens.typography.displaySmall.fontSize, stepSize = 1.sp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(tokens.spacing.md))
        InkCanvas(
            state = state,
            stylusOnly = stylusOnly,
            onInteraction = onInteraction,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                // Room for one word even with 200 % text in a short window.
                .heightIn(min = 120.dp)
                .onSizeChanged(onCanvasSize),
        )
        Spacer(Modifier.height(tokens.spacing.sm))
        FeedbackText(
            text = when {
                state.checking -> stringResource(R.string.mission_ink_reading)
                state.fingerRejected -> stringResource(R.string.mission_ink_pen_only)
                state.misread == "" -> stringResource(R.string.mission_ink_unreadable)
                state.misread != null -> stringResource(R.string.mission_ink_misread, state.misread.orEmpty())
                else -> null
            },
            error = state.misread != null || state.fingerRejected,
        )
        Spacer(Modifier.height(tokens.spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            AppButton(
                text = stringResource(R.string.mission_ink_undo),
                onClick = {
                    onInteraction()
                    state.undo()
                },
                enabled = state.strokes.isNotEmpty(),
                variant = AppButtonVariant.Secondary,
                size = AppButtonSize.Large,
                leadingIcon = AppIcons.Undo,
                modifier = Modifier.weight(1f),
            )
            AppButton(
                text = stringResource(R.string.mission_ink_clear),
                onClick = {
                    onInteraction()
                    state.clear()
                },
                enabled = !state.isEmpty,
                variant = AppButtonVariant.Secondary,
                size = AppButtonSize.Large,
                leadingIcon = AppIcons.Delete,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(tokens.spacing.sm))
        AppButton(
            text = stringResource(R.string.mission_ink_check),
            onClick = onCheck,
            enabled = !state.isEmpty && !state.checking,
            size = AppButtonSize.Large,
            leadingIcon = AppIcons.Check,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The writing surface. Pen input — the S Pen, reported by Android as `MotionEvent.TOOL_TYPE_STYLUS`
 * (or `TOOL_TYPE_ERASER` with the button held), which Compose exposes as [PointerType.Stylus] /
 * [PointerType.Eraser] — is always accepted; finger input only without [stylusOnly]. Historical
 * points are kept so fast strokes stay smooth for the recognizer.
 */
@Composable
internal fun InkCanvas(state: HandwritingMissionState, stylusOnly: Boolean, onInteraction: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val currentOnInteraction by rememberUpdatedState(onInteraction)
    val ink = c.onCard
    val guide = c.outline
    val description = stringResource(R.string.mission_ink_canvas)
    val border = if (tokens.border.isVisible) ContainerBorder(tokens.border.width, tokens.border.color) else ContainerBorder(1.dp, c.outline)
    Box(
        modifier
            .themedContainer(tokens.shapes.card, SolidColor(if (c.card.alpha < 1f) c.surface else c.card), border, tokens.shadow)
            .semantics { contentDescription = description }
            .pointerInput(stylusOnly) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pen = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                    if (stylusOnly && !pen) {
                        state.fingerRejected = true
                        return@awaitEachGesture
                    }
                    down.consume()
                    state.start(InkPoint(down.position.x, down.position.y, down.uptimeMillis))
                    currentOnInteraction()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.historical.forEach { h -> state.extend(InkPoint(h.position.x, h.position.y, h.uptimeMillis)) }
                        state.extend(InkPoint(change.position.x, change.position.y, change.uptimeMillis))
                        change.consume()
                        currentOnInteraction()
                        if (!change.pressed) break
                    }
                    state.end()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (state.isEmpty) {
            Text(
                text = stringResource(if (stylusOnly) R.string.mission_ink_canvas_hint_pen else R.string.mission_ink_canvas_hint),
                style = tokens.typography.titleMedium,
                color = c.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(tokens.spacing.xl),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            // Writing line, like ruled paper.
            val y = size.height * 0.68f
            drawLine(
                guide,
                Offset(size.width * 0.06f, y),
                Offset(size.width * 0.94f, y),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx())),
            )
            val stroke = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            (state.strokes.map { it.points } + listOf(state.current.toList())).forEach { points ->
                if (points.isEmpty()) return@forEach
                if (points.size == 1) {
                    drawCircle(ink, radius = stroke.width / 2, center = Offset(points[0].x, points[0].y))
                    return@forEach
                }
                val path = Path().apply {
                    moveTo(points[0].x, points[0].y)
                    for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
                }
                drawPath(path, ink, style = stroke)
            }
        }
    }
}

private const val MODEL_CHECK_TIMEOUT_MILLIS = 4_000L
private const val AUTO_CHECK_MILLIS = 1_100L
private const val MAX_RECOGNITION_FAILURES = 2
