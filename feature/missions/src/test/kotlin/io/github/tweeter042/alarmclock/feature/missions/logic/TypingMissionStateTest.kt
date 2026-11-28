package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.TypingMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.TypingResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TypingMissionStateTest {

    @Test
    fun sentencesMustBeTypedExactlyButCaseAndSpacingAreFree() {
        val state = TypingMissionState(MissionLanguage.ENGLISH, MissionDifficulty.EASY, total = 2, random = Random(8))
        val first = state.sentence
        assertTrue(first in MorningSentences.all(MissionLanguage.ENGLISH, MissionDifficulty.EASY))

        assertEquals(TypingResult.TYPING, state.onTyped(first.take(3)))
        assertFalse(state.hasTypo)
        assertEquals(3, state.correctPrefix)

        assertEquals(TypingResult.TYPING, state.onTyped(first.take(3) + "#"))
        assertTrue(state.hasTypo)

        assertEquals(TypingResult.SENTENCE_DONE, state.onTyped("  " + first.uppercase().replace(" ", "   ") + " "))
        assertEquals(1, state.completed)
        assertEquals("", state.typed)
        assertNotEquals("a new sentence", first, state.sentence)

        assertEquals(TypingResult.COMPLETE, state.onTyped(state.sentence))
        assertTrue(state.isComplete)
        assertEquals(TypingResult.COMPLETE, state.onTyped("anything"))
    }

    @Test
    fun thaiSentencesAcceptEquivalentSpellings() {
        val state = TypingMissionState(MissionLanguage.THAI, MissionDifficulty.MEDIUM, total = 1, random = Random(2))
        val sentence = state.sentence
        // A zero-width space between words and the tone mark typed before its vowel.
        val typed = sentence.replace("ที่", "ท\u0E48\u0E35").let { it.substring(0, 2) + "\u200B" + it.substring(2) }
        assertEquals(TypingResult.COMPLETE, state.onTyped(typed))
    }

    @Test
    fun restoredStateKeepsProgress() {
        val state = TypingMissionState(MissionLanguage.ENGLISH, MissionDifficulty.HARD, total = 3, completed = 2, sentence = "Rise and shine", typed = "Rise")
        assertEquals(2, state.completed)
        assertEquals("Rise", state.typed)
        assertEquals(TypingResult.COMPLETE, state.onTyped("rise and shine"))
    }
}
