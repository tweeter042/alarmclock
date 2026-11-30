package io.github.tweeter042.alarmclock.feature.integrations.calendar

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeCalendarSource
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A calendar provider answering instance queries with [rows], or failing as told. */
class FakeCalendarProvider : ContentProvider() {
    var rows: List<Array<Any?>> = emptyList()
    var failure: RuntimeException? = null
    var noCursor = false
    var queries = 0

    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        queries++
        failure?.let { throw it }
        if (noCursor) return null
        return MatrixCursor(projection ?: emptyArray()).apply { rows.forEach { addRow(it) } }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}

/** ContentCalendarSource tells "no events" apart from "the calendar could not be read". */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ContentCalendarSourceTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val source = ContentCalendarSource(app)
    private val from = TestTime.at(2026, 11, 29, 0)
    private val to = TestTime.at(2026, 11, 30, 0)
    private val standup = CalendarEvent(7, 3, "Standup", TestTime.at(2026, 11, 29, 9), TestTime.at(2026, 11, 29, 9, 15), allDay = false, location = "Room 2")

    private fun provider(): FakeCalendarProvider = Robolectric.setupContentProvider(FakeCalendarProvider::class.java, CalendarContract.AUTHORITY)

    private fun allowCalendar() = shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)

    /** A row in the source's projection order: event id, calendar id, title, begin, end, all day, location, description. */
    private fun row(e: CalendarEvent): Array<Any?> = arrayOf(e.id, e.calendarId, e.title, e.begin, e.end, if (e.allDay) 1 else 0, e.location, null)

    @Test
    fun `events are read from the calendar provider`() = runTest {
        allowCalendar()
        provider().rows = listOf(row(standup))
        assertEquals(listOf(standup), source.readEvents(from, to))
        assertEquals(listOf(standup), source.events(from, to))
    }

    @Test
    fun `a calendar without events is read, not unreadable`() = runTest {
        allowCalendar()
        provider()
        assertEquals(emptyList<CalendarEvent>(), source.readEvents(from, to))
    }

    @Test
    fun `calendars are listed with what finds them again after a restore`() = runTest {
        allowCalendar()
        // In the source's projection order: id, display name, name, account, owner, colour, visible, account type.
        provider().rows = listOf(
            arrayOf<Any?>(12L, "Work", "work", "me@gmail.com", "team@group.calendar.google.com", 0xFF3366, 1, "com.google"),
            arrayOf<Any?>(4L, null, "Gym", "My calendar", null, null, 0, null),
        )
        val (work, gym) = source.calendars()
        assertEquals(CalendarInfo(12L, "Work", "me@gmail.com", 0xFF3366, looksLikeHolidays = false, accountType = "com.google", ownerAccount = "team@group.calendar.google.com"), work)
        assertEquals(CalendarInfo(4L, "Gym", "My calendar", 0, looksLikeHolidays = false), gym)
    }

    @Test
    fun `without permission the calendar is not readable`() = runTest {
        shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR)
        val provider = provider()
        assertFalse(source.hasPermission())
        assertNull(source.readEvents(from, to))
        assertTrue(source.events(from, to).isEmpty())
        assertEquals(0, provider.queries)
    }

    @Test
    fun `provider errors make the calendar unreadable, and events() stays empty`() = runTest {
        allowCalendar()
        val provider = provider()
        for (failure in listOf(IllegalStateException("provider not ready"), SQLiteException("disk I/O error"), SecurityException("denied"))) {
            provider.failure = failure
            assertNull(failure.javaClass.simpleName, source.readEvents(from, to))
            assertTrue(source.events(from, to).isEmpty())
        }
        provider.failure = null
        provider.noCursor = true
        assertNull("no cursor", source.readEvents(from, to))
    }

    @Test
    fun `no calendar provider at all is unreadable`() = runTest {
        allowCalendar()
        assertNull(source.readEvents(from, to))
    }

    @Test
    fun `an empty range is read as no events`() = runTest {
        allowCalendar()
        provider().rows = listOf(row(standup))
        assertEquals(emptyList<CalendarEvent>(), source.readEvents(to, from))
    }

    @Test
    fun `the engine's calendar throws when the calendar cannot be read`() = runTest {
        allowCalendar()
        val provider = provider()
        val strict = StrictCalendarSource(source, source)
        provider.rows = listOf(row(standup))
        assertEquals(listOf(standup), strict.events(from, to, emptyList()))
        provider.rows = emptyList()
        assertEquals(emptyList<CalendarEvent>(), strict.events(from, to, emptyList()))
        provider.failure = IllegalStateException("provider not ready")
        try {
            strict.events(from, to, emptyList())
            fail("expected CalendarUnreadableException")
        } catch (expected: CalendarUnreadableException) {
            // The engine keeps its previous plan for calendar alarms.
        }
        assertTrue(strict.hasPermission())
    }

    @Test
    fun `eventsIfReadable reads only with permission and trusts sources that cannot tell`() = runTest {
        val fake = FakeCalendarSource(eventList = listOf(standup))
        assertEquals(listOf(standup), fake.eventsIfReadable(from, to))
        fake.readable = false
        assertNull(fake.eventsIfReadable(from, to))
        fake.permission = false
        assertNull(fake.eventsIfReadable(from, to))

        // A plain CalendarSource cannot report failures: its answer counts as read.
        val plain = object : io.github.tweeter042.alarmclock.core.model.service.CalendarSource by FakeCalendarSource() {}
        assertEquals(emptyList<CalendarEvent>(), plain.eventsIfReadable(from, to))
    }
}
