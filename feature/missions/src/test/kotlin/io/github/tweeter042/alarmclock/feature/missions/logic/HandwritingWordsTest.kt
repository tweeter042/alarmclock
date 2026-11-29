package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.feature.missions.platform.InkPoint
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.HandwritingMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.InkResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HandwritingWordsTest {

    @Test
    fun everyLevelHasWordsAndHarderMeansLonger() {
        MissionLanguage.entries.forEach { language ->
            val averages = MissionDifficulty.entries.map { d ->
                val words = HandwritingWords.all(language, d)
                assertTrue(words.size >= 10)
                assertEquals(words.size, words.toSet().size)
                words.map { it.length }.average()
            }
            assertEquals("$language", averages.sorted(), averages)
        }
    }

    @Test
    fun matchingIgnoresCaseSpacesAndInvisibleCharacters() {
        assertTrue(HandwritingWords.matches(listOf("sunrlse", "Sunrise"), "sunrise"))
        assertTrue(HandwritingWords.matches(listOf("goodmorning"), "good morning"))
        assertTrue(HandwritingWords.matches(listOf("Good  Morning"), "good morning"))
        assertFalse(HandwritingWords.matches(listOf("sunrlse", "sunrice"), "sunrise"))
        assertFalse(HandwritingWords.matches(emptyList(), "sun"))
        assertTrue(HandwritingWords.matches(listOf("อรุณ\u200Bสวัสดิ์"), "อรุณสวัสดิ์"))
        assertTrue(HandwritingWords.matches(listOf("ท\u0E48\u0E35"), "ที่"))
    }

    @Test
    fun missionStateWalksThroughTheWords() {
        val state = HandwritingMissionState(MissionLanguage.ENGLISH, MissionDifficulty.EASY, total = 2, random = Random(4))
        assertTrue(state.isEmpty)
        state.start(InkPoint(1f, 1f, 0))
        state.extend(InkPoint(5f, 5f, 10))
        assertTrue(state.isDrawing)
        state.end()
        assertFalse(state.isDrawing)
        assertEquals(1, state.strokes.size)
        assertEquals(2, state.strokes[0].points.size)

        val first = state.word
        assertEquals(InkResult.WRONG, state.accept(listOf("nonsense")))
        assertEquals("nonsense", state.misread)
        assertEquals(InkResult.WRONG, state.accept(emptyList()))
        assertEquals("unreadable", "", state.misread)

        state.undo()
        assertTrue(state.isEmpty)
        state.start(InkPoint(0f, 0f, 0)); state.end()
        assertEquals(InkResult.WORD_DONE, state.accept(listOf(first.uppercase())))
        assertEquals(1, state.completed)
        assertTrue("strokes cleared for the next word", state.isEmpty)
        assertNotEquals(first, state.word)
        assertEquals(InkResult.COMPLETE, state.accept(listOf(state.word)))
        assertTrue(state.isComplete)
    }

    @Test
    fun clearAndUndoBumpTheStrokeVersion() {
        val state = HandwritingMissionState(MissionLanguage.THAI, MissionDifficulty.MEDIUM, total = 1, random = Random(1))
        val v0 = state.strokeVersion
        state.start(InkPoint(0f, 0f, 0)); state.end()
        state.start(InkPoint(1f, 0f, 5)); state.end()
        assertEquals(v0 + 2, state.strokeVersion)
        state.undo()
        assertEquals(1, state.strokes.size)
        state.clear()
        assertTrue(state.isEmpty)
        assertEquals(v0 + 4, state.strokeVersion)
        assertTrue(state.word in HandwritingWords.all(MissionLanguage.THAI, MissionDifficulty.MEDIUM))
    }
}
