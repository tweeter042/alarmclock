package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import java.util.Locale
import kotlin.math.sqrt

/**
 * Compares what ML Kit image labeling saw in a photo with the labels stored for a registered
 * object. Both are "label → confidence" maps; their cosine similarity is 1 for the same labels
 * with proportional confidences and 0 when nothing is shared.
 */
object LabelSimilarity {

    /** Cosine similarity of two label → confidence maps (labels compared case-insensitively). */
    fun cosine(a: Map<String, Float>, b: Map<String, Float>): Float {
        val x = canonical(a)
        val y = canonical(b)
        if (x.isEmpty() || y.isEmpty()) return 0f
        var dot = 0.0
        x.forEach { (label, value) -> y[label]?.let { dot += value * it } }
        val nx = sqrt(x.values.sumOf { (it * it).toDouble() })
        val ny = sqrt(y.values.sumOf { (it * it).toDouble() })
        if (nx == 0.0 || ny == 0.0) return 0f
        return (dot / (nx * ny)).toFloat().coerceIn(0f, 1f)
    }

    /** Minimum similarity that counts as "the same object". Harder levels need a closer match. */
    fun threshold(difficulty: MissionDifficulty): Float = when (difficulty) {
        MissionDifficulty.EASY -> 0.35f
        MissionDifficulty.MEDIUM -> 0.45f
        MissionDifficulty.HARD -> 0.52f
        MissionDifficulty.EXPERT -> 0.60f
    }

    /** The registered target that looks most like [detected], with its similarity. */
    fun bestMatch(detected: Map<String, Float>, targets: List<PhotoTarget>): Pair<PhotoTarget, Float>? =
        targets.filter { it.labels.isNotEmpty() }
            .map { it to cosine(detected, it.labels) }
            .maxByOrNull { it.second }

    /** True if [detected] matches any of [targets] closely enough for [difficulty]. */
    fun matchesAny(detected: Map<String, Float>, targets: List<PhotoTarget>, difficulty: MissionDifficulty): Boolean {
        val best = bestMatch(detected, targets) ?: return false
        return best.second >= threshold(difficulty)
    }

    /** The [count] most confident labels, for "I can see: cup, table, …". */
    fun topLabels(labels: Map<String, Float>, count: Int = 3): List<String> =
        labels.entries.sortedByDescending { it.value }.take(count).map { it.key }

    private fun canonical(map: Map<String, Float>): Map<String, Float> {
        val out = HashMap<String, Float>(map.size)
        map.forEach { (label, value) ->
            if (value <= 0f || value.isNaN()) return@forEach
            val key = label.trim().lowercase(Locale.ROOT)
            if (key.isEmpty()) return@forEach
            // The same label twice (different case): keep the higher confidence.
            out[key] = maxOf(out[key] ?: 0f, value)
        }
        return out
    }
}
