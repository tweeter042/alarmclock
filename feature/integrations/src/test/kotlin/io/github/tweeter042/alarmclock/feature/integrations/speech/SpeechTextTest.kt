package io.github.tweeter042.alarmclock.feature.integrations.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTextTest {

    @Test
    fun `short text is one chunk`() {
        assertEquals(listOf("Good morning. It's 7:30 AM."), SpeechText.chunks("  Good morning. It's 7:30 AM.  ", 100))
    }

    @Test
    fun `long text splits at sentence ends first`() {
        val text = "First sentence is here. Second sentence follows it. Third one ends the paragraph."
        val chunks = SpeechText.chunks(text, 60)
        assertEquals(listOf("First sentence is here. Second sentence follows it.", "Third one ends the paragraph."), chunks)
        assertTrue(chunks.all { it.length <= 60 })
    }

    @Test
    fun `thai text splits at spaces and very long words are cut`() {
        val thai = "อรุณสวัสดิ์ ขณะนี้เวลา 7 นาฬิกา 30 นาที วันนี้ตรงกับวันอาทิตย์ที่ 29 พฤศจิกายน 2569 ขอให้เป็นวันที่ดีนะ"
        val chunks = SpeechText.chunks(thai, 40)
        assertTrue(chunks.all { it.length <= 40 })
        assertEquals(thai.replace(" ", ""), chunks.joinToString("").replace(" ", ""))
        val word = "a".repeat(95)
        assertEquals(listOf(40, 40, 15), SpeechText.chunks(word, 40).map { it.length })
    }

    @Test
    fun `utterance ids mark the last chunk of a batch`() {
        val first = SpeechText.utteranceId("b1", 0, 2)
        val last = SpeechText.utteranceId("b1", 2, 2)
        assertEquals("b1", SpeechText.batchOf(first))
        assertEquals("b1", SpeechText.batchOf(last))
        assertFalse(SpeechText.isLast(first))
        assertTrue(SpeechText.isLast(last))
        assertTrue(SpeechText.isLast(SpeechText.utteranceId("only", 0, 0)))
    }

    @Test
    fun `rate and timeout`() {
        assertEquals(1f, SpeechText.rate(100))
        assertEquals(0.5f, SpeechText.rate(10))
        assertEquals(2f, SpeechText.rate(400))
        val normal = SpeechText.timeoutMillis("x".repeat(100), 100)
        assertEquals(27_000L, normal)
        assertEquals("slow speech gets twice as long", 54_000L, SpeechText.timeoutMillis("x".repeat(100), 50))
        assertEquals(240_000L, SpeechText.timeoutMillis("x".repeat(10_000), 100))
    }
}
