package io.github.tweeter042.alarmclock.feature.integrations.calendar

import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.entity.CalendarChoiceState
import io.github.tweeter042.alarmclock.core.model.entity.CalendarIdentity
import io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.settings.HolidaySettings
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegLog
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A choice of calendars on this phone: the [ids] its users read (calendar alarm rules, the holiday
 * import; empty = none chosen), the [identities] that find them again after a restore, and its
 * [state] (core:model [CalendarChoiceState]).
 */
internal data class CalendarChoice(
    val ids: List<Long>,
    val identities: List<CalendarIdentity>,
    val state: CalendarChoiceState,
)

internal val CalendarAlarmRule.calendarChoice: CalendarChoice get() = CalendarChoice(calendarIds, calendars, calendarState)

internal val HolidaySettings.calendarChoice: CalendarChoice get() = CalendarChoice(calendarIds, calendars, calendarState)

internal fun CalendarAlarmRule.withCalendarChoice(choice: CalendarChoice): CalendarAlarmRule =
    copy(calendarIds = choice.ids, calendars = choice.identities, calendarState = choice.state)

internal fun HolidaySettings.withCalendarChoice(choice: CalendarChoice): HolidaySettings =
    copy(calendarIds = choice.ids, calendars = choice.identities, calendarState = choice.state)

/**
 * Calendar ids are row ids of each phone's calendar provider, so a choice restored from another
 * install (core:model `restoredFrom`) is found again here by the identities of its calendars
 * (pure, unit tested; [CalendarChoiceKeeper] runs it).
 */
internal object CalendarChoices {

    /** The identity of one of this phone's calendars. */
    fun identityOf(calendar: CalendarInfo): CalendarIdentity =
        CalendarIdentity(calendar.id, calendar.accountType, calendar.accountName, calendar.ownerAccount, calendar.name)

    /** What the user chose from [calendars] (this phone's): [ids] with their identities, [CalendarChoiceState.OK]. */
    fun chosen(ids: Collection<Long>, calendars: List<CalendarInfo>): CalendarChoice {
        val sorted = ids.distinct().sorted()
        return CalendarChoice(sorted, sorted.mapNotNull { id -> calendars.firstOrNull { it.id == id }?.let(::identityOf) }, CalendarChoiceState.OK)
    }

    /**
     * The calendar of this phone that [identity] names, or null. In order: the same account and
     * owner account (a Google calendar's own address, which stays when it is renamed); the same
     * account and name where an owner is unknown; the same owner address in another account of the
     * same kind (the same calendar subscribed there, e.g. a public holiday calendar). Several
     * candidates: the one with the same name, else — only if [idsAreThisPhones] (restored on the
     * phone that chose it) — the one with the same id, else none: a wrong calendar is worse than
     * asking, and another phone's id says nothing.
     */
    fun find(identity: CalendarIdentity, calendars: List<CalendarInfo>, idsAreThisPhones: Boolean = false): CalendarInfo? {
        val owner = identity.ownerAccount
        val sameType = calendars.filter { it.accountType.equals(identity.accountType, ignoreCase = true) }
        val sameAccount = sameType.filter { it.accountName.equals(identity.accountName, ignoreCase = true) }
        fun pick(candidates: List<CalendarInfo>): CalendarInfo? = when (candidates.size) {
            0 -> null
            1 -> candidates.single()
            else -> candidates.singleOrNull { it.name == identity.displayName }
                ?: candidates.takeIf { idsAreThisPhones }?.singleOrNull { it.id == identity.id }
        }
        if (owner.isNotBlank()) pick(sameAccount.filter { it.ownerAccount.equals(owner, ignoreCase = true) })?.let { return it }
        pick(sameAccount.filter { it.name == identity.displayName && (owner.isBlank() || it.ownerAccount.isBlank()) })?.let { return it }
        if ('@' in owner) pick(sameType.filter { it.ownerAccount.equals(owner, ignoreCase = true) })?.let { return it }
        return null
    }

