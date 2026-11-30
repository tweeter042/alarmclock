package io.github.tweeter042.alarmclock.feature.integrations.ui.holidays

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.entity.CalendarChoiceState
import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.entity.HolidaySource
import io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository
import io.github.tweeter042.alarmclock.core.model.repository.HolidayRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.ui.time.UiClock
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarChoices
import io.github.tweeter042.alarmclock.feature.integrations.calendar.calendarChoice
import io.github.tweeter042.alarmclock.feature.integrations.calendar.resolveCalendarChoices
import io.github.tweeter042.alarmclock.feature.integrations.calendar.resolveHolidayCalendars
import io.github.tweeter042.alarmclock.feature.integrations.calendar.withCalendarChoice
import io.github.tweeter042.alarmclock.feature.integrations.holiday.HolidayCalendarHeuristics
import io.github.tweeter042.alarmclock.feature.integrations.holiday.setHolidayEnabled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

internal data class HolidaysUiState(
    val loaded: Boolean = false,
    val year: Int,
    val currentYear: Int,
    val holidays: List<Holiday> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val calendars: List<CalendarInfo> = emptyList(),
    val calendarPermission: Boolean = false,
    val importing: Boolean = false,
) {
    val builtInThai: Boolean get() = settings.holidays.builtInThai
    val calendarIds: List<Long> get() = settings.holidays.calendarIds
    val lastImportAt: Long? get() = settings.holidays.lastCalendarImportAt
    val language: AppLanguage get() = settings.region.language
    val canGoBack: Boolean get() = year > currentYear - YEARS_BACK
    val canGoForward: Boolean get() = year < currentYear + YEARS_AHEAD

    /**
     * Names of the chosen holiday calendars: this phone's names, else the names they had when
     * chosen (a restored choice not found here yet).
     */
    val chosenCalendarNames: List<String> get() = CalendarChoices.names(settings.holidays.calendarChoice, calendars)

    /** The holiday calendars must be chosen again (not found on this phone after a restore, or gone). */
    val chooseCalendarsAgain: Boolean get() = CalendarChoices.chooseAgain(settings.holidays.calendarChoice, calendars, calendarPermission) != null

    companion object {
        const val YEARS_BACK = 5
        const val YEARS_AHEAD = 10
    }
}

internal sealed interface HolidaysEvent {
    data class Imported(val count: Int) : HolidaysEvent
    data class Failed(val error: Throwable) : HolidaysEvent
}

/**
 * Settings › Holidays: the year's holidays from every source with on/off switches, the built-in
 * source, the holiday calendars to import from, and the user's own holidays.
 */
