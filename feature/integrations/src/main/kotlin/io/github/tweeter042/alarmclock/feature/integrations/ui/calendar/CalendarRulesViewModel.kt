package io.github.tweeter042.alarmclock.feature.integrations.ui.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.entity.CalendarChoiceState
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import io.github.tweeter042.alarmclock.core.ui.time.UiClock
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarChoices
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarOccurrence
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarRulePlanner
import io.github.tweeter042.alarmclock.feature.integrations.calendar.DayPlan
import io.github.tweeter042.alarmclock.feature.integrations.calendar.resolveCalendarChoices
import io.github.tweeter042.alarmclock.feature.integrations.calendar.resolveHolidayCalendars
import io.github.tweeter042.alarmclock.feature.integrations.calendar.withCalendarChoice
import io.github.tweeter042.alarmclock.feature.integrations.ui.Templates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Events and calendars as far as the app may read them. Like the engine, a rule without calendars
 * sees the calendars visible in the calendar app ([visibleEvents]); a rule with chosen calendars
 * sees those, visible or not ([allEvents]).
 */
internal class CalendarSnapshot(
    val permission: Boolean,
    val calendars: List<CalendarInfo>,
    val visibleEvents: List<CalendarEvent>,
    val allEvents: List<CalendarEvent>,
) {
    fun eventsFor(rule: CalendarAlarmRule): List<CalendarEvent> = if (rule.calendarIds.isEmpty()) visibleEvents else allEvents

    /** This phone's calendars, when they could be read (restored choices are found again in them). */
    val readableCalendars: List<CalendarInfo>? get() = calendars.takeIf { permission && it.isNotEmpty() }

    companion object {
        val NONE = CalendarSnapshot(false, emptyList(), emptyList(), emptyList())
    }
}

/** Reads what the rules need: the calendars and the events of the planner's window. */
internal suspend fun CalendarSource.snapshot(now: Long, clock: UiClock): CalendarSnapshot {
    if (!hasPermission()) return CalendarSnapshot.NONE
    return try {
        val window = CalendarRulePlanner.queryWindow(now, clock.zone())
        val calendars = calendars()
        val visible = events(window.first, window.last + 1)
        val all = if (calendars.isEmpty()) visible else events(window.first, window.last + 1, calendars.map { it.id })
        CalendarSnapshot(true, calendars, visible, all)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        CalendarSnapshot(true, emptyList(), emptyList(), emptyList())
    }
}

internal data class CalendarRulesUiState(
    val loaded: Boolean = false,
    val rules: List<CalendarAlarmRule> = emptyList(),
    val permission: Boolean = false,
    val calendars: List<CalendarInfo> = emptyList(),
    /** Next generated alarm per rule id (enabled rules with an upcoming event only). */
    val next: Map<Long, CalendarOccurrence> = emptyMap(),
)

/**
 * Settings › Calendar alarms: the rules with their next alarm and on/off switches. [settings]: the
 * restored holiday calendars are found again too when this screen can read the calendars.
 */
