package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import kotlin.random.Random

/**
 * Parameters of the MEMORY mission for one difficulty: a [gridSize] × [gridSize] board, the first
 * round flashes [startLength] tiles and every later round one more (up to [maxLength]).
 */
data class MemorySpec(
    val gridSize: Int,
    val startLength: Int,
    val maxLength: Int,
    /** How long each tile stays lit while the sequence is shown. */
    val flashMillis: Long,
    /** Pause between two lit tiles. */
    val gapMillis: Long,
) {
    val cellCount: Int get() = gridSize * gridSize

    /** Sequence length of round [round] (0-based). */
    fun lengthOfRound(round: Int): Int = (startLength + round.coerceAtLeast(0)).coerceAtMost(maxLength)

    companion object {
        fun of(difficulty: MissionDifficulty): MemorySpec = when (difficulty) {
            MissionDifficulty.EASY -> MemorySpec(gridSize = 3, startLength = 3, maxLength = 8, flashMillis = 700, gapMillis = 300)
            MissionDifficulty.MEDIUM -> MemorySpec(gridSize = 4, startLength = 4, maxLength = 10, flashMillis = 600, gapMillis = 250)
            MissionDifficulty.HARD -> MemorySpec(gridSize = 4, startLength = 5, maxLength = 11, flashMillis = 500, gapMillis = 220)
            MissionDifficulty.EXPERT -> MemorySpec(gridSize = 5, startLength = 6, maxLength = 12, flashMillis = 450, gapMillis = 200)
        }
    }
}

/** Random tile sequences; a tile never lights twice in a row (that would be invisible). */
class MemorySequenceGenerator(private val random: Random = Random.Default) {
    fun next(cellCount: Int, length: Int): List<Int> {
        require(cellCount >= 2) { "Need at least two cells" }
        val out = ArrayList<Int>(length)
        repeat(length) {
            var cell: Int
            do {
                cell = random.nextInt(cellCount)
            } while (out.isNotEmpty() && out.last() == cell)
            out += cell
        }
        return out
    }
}

/** What a tap on the board meant. */
enum class MemoryTap {
    /** Right tile, more to go. */
    CORRECT,
    /** Right tile and the whole sequence is repeated. */
    COMPLETE,
    /** Wrong tile: the round starts over with a new sequence. */
    WRONG,
}

/** The user's progress repeating one [sequence]. Immutable: [tap] returns the next state. */
data class MemoryAttempt(val sequence: List<Int>, val entered: Int = 0) {
    val remaining: Int get() = sequence.size - entered

    fun tap(cell: Int): Pair<MemoryTap, MemoryAttempt> = when {
        entered >= sequence.size -> MemoryTap.COMPLETE to this
        sequence[entered] != cell -> MemoryTap.WRONG to this
        entered + 1 == sequence.size -> MemoryTap.COMPLETE to copy(entered = entered + 1)
        else -> MemoryTap.CORRECT to copy(entered = entered + 1)
    }
}
