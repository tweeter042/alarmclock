package io.github.tweeter042.alarmclock.feature.alarms.list

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.ui.time.UiClock
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmListLogic
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmSection
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmSnooze
import io.github.tweeter042.alarmclock.feature.alarms.model.GroupOrdering
import io.github.tweeter042.alarmclock.feature.alarms.model.NapOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate

/** Everything the alarm list shows. */
data class AlarmListUiState(
    val loaded: Boolean = false,
    val alarms: List<Alarm> = emptyList(),
    val groups: List<AlarmGroup> = emptyList(),
    val sections: List<AlarmSection> = emptyList(),
    val nextAlarm: NextAlarm? = null,
    /** Holidays of the coming year ("skip next" shows which ring it skips). */
    val holidays: Set<LocalDate> = emptySet(),
    /** Calendar rules, for the hover card of a [nextAlarm] that one of them set. */
    val calendarRules: List<CalendarAlarmRule> = emptyList(),
    /** Alarm id → its snoozed ring (the engine's rings): a snoozed alarm rings next at its end. */
    val snoozes: Map<Long, AlarmSnooze> = emptyMap(),
    /** Multi-select mode (entered by a long press); stays on with nothing selected until closed. */
    val selectionMode: Boolean = false,
    val selection: Set<Long> = emptySet(),
) {
    val isEmpty: Boolean get() = loaded && alarms.isEmpty()
    val selectedAlarms: List<Alarm> get() = alarms.filter { it.id in selection }
    val allSelected: Boolean get() = alarms.isNotEmpty() && alarms.all { it.id in selection }
}

/** One-off results the screen reports in a snackbar. */
sealed interface AlarmListEvent {
    /** [alarms] were deleted; "Undo" restores exactly these. */
    data class Deleted(val alarms: List<Alarm>) : AlarmListEvent
    data class Duplicated(val count: Int) : AlarmListEvent
    data class EnabledChanged(val count: Int, val enabled: Boolean) : AlarmListEvent
    data class Moved(val count: Int, val groupName: String?) : AlarmListEvent
    /** [alarm]'s ring at [skippedAt] will be skipped; "Undo" clears the skip. */
    data class SkipSet(val alarm: Alarm, val skippedAt: Long) : AlarmListEvent
    data object SkipCleared : AlarmListEvent
    data object NothingToSkip : AlarmListEvent
    data class NapStarted(val ringsAt: Long) : AlarmListEvent
    data object TestScheduled : AlarmListEvent
    data object Failed : AlarmListEvent
}

/**
 * The alarm list: alarms grouped by [AlarmGroup], the next alarm, the snoozed alarms (from the
 * engine's rings), multi-select and every quick action (toggle, skip, duplicate, delete with
 * undo, test ring, naps). Collapsed groups and the selection survive process death ([savedState]).
 *
 * @param calendarRules `graph.calendarRules.observe()`: lets the header's hover card describe a
 *   next alarm that a calendar rule set. A failing flow only leaves that card shorter.
 */
