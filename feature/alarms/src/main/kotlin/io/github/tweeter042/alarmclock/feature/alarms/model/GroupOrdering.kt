package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup

/** Reordering and naming rules of alarm groups (pure; unit tested). */
object GroupOrdering {
    const val NAME_MAX_LENGTH = 40

    /**
     * Number of group colours: a group's colorIndex picks one of the theme's first COLOR_COUNT
     * categorical colours. Kept fixed so every group keeps its colour.
     */
    const val COLOR_COUNT = 5

    /**
     * Moves group [id] by [delta] places (−1 = up) and returns the groups whose sortOrder must be
     * written, numbered 0…n−1 in the new order. Empty if nothing moves.
     */
    fun move(groups: List<AlarmGroup>, id: Long, delta: Int): List<AlarmGroup> {
        val ordered = groups.sortedWith(AlarmListLogic.groupOrder).toMutableList()
        val from = ordered.indexOfFirst { it.id == id }
        if (from < 0) return emptyList()
        val to = (from + delta).coerceIn(0, ordered.lastIndex)
        if (to == from) return emptyList()
        ordered.add(to, ordered.removeAt(from))
        return renumber(ordered)
    }

    /** sortOrder 0…n−1 for [ordered]; returns only the groups that change. */
    fun renumber(ordered: List<AlarmGroup>): List<AlarmGroup> =
        ordered.mapIndexedNotNull { index, group -> if (group.sortOrder != index) group.copy(sortOrder = index) else null }

    /** A user-entered group name, trimmed and shortened; null if blank. */
    fun cleanName(input: String): String? = input.trim().replace(Regex("\\s+"), " ").take(NAME_MAX_LENGTH).takeIf { it.isNotBlank() }

    /** A colour for a new group: the least used one. */
    fun nextColorIndex(groups: List<AlarmGroup>): Int {
        val used = groups.groupingBy { it.colorIndex.mod(COLOR_COUNT) }.eachCount()
        return (0 until COLOR_COUNT).minBy { used[it] ?: 0 }
    }
}
