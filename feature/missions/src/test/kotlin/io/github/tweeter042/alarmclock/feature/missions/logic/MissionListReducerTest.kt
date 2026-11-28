package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDefaults
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionListReducerTest {

    private fun reduce(list: List<MissionConfig>, vararg actions: MissionListAction) =
        actions.fold(list) { acc, action -> MissionListReducer.reduce(acc, action) }

    @Test
    fun addAppendsAMissionWithDefaults() {
        val list = reduce(emptyList(), MissionListAction.Add(MissionType.MATH), MissionListAction.Add(MissionType.SHAKE))
        assertEquals(listOf(MissionType.MATH, MissionType.SHAKE), list.map { it.type })
        assertEquals(MissionConfig(MissionType.SHAKE), list[1])
        assertEquals(MissionDefaults.defaultCount(MissionType.SHAKE), list[1].count)
        assertEquals(MissionDifficulty.MEDIUM, list[1].difficulty)
    }

    @Test
    fun atMostFiveMissions() {
        val five = reduce(emptyList(), *Array(5) { MissionListAction.Add(MissionType.entries[it]) })
        assertEquals(5, five.size)
        assertFalse(MissionListReducer.canAdd(five))
        assertSame(five, MissionListReducer.reduce(five, MissionListAction.Add(MissionType.MEMORY)))
        assertTrue(MissionListReducer.canAdd(five.drop(1)))
    }

    @Test
    fun removeDropsOnlyThatMission() {
        val list = reduce(emptyList(), MissionListAction.Add(MissionType.MATH), MissionListAction.Add(MissionType.TYPING), MissionListAction.Add(MissionType.MEMORY))
        assertEquals(listOf(MissionType.MATH, MissionType.MEMORY), reduce(list, MissionListAction.Remove(1)).map { it.type })
        assertSame(list, MissionListReducer.reduce(list, MissionListAction.Remove(3)))
        assertSame(list, MissionListReducer.reduce(list, MissionListAction.Remove(-1)))
    }

    @Test
    fun reorderUpAndDown() {
        val list = reduce(emptyList(), MissionListAction.Add(MissionType.MATH), MissionListAction.Add(MissionType.TYPING), MissionListAction.Add(MissionType.MEMORY))
        assertEquals(listOf(MissionType.TYPING, MissionType.MATH, MissionType.MEMORY), reduce(list, MissionListAction.MoveUp(1)).map { it.type })
        assertEquals(listOf(MissionType.MATH, MissionType.MEMORY, MissionType.TYPING), reduce(list, MissionListAction.MoveDown(1)).map { it.type })
        // Edges do nothing.
        assertSame(list, MissionListReducer.reduce(list, MissionListAction.MoveUp(0)))
        assertSame(list, MissionListReducer.reduce(list, MissionListAction.MoveDown(2)))
        // Down then up is a no-op.
        assertEquals(list, reduce(list, MissionListAction.MoveDown(0), MissionListAction.MoveUp(1)))
    }

    @Test
    fun updateKeepsSettingsValidForTheType() {
        val list = reduce(emptyList(), MissionListAction.Add(MissionType.MATH), MissionListAction.Add(MissionType.BARCODE))
        val math = reduce(list, MissionListAction.Update(0, list[0].copy(count = 99, targetIds = listOf(1, 2), stylusOnly = true, difficulty = MissionDifficulty.HARD)))[0]
        assertEquals(MissionDefaults.countRange(MissionType.MATH).last, math.count)
        assertEquals(emptyList<Long>(), math.targetIds)
        assertFalse(math.stylusOnly)
        assertEquals(MissionDifficulty.HARD, math.difficulty)

        val barcode = reduce(list, MissionListAction.Update(1, list[1].copy(count = 7, targetIds = listOf(3, 3, 4))))[1]
        assertEquals(1, barcode.count)
        assertEquals(listOf(3L, 4L), barcode.targetIds)

        val withInk = reduce(list, MissionListAction.Add(MissionType.HANDWRITING))
        val ink = reduce(withInk, MissionListAction.Update(2, withInk[2].copy(stylusOnly = true, count = 0)))[2]
        assertTrue(ink.stylusOnly)
        assertEquals(MissionDefaults.countRange(MissionType.HANDWRITING).first, ink.count)

        assertSame(list, MissionListReducer.reduce(list, MissionListAction.Update(5, list[0])))
    }

    @Test
    fun sanitizeLeavesValidMissionsUntouched() {
        MissionType.entries.forEach { type ->
            val mission = MissionConfig(type)
            assertEquals(mission, MissionListReducer.sanitize(mission))
        }
    }
}