    /**
     * [choice] on this phone, whose calendars are [calendars] (all of them, read successfully):
     * - [CalendarChoiceState.RESTORED] or [CalendarChoiceState.CHOOSE_AGAIN] with identities: every
     *   calendar found again → [CalendarChoiceState.OK] with their ids here (and their identities as
     *   they are now, e.g. renamed); any missing → [CalendarChoiceState.CHOOSE_AGAIN] with no ids
     *   (a rule then matches every calendar, so its alarms still ring; no holidays are imported),
     *   the identities kept so that a later try (the account synced) can still find them.
     * - [CalendarChoiceState.OK]: unchanged, except with [backfill] (the ids are known to be this
     *   phone's): identities recorded for chosen calendars that have none (saved before they were
     *   kept), and refreshed for those found.
     */
    fun resolve(choice: CalendarChoice, calendars: List<CalendarInfo>, backfill: Boolean = false): CalendarChoice = when (choice.state) {
        CalendarChoiceState.OK -> if (backfill) backfilled(choice, calendars) else choice
        CalendarChoiceState.RESTORED, CalendarChoiceState.CHOOSE_AGAIN -> {
            // A restore on the same phone keeps its ids (core:model restoredFrom); another phone's are gone.
            val found = choice.identities.map { find(it, calendars, idsAreThisPhones = choice.ids.isNotEmpty()) }
            when {
                choice.identities.isEmpty() -> choice.copy(ids = emptyList(), state = CalendarChoiceState.CHOOSE_AGAIN)
                found.all { it != null } -> found.filterNotNull().distinctBy { it.id }.sortedBy { it.id }.let { list ->
                    CalendarChoice(list.map { it.id }, list.map(::identityOf), CalendarChoiceState.OK)
                }
                else -> choice.copy(ids = emptyList(), state = CalendarChoiceState.CHOOSE_AGAIN)
            }
        }
    }

    private fun backfilled(choice: CalendarChoice, calendars: List<CalendarInfo>): CalendarChoice {
        val identities = choice.ids.mapNotNull { id ->
            calendars.firstOrNull { it.id == id }?.let(::identityOf) ?: choice.identities.firstOrNull { it.id == id }
        }
        return if (identities == choice.identities) choice else choice.copy(identities = identities)
    }

    fun resolve(rule: CalendarAlarmRule, calendars: List<CalendarInfo>, backfill: Boolean = false): CalendarAlarmRule {
        val resolved = resolve(rule.calendarChoice, calendars, backfill)
        return if (resolved == rule.calendarChoice) rule else rule.withCalendarChoice(resolved)
    }

    fun resolve(holidays: HolidaySettings, calendars: List<CalendarInfo>, backfill: Boolean = false): HolidaySettings {
        val resolved = resolve(holidays.calendarChoice, calendars, backfill)
        return if (resolved == holidays.calendarChoice) holidays else holidays.withCalendarChoice(resolved)
    }

    /**
     * The names of the chosen calendars to show: this phone's names of its ids, else the names
     * they had when chosen; for a restored choice not found here yet, the names it had.
     */
    fun names(choice: CalendarChoice, calendars: List<CalendarInfo>): List<String> = when (choice.state) {
        CalendarChoiceState.OK -> choice.ids.mapNotNull { id ->
            calendars.firstOrNull { it.id == id }?.name ?: choice.identities.firstOrNull { it.id == id }?.displayName
        }
        CalendarChoiceState.RESTORED, CalendarChoiceState.CHOOSE_AGAIN -> choice.identities.map { it.displayName }
    }.filter { it.isNotBlank() }

