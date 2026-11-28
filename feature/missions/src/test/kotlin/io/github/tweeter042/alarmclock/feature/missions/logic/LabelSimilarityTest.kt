package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelSimilarityTest {

    private val sink = mapOf("Sink" to 0.9f, "Tap" to 0.8f, "Bathroom" to 0.7f, "Plumbing fixture" to 0.6f)

    @Test
    fun identicalLabelsAreOneAndDisjointLabelsZero() {
        assertEquals(1f, LabelSimilarity.cosine(sink, sink), 1e-5f)
        assertEquals(0f, LabelSimilarity.cosine(sink, mapOf("Cup" to 0.9f, "Tableware" to 0.8f)), 1e-5f)
        assertEquals(0f, LabelSimilarity.cosine(emptyMap(), sink), 1e-5f)
        assertEquals(0f, LabelSimilarity.cosine(sink, emptyMap()), 1e-5f)
    }

    @Test
    fun similarityIsSymmetricCaseInsensitiveAndScaleInvariant() {
        val other = mapOf("sink" to 0.85f, "BATHROOM" to 0.75f, "Tap" to 0.6f, "Tile" to 0.5f)
        val ab = LabelSimilarity.cosine(sink, other)
        assertEquals(ab, LabelSimilarity.cosine(other, sink), 1e-5f)
        assertEquals(ab, LabelSimilarity.cosine(sink, other.mapValues { it.value * 0.5f }), 1e-4f)
        assertTrue("same sink from another angle: $ab", ab > 0.8f)
    }

    @Test
    fun invalidConfidencesAreIgnored() {
        val noisy = sink + mapOf("Ghost" to -1f, "Nothing" to 0f, "Broken" to Float.NaN, "  " to 0.9f)
        assertEquals(1f, LabelSimilarity.cosine(noisy, sink), 1e-5f)
    }

    @Test
    fun thresholdsRiseWithDifficulty() {
        assertEquals(0.35f, LabelSimilarity.threshold(MissionDifficulty.EASY))
        assertEquals(0.6f, LabelSimilarity.threshold(MissionDifficulty.EXPERT))
        val all = MissionDifficulty.entries.map(LabelSimilarity::threshold)
        assertEquals(all.sorted(), all)
    }

    @Test
    fun bestMatchPicksTheClosestTargetAndSkipsTargetsWithoutLabels() {
        val kettle = PhotoTarget(id = 1, label = "Kettle", imagePath = "a", labels = mapOf("Kettle" to 0.9f, "Kitchen appliance" to 0.7f))
        val basin = PhotoTarget(id = 2, label = "Sink", imagePath = "b", labels = sink)
        val empty = PhotoTarget(id = 3, label = "Blank", imagePath = "c")
        val (best, score) = LabelSimilarity.bestMatch(mapOf("Sink" to 0.8f, "Tap" to 0.5f), listOf(kettle, empty, basin))!!
        assertEquals(basin, best)
        assertTrue(score > 0.6f)
        assertNull(LabelSimilarity.bestMatch(sink, listOf(empty)))
    }

    @Test
    fun matchesAnyDependsOnDifficulty() {
        val target = PhotoTarget(id = 1, label = "Sink", imagePath = "x", labels = sink)
        // Shares only part of the labels: about 0.5 similar.
        val partial = mapOf("Sink" to 0.9f, "Tap" to 0.5f, "Mirror" to 0.9f, "Towel" to 0.6f)
        val score = LabelSimilarity.cosine(partial, sink)
        assertTrue("score $score", score in 0.35f..0.6f)
        assertTrue(LabelSimilarity.matchesAny(partial, listOf(target), MissionDifficulty.EASY))
        assertFalse(LabelSimilarity.matchesAny(partial, listOf(target), MissionDifficulty.EXPERT))
        assertFalse(LabelSimilarity.matchesAny(partial, emptyList(), MissionDifficulty.EASY))
    }

    @Test
    fun topLabelsAreTheMostConfident() {
        assertEquals(listOf("Sink", "Tap"), LabelSimilarity.topLabels(sink, 2))
        assertEquals(emptyList<String>(), LabelSimilarity.topLabels(emptyMap()))
    }
}
