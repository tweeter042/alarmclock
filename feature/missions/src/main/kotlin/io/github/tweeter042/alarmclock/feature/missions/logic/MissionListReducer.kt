package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDefaults
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType

/** Edits of an alarm's mission list in the editor. */
sealed interface MissionListAction {
    data class Add(val type: MissionType) : MissionListAction
    data class Remove(val index: Int) : MissionListAction
    data class MoveUp(val index: Int) : MissionListAction
    data class MoveDown(val index: Int) : MissionListAction
    data class Update(val index: Int, val mission: MissionConfig) : MissionListAction
}

/**
 * The editor's list logic (pure): at most [MAX_MISSIONS] missions, reordering, and settings that
 * always stay valid for their type (count inside [MissionDefaults.countRange], targets only for
 * BARCODE/PHOTO, "S Pen only" only for HANDWRITING). Invalid actions return the list unchanged.
 */
object MissionListReducer {
    const val MAX_MISSIONS = 5

    fun canAdd(missions: List<MissionConfig>): Boolean = missions.size < MAX_MISSIONS

    /** A new mission of [type] with the default settings. */
    fun newMission(type: MissionType): MissionConfig = MissionConfig(type = type)

    fun reduce(missions: List<MissionConfig>, action: MissionListAction): List<MissionConfig> = when (action) {
        is MissionListAction.Add ->
            if (canAdd(missions)) missions + newMission(action.type) else missions
        is MissionListAction.Remove ->
            if (action.index in missions.indices) missions.filterIndexed { i, _ -> i != action.index } else missions
        is MissionListAction.MoveUp -> swap(missions, action.index, action.index - 1)
        is MissionListAction.MoveDown -> swap(missions, action.index, action.index + 1)
        is MissionListAction.Update ->
            if (action.index in missions.indices) {
                missions.mapIndexed { i, m -> if (i == action.index) sanitize(action.mission) else m }
            } else {
                missions
            }
    }

    /** [mission] with every setting made valid for its type. */
    fun sanitize(mission: MissionConfig): MissionConfig {
        val range = MissionDefaults.countRange(mission.type)
        val usesTargets = mission.type == MissionType.BARCODE || mission.type == MissionType.PHOTO
        return mission.copy(
            count = mission.count.coerceIn(range.first, range.last),
            targetIds = if (usesTargets) mission.targetIds.distinct() else emptyList(),
            stylusOnly = mission.type == MissionType.HANDWRITING && mission.stylusOnly,
        )
    }

    private fun swap(missions: List<MissionConfig>, from: Int, to: Int): List<MissionConfig> {
        if (from !in missions.indices || to !in missions.indices) return missions
        val out = missions.toMutableList()
        out[from] = missions[to]
        out[to] = missions[from]
        return out
    }
}
