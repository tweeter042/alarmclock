package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import kotlin.random.Random

/** An arithmetic operator as shown on screen. */
enum class MathOp(val symbol: String) {
    PLUS("+"),
    /** Shown with the real minus sign (U+2212), not a hyphen. */
    MINUS("\u2212"),
    TIMES("\u00D7"),
}

/** One token of a displayed problem: "(23 × 14) + 92" is Open, 23, ×, 14, Close, +, 92. */
sealed interface MathToken {
    data class Num(val value: Int) : MathToken
    data class Op(val op: MathOp) : MathToken
    data object Open : MathToken
    data object Close : MathToken
}

/**
 * A problem and its answer. Every generated answer is a whole number ≥ 0, so the keypad needs no
 * minus key.
 */
data class MathProblem(val tokens: List<MathToken>, val answer: Int) {

    /** "(23 × 14) + 92"; [number] localizes digits (Thai numerals). */
    fun display(number: (Int) -> String = Int::toString): String = buildString {
        tokens.forEach { token ->
            when (token) {
                is MathToken.Num -> append(number(token.value))
                // At large font sizes the line may only wrap after + or −, never inside "23 × 14".
                is MathToken.Op -> append('\u00A0').append(token.op.symbol).append(if (token.op == MathOp.TIMES) '\u00A0' else ' ')
                MathToken.Open -> append('(')
                MathToken.Close -> append(')')
            }
        }
    }

    /** Words for screen readers: "23 times 14, plus 92". [word] maps operators to localized words. */
    fun spoken(word: (MathOp) -> String, number: (Int) -> String = Int::toString): String = buildString {
        tokens.forEach { token ->
            when (token) {
                is MathToken.Num -> append(number(token.value))
                is MathToken.Op -> append(' ').append(word(token.op)).append(' ')
                MathToken.Open, MathToken.Close -> Unit
            }
        }
    }

    /** Evaluates [tokens] independently of [answer] (used by tests and as a self-check). */
    fun evaluate(): Int = MathEvaluator.evaluate(tokens)
}

/**
 * Problems per difficulty (all results are positive whole numbers):
 * - EASY: a + b or a − b with numbers 1–20.
 * - MEDIUM: two-digit addition or subtraction, or a times-table product a × b (2–12).
 * - HARD: (a × b) + c with two-digit terms.
 * - EXPERT: (a × b) + (c × d) with two- and three-digit numbers.
 */
class MathProblemGenerator(private val random: Random = Random.Default) {

    fun next(difficulty: MissionDifficulty): MathProblem = when (difficulty) {
        MissionDifficulty.EASY -> easy()
        MissionDifficulty.MEDIUM -> medium()
        MissionDifficulty.HARD -> hard()
        MissionDifficulty.EXPERT -> expert()
    }

    /** A problem different from [previous] (a wrong answer always brings a new problem). */
    fun nextDifferent(difficulty: MissionDifficulty, previous: MathProblem?): MathProblem {
        repeat(MAX_ATTEMPTS) {
            val candidate = next(difficulty)
            if (candidate != previous) return candidate
        }
        return next(difficulty)
    }

    private fun easy(): MathProblem = if (random.nextBoolean()) {
        val a = random.nextInt(1, 21)
        val b = random.nextInt(1, 21)
        binary(a, MathOp.PLUS, b, a + b)
    } else {
        // a > b so the result is at least 1.
        val a = random.nextInt(2, 21)
        val b = random.nextInt(1, a)
        binary(a, MathOp.MINUS, b, a - b)
    }

    private fun medium(): MathProblem = when (random.nextInt(3)) {
        0 -> {
            val a = random.nextInt(10, 100)
            val b = random.nextInt(10, 100)
            binary(a, MathOp.PLUS, b, a + b)
        }
        1 -> {
            val a = random.nextInt(20, 100)
            val b = random.nextInt(10, a)
            binary(a, MathOp.MINUS, b, a - b)
        }
        else -> {
            val a = random.nextInt(2, 13)
            val b = random.nextInt(2, 13)
            binary(a, MathOp.TIMES, b, a * b)
        }
    }

    private fun hard(): MathProblem {
        val a = twoDigitFactor(11, 49)
        val b = twoDigitFactor(11, 29)
        val c = random.nextInt(11, 100)
        val tokens = listOf(
            MathToken.Open, MathToken.Num(a), MathToken.Op(MathOp.TIMES), MathToken.Num(b), MathToken.Close,
            MathToken.Op(MathOp.PLUS), MathToken.Num(c),
        )
        return MathProblem(tokens, a * b + c)
    }

    private fun expert(): MathProblem {
        val a = threeDigitFactor()
        val b = twoDigitFactor(11, 29)
        val c = twoDigitFactor(11, 99)
        val d = twoDigitFactor(11, 29)
        val tokens = listOf(
            MathToken.Open, MathToken.Num(a), MathToken.Op(MathOp.TIMES), MathToken.Num(b), MathToken.Close,
            MathToken.Op(MathOp.PLUS),
            MathToken.Open, MathToken.Num(c), MathToken.Op(MathOp.TIMES), MathToken.Num(d), MathToken.Close,
        )
        return MathProblem(tokens, a * b + c * d)
    }

    /** A factor in [from]..[to] that is not a multiple of 10 (× 20 is no challenge). */
    private fun twoDigitFactor(from: Int, to: Int): Int {
        while (true) {
            val v = random.nextInt(from, to + 1)
            if (v % 10 != 0) return v
        }
    }

    private fun threeDigitFactor(): Int {
        while (true) {
            val v = random.nextInt(101, 200)
            if (v % 10 != 0) return v
        }
    }

    private fun binary(a: Int, op: MathOp, b: Int, answer: Int) =
        MathProblem(listOf(MathToken.Num(a), MathToken.Op(op), MathToken.Num(b)), answer)

    companion object {
        private const val MAX_ATTEMPTS = 8

        /** Longest answer that can be typed (EXPERT answers have at most 4 digits). */
        const val MAX_ANSWER_DIGITS = 6
    }
}

/** Evaluates a token list with normal precedence (× before + and −) and parentheses. */
internal object MathEvaluator {
    fun evaluate(tokens: List<MathToken>): Int {
        var index = 0

        fun parseExpression(): Int {
            fun parsePrimary(): Int {
                val token = tokens[index++]
                return when (token) {
                    is MathToken.Num -> token.value
                    MathToken.Open -> {
                        val inner = parseExpression()
                        check(tokens[index++] == MathToken.Close) { "Unbalanced parentheses" }
                        inner
                    }
                    else -> error("Unexpected token $token")
                }
            }

            fun parseTerm(): Int {
                var value = parsePrimary()
                while (index < tokens.size && (tokens[index] as? MathToken.Op)?.op == MathOp.TIMES) {
                    index++
                    value *= parsePrimary()
                }
                return value
            }

            var value = parseTerm()
            while (index < tokens.size) {
                val op = (tokens[index] as? MathToken.Op)?.op ?: break
                index++
                value = if (op == MathOp.PLUS) value + parseTerm() else value - parseTerm()
            }
            return value
        }

        return parseExpression()
    }
}