internal class HolidaysViewModel(
    private val settings: SettingsRepository,
    private val repository: HolidayRepository,
    private val provider: HolidayProvider,
    private val calendar: CalendarSource,
    clock: UiClock,
    /** The calendar alarm rules: their restored calendars are found again too when this screen can read the calendars. */
    private val rules: CalendarRuleRepository? = null,
) : ViewModel() {

    private val thisYear = Instant.ofEpochMilli(clock.now()).atZone(clock.zone()).year
    private val year = MutableStateFlow(thisYear)
    private val _state = MutableStateFlow(HolidaysUiState(year = thisYear, currentYear = thisYear))
    val state: StateFlow<HolidaysUiState> = _state.asStateFlow()

    private val _events = Channel<HolidaysEvent>(Channel.BUFFERED)
    val events: Flow<HolidaysEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            combine(settings.settings.catch { emit(AppSettings()) }, repository.observeAll().catch { emit(emptyList()) }, year) { s, _, y -> s to y }
                .mapLatest { (s, y) -> Triple(s, y, safeHolidays(y)) }
                .collect { (s, y, list) -> _state.update { it.copy(loaded = true, settings = s, year = y, holidays = list) } }
        }
        refreshCalendars()
    }

    private suspend fun safeHolidays(year: Int): List<Holiday> = try {
        provider.holidaysIn(year)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

    /**
     * Re-reads the calendars and the permission (on start, on resume, after the permission dialog).
     * Holiday calendars restored from another install are found again on them as soon as they can
     * be read.
     */
    fun refreshCalendars() {
        viewModelScope.launch {
            val permitted = calendar.hasPermission()
            val list = if (permitted) {
                try {
                    calendar.calendars()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emptyList()
                }
            } else {
                emptyList()
            }
            _state.update { it.copy(calendarPermission = permitted, calendars = sortForHolidays(list)) }
            if (permitted && list.isNotEmpty()) {
                try {
                    if (settings.current().holidays.calendarState != CalendarChoiceState.OK) settings.resolveHolidayCalendars(list)
                    rules?.resolveCalendarChoices(list)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Tried again at the next refresh or start.
                }
            }
        }
    }

    fun previousYear() = year.update { (it - 1).coerceAtLeast(thisYear - HolidaysUiState.YEARS_BACK) }

    fun nextYear() = year.update { (it + 1).coerceAtMost(thisYear + HolidaysUiState.YEARS_AHEAD) }

    fun setBuiltIn(enabled: Boolean) {
        viewModelScope.launch { settings.update { it.copy(holidays = it.holidays.copy(builtInThai = enabled)) } }
    }

    fun setEnabled(holiday: Holiday, enabled: Boolean) {
        // Optimistic: the switch moves at once; the repository flow confirms it.
        _state.update { s -> s.copy(holidays = s.holidays.map { if (it.date == holiday.date && it.source == holiday.source && it.id == holiday.id && it.nameEn == holiday.nameEn) it.copy(enabled = enabled) else it }) }
        viewModelScope.launch { repository.setHolidayEnabled(holiday, enabled) }
    }

    /**
     * Saves a holiday of the user's own. [name] is in the UI language, [otherName] (optional) in
     * the other one.
     */
    fun saveCustom(existing: Holiday?, date: LocalDate, name: String, otherName: String) {
        val primary = name.trim()
        if (primary.isEmpty()) return
        val other = otherName.trim().ifEmpty { primary }
        val thai = _state.value.language == AppLanguage.THAI
        val holiday = Holiday(
            id = existing?.takeIf { it.source == HolidaySource.CUSTOM }?.id ?: 0L,
            date = date,
            nameEn = if (thai) other else primary,
            nameTh = if (thai) primary else other,
            source = HolidaySource.CUSTOM,
            enabled = existing?.enabled ?: true,
        )
        viewModelScope.launch {
            repository.upsert(holiday)
            if (date.year != year.value) year.value = date.year
        }
    }

    fun deleteCustom(holiday: Holiday) {
        if (holiday.source != HolidaySource.CUSTOM || holiday.id == 0L) return
        viewModelScope.launch { repository.delete(holiday.id) }
    }

    /** The calendars the user ticked, with their identities (found again after a restore on another phone). */
    fun chooseCalendars(ids: Set<Long>) {
        val chosen = CalendarChoices.chosen(ids, _state.value.calendars)
        viewModelScope.launch {
            settings.update { it.copy(holidays = it.holidays.withCalendarChoice(chosen)) }
            importNow()
        }
    }

    fun importNow() {
        if (_state.value.importing) return
        viewModelScope.launch {
            _state.update { it.copy(importing = true) }
            val result = provider.importFromCalendars()
            _state.update { it.copy(importing = false) }
            result.fold(
                onSuccess = { if (settings.current().holidays.calendarIds.isNotEmpty()) _events.send(HolidaysEvent.Imported(it)) },
                onFailure = { _events.send(HolidaysEvent.Failed(it)) },
            )
        }
    }

    /** Holiday calendars first (Thai ones on top), then the rest by account and name. */
    private fun sortForHolidays(calendars: List<CalendarInfo>): List<CalendarInfo> = calendars.sortedWith(
        compareBy<CalendarInfo>(
            { !it.looksLikeHolidays },
            { !HolidayCalendarHeuristics.looksThai(it.name, it.accountName, null) },
            { it.accountName.lowercase() },
            { it.name.lowercase() },
        ),
    )
}
