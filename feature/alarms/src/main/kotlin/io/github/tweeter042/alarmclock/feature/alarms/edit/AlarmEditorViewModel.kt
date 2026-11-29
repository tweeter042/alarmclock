package io.github.tweeter042.alarmclock.feature.alarms.edit

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AlarmScheduleCalculator
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmEditRoute
import io.github.tweeter042.alarmclock.core.ui.time.UiClock
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmListLogic
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmRules
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorAction
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorIssue
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorReducer
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorState
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorValidation
import io.github.tweeter042.alarmclock.feature.alarms.model.GroupOrdering
import io.github.tweeter042.alarmclock.feature.alarms.model.NewAlarmDefaults
import io.github.tweeter042.alarmclock.feature.alarms.sound.SoundGrants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime

/** What the editor screen shows. */
sealed interface EditorUiState {
    data object Loading : EditorUiState

    /** The alarm was deleted (e.g. from another screen) before the editor opened. */
    data object NotFound : EditorUiState

    data class Ready(
        val editor: EditorState,
        val groups: List<AlarmGroup>,
        /** Holidays of the next year, for "skip holidays" in the ring-time preview. */
        val holidays: Set<LocalDate>,
        val issues: List<EditorIssue>,
        /** Saving or deleting: buttons are disabled. */
        val busy: Boolean,
    ) : EditorUiState {
        val alarm: Alarm get() = editor.alarm
        val group: AlarmGroup? get() = alarm.groupId?.let { id -> groups.firstOrNull { it.id == id } }
        val groupEnabled: Boolean get() = group?.enabled ?: true
        fun issuesIn(section: io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection) = issues.filter { it.section == section }
    }
}

/** One-off results of the editor. */
sealed interface EditorEvent {
    /** Saved as [alarmId]; it next rings at [nextAt] (null if it will not ring, e.g. its group is off). */
    data class Saved(val alarmId: Long, val nextAt: Long?, val wasNew: Boolean) : EditorEvent

    /** The alarm was deleted; the list offers "Undo" with [alarm]. */
    data class Deleted(val alarm: Alarm) : EditorEvent

    /** A test ring of the current (unsaved) settings is on its way. */
    data object PreviewScheduled : EditorEvent

    /** Saving was refused because of [issues] (errors only). */
    data class Blocked(val issues: List<EditorIssue>) : EditorEvent

    data class GroupCreated(val group: AlarmGroup) : EditorEvent

    data object Failed : EditorEvent
}

/**
 * The alarm editor. The draft lives in an [EditorState] that is changed only through the pure
 * [EditorReducer] and mirrored into [savedState] (JSON), so unsaved edits survive rotation and
 * process death. New alarms start from Settings › Alarm defaults with the route's preset time or
 * the next round half hour.
 *
 * @param onSoundsDropped after a save: the sound files the stored alarm played and no longer
 *   does (`AlarmSoundAccess.forget` gives their lasting access back if nothing else uses them).
 */