    /**
     * Why calendars must be chosen again, or null: [ChooseAgain.NOT_FOUND] for a restored choice
     * whose calendars are not on this phone (a rule matches every calendar meanwhile);
     * [ChooseAgain.GONE] for a choice of this phone none of whose calendars is here any more
     * (deleted, account removed; it reads no events) — known only when [calendars] could be read
     * ([readable]).
     */
    fun chooseAgain(choice: CalendarChoice, calendars: List<CalendarInfo>, readable: Boolean): ChooseAgain? = when {
        choice.state == CalendarChoiceState.CHOOSE_AGAIN -> ChooseAgain.NOT_FOUND
        choice.state == CalendarChoiceState.OK && readable && calendars.isNotEmpty() && choice.ids.isNotEmpty() &&
            choice.ids.none { id -> calendars.any { it.id == id } } -> ChooseAgain.GONE
        else -> null
    }

    enum class ChooseAgain { NOT_FOUND, GONE }

    /**
     * [choice] waits to be found on this phone: restored, or to be chosen again with identities
     * that may still turn up (an account that syncs later). One saved without identities cannot.
     */
    fun waiting(choice: CalendarChoice): Boolean =
        choice.state == CalendarChoiceState.RESTORED || (choice.state == CalendarChoiceState.CHOOSE_AGAIN && choice.identities.isNotEmpty())
}

/**
 * Keeps the calendar choices — the calendar alarm rules' ([rules]) and the holiday calendars (in
 * [settings]) — on this phone's calendars ([CalendarChoices]): restored ones are found again by
 * their identities as soon as the calendar can be read, and with `backfill` choices saved before
 * identities were kept get them. Without READ_CALENDAR, or while the provider lists no calendars
 * (not readable, or no account synced yet), nothing changes: it runs again at the next app start,
 * screen refresh or restore. One update at a time; never on the ring path.
 */
class CalendarChoiceKeeper(
    private val settings: SettingsRepository,
    private val rules: CalendarRuleRepository?,
    private val calendar: CalendarSource,
) {
    private val lock = Mutex()

    /** Returns false when the calendars could not be read (nothing changed). */
    suspend fun update(backfill: Boolean = false): Boolean = lock.withLock {
        val calendars = calendar.readableCalendars() ?: return@withLock false
        settings.resolveHolidayCalendars(calendars, backfill)
        rules?.resolveCalendarChoices(calendars, backfill)
        true
    }

    /** The holiday calendars only (before a holiday import). */
    suspend fun updateHolidays(): Boolean = lock.withLock {
        val calendars = calendar.readableCalendars() ?: return@withLock false
        settings.resolveHolidayCalendars(calendars, backfill = false)
        true
    }
}

/** This phone's calendars, or null without READ_CALENDAR or when none can be listed (unreadable, nothing synced yet). */
internal suspend fun CalendarSource.readableCalendars(): List<CalendarInfo>? {
    if (!hasPermission()) return null
    return calendars().takeIf { it.isNotEmpty() }
}

/** The holiday calendars on this phone's [calendars] ([CalendarChoices.resolve]); written only when they change. */
internal suspend fun SettingsRepository.resolveHolidayCalendars(calendars: List<CalendarInfo>, backfill: Boolean = false) {
    val before = current().holidays
    if (CalendarChoices.resolve(before, calendars, backfill) == before) return
    update { it.copy(holidays = CalendarChoices.resolve(it.holidays, calendars, backfill)) }
    IntegLog.calendar.i("Holiday calendars: ${current().holidays.calendarState}")
}

/** Every rule's calendars on this phone's [calendars] ([CalendarChoices.resolve]); a rule is written only when it changes. */
internal suspend fun CalendarRuleRepository.resolveCalendarChoices(calendars: List<CalendarInfo>, backfill: Boolean = false) {
    getAll().forEach { listed ->
        if (CalendarChoices.resolve(listed, calendars, backfill) == listed) return@forEach
        // Read again just before writing: a rule deleted meanwhile is not brought back.
        val rule = get(listed.id) ?: return@forEach
        val resolved = CalendarChoices.resolve(rule, calendars, backfill)
        if (resolved != rule) {
            upsert(resolved)
            IntegLog.calendar.i("Calendar alarm rule ${rule.id}: ${resolved.calendarState}")
        }
    }
}
