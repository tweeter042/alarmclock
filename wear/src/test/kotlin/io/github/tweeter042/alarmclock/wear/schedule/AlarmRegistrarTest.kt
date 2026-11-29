package io.github.tweeter042.alarmclock.wear.schedule

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.wear.Fixtures
import io.github.tweeter042.alarmclock.wear.Fixtures.MINUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(AndroidJUnit4::class)
// A plain Application: the app's own would start its graph (and DataStore) in the background.
@Config(sdk = [35], application = Application::class)
class AlarmRegistrarTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val registrar = AndroidAlarmRegistrar(context) { Fixtures.NOW }
    private val six = Fixtures.tomorrowAt(6, 30)

    @Before
    fun exactAlarmsAllowed() {
        // USE_EXACT_ALARM grants this on a device.
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    @Test
    fun `without exact alarms the watch still registers the closest allowed alarm`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        registrar.apply(listOf(WatchTrigger(TriggerType.ALARM, 1L, six, six)), previous = emptyList())
        val alarm = alarms.scheduledAlarms.single()
        assertEquals(six, alarm.triggerAtMs)
        assertTrue(alarm.allowWhileIdle)
    }

    @Test
    fun `rings use setAlarmClock and smart-wake windows an exact idle alarm`() {
        registrar.apply(
            listOf(WatchTrigger(TriggerType.ALARM, 1L, six, six), WatchTrigger(TriggerType.SMART_WAKE, 1L, six - 30 * MINUTE, six)),
            previous = emptyList(),
        )
        val scheduled = alarms.scheduledAlarms
        assertEquals(2, scheduled.size)
        val ring = scheduled.single { it.triggerAtMs == six }
        assertNotNull(ring.alarmClockInfo)
        assertNotNull(ring.showIntent)
        val window = scheduled.single { it.triggerAtMs == six - 30 * MINUTE }
        assertNull(window.alarmClockInfo)
        assertTrue(window.allowWhileIdle)
        assertEquals(AlarmManager.RTC_WAKEUP, window.type)
    }

    @Test
    fun `a new time for the same alarm replaces it and dropped ones are cancelled`() {
        val first = listOf(WatchTrigger(TriggerType.ALARM, 1L, six, six), WatchTrigger(TriggerType.TIMER, 2L, Fixtures.NOW + MINUTE))
        registrar.apply(first, previous = emptyList())
        assertEquals(2, alarms.scheduledAlarms.size)

        val moved = listOf(WatchTrigger(TriggerType.ALARM, 1L, six + 15 * MINUTE, six + 15 * MINUTE))
        registrar.apply(moved, previous = first)
        val left = alarms.scheduledAlarms
        assertEquals(1, left.size)
        assertEquals(six + 15 * MINUTE, left.single().triggerAtMs)
    }

    @Test
    fun `the kick is an exact alarm a moment from now`() {
        registrar.kick(500L)
        assertEquals(Fixtures.NOW + 500L, alarms.scheduledAlarms.single().triggerAtMs)
    }
}
