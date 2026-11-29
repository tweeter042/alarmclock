package io.github.tweeter042.alarmclock.feature.integrations.holiday

import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.entity.HolidaySource
import io.github.tweeter042.alarmclock.core.model.repository.HolidayRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/**
 * How the three holiday sources are combined (pure, unit tested).
 *
 * - BUILT_IN holidays are generated, never stored. Switching one off stores an **override row**
 *   in the holiday repository: `source = BUILT_IN, enabled = false` on that date (one built-in
 *   holiday per date, so the date is the key). Switching it on again deletes the row. Override
 *   rows are backed up and restored with the other holidays, and an engine without the provider
 *   still ignores them (they are disabled).
 * - CUSTOM holidays are the user's own rows; CALENDAR rows come from the calendar import.
 * - Only enabled holidays count for "skip holidays"; the built-in source counts only while
 *   `settings.holidays.builtInThai` is on.
 */
object HolidayMerge {

    /** Every holiday in [from]..[to] (enabled or not), sorted by date, then source, then name. */
    fun list(
        from: LocalDate,
        to: LocalDate,
        builtInEnabled: Boolean,
        generator: ThaiHolidayGenerator,
        stored: List<Holiday>,
    ): List<Holiday> {
        if (to.isBefore(from)) return emptyList()
        val inRange = stored.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
        val overrides = inRange.filter { it.source == HolidaySource.BUILT_IN }.associateBy { it.date }
        val builtIns = if (builtInEnabled) {
            generator.between(from, to).map { holiday ->
                val override = overrides[holiday.date]
                if (override == null) holiday else holiday.copy(id = override.id, enabled = override.enabled)
            }
        } else {
            emptyList()
        }
        val others = inRange.filter { it.source != HolidaySource.BUILT_IN }
        return (builtIns + others).sortedWith(ORDER)
    }

    /** The enabled holiday dates in [from]..[to]. */
    fun enabledDates(
        from: LocalDate,
        to: LocalDate,
        builtInEnabled: Boolean,
        generator: ThaiHolidayGenerator,
        stored: List<Holiday>,
    ): Set<LocalDate> = list(from, to, builtInEnabled, generator, stored).filter { it.enabled }.mapTo(HashSet()) { it.date }

    /** The row that switches the built-in holiday on [holiday]'s date off. */
    fun disabledOverride(holiday: Holiday): Holiday =
        holiday.copy(id = 0L, source = HolidaySource.BUILT_IN, enabled = false)

    /** Whether the chosen calendars should be imported again (a week after the last import). */
    fun importDue(lastImportAt: Long?, calendarIds: List<Long>, now: Long): Boolean =
        calendarIds.isNotEmpty() && (lastImportAt == null || now - lastImportAt !in 0 until REIMPORT_MILLIS)

    private const val REIMPORT_MILLIS = 7L * 24 * 60 * 60 * 1000

    private val ORDER = compareBy<Holiday>({ it.date }, { it.source.ordinal }, { it.nameEn.lowercase(Locale.ROOT) })
}

/**
 * Switches one holiday on or off: a built-in one through its override row (see [HolidayMerge]),
 * any other by updating its row.
 */
suspend fun HolidayRepository.setHolidayEnabled(holiday: Holiday, enabled: Boolean) {
    when (holiday.source) {
        HolidaySource.BUILT_IN -> {
            val overrides = between(holiday.date, holiday.date).filter { it.source == HolidaySource.BUILT_IN }
            if (enabled) {
                overrides.forEach { delete(it.id) }
            } else if (overrides.none { !it.enabled }) {
                overrides.forEach { delete(it.id) }
                upsert(HolidayMerge.disabledOverride(holiday))
            }
        }
        HolidaySource.CUSTOM, HolidaySource.CALENDAR -> upsert(holiday.copy(enabled = enabled))
    }
}

/** Recognises public-holiday calendars by name and account (pure, unit tested). */
object HolidayCalendarHeuristics {

    private val NAME_HINTS = listOf(
        "holiday", // "Holidays in Thailand", "Thai holidays", "Public holidays"
        "วันหยุด", // "วันหยุดในประเทศไทย", "วันหยุดราชการ"
        "วันสำคัญ",
        "feiertag",
        "jours fériés",
        "festivos",
    )
    private val NOT_HOLIDAYS = listOf("birthday", "วันเกิด", "anniversar")

    /** Google's public-holiday calendars, e.g. "en.th#holiday@group.v.calendar.google.com". */
    private const val GOOGLE_HOLIDAY_ID = "#holiday@group.v.calendar.google.com"

