package io.github.tweeter042.alarmclock.core.model.entity

import kotlinx.serialization.Serializable

/**
 * A chosen calendar as it can be found again on any phone. Calendar ids are row ids of a phone's
 * calendar provider (CalendarContract.Calendars._ID), numbered in sync order: after a restore on
 * another phone (a JSON backup, Android's cloud backup or device transfer) the same id can name
 * another calendar or none. The account ([accountType], [accountName]), the owner account (for a
 * Google calendar its own address, e.g. "en.th#holiday@group.v.calendar.google.com", which stays
 * when the calendar is renamed) and the [displayName] find it again (feature:integrations
 * `CalendarChoices`). Backed up with the choice it belongs to.
 */
@Serializable
data class CalendarIdentity(
    /** Its calendar id where it was chosen or last found. */
    val id: Long,
    val accountType: String = "",
    val accountName: String = "",
    val ownerAccount: String = "",
    val displayName: String = "",
)

/**
 * Whether the calendar ids of a choice (a [CalendarAlarmRule]'s, the holiday calendars of
 * `HolidaySettings`) are this phone's. Choices saved before identities were kept are [OK].
 */
@Serializable
enum class CalendarChoiceState {
    /** Chosen on this phone, or found again here: the ids are this phone's. */
    OK,

    /**
     * Restored from another install's data: found again by its identities as soon as the calendar
     * can be read (feature:integrations). Until then the ids of a backup made on another phone (or
     * one that does not say) count as no choice: a calendar alarm rule matches every calendar, so
     * its alarms still ring, and the holiday import waits.
     */
    RESTORED,

    /**
     * Restored, but its calendars are not on this phone (or it was saved without identities): a
     * calendar alarm rule matches every calendar, so its alarms still ring, and no holidays are
     * imported, until calendars are chosen again (or turn up later, e.g. once the account synced).
     */
    CHOOSE_AGAIN,
}

/**
 * This rule as restored from another install's data (a JSON backup, Android's backup). [samePhone]:
 * the data was made on this phone, so its calendar ids name this phone's calendars (as long as
 * nothing changed since). A rule with identities is found again by them ([CalendarChoiceState.RESTORED]);
 * meanwhile the ids of another phone count as no choice (every calendar). A rule saved before
 * identities were kept keeps its ids only on the same phone; elsewhere it matches every calendar
 * until calendars are chosen again. A rule for every calendar stays as it is. Idempotent.
 */
fun CalendarAlarmRule.restoredFrom(samePhone: Boolean): CalendarAlarmRule = when {
    calendars.isNotEmpty() -> copy(calendarIds = if (samePhone) calendarIds else emptyList(), calendarState = CalendarChoiceState.RESTORED)
    calendarIds.isEmpty() -> this
    samePhone -> copy(calendarState = CalendarChoiceState.OK)
    else -> copy(calendarIds = emptyList(), calendarState = CalendarChoiceState.CHOOSE_AGAIN)
}
