package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.feature.missions.ui.components.PasteGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MorningSentencesTest {

    @Test
    fun atLeastFortySentencesPerLanguage() {
        MissionLanguage.entries.forEach { language ->
            val all = MorningSentences.all(language)
            assertTrue("$language has ${all.size}", all.size >= 40)
            assertEquals("no duplicates in $language", all.size, all.toSet().size)
            MissionDifficulty.entries.forEach { d -> assertTrue(MorningSentences.all(language, d).size >= 10) }
        }
    }

    @Test
    fun sentencesAreAlreadyNormalisedAndHaveNoPunctuation() {
        MissionLanguage.entries.forEach { language ->
            MorningSentences.all(language).forEach { sentence ->
                assertEquals(sentence, sentence.trim())
                assertFalse("double space: $sentence", "  " in sentence)
                assertEquals(sentence.lowercase(), TextNormalizer.normalize(sentence))
                assertFalse("punctuation: $sentence", sentence.any { it in ".,!?;:'\"’“”-" })
            }
        }
    }

    @Test
    fun englishLengthGrowsWithDifficulty() {
        val words = MissionDifficulty.entries.map { d -> MorningSentences.all(MissionLanguage.ENGLISH, d).map { it.split(' ').size } }
        assertTrue(words[0].all { it in 3..5 })
        assertTrue(words[1].all { it in 6..8 })
        assertTrue(words[2].all { it in 9..12 })
        assertTrue(words[3].all { it >= 13 })
    }

    @Test
    fun thaiLengthGrowsWithDifficulty() {
        val lengths = MissionDifficulty.entries.map { d -> MorningSentences.all(MissionLanguage.THAI, d).map { it.length } }
        for (i in 1 until lengths.size) {
            assertTrue("level $i is longer on average", lengths[i].average() > lengths[i - 1].average())
            assertTrue("the shortest of level $i is longer than the longest of level ${i - 2}", i < 2 || lengths[i].min() > lengths[i - 2].max())
        }
        MorningSentences.all(MissionLanguage.THAI).forEach { s -> assertTrue("Thai only: $s", s.all { it == ' ' || it in '฀'..'๿' }) }
    }

    @Test
    fun wordsAreShorterThanThePasteGuard() {
        MorningSentences.all(MissionLanguage.ENGLISH).flatMap { it.split(' ') }.forEach { word ->
            assertTrue(word, word.length < PasteGuard.MAX_INSERT)
        }
        // Pasting a whole sentence (beyond the shortest phrases) is refused.
        listOf(MissionDifficulty.MEDIUM, MissionDifficulty.HARD, MissionDifficulty.EXPERT).forEach { d ->
            MissionLanguage.entries.forEach { language ->
                MorningSentences.all(language, d).forEach { assertTrue(it, it.length > PasteGuard.MAX_INSERT) }
            }
        }
    }

    @Test
    fun pickAvoidsSentencesAlreadyShown() {
        val random = Random(5)
        val shown = mutableListOf<String>()
        repeat(MorningSentences.all(MissionLanguage.ENGLISH, MissionDifficulty.EASY).size) {
            shown += MorningSentences.pick(MissionLanguage.ENGLISH, MissionDifficulty.EASY, random, shown)
        }
        assertEquals(shown.size, shown.toSet().size)
        // Once all have been shown it still returns one.
        assertTrue(MorningSentences.pick(MissionLanguage.ENGLISH, MissionDifficulty.EASY, random, shown) in shown)
    }
}
