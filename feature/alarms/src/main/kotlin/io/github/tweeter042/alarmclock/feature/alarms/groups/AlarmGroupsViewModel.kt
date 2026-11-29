package io.github.tweeter042.alarmclock.feature.alarms.groups

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmListLogic
import io.github.tweeter042.alarmclock.feature.alarms.model.GroupOrdering
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A group with the number of its alarms. */
data class GroupRow(val group: AlarmGroup, val alarmCount: Int, val enabledCount: Int)

data class GroupsUiState(val loaded: Boolean = false, val rows: List<GroupRow> = emptyList())

sealed interface GroupsEvent {
    /** [group] was deleted; its alarms ([alarmIds]) were kept without a group. "Undo" restores both. */
    data class Deleted(val group: AlarmGroup, val alarmIds: List<Long>) : GroupsEvent
    data class Created(val group: AlarmGroup) : GroupsEvent
    data object Failed : GroupsEvent
}

/** The Groups screen: create, rename, recolour, delete (alarms are kept), reorder and switch groups. */
class AlarmGroupsViewModel(private val repository: AlarmRepository) : ViewModel() {

    private val events = Channel<GroupsEvent>(Channel.BUFFERED)
    val eventFlow: Flow<GroupsEvent> = events.receiveAsFlow()

    val state: StateFlow<GroupsUiState> = combine(repository.observeGroups(), repository.observeAlarms()) { groups, alarms ->
        val byGroup = alarms.groupBy { it.groupId }
        GroupsUiState(
            loaded = true,
            rows = groups.sortedWith(AlarmListLogic.groupOrder).map { group ->
                val members = byGroup[group.id].orEmpty()
                GroupRow(group, members.size, members.count { it.enabled })
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroupsUiState())

    fun create(name: String, colorIndex: Int) {
        val clean = GroupOrdering.cleanName(name) ?: return
        launch {
            val group = AlarmGroup(name = clean, colorIndex = colorIndex.mod(GroupOrdering.COLOR_COUNT))
            val id = repository.upsertGroup(group)
            events.send(GroupsEvent.Created(group.copy(id = id)))
        }
    }

    fun update(group: AlarmGroup, name: String, colorIndex: Int) {
        val clean = GroupOrdering.cleanName(name) ?: return
        launch { repository.upsertGroup(group.copy(name = clean, colorIndex = colorIndex.mod(GroupOrdering.COLOR_COUNT))) }
    }

    fun setEnabled(group: AlarmGroup, enabled: Boolean) = launch { repository.setGroupEnabled(group.id, enabled) }

    /** Deletes [group]; its alarms stay (without a group). */
    fun delete(group: AlarmGroup) = launch {
        val members = repository.getAlarms().filter { it.groupId == group.id }.map { it.id }
        repository.deleteGroup(group.id)
        events.send(GroupsEvent.Deleted(group, members))
    }

    /** "Undo" of a delete: the group comes back with its id, order and alarms. */
    fun restore(group: AlarmGroup, alarmIds: List<Long>) = launch {
        val id = repository.upsertGroup(group)
        alarmIds.forEach { alarmId -> repository.update(alarmId) { it.copy(groupId = id) } }
    }

    /** Moves [group] up (−1) or down (+1). */
    fun move(group: AlarmGroup, delta: Int) = launch {
        val changed = GroupOrdering.move(state.value.rows.map { it.group }, group.id, delta)
        changed.forEach { repository.upsertGroup(it) }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AlarmClock/Alarms", "Group action failed", e)
                events.trySend(GroupsEvent.Failed)
            }
        }
    }
}