    fun looksLikeHolidays(displayName: String?, accountName: String?, ownerAccount: String?): Boolean {
        val ids = listOfNotNull(accountName, ownerAccount).map { it.lowercase(Locale.ROOT) }
        if (ids.any { it.contains(GOOGLE_HOLIDAY_ID) }) return true
        val name = displayName?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (name.isEmpty()) return false
        if (NOT_HOLIDAYS.any { name.contains(it) }) return false
        return NAME_HINTS.any { name.contains(it) }
    }

    /** Thai holiday calendars (named in Thai script, or "Thai"/"Thailand", or Google's ".th" ids) are listed first. */
    fun looksThai(displayName: String?, accountName: String?, ownerAccount: String?): Boolean {
        if (displayName.orEmpty().any { it in '\u0E00'..'\u0E7F' }) return true
        val text = listOfNotNull(displayName, accountName, ownerAccount).joinToString(" ").lowercase(Locale.ROOT)
        return text.contains("thai") || text.contains(".th#holiday")
    }
}

/** An all-day event read from a holiday calendar. */
data class HolidayEvent(
    val calendarId: Long,
    val title: String,
    val description: String?,
    /** CalendarContract all-day instances start at UTC midnight of their first date. */
    val begin: Long,
    /** UTC midnight after the last date (exclusive). */
    val end: Long,
    val allDay: Boolean,
)

/** Turns calendar events into CALENDAR holidays (pure, unit tested). */
object CalendarHolidayImport {

    /** Google marks non-public "observances" in the description; they are imported switched off. */
    private val OBSERVANCE_HINTS = listOf("observance", "วันสำคัญ", "ไม่ใช่วันหยุด", "not a public holiday")

    /** Longer "all-day" events (vacations, school terms) are not holidays. */
    private const val MAX_DAYS = 7

    /**
     * One holiday per date and kind (public / observance). When the same date has a Latin and a
     * Thai title (English and Thai holiday calendars chosen together), they become the English and
     * Thai names of one holiday. A holiday the user switched off before stays off ([previous]).
     */
    fun build(events: List<HolidayEvent>, previous: List<Holiday>): List<Holiday> {
        val previousEnabled = previous
            .filter { it.source == HolidaySource.CALENDAR }
            .associate { key(it.date, it.nameEn) to it.enabled }
        data class Entry(val date: LocalDate, val title: String, val observance: Boolean)
        val entries = events
            .filter { it.allDay && it.title.isNotBlank() }
            .flatMap { event ->
                val observance = isObservance(event.description)
                datesOf(event).map { Entry(it, event.title.trim(), observance) }
            }
        return entries
            .groupBy { it.date to it.observance }
            .map { (dateAndKind, group) ->
                val (date, observance) = dateAndKind
                val titles = group.map { it.title }.distinct()
                val latin = titles.filterNot(::hasThai)
                val thai = titles.filter(::hasThai)
                val nameEn = (latin.ifEmpty { thai }).joinToString(" · ")
                val nameTh = (thai.ifEmpty { latin }).joinToString(" · ")
                Holiday(
                    date = date,
                    nameEn = nameEn,
                    nameTh = nameTh,
                    source = HolidaySource.CALENDAR,
                    enabled = previousEnabled[key(date, nameEn)] ?: !observance,
                )
            }
            .sortedWith(compareBy({ it.date }, { it.nameEn }))
    }

    fun isObservance(description: String?): Boolean {
        val text = description?.lowercase(Locale.ROOT) ?: return false
        return OBSERVANCE_HINTS.any { text.contains(it) }
    }

    /** The dates an all-day event covers (UTC dates, end exclusive, at most [MAX_DAYS]). */
    fun datesOf(event: HolidayEvent): List<LocalDate> {
        val first = Instant.ofEpochMilli(event.begin).atOffset(ZoneOffset.UTC).toLocalDate()
        val endExclusive = Instant.ofEpochMilli(event.end).atOffset(ZoneOffset.UTC).toLocalDate()
        val days = generateSequence(first) { it.plusDays(1) }.takeWhile { it.isBefore(endExclusive) }.take(MAX_DAYS + 1).toList()
        return when {
            days.isEmpty() -> listOf(first)
            days.size > MAX_DAYS -> emptyList()
            else -> days
        }
    }

    private fun key(date: LocalDate, nameEn: String) = "$date|${nameEn.lowercase(Locale.ROOT)}"

    private fun hasThai(text: String): Boolean = text.any { it in '฀'..'๿' }
}
