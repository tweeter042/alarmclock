package io.github.tweeter042.alarmclock.feature.missions.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextNormalizerTest {

    @Test
    fun whitespaceAndCaseDoNotMatter() {
        assertTrue(TextNormalizer.matches("  good   MORNING\tsunshine ", "Good morning sunshine"))
        assertTrue(TextNormalizer.matches("good\u00A0morning", "Good morning"))
        assertFalse(TextNormalizer.matches("goodmorning", "Good morning"))
        assertFalse(TextNormalizer.matches("Good mornin", "Good morning"))
    }

    @Test
    fun decomposedAccentsEqualComposedOnes() {
        assertTrue(TextNormalizer.matches("cafe\u0301", "café"))
    }

    @Test
    fun typographicApostrophesBecomeAscii() {
        assertTrue(TextNormalizer.matches("it’s fine", "It's fine"))
    }

    @Test
    fun zeroWidthCharactersAreIgnored() {
        assertTrue(TextNormalizer.matches("อรุณ\u200Bสวัสดิ์", "อรุณสวัสดิ์"))
        assertTrue(TextNormalizer.matches("\uFEFFสวัสดี\u200C\u200D", "สวัสดี"))
        assertTrue(TextNormalizer.matches("wake\u00ADup", "wakeup"))
    }

    @Test
    fun thaiSaraAmWrittenAsTwoCharactersMatches() {
        // น + ้ + \u0E4D + า  and  น + \u0E4D + ้ + า  both mean "น้ำ" (น + ้ + ำ).
        assertTrue(TextNormalizer.matches("น้\u0E4D\u0E32", "น้ำ"))
        assertTrue(TextNormalizer.matches("น\u0E4D\u0E49\u0E32", "น้ำ"))
        assertTrue(TextNormalizer.matches("ทำ", "ท\u0E4D\u0E32"))
    }

    @Test
    fun thaiToneMarkTypedBeforeTheVowelMatches() {
        // "ที่" is ท + ี + ่ ; a keyboard may produce ท + ่ + ี.
        assertTrue(TextNormalizer.matches("ท\u0E48\u0E35", "ที่"))
        assertTrue(TextNormalizer.matches("วันใหม่ท\u0E48\u0E35สดใส", "วันใหม่ที่สดใส"))
        // Different tone marks are still different words.
        assertFalse(TextNormalizer.matches("ที้", "ที่"))
    }

    @Test
    fun thaiTextKeepsItsLength() {
        val sentence = "เช้านี้ฉันตื่นมาพร้อมรอยยิ้ม"
        assertEquals(sentence.length, TextNormalizer.normalize(sentence).length)
        assertEquals(sentence, TextNormalizer.normalize(sentence))
    }

    @Test
    fun prefixLengthAndTrackingForHighlighting() {
        val target = "Rise and shine"
        assertEquals(0, TextNormalizer.correctPrefixLength("", target))
        assertEquals(4, TextNormalizer.correctPrefixLength("rise", target))
        assertEquals(4, TextNormalizer.correctPrefixLength("Rise ", target))
        assertEquals(6, TextNormalizer.correctPrefixLength("rise abd", target))
        assertTrue(TextNormalizer.isOnTrack("RISE an", target))
        assertFalse(TextNormalizer.isOnTrack("rise abd", target))
        assertTrue(TextNormalizer.isOnTrack("ยิ้ม", "ยิ้มรับวันใหม่"))
    }
}