class AlarmListViewModel(
    private val savedState: SavedStateHandle,
    private val repository: AlarmRepository,
    private val engine: AlarmEngine,
    private val holidayProvider: HolidayProvider,
    private val clock: UiClock = UiClock.System,
    calendarRules: Flow<List<CalendarAlarmRule>> = flowOf(emptyList()),
) : ViewModel() {

    private val events = Channel<AlarmListEvent>(Channel.BUFFERED)
    private val holidays = MutableStateFlow<Set<LocalDate>>(emptySet())

    /** One-off results; collect once from the screen. */
    val eventFlow: Flow<AlarmListEvent> = events.receiveAsFlow()

    val state: StateFlow<AlarmListUiState> = combine(
        repository.observeAlarms(),
        repository.observeGroups(),
        combine(
            engine.nextAlarm,
            holidays,
            calendarRules.catch { e ->
                Log.w(TAG, "Calendar rules unavailable", e)
                emit(emptyList())
            },
            engine.observeRings()
                .catch { e ->
                    Log.w(TAG, "Rings unavailable", e)
                    emit(emptyList())
                }
                .map(AlarmListLogic::snoozes)
                .distinctUntilChanged(),
        ) { next, dates, rules, snoozes -> EngineView(next, dates, rules, snoozes) },
        combine(
            savedState.getStateFlow(KEY_COLLAPSED, LongArray(0)),
            savedState.getStateFlow(KEY_SELECTION, LongArray(0)),
            savedState.getStateFlow(KEY_SELECTION_MODE, false),
        ) { c, s, m -> Triple(c.toSet(), s.toSet(), m) },
    ) { alarms, groups, (next, holidayDates, rules, snoozes), (collapsedIds, selectedIds, mode) ->
        val ids = alarms.mapTo(HashSet()) { it.id }
        AlarmListUiState(
            loaded = true,
            alarms = alarms,
            groups = groups.sortedWith(AlarmListLogic.groupOrder),
            sections = AlarmListLogic.sections(alarms, groups, collapsedIds),
            nextAlarm = next,
            holidays = holidayDates,
            calendarRules = rules,
            snoozes = snoozes,
            selectionMode = mode && alarms.isNotEmpty(),
            // Alarms deleted elsewhere drop out of the selection.
            selection = if (mode) selectedIds.filterTo(HashSet()) { it in ids } else emptySet(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AlarmListUiState())

    init {
        viewModelScope.launch {
            val today = Instant.ofEpochMilli(clock.now()).atZone(clock.zone()).toLocalDate()
            val dates = try {
                withTimeoutOrNull(HOLIDAY_TIMEOUT_MILLIS) { holidayProvider.holidayDates(today, today.plusDays(HOLIDAY_DAYS)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Holidays unavailable", e)
                null
            }
            if (dates != null) holidays.value = dates
        }
    }

    // --- Single alarms ------------------------------------------------------------------------

    fun setEnabled(alarm: Alarm, enabled: Boolean) = launch { repository.setEnabled(alarm.id, enabled) }

    fun delete(alarm: Alarm) = launch {
        repository.delete(alarm.id)
        events.send(AlarmListEvent.Deleted(listOf(alarm)))
    }

    /** "Undo": puts deleted alarms back with their ids (and so their history). */
    fun restore(alarms: List<Alarm>) = launch { alarms.forEach { repository.upsert(it) } }

    fun duplicate(alarm: Alarm) = launch {
        repository.upsert(AlarmListLogic.duplicate(alarm))
        events.send(AlarmListEvent.Duplicated(1))
    }

    fun skipNext(alarm: Alarm) = launch {
        engine.skipNext(alarm.id)
        val skipped = repository.getAlarm(alarm.id)?.skippedOccurrenceAt
        events.send(if (skipped != null) AlarmListEvent.SkipSet(alarm, skipped) else AlarmListEvent.NothingToSkip)
    }

    fun clearSkip(alarm: Alarm) = launch {
        engine.clearSkip(alarm.id)
        events.send(AlarmListEvent.SkipCleared)
    }

    /** Rings [alarm] as a test in a few seconds. */
    fun testRing(alarm: Alarm) = launch {
        engine.testRing(alarm.copy(enabled = true), TEST_DELAY_SECONDS)
        events.send(AlarmListEvent.TestScheduled)
    }

    // --- Groups -------------------------------------------------------------------------------

    fun setGroupEnabled(group: AlarmGroup, enabled: Boolean) = launch { repository.setGroupEnabled(group.id, enabled) }

    fun toggleCollapsed(groupId: Long) {
        val current = ids(KEY_COLLAPSED)
        savedState[KEY_COLLAPSED] = (if (groupId in current) current - groupId else current + groupId).toLongArray()
    }

    // --- Whole list ---------------------------------------------------------------------------

    /** "Turn on all" / "Turn off all". */
    fun setAllEnabled(enabled: Boolean) = launch {
        val changed = state.value.alarms.filter { it.enabled != enabled }
        changed.forEach { repository.setEnabled(it.id, enabled) }
        events.send(AlarmListEvent.EnabledChanged(changed.size, enabled))
    }

    fun startNap(minutes: Int) = launch {
        if (!NapOptions.isValid(minutes)) return@launch
        val ringsAt = engine.startNap(minutes)
        events.send(AlarmListEvent.NapStarted(ringsAt))
    }

    // --- Multi-select ---------------------------------------------------------------------------

    /** Menu › Select alarms: multi-select with nothing selected yet. */
    fun enterSelectionMode() {
        savedState[KEY_SELECTION_MODE] = true
    }

    /** Long press: enters multi-select with [alarm] selected. */
    fun startSelection(alarm: Alarm) {
        savedState[KEY_SELECTION_MODE] = true
        savedState[KEY_SELECTION] = (ids(KEY_SELECTION) + alarm.id).toLongArray()
    }

    fun toggleSelected(alarm: Alarm) {
        val current = ids(KEY_SELECTION)
        savedState[KEY_SELECTION] = (if (alarm.id in current) current - alarm.id else current + alarm.id).toLongArray()
    }

    /** Selects every alarm, or clears the selection when all are selected already. */
    fun toggleSelectAll() {
        val s = state.value
        savedState[KEY_SELECTION] = if (s.allSelected) LongArray(0) else s.alarms.map { it.id }.toLongArray()
    }

    fun exitSelection() {
        savedState[KEY_SELECTION_MODE] = false
        savedState[KEY_SELECTION] = LongArray(0)
    }

    fun setSelectedEnabled(enabled: Boolean) = bulk { selected ->
        selected.filter { it.enabled != enabled }.forEach { repository.setEnabled(it.id, enabled) }
        events.send(AlarmListEvent.EnabledChanged(selected.size, enabled))
    }

    fun deleteSelected() = bulk { selected ->
        selected.forEach { repository.delete(it.id) }
        events.send(AlarmListEvent.Deleted(selected))
    }

    fun duplicateSelected() = bulk { selected ->
        selected.forEach { repository.upsert(AlarmListLogic.duplicate(it)) }
        events.send(AlarmListEvent.Duplicated(selected.size))
    }

    /** Moves the selected alarms into [group] (null = no group). */
    fun moveSelected(group: AlarmGroup?) = bulk { selected ->
        selected.forEach { alarm -> repository.update(alarm.id) { it.copy(groupId = group?.id) } }
        events.send(AlarmListEvent.Moved(selected.size, group?.name))
    }

    /** Creates a group called [name] and moves the selected alarms into it. */
    fun moveSelectedToNewGroup(name: String) {
        val clean = GroupOrdering.cleanName(name) ?: return
        bulk { selected ->
            val group = AlarmGroup(name = clean, colorIndex = GroupOrdering.nextColorIndex(state.value.groups))
            val id = repository.upsertGroup(group)
            selected.forEach { alarm -> repository.update(alarm.id) { it.copy(groupId = id) } }
            events.send(AlarmListEvent.Moved(selected.size, clean))
        }
    }

    private fun bulk(block: suspend (List<Alarm>) -> Unit) {
        val selected = state.value.selectedAlarms
        if (selected.isEmpty()) return
        exitSelection()
        launch { block(selected) }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Alarm list action failed", e)
                events.trySend(AlarmListEvent.Failed)
            }
        }
    }

    private fun ids(key: String): Set<Long> = savedState.get<LongArray>(key)?.toSet().orEmpty()

    /** What the list takes from the engine and the other sources besides the alarms. */
    private data class EngineView(
        val next: NextAlarm?,
        val holidays: Set<LocalDate>,
        val rules: List<CalendarAlarmRule>,
        val snoozes: Map<Long, AlarmSnooze>,
    )

    companion object {
        private const val TAG = "AlarmClock/Alarms"
        private const val KEY_COLLAPSED = "alarms.list.collapsed"
        private const val KEY_SELECTION = "alarms.list.selection"
        private const val KEY_SELECTION_MODE = "alarms.list.selectionMode"
        private const val STOP_TIMEOUT_MILLIS = 5_000L
        private const val HOLIDAY_DAYS = 400L
        private const val HOLIDAY_TIMEOUT_MILLIS = 5_000L
        const val TEST_DELAY_SECONDS = 3
    }
}
