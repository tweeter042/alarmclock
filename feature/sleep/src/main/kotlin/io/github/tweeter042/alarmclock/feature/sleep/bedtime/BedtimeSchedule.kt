package io.github.tweeter042.alarmclock.feature.sleep.bedtime

import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** What a bedtime trigger does when it fires. */
enum class BedtimeTriggerKind {
    /** "Bedtime in 30 min" notification. */
    REMINDER,

    /** Bedtime itself: Do Not Disturb, lights, battery check, sleep log (and the reminder when it is set to 0 min). */
    BEDTIME,

    /** Safety net that turns our Do Not Disturb off if the morning alarm never finishes. */
    DND_RESTORE,
}

/** One AlarmManager registration: [kind] fires at [triggerAt] for the bedtime at [bedtimeAt]. */
data class BedtimeTrigger(val kind: BedtimeTriggerKind, val triggerAt: Long, val bedtimeAt: Long)

/**
 * When the bedtime reminder and bedtime happen (pure; JVM tested).
 *
 * - A bedtime belongs to the calendar date it falls on: with bedtime 00:30 and only Monday
 *   selected, it is Monday 00:30 (the night from Sunday to Monday).
 * - The reminder is [BedtimeSettings.reminderMinutesBefore] real minutes before bedtime, so it
 *   may fall on the previous day (bedtime 00:15, reminder 23:45) and stays exactly that far ahead
 *   across daylight-saving changes. 0 minutes = no separate reminder: bedtime itself notifies.
 * - Daylight saving like the alarm schedule: a bedtime inside a skipped hour moves forward
 *   (02:30 becomes 03:30), a repeated hour uses the earlier offset.
 */
object BedtimeSchedule {

    /** Reminders further ahead than this are clamped (the settings UI offers at most 2 h). */
    const val MAX_REMINDER_MINUTES = 180

    /** The bedtime instant on [date], or null when bedtime is off or [date]'s weekday is not selected. */
    fun bedtimeOn(date: LocalDate, settings: BedtimeSettings, zone: ZoneId): Long? {
        if (!settings.enabled || date.dayOfWeek.value !in settings.days) return null
        return ZonedDateTime.of(date, settings.time.toLocalTime(), zone).toInstant().toEpochMilli()
    }

    /** Effective reminder lead time in minutes (0 = no separate reminder). */
    fun reminderLeadMinutes(settings: BedtimeSettings): Int = settings.reminderMinutesBefore.coerceIn(0, MAX_REMINDER_MINUTES)

    /** Bedtimes from the day before [now] on, in order, for about [days] days. */
    fun bedtimesAround(settings: BedtimeSettings, now: Long, zone: ZoneId, days: Int = SEARCH_DAYS): List<Long> {
        if (!settings.enabled || settings.days.isEmpty()) return emptyList()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return (-1L..days.toLong()).mapNotNull { offset -> bedtimeOn(today.plusDays(offset), settings, zone) }.sorted()
    }

    /** The first bedtime strictly after [now], or null when bedtime is off or no day is selected. */
    fun nextBedtime(settings: BedtimeSettings, now: Long, zone: ZoneId): Long? =
        bedtimesAround(settings, now, zone).firstOrNull { it > now }

    /** The most recent bedtime at or before [now] (looking back at most [withinMillis]). */
    fun previousBedtime(settings: BedtimeSettings, now: Long, zone: ZoneId, withinMillis: Long = DAY_MILLIS): Long? =
        bedtimesAround(settings, now, zone).lastOrNull { it <= now && now - it <= withinMillis }

    /** The next reminder strictly after [now] (null when there is no separate reminder). */
    fun nextReminder(settings: BedtimeSettings, now: Long, zone: ZoneId): BedtimeTrigger? {
        val lead = reminderLeadMinutes(settings)
        if (lead == 0) return null
        val leadMillis = lead * MINUTE_MILLIS
        return bedtimesAround(settings, now, zone)
            .firstOrNull { it - leadMillis > now }
            ?.let { BedtimeTrigger(BedtimeTriggerKind.REMINDER, it - leadMillis, it) }
    }

    /** The next reminder and the next bedtime (each strictly after [now]), earliest first. */
    fun upcoming(settings: BedtimeSettings, now: Long, zone: ZoneId): List<BedtimeTrigger> = listOfNotNull(
        nextReminder(settings, now, zone),
        nextBedtime(settings, now, zone)?.let { BedtimeTrigger(BedtimeTriggerKind.BEDTIME, it, it) },
    ).sortedBy { it.triggerAt }

    /** The next moment the user hears from bedtime: the reminder, or bedtime when there is no reminder. */
    fun nextNotice(settings: BedtimeSettings, now: Long, zone: ZoneId): BedtimeTrigger? =
        nextReminder(settings, now, zone) ?: nextBedtime(settings, now, zone)?.let { BedtimeTrigger(BedtimeTriggerKind.BEDTIME, it, it) }

    private const val SEARCH_DAYS = 8
    const val MINUTE_MILLIS = 60_000L
    const val HOUR_MILLIS = 60 * MINUTE_MILLIS
    const val DAY_MILLIS = 24 * HOUR_MILLIS
}
