package io.github.tweeter042.alarmclock.feature.integrations.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegLog
import io.github.tweeter042.alarmclock.feature.integrations.holiday.HolidayCalendarHeuristics
import io.github.tweeter042.alarmclock.feature.integrations.holiday.HolidayEvent
import io.github.tweeter042.alarmclock.feature.integrations.holiday.HolidayEventSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A calendar with the extra columns the holiday chooser needs. */
data class CalendarDetails(
    val info: CalendarInfo,
    val ownerAccount: String?,
    val visible: Boolean,
    /** Looks like a Thai public-holiday calendar (listed first by the holiday chooser). */
    val looksThai: Boolean,
)

/**
 * [CalendarSource] on CalendarContract (READ_CALENDAR). Queries run on the IO dispatcher and never
 * throw: without permission, before the first unlock (the calendar provider is not Direct Boot
 * aware) or on a provider error they return an empty list — or null from [readEvents], which
 * tells that apart from a calendar without events.
 *
 * Instances are returned sorted by begin time; cancelled instances and instances the user
 * declined are left out. With no calendar ids, only calendars visible in the calendar app count.
 */
class ContentCalendarSource(context: Context) : CalendarSource, CalendarReader, HolidayEventSource {
    private val appContext = context.applicationContext ?: context
    private val log = IntegLog.calendar

    override fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    override suspend fun calendars(): List<CalendarInfo> = calendarDetails().map { it.info }

    /**
     * Every calendar on the device with its account details (account type and owner too: what
     * finds a chosen calendar again after a restore), visible ones first.
     */
    suspend fun calendarDetails(): List<CalendarDetails> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.OWNER_ACCOUNT,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.VISIBLE,
            CalendarContract.Calendars.ACCOUNT_TYPE,
        )
        query("calendars", open = {
            appContext.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, projection, null, null, null)
        }) { cursor ->
            val id = cursor.getLong(0)
            val displayName = cursor.getStringOrNull(1)?.takeIf { it.isNotBlank() } ?: cursor.getStringOrNull(2).orEmpty()
            val account = cursor.getStringOrNull(3).orEmpty()
            val owner = cursor.getStringOrNull(4)
            CalendarDetails(
                info = CalendarInfo(
                    id = id,
                    name = displayName,
                    accountName = account,
                    color = if (cursor.isNull(5)) 0 else cursor.getInt(5),
                    looksLikeHolidays = HolidayCalendarHeuristics.looksLikeHolidays(displayName, account, owner),
                    accountType = cursor.getStringOrNull(7).orEmpty(),
                    ownerAccount = owner.orEmpty(),
                ),
                ownerAccount = owner,
                visible = cursor.isNull(6) || cursor.getInt(6) != 0,
                looksThai = HolidayCalendarHeuristics.looksThai(displayName, account, owner),
            )
        }.orEmpty().sortedWith(compareBy({ !it.visible }, { it.info.accountName.lowercase() }, { it.info.name.lowercase() }))
    }

    override suspend fun events(fromMillis: Long, toMillis: Long, calendarIds: List<Long>): List<CalendarEvent> =
        readEvents(fromMillis, toMillis, calendarIds).orEmpty()

    override suspend fun readEvents(fromMillis: Long, toMillis: Long, calendarIds: List<Long>): List<CalendarEvent>? =
        instances(fromMillis, toMillis, calendarIds, withDescription = false)?.map { it.event }

    /** All-day events (with descriptions) of the given holiday calendars, for the holiday import. */
    override suspend fun holidayEvents(fromMillis: Long, toMillis: Long, calendarIds: List<Long>): List<HolidayEvent> {
        if (calendarIds.isEmpty()) return emptyList()
        return instances(fromMillis, toMillis, calendarIds, withDescription = true).orEmpty()
            .filter { it.event.allDay }
            .map { HolidayEvent(it.event.calendarId, it.event.title, it.description, it.event.begin, it.event.end, allDay = true) }
    }

    private class Row(val event: CalendarEvent, val description: String?)

    /** Null when the calendar could not be read (no permission, provider unavailable or failing). */
    private suspend fun instances(fromMillis: Long, toMillis: Long, calendarIds: List<Long>, withDescription: Boolean): List<Row>? =
        withContext(Dispatchers.IO) {
            if (!hasPermission()) return@withContext null
            if (toMillis <= fromMillis) return@withContext emptyList()
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
                ContentUris.appendId(it, fromMillis)
                ContentUris.appendId(it, toMillis)
            }.build()
            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.DESCRIPTION,
            )
            val clauses = mutableListOf(
                "(${CalendarContract.Instances.STATUS} IS NULL OR ${CalendarContract.Instances.STATUS} != ${CalendarContract.Instances.STATUS_CANCELED})",
                "(${CalendarContract.Instances.SELF_ATTENDEE_STATUS} IS NULL OR " +
                    "${CalendarContract.Instances.SELF_ATTENDEE_STATUS} != ${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED})",
            )
            val args = mutableListOf<String>()
            if (calendarIds.isEmpty()) {
                clauses += "${CalendarContract.Instances.VISIBLE} = 1"
            } else {
                clauses += "${CalendarContract.Instances.CALENDAR_ID} IN (${calendarIds.joinToString(",") { "?" }})"
                args += calendarIds.map { it.toString() }
            }
            query("instances", open = {
                appContext.contentResolver.query(
                    uri,
                    projection,
                    clauses.joinToString(" AND "),
                    args.toTypedArray(),
                    "${CalendarContract.Instances.BEGIN} ASC",
                )
            }) { cursor ->
                Row(
                    event = CalendarEvent(
                        id = cursor.getLong(0),
                        calendarId = cursor.getLong(1),
                        title = cursor.getStringOrNull(2).orEmpty(),
                        begin = cursor.getLong(3),
                        end = if (cursor.isNull(4)) cursor.getLong(3) else cursor.getLong(4),
                        allDay = !cursor.isNull(5) && cursor.getInt(5) != 0,
                        location = cursor.getStringOrNull(6)?.takeIf { it.isNotBlank() },
                    ),
                    description = if (withDescription) cursor.getStringOrNull(7) else null,
                )
            }
        }

    /** The rows of a query, or null when it failed (denied, provider unavailable or failing: no cursor). */
    private inline fun <T> query(what: String, open: () -> Cursor?, read: (Cursor) -> T): List<T>? = try {
        val cursor = open()
        if (cursor == null) log.w("Calendar $what query: no calendar provider")
        cursor?.use { c -> buildList(c.count.coerceAtLeast(0)) { while (c.moveToNext()) add(read(c)) } }
    } catch (e: SecurityException) {
        log.w("Calendar $what query denied", e)
        null
    } catch (e: IllegalStateException) {
        // Provider not available (e.g. Direct Boot) or a cursor problem.
        log.w("Calendar $what query failed", e)
        null
    } catch (e: IllegalArgumentException) {
        log.w("Calendar $what query rejected", e)
        null
    } catch (e: android.database.SQLException) {
        log.w("Calendar $what query failed", e)
        null
    }

    private fun Cursor.getStringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)
}
