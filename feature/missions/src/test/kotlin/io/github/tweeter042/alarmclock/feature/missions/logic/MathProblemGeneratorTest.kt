package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MathMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MathResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MathProblemGeneratorTest {

    private fun problems(difficulty: MissionDifficulty, n: Int = 3_000, seed: Int = 42): List<MathProblem> {
        val generator = MathProblemGenerator(Random(seed))
        return List(n) { generator.next(difficulty) }
    }

    private fun MathProblem.numbers() = tokens.filterIsInstance<MathToken.Num>().map { it.value }
    private fun MathProblem.ops() = tokens.filterIsInstance<MathToken.Op>().map { it.op }

    @Test
    fun everyAnswerMatchesTheExpression() {
        MissionDifficulty.entries.forEach { difficulty ->
            problems(difficulty).forEach { p ->
                assertEquals("$difficulty ${p.display()}", p.evaluate(), p.answer)
            }
        }
    }

    @Test
    fun answersAreNeverNegativeAndFitTheKeypad() {
        MissionDifficulty.entries.forEach { difficulty ->
            problems(difficulty).forEach { p ->
                assertTrue("${p.display()} = ${p.answer}", p.answer >= 0)
                assertTrue(p.answer.toString().length <= MathProblemGenerator.MAX_ANSWER_DIGITS)
            }
        }
    }

    @Test
    fun easyIsAdditionOrSubtractionWithinTwenty() {
        val all = problems(MissionDifficulty.EASY)
        all.forEach { p ->
            assertEquals(2, p.numbers().size)
            assertTrue(p.numbers().all { it in 1..20 })
            assertTrue(p.ops().single() in setOf(MathOp.PLUS, MathOp.MINUS))
            // No negative results (and no zero either: a > b).
            assertTrue("${p.display()} = ${p.answer}", p.answer >= 1)
        }
        assertTrue(all.any { it.ops().single() == MathOp.PLUS })
        assertTrue(all.any { it.ops().single() == MathOp.MINUS })
    }

    @Test
    fun mediumIsTwoDigitSumsOrTimesTables() {
        val all = problems(MissionDifficulty.MEDIUM)
        all.forEach { p ->
            val (a, b) = p.numbers()
            when (p.ops().single()) {
                MathOp.PLUS -> assertTrue(a in 10..99 && b in 10..99)
                MathOp.MINUS -> {
                    assertTrue(a in 10..99 && b in 10..99)
                    assertTrue(a > b)
                }
                MathOp.TIMES -> assertTrue("$a × $b", a in 2..12 && b in 2..12)
            }
        }
        assertEquals(setOf(MathOp.PLUS, MathOp.MINUS, MathOp.TIMES), all.map { it.ops().single() }.toSet())
    }

    @Test
    fun hardIsProductPlusTermWithTwoDigitNumbers() {
        problems(MissionDifficulty.HARD).forEach { p ->
            assertEquals(listOf(MathOp.TIMES, MathOp.PLUS), p.ops())
            val (a, b, c) = p.numbers()
            assertTrue(a in 10..99 && b in 10..99 && c in 10..99)
            assertTrue("no ×10 shortcuts", a % 10 != 0 && b % 10 != 0)
            assertEquals(a * b + c, p.answer)
        }
    }

    @Test
    fun expertIsTwoProductsWithTwoAndThreeDigitNumbers() {
        problems(MissionDifficulty.EXPERT).forEach { p ->
            assertEquals(listOf(MathOp.TIMES, MathOp.PLUS, MathOp.TIMES), p.ops())
            val (a, b, c, d) = p.numbers()
            assertTrue(a in 100..999)
            assertTrue(listOf(b, c, d).all { it in 10..99 })
            assertEquals(a * b + c * d, p.answer)
        }
    }

    @Test
    fun harderLevelsHaveBiggerAnswersOnAverage() {
        val averages = MissionDifficulty.entries.map { d -> problems(d).map { it.answer }.average() }
        assertEquals(averages.sorted(), averages)
    }

    @Test
    fun displayUsesRealSymbolsAndKeepsProductsTogether() {
        val p = MathProblem(
            listOf(
                MathToken.Open, MathToken.Num(23), MathToken.Op(MathOp.TIMES), MathToken.Num(14), MathToken.Close,
                MathToken.Op(MathOp.PLUS), MathToken.Num(92),
            ),
            414,
        )
        assertEquals("(23\u00A0×\u00A014)\u00A0+ 92", p.display())
        assertEquals("(๒๓\u00A0×\u00A0๑๔)\u00A0+ ๙๒", p.display { n -> n.toString().map { '๐' + (it - '0') }.joinToString("") })
        assertEquals("23 times 14 plus 92", p.spoken({ if (it == MathOp.TIMES) "times" else "plus" }).replace("  ", " "))
        assertEquals("−", MathOp.MINUS.symbol)
    }

    @Test
    fun nextDifferentNeverRepeatsThePreviousProblem() {
        val generator = MathProblemGenerator(Random(7))
        var previous: MathProblem? = null
        repeat(500) {
            val next = generator.nextDifferent(MissionDifficulty.EASY, previous)
            assertNotEquals(previous, next)
            previous = next
        }
    }

    @Test
    fun stateCountsCorrectAnswersAndReplacesProblemAfterWrongOne() {
        val state = MathMissionState(MissionDifficulty.MEDIUM, total = 2, generator = MathProblemGenerator(Random(1)))
        assertEquals(MathResult.IGNORED, state.submit())

        val first = state.problem
        val wrong = (first.answer + 1).toString()
        wrong.forEach(state::type)
        assertEquals(MathResult.WRONG, state.submit())
        assertTrue(state.showWrong)
        assertNotEquals(first, state.problem)
        assertEquals(0, state.solvedCount)
        assertEquals("", state.input)

        state.problem.answer.toString().forEach(state::type)
        assertFalse(state.showWrong)
        assertEquals(MathResult.CORRECT, state.submit())
        assertEquals(1, state.solvedCount)

        state.problem.answer.toString().forEach(state::type)
        assertEquals(MathResult.COMPLETE, state.submit())
        assertTrue(state.isComplete)
        assertEquals(MathResult.IGNORED, state.submit())
    }

    @Test
    fun keypadInputIsLimitedAndEditable() {
        val state = MathMissionState(MissionDifficulty.EASY, total = 1, generator = MathProblemGenerator(Random(3)))
        "0".forEach(state::type)
        "7".forEach(state::type)
        assertEquals("leading zero replaced", "7", state.input)
        "12345678".forEach(state::type)
        assertEquals(MathProblemGenerator.MAX_ANSWER_DIGITS, state.input.length)
        state.backspace()
        assertEquals(MathProblemGenerator.MAX_ANSWER_DIGITS - 1, state.input.length)
        state.type('x')
        assertEquals(MathProblemGenerator.MAX_ANSWER_DIGITS - 1, state.input.length)
        state.clear()
        assertEquals("", state.input)
    }

    @Test
    fun savedProblemsRoundTrip() {
        val generator = MathProblemGenerator(Random(9))
        MissionDifficulty.entries.forEach { d ->
            val p = generator.next(d)
            assertEquals(p, MathMissionState.decode(MathMissionState.encode(p)))
        }
        assertEquals(null, MathMissionState.decode("garbage"))
    }
}
