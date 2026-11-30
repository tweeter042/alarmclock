package io.github.tweeter042.alarmclock.feature.integrations.holiday

import io.github.tweeter042.alarmclock.core.model.entity.CalendarChoiceState
import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.entity.HolidaySource
import io.github.tweeter042.alarmclock.core.model.repository.HolidayRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.feature.integrations.common.CalendarPermissionException
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegLog
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationClock
import io.github.tweeter042.alarmclock.feature.integrations.common.integrationResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate

/** Where the holiday import reads its events (the device calendars in the app). */
interface HolidayEventSource {
    fun hasPermission(): Boolean
    suspend fun holidayEvents(fromMillis: Long, toMillis: Long, calendarIds: List<Long>): List<HolidayEvent>
}

/**
 * [HolidayProvider]: generated fixed-date Thai holidays (while `settings.holidays.builtInThai`),
 * the user's own holidays and those imported from the calendars chosen in the settings. See
 * [HolidayMerge] for how they combine and how a built-in holiday is switched off.
 *
 * [holidayDates] is on the ring path (the engine's "skip holidays"): it only reads settings and
 * the holiday repository (both device-protected) and is fast.
 */
class DefaultHolidayProvider(
    private val settings: SettingsRepository,
    private val repository: HolidayRepository,
    private val events: HolidayEventSource,
    private val generator: ThaiHolidayGenerator,
    private val clock: IntegrationClock = IntegrationClock.System,
    /** Finds restored holiday calendars again on this phone (CalendarChoiceKeeper) before an import. */
    private val beforeImport: suspend () -> Unit = {},
) : HolidayProvider {
    private val log = IntegLog.holidays
    private val importLock = Mutex()

    override suspend fun holidayDates(from: LocalDate, to: LocalDate): Set<LocalDate> {
        if (to.isBefore(from)) return emptySet()
        val builtIn = settings.current().holidays.builtInThai
        return HolidayMerge.enabledDates(from, to, builtIn, generator, repository.between(from, to))
    }

    override suspend fun holidaysIn(year: Int): List<Holiday> {
        val from = LocalDate.of(year, 1, 1)
        val to = LocalDate.of(year, 12, 31)
        val builtIn = settings.current().holidays.builtInThai
        return HolidayMerge.list(from, to, builtIn, generator, repository.between(from, to))
    }

    /**
     * Imports the chosen calendars' holidays. Holiday calendars restored from another install wait
     * until they are found again on this phone ([beforeImport]; `CalendarChoiceState`): until
     * then, or while they must be chosen again, nothing is imported and the restored CALENDAR
     * holidays stay as they are (0).
     */
    override suspend fun importFromCalendars(): Result<Int> = integrationResult {
        importLock.withLock {
            beforeImport()
            val chosen = settings.current().holidays
            if (chosen.calendarState != CalendarChoiceState.OK) {
                log.i("Holiday import waits: the holiday calendars are not found on this phone (${chosen.calendarState})")
                return@withLock 0
            }
            val calendarIds = chosen.calendarIds
            val now = clock.now()
            val imported = if (calendarIds.isEmpty()) {
                repository.replaceSource(HolidaySource.CALENDAR, emptyList())
                emptyList()
            } else {
                if (!events.hasPermission()) throw CalendarPermissionException()
                val today = Instant.ofEpochMilli(now).atZone(clock.zone()).toLocalDate()
                val from = LocalDate.of(today.year - 1, 1, 1)
                val to = LocalDate.of(today.year + IMPORT_YEARS_AHEAD, 12, 31)
                // All-day instances sit at UTC midnight: query a day of margin on both sides.
                val fromMillis = from.minusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                val toMillis = to.plusDays(2).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                val read = events.holidayEvents(fromMillis, toMillis, calendarIds)
                val previous = repository.between(from.minusYears(1), to.plusYears(1)).filter { it.source == HolidaySource.CALENDAR }
                val holidays = CalendarHolidayImport.build(read, previous).filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
                repository.replaceSource(HolidaySource.CALENDAR, holidays)
                holidays
            }
            settings.update { it.copy(holidays = it.holidays.copy(lastCalendarImportAt = now)) }
            log.i("Imported ${imported.size} holidays from ${calendarIds.size} calendars")
            imported.size
        }
    }

    private companion object {
        const val IMPORT_YEARS_AHEAD = 2
    }
}
