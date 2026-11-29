package io.github.tweeter042.alarmclock.feature.widgets.android

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationActivity
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationContract
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationReceiver
import io.github.tweeter042.alarmclock.feature.widgets.intent.AlarmClockApi
import io.github.tweeter042.alarmclock.feature.widgets.intent.AlarmClockIntentActivity
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestWidgetsApplication
import io.github.tweeter042.alarmclock.feature.widgets.tile.TilePreferencesActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestWidgetsApplication::class)
class EntryPointsTest {
    private val app: TestWidgetsApplication = ApplicationProvider.getApplicationContext()
    private val alarms = FakeAlarmRepository(groups = listOf(AlarmGroup(id = 1, name = "Work days", enabled = true)))
    private val graph = FakeAppGraph(alarms = alarms)

    @Before
    fun graph() {
        app.graph = graph
    }

    private fun startedActivity(): Intent? = shadowOf(app as Application).nextStartedActivity

    private fun alarmClock(intent: Intent) {
        Robolectric.buildActivity(AlarmClockIntentActivity::class.java, intent).setup()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun `set alarm with skip ui creates the alarm and says so`() = runBlocking {
        alarmClock(
            Intent(AlarmClockApi.ACTION_SET_ALARM)
                .putExtra(AlarmClockApi.EXTRA_HOUR, 6)
                .putExtra(AlarmClockApi.EXTRA_MINUTES, 45)
                .putExtra(AlarmClockApi.EXTRA_MESSAGE, "Gym")
                .putIntegerArrayListExtra(AlarmClockApi.EXTRA_DAYS, arrayListOf(2, 4, 6))
                .putExtra(AlarmClockApi.EXTRA_SKIP_UI, true),
        )
        val alarm = alarms.getAlarms().single()
        assertEquals(AlarmTime(6, 45), alarm.time)
        assertEquals("Gym", alarm.label)
        assertEquals(RepeatRule.Weekly(setOf(IsoDays.MONDAY, IsoDays.WEDNESDAY, IsoDays.FRIDAY)), alarm.repeat)
        assertTrue(ShadowToast.getTextOfLatestToast().startsWith("Alarm set: "))
        assertNull(startedActivity())
    }

    @Test
    fun `set alarm without skip ui opens the new alarm's editor`() = runBlocking {
        alarmClock(Intent(AlarmClockApi.ACTION_SET_ALARM).putExtra(AlarmClockApi.EXTRA_HOUR, 7))
        val id = alarms.getAlarms().single().id
        val started = startedActivity()!!
        assertEquals(MainIntents.MAIN_ACTIVITY_CLASS, started.component?.className)
        assertEquals(id, started.getLongExtra(MainIntents.EXTRA_OPEN_ALARM_ID, -1))
    }

    @Test
    fun `show timers opens the timer screen`() {
        alarmClock(Intent(AlarmClockApi.ACTION_SHOW_TIMERS))
        assertEquals(MainIntents.ROUTE_TIMER, startedActivity()!!.getStringExtra(MainIntents.EXTRA_OPEN_ROUTE))
    }

    @Test
    fun `invalid requests change nothing`() = runBlocking {
        alarmClock(Intent(AlarmClockApi.ACTION_SET_ALARM).putExtra(AlarmClockApi.EXTRA_HOUR, 30))
        assertTrue(alarms.getAlarms().isEmpty())
        assertEquals("That time isn't valid", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `automation activity starts a nap from the shortcut`() {
        val intent = Intent(AutomationContract.ACTION_START_NAP).setClass(app, AutomationActivity::class.java).putExtra(AutomationContract.EXTRA_MINUTES, 20)
        val controller = Robolectric.buildActivity(AutomationActivity::class.java, intent).setup()
        ShadowLooper.idleMainLooper()
        assertTrue("nap:20" in graph.engine.calls)
        assertTrue(ShadowToast.getTextOfLatestToast().startsWith("Nap set: rings at"))
        assertTrue(controller.get().isFinishing)
    }

    @Test
    fun `automation activity ignores other actions`() {
        val controller = Robolectric.buildActivity(AutomationActivity::class.java, Intent(Intent.ACTION_VIEW)).setup()
        assertTrue(controller.get().isFinishing)
        assertTrue(graph.engine.calls.isEmpty())
    }

    @Test
    fun `automation broadcast switches a group off`() = runBlocking {
        shadowOf(app as Application).grantPermissions("com.android.alarm.permission.SET_ALARM")
        app.sendBroadcast(
            Intent(AutomationContract.ACTION_DISABLE_GROUP).setPackage(app.packageName).putExtra(AutomationContract.EXTRA_GROUP_NAME, "work days"),
        )
        ShadowLooper.idleMainLooper()
        assertFalse(alarms.getGroups().single().enabled)
    }

    @Test
    fun `the automation receiver is registered for every action`() {
        val receivers = app.packageManager.queryBroadcastReceivers(Intent(AutomationContract.ACTION_SKIP_NEXT).setPackage(app.packageName), 0)
        assertEquals(AutomationReceiver::class.java.name, receivers.single().activityInfo.name)
        for (action in AutomationContract.ACTIONS) {
            assertEquals(action, 1, app.packageManager.queryBroadcastReceivers(Intent(action).setPackage(app.packageName), 0).size)
            assertEquals(action, 1, app.packageManager.queryIntentActivities(Intent(action).setPackage(app.packageName), 0).size)
        }
    }

    @Test
    fun `alarm clock actions resolve to this app`() {
        for (action in listOf(
            AlarmClockApi.ACTION_SET_ALARM, AlarmClockApi.ACTION_SET_TIMER, AlarmClockApi.ACTION_SHOW_ALARMS, AlarmClockApi.ACTION_SHOW_TIMERS,
            AlarmClockApi.ACTION_DISMISS_ALARM, AlarmClockApi.ACTION_SNOOZE_ALARM, AlarmClockApi.ACTION_DISMISS_TIMER,
        )) {
            val found = app.packageManager.queryIntentActivities(Intent(action).setPackage(app.packageName), 0)
            assertEquals(action, 1, found.size)
        }
        // The platform constants are the ones the parser uses.
        assertEquals(android.provider.AlarmClock.ACTION_SET_ALARM, AlarmClockApi.ACTION_SET_ALARM)
        assertEquals(android.provider.AlarmClock.EXTRA_ALARM_SNOOZE_DURATION, AlarmClockApi.EXTRA_ALARM_SNOOZE_DURATION)
        assertEquals(android.provider.AlarmClock.ALARM_SEARCH_MODE_LABEL, AlarmClockApi.ALARM_SEARCH_MODE_LABEL)
        assertEquals(android.provider.AlarmClock.EXTRA_IS_PM, AlarmClockApi.EXTRA_IS_PM)
        assertEquals(android.provider.AlarmClock.VALUE_RINGTONE_SILENT, AlarmClockApi.VALUE_RINGTONE_SILENT)
    }

    @Test
    fun `tile long-press opens the app`() {
        val controller = Robolectric.buildActivity(TilePreferencesActivity::class.java).setup()
        assertEquals(MainIntents.MAIN_ACTIVITY_CLASS, startedActivity()!!.component?.className)
        assertTrue(controller.get().isFinishing)
    }
}