internal class CalendarRulesViewModel(
    private val repository: CalendarRuleRepository,
    private val calendar: CalendarSource,
    private val clock: UiClock,
    private val settings: SettingsRepository? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(CalendarRulesUiState())
    val state: StateFlow<CalendarRulesUiState> = _state.asStateFlow()
    private var snapshot = CalendarSnapshot.NONE

    init {
        viewModelScope.launch {
            repository.observe().catch { emit(emptyList()) }.collect { rules ->
                _state.update { it.copy(loaded = true, rules = rules) }
                recompute()
                findRestoredCalendars()
            }
        }
        refresh()
    }

    /** Re-reads the calendar (on resume and after the permission dialog). */
    fun refresh() {
        viewModelScope.launch {
            snapshot = calendar.snapshot(clock.now(), clock)
            _state.update { it.copy(permission = snapshot.permission, calendars = snapshot.calendars) }
            recompute()
            findRestoredCalendars()
        }
    }

    /**
     * Rules restored from another install are found again on this phone's calendars as soon as
     * they can be read (written to the repository, which the engine follows).
     */
    private suspend fun findRestoredCalendars() {
        val calendars = snapshot.readableCalendars ?: return
        if (_state.value.rules.any { it.calendarState != CalendarChoiceState.OK }) safe { repository.resolveCalendarChoices(calendars) }
        settings?.let { safe { it.resolveHolidayCalendars(calendars) } }
    }

    private suspend fun <T> safe(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun recompute() {
        val now = clock.now()
        val zone = clock.zone()
        val next = _state.value.rules.mapNotNull { rule ->
            CalendarRulePlanner.nextOccurrence(rule, snapshot.eventsFor(rule), now, zone)?.let { rule.id to it }
        }.toMap()
        _state.update { it.copy(next = next) }
    }

    fun setEnabled(rule: CalendarAlarmRule, enabled: Boolean) {
        _state.update { s -> s.copy(rules = s.rules.map { if (it.id == rule.id) it.copy(enabled = enabled) else it }) }
        recompute()
        viewModelScope.launch { repository.upsert(rule.copy(enabled = enabled)) }
    }
}

internal data class RuleEditUiState(
    val loaded: Boolean = false,
    val isNew: Boolean = true,
    val rule: CalendarAlarmRule = CalendarAlarmRule(),
    /** The rule as stored (or as first shown for a new one), for "discard changes?". */
    val baseline: CalendarAlarmRule = rule,
    val permission: Boolean = false,
    val calendars: List<CalendarInfo> = emptyList(),
    val calendarData: CalendarSnapshot = CalendarSnapshot.NONE,
    val alarms: List<Alarm> = emptyList(),
    val defaults: Alarm = Alarm(),
    val saving: Boolean = false,
) {
    val dirty: Boolean get() = rule != baseline
    val usesDefaults: Boolean get() = Templates.sameAs(rule.template, Templates.fromAlarm(defaults))

    /** What the rule does today and tomorrow (same rules as the engine). */
    fun preview(now: Long, clock: UiClock): Pair<DayPlan, DayPlan> {
        val zone = clock.zone()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val events = calendarData.eventsFor(rule)
        return CalendarRulePlanner.planFor(rule, events, today, now, zone) to CalendarRulePlanner.planFor(rule, events, today.plusDays(1), now, zone)
    }
}

internal sealed interface RuleEditEvent {
    data object Saved : RuleEditEvent
    data object Deleted : RuleEditEvent
}

/** Settings › Calendar alarms › one rule (new when [ruleId] is 0). The draft survives process death. */
internal class CalendarRuleEditViewModel(
    private val ruleId: Long,
    private val savedState: SavedStateHandle,
    private val repository: CalendarRuleRepository,
    private val alarms: AlarmRepository,
    private val settings: SettingsRepository,
    private val calendar: CalendarSource,
    private val clock: UiClock,
) : ViewModel() {
    private val _state = MutableStateFlow(RuleEditUiState())
    val state: StateFlow<RuleEditUiState> = _state.asStateFlow()
    private val _events = Channel<RuleEditEvent>(Channel.BUFFERED)
    val events: Flow<RuleEditEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            val defaults = safe { settings.current().alarmDefaults } ?: Alarm()
            val stored = if (ruleId != 0L) safe { repository.get(ruleId) } else null
            val baseline = stored ?: CalendarAlarmRule(template = Templates.fromAlarm(defaults))
            val draft = savedState.get<String>(KEY_DRAFT)?.let { json ->
                runCatching { ModelJson.decodeFromString(CalendarAlarmRule.serializer(), json) }.getOrNull()
            } ?: baseline
            _state.update {
                it.copy(loaded = true, isNew = stored == null, rule = draft, baseline = baseline, defaults = defaults).withRestoredCalendarsFound()
            }
        }
        viewModelScope.launch {
            alarms.observeAlarms().catch { emit(emptyList()) }.collect { list ->
                _state.update { it.copy(alarms = list.sortedBy { alarm -> alarm.time.minuteOfDay }) }
            }
        }
        refreshCalendar()
    }

    fun refreshCalendar() {
        viewModelScope.launch {
            val snapshot = calendar.snapshot(clock.now(), clock)
            _state.update { it.copy(permission = snapshot.permission, calendars = snapshot.calendars, calendarData = snapshot).withRestoredCalendarsFound() }
        }
    }

    /**
     * A rule restored from another install, shown as found on this phone's calendars once they can
     * be read (the rule list writes the same into the repository): draft and baseline alike, so
     * this alone never makes the draft "changed".
     */
    private fun RuleEditUiState.withRestoredCalendarsFound(): RuleEditUiState {
        val calendars = calendarData.readableCalendars ?: return this
        if (!loaded) return this
        return copy(rule = CalendarChoices.resolve(rule, calendars), baseline = CalendarChoices.resolve(baseline, calendars))
    }

    fun update(transform: (CalendarAlarmRule) -> CalendarAlarmRule) {
        _state.update { it.copy(rule = transform(it.rule)) }
        savedState[KEY_DRAFT] = ModelJson.encodeToString(CalendarAlarmRule.serializer(), _state.value.rule)
    }

    /** The calendars the user ticked ([ids], empty = all) with their identities: confirmed, so asked for no more. */
    fun chooseCalendars(ids: Set<Long>) = update { it.withCalendarChoice(CalendarChoices.chosen(ids, _state.value.calendars)) }

    fun copyTemplateFrom(alarm: Alarm) = update { it.copy(template = Templates.fromAlarm(alarm)) }

    fun useDefaults() = update { it.copy(template = Templates.fromAlarm(_state.value.defaults)) }

    fun save() {
        val current = _state.value
        if (current.saving || !current.loaded) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val rule = current.rule.copy(
                name = current.rule.name.trim(),
                keyword = current.rule.keyword.trim(),
                minutesBefore = current.rule.minutesBefore.coerceIn(0, MAX_MINUTES_BEFORE),
            )
            val saved = safe { repository.upsert(rule) }
            _state.update { it.copy(saving = false) }
            if (saved != null) {
                savedState.remove<String>(KEY_DRAFT)
                _events.send(RuleEditEvent.Saved)
            }
        }
    }

    fun delete() {
        if (ruleId == 0L) return
        viewModelScope.launch {
            safe { repository.delete(ruleId) }
            savedState.remove<String>(KEY_DRAFT)
            _events.send(RuleEditEvent.Deleted)
        }
    }

    private suspend fun <T> safe(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    companion object {
        const val MAX_MINUTES_BEFORE = 240
        private const val KEY_DRAFT = "calendar_rule_draft"
    }
}
