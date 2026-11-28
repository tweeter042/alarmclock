package io.github.tweeter042.alarmclock.feature.missions.ui.runner

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.readableAccent
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppColors
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionLanguage
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionRules
import io.github.tweeter042.alarmclock.feature.missions.logic.MorningSentences
import io.github.tweeter042.alarmclock.feature.missions.logic.TextNormalizer
import io.github.tweeter042.alarmclock.feature.missions.ui.components.FeedbackText
import io.github.tweeter042.alarmclock.feature.missions.ui.components.MissionHeader
import io.github.tweeter042.alarmclock.feature.missions.ui.components.NoPasteTextField
import io.github.tweeter042.alarmclock.feature.missions.ui.currentMissionLanguage
import kotlinx.coroutines.delay
import kotlin.random.Random

internal enum class TypingResult { TYPING, SENTENCE_DONE, COMPLETE }

/** State of the typing mission: [total] sentences in [language], typed exactly (normalised). */
@Stable
internal class TypingMissionState(
    val language: MissionLanguage,
    val difficulty: MissionDifficulty,
    val total: Int,
    private val random: Random = Random.Default,
    completed: Int = 0,
    sentence: String? = null,
    typed: String = "",
    shown: List<String> = emptyList(),
) {
    private val shownSentences = shown.toMutableList()
    var completed by mutableIntStateOf(completed)
        private set
    var sentence by mutableStateOf(sentence ?: pickNext())
        private set
    var typed by mutableStateOf(typed)
        private set

    val isComplete: Boolean get() = completed >= total

    /** How many characters of [sentence] are typed correctly so far. */
    val correctPrefix: Int get() = TextNormalizer.correctPrefixLength(typed, sentence)

    /** The typed text has a mistake (it is no longer a prefix of the sentence). */
    val hasTypo: Boolean get() = typed.isNotBlank() && !TextNormalizer.isOnTrack(typed, sentence)

    fun onTyped(text: String): TypingResult {
        if (isComplete) return TypingResult.COMPLETE
        typed = text
        if (!TextNormalizer.matches(text, sentence)) return TypingResult.TYPING
        completed++
        if (isComplete) return TypingResult.COMPLETE
        sentence = pickNext()
        typed = ""
        return TypingResult.SENTENCE_DONE
    }

    private fun pickNext(): String =
        MorningSentences.pick(language, difficulty, random, shownSentences).also { shownSentences += it }

    internal fun savedShown(): List<String> = shownSentences.toList()

    companion object {
        fun saver(language: MissionLanguage, difficulty: MissionDifficulty, total: Int): Saver<TypingMissionState, Any> = Saver(
            save = { listOf(it.completed, it.sentence, it.typed, ArrayList(it.savedShown())) },
            restore = { saved ->
                val list = saved as List<*>
                TypingMissionState(
                    language = language,
                    difficulty = difficulty,
                    total = total,
                    completed = list[0] as Int,
                    sentence = list[1] as String,
                    typed = list[2] as String,
                    shown = (list[3] as List<*>).filterIsInstance<String>(),
                )
            },
        )
    }
}

@Composable
internal fun rememberTypingMissionState(language: MissionLanguage, difficulty: MissionDifficulty, total: Int): TypingMissionState =
    rememberSaveable(language, difficulty, total, saver = TypingMissionState.saver(language, difficulty, total)) {
        TypingMissionState(language, difficulty, total, Random(System.nanoTime()))
    }

/**
 * TYPING: type cheerful sentences exactly. Pasting is blocked; the sentence is shown as plain
 * (not selectable) text with the correctly typed part highlighted.
 *
 * @param notice shown above the sentence, e.g. why handwriting fell back to typing.
 */
@Composable
internal fun TypingMission(
    mission: MissionConfig,
    difficulty: MissionDifficulty,
    events: MissionEvents,
    modifier: Modifier = Modifier,
    notice: String? = null,
) {
    val total = MissionRules.count(mission.copy(type = MissionType.TYPING))
    val state = rememberTypingMissionState(currentMissionLanguage(), difficulty, total)
    TypingMissionContent(state, events, modifier, notice = notice, autoFocus = true)
}

