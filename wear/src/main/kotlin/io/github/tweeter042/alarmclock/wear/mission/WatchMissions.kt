package io.github.tweeter042.alarmclock.wear.mission

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDefaults
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

enum class MathOp { PLUS, MINUS, TIMES }

/** A sum on the watch, answered by tapping one of four [options]. */
data class MathProblem(val left: Int, val op: MathOp, val right: Int, val answer: Int, val options: List<Int>)

/**
 * Math problems sized for a watch (pure, unit tested): two-digit sums and differences and small
 * products, answered by multiple choice (typing digits on a round screen is slow and error-prone).
 */
object MathProblems {
    const val OPTION_COUNT = 4

    fun next(random: Random): MathProblem {
        val op = MathOp.entries[random.nextInt(MathOp.entries.size)]
        val (left, right) = when (op) {
            MathOp.PLUS -> random.nextInt(12, 90) to random.nextInt(11, 90)
            MathOp.MINUS -> {
                val a = random.nextInt(30, 100)
                a to random.nextInt(11, a - 5)
            }
            MathOp.TIMES -> random.nextInt(3, 10) to random.nextInt(6, 20)
        }
        val answer = when (op) {
            MathOp.PLUS -> left + right
            MathOp.MINUS -> left - right
            MathOp.TIMES -> left * right
        }
        return MathProblem(left, op, right, answer, options(answer, random))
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

    /** Problems to solve for the watch's math mission. */
    fun count(): Int = MissionDefaults.defaultCount(MissionType.MATH)
}

/**
 * Counts wrist shakes from accelerometer samples (pure, unit tested): a shake is the acceleration
 * magnitude leaving gravity by more than [threshold] m/s², counted at most every [minGapMillis].
 */
class ShakeCounter(private val threshold: Float = 8f, private val minGapMillis: Long = 250L) {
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

        /** Shakes to do for the watch's shake mission. */
        fun target(): Int = MissionDefaults.defaultCount(MissionType.SHAKE)
    }
}
