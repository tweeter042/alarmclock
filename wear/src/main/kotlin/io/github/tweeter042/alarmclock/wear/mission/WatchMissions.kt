package io.github.tweeter042.alarmclock.wear.mission

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

enum class MathOp { PLUS, MINUS, TIMES }

/**
 * A sum on the watch, answered by tapping one of four [options]: [left] [op] [right], plus [plus]
 * when set (shown on a second line, "23 × 7" / "+ 45": the product comes first).
 */
data class MathProblem(
    val left: Int,
    val op: MathOp,
    val right: Int,
    val answer: Int,
    val options: List<Int>,
    val plus: Int? = null,
) {
    /** The problem worked out from its numbers (independent of [answer]; tests and a self-check). */
    fun evaluate(): Int {
        val first = when (op) {
            MathOp.PLUS -> left + right
            MathOp.MINUS -> left - right
            MathOp.TIMES -> left * right
        }
        return first + (plus ?: 0)
    }
}

/**
 * Math problems sized for a watch, by the alarm's difficulty (pure, unit tested), answered by
 * multiple choice (typing digits on a round screen is slow and error-prone):
 * - EASY: a + b or a − b with numbers 1–20;
 * - MEDIUM: two-digit sums and differences, or a small product;
 * - HARD: a two-digit times a one-digit number, plus a two-digit number;
 * - EXPERT: a product of two two-digit numbers, plus a two-digit number.
 * Every answer is a whole number ≥ 0.
 */
object MathProblems {
    const val OPTION_COUNT = 4

    fun next(random: Random, difficulty: MissionDifficulty = MissionDifficulty.MEDIUM): MathProblem = when (difficulty) {
        MissionDifficulty.EASY -> easy(random)
        MissionDifficulty.MEDIUM -> medium(random)
        MissionDifficulty.HARD -> productPlus(random, factor(random, 11, 29), random.nextInt(3, 10))
        MissionDifficulty.EXPERT -> productPlus(random, factor(random, 11, 29), factor(random, 11, 19))
    }

    private fun easy(random: Random): MathProblem = if (random.nextBoolean()) {
        binary(random, random.nextInt(1, 21), MathOp.PLUS, random.nextInt(1, 21))
    } else {
        val a = random.nextInt(2, 21)
        binary(random, a, MathOp.MINUS, random.nextInt(1, a))
    }

    private fun medium(random: Random): MathProblem {
        val op = MathOp.entries[random.nextInt(MathOp.entries.size)]
        val (left, right) = when (op) {
            MathOp.PLUS -> random.nextInt(12, 90) to random.nextInt(11, 90)
            MathOp.MINUS -> {
                val a = random.nextInt(30, 100)
                a to random.nextInt(11, a - 5)
            }
            MathOp.TIMES -> random.nextInt(3, 10) to random.nextInt(6, 20)
        }
        return binary(random, left, op, right)
    }

    private fun productPlus(random: Random, left: Int, right: Int): MathProblem {
        val plus = random.nextInt(11, 100)
        val answer = left * right + plus
        return MathProblem(left, MathOp.TIMES, right, answer, options(answer, random), plus)
    }

    private fun binary(random: Random, left: Int, op: MathOp, right: Int): MathProblem {
        val answer = MathProblem(left, op, right, 0, emptyList()).evaluate()
        return MathProblem(left, op, right, answer, options(answer, random))
    }

    /** A factor in [from]..[to] that is not a multiple of 10 (× 20 is no challenge). */
    private fun factor(random: Random, from: Int, to: Int): Int {
        while (true) {
            val value = random.nextInt(from, to + 1)
            if (value % 10 != 0) return value
        }
    }

    /** The answer plus three plausible wrong answers (off by one, by ten, digits swapped), shuffled. */
    fun options(answer: Int, random: Random): List<Int> {
        val candidates = linkedSetOf<Int>()
        val swapped = answer.toString().reversed().toIntOrNull()
        listOfNotNull(answer + 1, answer - 1, answer + 10, answer - 10, answer + 2, swapped)
            .filter { it >= 0 && it != answer }
            .shuffled(random)
            .forEach { candidates += it }
        var step = 3
        while (candidates.size < OPTION_COUNT - 1) {
            candidates += answer + step
            step++
        }
        return (candidates.take(OPTION_COUNT - 1) + answer).shuffled(random)
    }
}

/**
 * Counts wrist shakes from accelerometer samples (pure, unit tested): a shake is the acceleration
 * magnitude leaving gravity by more than [threshold] m/s², counted at most every [minGapMillis].
 */
class ShakeCounter(private val threshold: Float = thresholdFor(MissionDifficulty.MEDIUM), private val minGapMillis: Long = 250L) {
    var count: Int = 0
        private set
    private var lastShakeAt: Long = Long.MIN_VALUE / 2

    /** Returns true when this sample counted a shake. */
    fun onSample(at: Long, x: Float, y: Float, z: Float): Boolean {
        val magnitude = sqrt(x * x + y * y + z * z)
        if (abs(magnitude - GRAVITY) < threshold) return false
        if (at - lastShakeAt < minGapMillis) return false
        lastShakeAt = at
        count++
        return true
    }

    companion object {
        const val GRAVITY = 9.81f

        /** m/s² beyond gravity per shake: a flick of the wrist for EASY, a vigorous swing for EXPERT. */
        fun thresholdFor(difficulty: MissionDifficulty): Float = when (difficulty) {
            MissionDifficulty.EASY -> 6f
            MissionDifficulty.MEDIUM -> 8f
            MissionDifficulty.HARD -> 11f
            MissionDifficulty.EXPERT -> 14f
        }

        fun forDifficulty(difficulty: MissionDifficulty) = ShakeCounter(thresholdFor(difficulty))
    }
}