class AlarmEditorViewModel(
    private val route: AlarmEditRoute,
    private val savedState: SavedStateHandle,
    private val repository: AlarmRepository,
    private val engine: AlarmEngine,
    private val settings: SettingsRepository,
    private val holidayProvider: HolidayProvider,
    private val clock: UiClock = UiClock.System,
    private val onSoundsDropped: (Set<String>) -> Unit = {},
) : ViewModel() {

    private val editor = MutableStateFlow(restore())
    private val notFound = MutableStateFlow(false)
    private val busy = MutableStateFlow(false)
    private val holidays = MutableStateFlow<Set<LocalDate>>(emptySet())
    private val events = Channel<EditorEvent>(Channel.BUFFERED)

    val eventFlow: Flow<EditorEvent> = events.receiveAsFlow()

    val state: StateFlow<EditorUiState> = combine(
        editor,
        repository.observeGroups().catch { emit(emptyList()) },
        holidays,
        busy,
        notFound,
    ) { current, groups, holidayDates, isBusy, missing ->
        when {
            missing -> EditorUiState.NotFound
            current == null -> EditorUiState.Loading
            else -> EditorUiState.Ready(
                editor = current,
                groups = groups.sortedWith(AlarmListLogic.groupOrder),
                holidays = holidayDates,
                issues = EditorValidation.validate(current.alarm, current.repeatMode, now()),
                busy = isBusy,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EditorUiState.Loading)

    init {
        if (editor.value == null) viewModelScope.launch { load() }
        viewModelScope.launch { loadHolidays() }
    }

    /** Applies an edit. */
    fun onAction(action: EditorAction) {
        editor.update { current -> current?.let { EditorReducer.reduce(it, action) } }
        persist()
    }

    /** Validates and saves; on success emits [EditorEvent.Saved]. */
    fun save() {
        val current = editor.value ?: return
        if (busy.value) return
        val errors = EditorValidation.errors(EditorValidation.validate(current.alarm, current.repeatMode, now()))
        if (errors.isNotEmpty()) {
            onAction(EditorAction.RevealIssues(errors.mapTo(HashSet()) { it.section }))
            events.trySend(EditorEvent.Blocked(errors))
            return
        }
        busy.value = true
        viewModelScope.launch {
            try {
                val toSave = AlarmRules.forSaving(current.alarm)
                val stored = if (current.isNew) null else storedAlarm(current.alarm.id)
                val id = repository.upsert(toSave)
                stored?.let { onSoundsDropped(SoundGrants.uris(it.sound) - SoundGrants.uris(toSave.sound)) }
                val nextAt = try {
                    engine.nextOccurrenceOf(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Saved anyway; the confirmation falls back to the editor's own calculation.
                    Log.w(TAG, "Next ring of the saved alarm unavailable", e)
                    localNextOccurrence(toSave.copy(id = id))
                }
                // Saved: the draft now matches what is stored (no "discard changes?" on the way out).
                editor.update { it?.copy(alarm = toSave.copy(id = id), original = toSave.copy(id = id), isNew = false) }
                persist()
                events.send(EditorEvent.Saved(id, nextAt, wasNew = current.isNew))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Saving the alarm failed", e)
                events.send(EditorEvent.Failed)
            } finally {
                busy.value = false
            }
        }
    }

    /** The alarm as stored before this save (null if unreadable: then no sound access is given back). */
    private suspend fun storedAlarm(id: Long): Alarm? = try {
        repository.getAlarm(id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Stored alarm unreadable before saving", e)
        null
    }

    /** Deletes the alarm being edited (asked for confirmation by the screen). */
    fun delete() {
        val current = editor.value ?: return
        if (current.isNew || busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                val stored = repository.getAlarm(current.original.id) ?: current.original
                repository.delete(current.original.id)
                events.send(EditorEvent.Deleted(stored))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deleting the alarm failed", e)
                events.send(EditorEvent.Failed)
            } finally {
                busy.value = false
            }
        }
    }

    /** Rings the current, unsaved settings as a test in a few seconds. */
    fun preview() {
        val current = editor.value ?: return
        viewModelScope.launch {
            try {
                engine.testRing(AlarmRules.forSaving(current.alarm), PREVIEW_DELAY_SECONDS)
                events.send(EditorEvent.PreviewScheduled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Scheduling the preview failed", e)
                events.send(EditorEvent.Failed)
            }
        }
    }

    /** Creates a group and puts the alarm in it. */
    fun createGroup(name: String) {
        val clean = GroupOrdering.cleanName(name) ?: return
        viewModelScope.launch {
            try {
                val groups = repository.getGroups()
                val existing = groups.firstOrNull { it.name.equals(clean, ignoreCase = true) }
                val group = existing ?: AlarmGroup(name = clean, colorIndex = GroupOrdering.nextColorIndex(groups)).let { it.copy(id = repository.upsertGroup(it)) }
                onAction(EditorAction.SetGroup(group.id))
                events.send(EditorEvent.GroupCreated(group))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Creating the group failed", e)
                events.send(EditorEvent.Failed)
            }
        }
    }

    private suspend fun load() {
        try {
            val start = if (route.alarmId > 0) {
                val alarm = repository.getAlarm(route.alarmId)
                if (alarm == null) {
                    notFound.value = true
                    return
                }
                EditorState.start(alarm, isNew = false)
            } else {
                val defaults = runCatching { settings.current().alarmDefaults }.getOrDefault(Alarm())
                val preset = NewAlarmDefaults.presetTime(route.presetHour, route.presetMinute)
                EditorState.start(NewAlarmDefaults.newAlarm(defaults, preset, nowZoned().toLocalTime()), isNew = true)
            }
            // A restore may have raced us; never overwrite edits.
            editor.update { it ?: start }
            persist()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Loading the alarm failed", e)
            notFound.value = true
        }
    }

    private suspend fun loadHolidays() {
        val today = nowZoned().toLocalDate()
        val dates = try {
            withTimeoutOrNull(HOLIDAY_TIMEOUT_MILLIS) { holidayProvider.holidayDates(today, today.plusDays(HOLIDAY_DAYS)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Holidays unavailable for the preview", e)
            null
        }
        if (dates != null) holidays.value = dates
    }

    private fun localNextOccurrence(alarm: Alarm): Long? {
        val holidayDates = holidays.value
        return AlarmScheduleCalculator.nextOccurrence(alarm, nowZoned(), isHoliday = { it in holidayDates })
            ?.toInstant()?.toEpochMilli()
    }

    private fun restore(): EditorState? = savedState.get<String>(KEY_EDITOR)?.let { json ->
        runCatching { ModelJson.decodeFromString(EditorState.serializer(), json) }
            .onFailure { Log.w(TAG, "Could not restore the editor state", it) }
            .getOrNull()
    }

    private fun persist() {
        val current = editor.value ?: return
        savedState[KEY_EDITOR] = ModelJson.encodeToString(EditorState.serializer(), current)
    }

    private fun nowZoned(): ZonedDateTime = Instant.ofEpochMilli(clock.now()).atZone(clock.zone())

    private fun now(): LocalDateTime = nowZoned().toLocalDateTime()

    companion object {
        private const val TAG = "AlarmClock/Alarms"
        internal const val KEY_EDITOR = "alarms.editor.state"
        const val PREVIEW_DELAY_SECONDS = 3
        private const val HOLIDAY_DAYS = 400L
        private const val HOLIDAY_TIMEOUT_MILLIS = 5_000L
    }
}
