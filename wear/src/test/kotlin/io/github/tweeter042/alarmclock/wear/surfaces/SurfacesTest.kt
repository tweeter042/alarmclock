package io.github.tweeter042.alarmclock.wear.surfaces

import android.app.AlarmManager
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.wear.FakeSurfaceTexts
import io.github.tweeter042.alarmclock.wear.Fixtures
import io.github.tweeter042.alarmclock.wear.Fixtures.MINUTE
import io.github.tweeter042.alarmclock.wear.data.WatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.ZonedDateTime

/** The complication's "Today" / "Tomorrow" follow the local date: refreshed at midnight and on a new zone. */
@RunWith(AndroidJUnit4::class)
// A plain Application: the app's own would start its graph (and DataStore) in the background.
@Config(sdk = [35], application = Application::class)
class SurfacesTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val zone = Fixtures.ZONE
    private val state = WatchState(alarms = Fixtures.payload(Fixtures.alarm(1L, 6, 30, label = "Work")))

    /** Sunday 22:30 and Monday 00:30 in Bangkok; the alarm rings Monday 06:30. */
    private val sundayNight = Fixtures.NOW
    private val mondayNight = Fixtures.tomorrowAt(0, 30)
    private val mondayMidnight = Fixtures.tomorrowAt(0, 0)

    @Test
    fun `the same alarm is Tomorrow before midnight and Today after it`() {
        val texts = FakeSurfaceTexts()
        assertEquals("Tomorrow", ComplicationContent.build(state, sundayNight, zone, texts).longTitle)
        assertEquals("Today", ComplicationContent.build(state, mondayNight, zone, texts).longTitle)
    }

    @Test
    fun `a new day or a new time zone is a change for the tile and the complication`() {
        // Nothing else changed, but what they show did: they must be refreshed.
        assertNotEquals(Surfaces.key(state, sundayNight, zone), Surfaces.key(state, mondayNight, zone))
        assertNotEquals(Surfaces.key(state, sundayNight, zone), Surfaces.key(state, sundayNight, ZoneId.of("Asia/Tokyo")))
        // Within the day nothing is requested again.
        assertEquals(Surfaces.key(state, sundayNight, zone), Surfaces.key(state, sundayNight + 80 * MINUTE, zone))
    }

    @Test
    fun `the next day starts at local midnight`() {
        assertEquals(mondayMidnight, Surfaces.nextDayStart(sundayNight, zone))
        assertEquals(mondayMidnight, Surfaces.nextDayStart(mondayMidnight - 1, zone))
        assertEquals(Fixtures.dayAt(1, 0, 0), Surfaces.nextDayStart(mondayMidnight, zone))
        // Where a day starts at 01:00 (midnight skipped by a DST change), that is the next refresh.
        val santiago = ZoneId.of("America/Santiago")
        val before = ZonedDateTime.of(2026, 9, 5, 22, 0, 0, 0, santiago).toInstant().toEpochMilli()
        assertEquals(ZonedDateTime.of(2026, 9, 6, 1, 0, 0, 0, santiago).toInstant().toEpochMilli(), Surfaces.nextDayStart(before, santiago))
    }

    @Test
    fun `a refresh comes back at the next local midnight`() {
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        // Its own alarm label: Surfaces remembers the last key process-wide.
        val gym = WatchState(alarms = Fixtures.payload(Fixtures.alarm(1L, 6, 30, label = "Gym")))
        Surfaces.refresh(context, gym, sundayNight, zone)
        val scheduled = alarms.scheduledAlarms.single { it.operation?.isDayChange() == true }
        assertEquals(mondayMidnight, scheduled.triggerAtMs)
        assertEquals(AlarmManager.RTC_WAKEUP, scheduled.getType())
        assertEquals(DayChangeReceiver.WINDOW_MILLIS, scheduled.windowLengthMs)

        // At midnight the receiver refreshes again (a new day: a new key) and plans the next one.
        Surfaces.refresh(context, gym, mondayMidnight + MINUTE, zone)
        val next = alarms.scheduledAlarms.filter { it.operation?.isDayChange() == true }
        assertEquals(listOf(Fixtures.dayAt(1, 0, 0)), next.map { it.triggerAtMs })
    }

    private fun android.app.PendingIntent.isDayChange(): Boolean =
        shadowOf(this).savedIntent.action == DayChangeReceiver.ACTION_DAY_CHANGED
}