@Composable
internal fun TypingMissionContent(
    state: TypingMissionState,
    events: MissionEvents,
    modifier: Modifier = Modifier,
    notice: String? = null,
    autoFocus: Boolean = true,
    pasteBlocked: Boolean = false,
) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val haptics = rememberAppHaptics()
    val n: (Int) -> String = { formatters.time.number(it) }
    val focus = remember { FocusRequester() }
    var showPasteBlocked by remember { mutableStateOf(pasteBlocked) }
    var justDone by remember { mutableStateOf(false) }
    if (autoFocus) {
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    }
    LaunchedEffect(justDone) {
        if (justDone) {
            delay(FEEDBACK_MILLIS)
            justDone = false
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.md),
    ) {
        MissionHeader(
            icon = AppIcons.Keyboard,
            title = pluralStringResource(R.plurals.mission_typing_title, state.total, n(state.total)),
            progressLabel = stringResource(R.string.mission_typing_progress, n((state.completed + 1).coerceAtMost(state.total)), n(state.total)),
            progress = state.completed.toFloat() / state.total,
        )
        if (notice != null) {
            Spacer(Modifier.height(tokens.spacing.md))
            AppCard(Modifier.fillMaxWidth(), variant = AppCardVariant.Outlined) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(AppIcons.Info, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(tokens.spacing.sm))
                    Text(notice, style = tokens.typography.bodyMedium)
                }
            }
        }
        Spacer(Modifier.height(tokens.spacing.xl))
        Text(
            text = stringResource(R.string.mission_typing_instruction),
            style = tokens.typography.labelLarge,
            color = tokens.colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(tokens.spacing.xs))
        val sentenceDescription = stringResource(R.string.mission_typing_sentence_description, state.sentence)
        AppCard(Modifier.fillMaxWidth().semantics { contentDescription = sentenceDescription }) {
            Text(
                text = highlighted(state.sentence, state.correctPrefix, state.hasTypo, readableAccent(), tokens.colors),
                style = tokens.typography.headlineSmall,
                color = tokens.colors.onCard,
            )
        }
        Spacer(Modifier.height(tokens.spacing.lg))
        NoPasteTextField(
            value = state.typed,
            onValueChange = { text ->
                events.onInteraction()
                showPasteBlocked = false
                when (state.onTyped(text)) {
                    TypingResult.SENTENCE_DONE -> {
                        haptics.confirm()
                        justDone = true
                    }
                    TypingResult.COMPLETE -> events.onSolved()
                    TypingResult.TYPING -> Unit
                }
            },
            onPasteBlocked = {
                haptics.reject()
                showPasteBlocked = true
            },
            label = stringResource(R.string.mission_typing_field),
            placeholder = stringResource(R.string.mission_typing_placeholder),
            errorText = if (state.hasTypo) stringResource(R.string.mission_typing_typo) else null,
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Spacer(Modifier.height(tokens.spacing.sm))
        FeedbackText(
            text = when {
                showPasteBlocked -> stringResource(R.string.mission_typing_paste_blocked)
                justDone -> stringResource(R.string.mission_typing_next)
                else -> null
            },
            error = showPasteBlocked,
        )
    }
}

/** The sentence with the correctly typed part in the accent colour and the next letter underlined. */
/**
 * The sentence with the correctly typed part in the accent colour (bold), the next letter
 * underlined (red after a typo) and the rest dimmed, so progress shows in every theme, also where
 * the accent is as dark as the text.
 */
private fun highlighted(sentence: String, correct: Int, typo: Boolean, accent: Color, c: AppColors): AnnotatedString = buildAnnotatedString {
    val done = correct.coerceIn(0, sentence.length)
    withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold)) { append(sentence.substring(0, done)) }
    if (done < sentence.length) {
        val next = sentence.substring(done, done + 1)
        // Thai is not underlined: the line would run through the vowels below the letters.
        val thai = next[0] in '\u0E00'..'\u0E7F'
        withStyle(SpanStyle(textDecoration = if (thai) null else TextDecoration.Underline, color = if (typo) c.error else c.onCard)) { append(next) }
        withStyle(SpanStyle(color = c.onSurfaceVariant)) { append(sentence.substring(done + 1)) }
    }
}

private const val FEEDBACK_MILLIS = 1_500L
