package io.github.tweeter042.alarmclock.feature.widgets.android

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationActivity
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationContract
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationReceiver
import io.github.tweeter042.alarmclock.feature.widgets.intent.AlarmClockApi
import io.github.tweeter042.alarmclock.feature.widgets.intent.AlarmClockIntentActivity
import io.github.tweeter042.alarmclock.feature.widgets.intent.ShowAlarmClockScreens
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

    /** SHOW_ALARMS / SHOW_TIMERS land here (no permission needed); returns whether it finished. */
    private fun showScreens(intent: Intent): Boolean {
        val controller = Robolectric.buildActivity(ShowAlarmClockScreens::class.java, intent).setup()
        ShadowLooper.idleMainLooper()
        return controller.get().isFinishing
    }

    /** A ringing alarm without a mission, and an enabled alarm that rings tomorrow at 6:00 (within 24 h). */
    private suspend fun ringingAndUpcoming() {
        alarms.upsert(Alarm(id = 5, time = AlarmTime(6, 0)))
        val ringing = Alarm(id = 3, time = AlarmTime(22, 30))
        graph.engine.ring.value = ActiveRing(
            ringId = "r3", kind = RingKind.ALARM, sourceId = ringing.id, alarm = ringing,
            occurrenceAt = graph.clock.now, startedAt = graph.clock.now, state = RingState.RINGING,
        )
    }

    /** Everything a caller could ask for: dismiss all, snooze an hour, a new alarm, a timer, stop timers. */
    private fun protectedRequests(): List<Intent> = listOf(
        Intent(AlarmClockApi.ACTION_DISMISS_ALARM).putExtra(AlarmClockApi.EXTRA_ALARM_SEARCH_MODE, AlarmClockApi.ALARM_SEARCH_MODE_ALL),
        Intent(AlarmClockApi.ACTION_SNOOZE_ALARM).putExtra(AlarmClockApi.EXTRA_ALARM_SNOOZE_DURATION, 60),
        Intent(AlarmClockApi.ACTION_SET_ALARM).putExtra(AlarmClockApi.EXTRA_HOUR, 4).putExtra(AlarmClockApi.EXTRA_SKIP_UI, true),
        Intent(AlarmClockApi.ACTION_SET_TIMER).putExtra(AlarmClockApi.EXTRA_LENGTH, 60).putExtra(AlarmClockApi.EXTRA_SKIP_UI, true),
        Intent(AlarmClockApi.ACTION_DISMISS_TIMER),
    )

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
        // It repeats, so it stays after ringing.
        assertFalse(alarm.deleteAfterDismiss)
        assertTrue(ShadowToast.getTextOfLatestToast().startsWith("Alarm set: "))
        assertNull(startedActivity())
    }

    @Test
    fun `a one-time alarm set with skip ui deletes itself after use`() = runBlocking {
        alarmClock(
            Intent(AlarmClockApi.ACTION_SET_ALARM)
                .putExtra(AlarmClockApi.EXTRA_HOUR, 5)
                .putExtra(AlarmClockApi.EXTRA_MINUTES, 30)
                .putExtra(AlarmClockApi.EXTRA_SKIP_UI, true),
        )
        val alarm = alarms.getAlarms().single()
        assertEquals(RepeatRule.Once(), alarm.repeat)
        assertTrue(alarm.deleteAfterDismiss)
        assertNull(startedActivity())
    }

    @Test
    fun `set alarm without skip ui opens the new alarm's editor`() = runBlocking {
        alarmClock(Intent(AlarmClockApi.ACTION_SET_ALARM).putExtra(AlarmClockApi.EXTRA_HOUR, 7))
        val alarm = alarms.getAlarms().single()
        val started = startedActivity()!!
        assertEquals(MainIntents.MAIN_ACTIVITY_CLASS, started.component?.className)
        assertEquals(alarm.id, started.getLongExtra(MainIntents.EXTRA_OPEN_ALARM_ID, -1))
        // Shown to the user, it is an ordinary alarm.
        assertFalse(alarm.deleteAfterDismiss)
    }

    @Test
    fun `show alarms opens the alarm list`() {
        assertTrue(showScreens(Intent(AlarmClockApi.ACTION_SHOW_ALARMS)))
        val started = startedActivity()!!
        assertEquals(MainIntents.MAIN_ACTIVITY_CLASS, started.component?.className)
        assertEquals(MainIntents.ROUTE_ALARMS, started.getStringExtra(MainIntents.EXTRA_OPEN_ROUTE))
        assertEquals(AlarmsRoute, MainIntents.destinationOf(started))
    }

    @Test
    fun `the screen-showing entry point never changes alarms or timers`() = runBlocking {
        ringingAndUpcoming()
        // What any app may send it by name: it is exported without a permission.
        for (request in protectedRequests()) {
            assertTrue(request.action, showScreens(request.setComponent(ComponentName(app, ShowAlarmClockScreens::class.java))))
        }
        assertEquals(emptyList<String>(), graph.engine.calls)
        assertEquals("r3", graph.engine.activeRing.value?.ringId)
        assertEquals(listOf(5L), alarms.getAlarms().map { it.id })
        assertTrue(alarms.getAlarms().single().enabled)
        assertTrue(graph.timers.timersState.value.isEmpty())
        assertNull(startedActivity())
        assertNull(ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `requests reaching the alarm clock activity through another component name are ignored`() = runBlocking {
        ringingAndUpcoming()
        // The intent names the component the caller started, e.g. an alias without the permission.
        for (request in protectedRequests()) {
            alarmClock(request.setClassName(app.packageName, ShowAlarmClockScreens::class.java.name))
        }
        assertEquals(emptyList<String>(), graph.engine.calls)
        assertTrue(alarms.getAlarms().single().enabled)
        assertTrue(graph.timers.timersState.value.isEmpty())
        // Addressed to the activity itself (the caller holds SET_ALARM), the same request works.
        alarmClock(protectedRequests().first().setComponent(ComponentName(app, AlarmClockIntentActivity::class.java)))
        assertEquals("dismiss:r3", graph.engine.calls.first())
    }

    @Test
    fun `every entry point that changes alarms requires SET_ALARM`() {
        val pm = app.packageManager
        for (action in AlarmClockApi.PROTECTED_ACTIONS) {
            val found = pm.queryIntentActivities(Intent(action).setPackage(app.packageName), 0)
            assertEquals(action, listOf(AlarmClockIntentActivity::class.java.name), found.map { it.activityInfo.name })
            assertEquals(action, SET_ALARM, found.single().activityInfo.permission)
        }
        for (action in listOf(AlarmClockApi.ACTION_SHOW_ALARMS, AlarmClockApi.ACTION_SHOW_TIMERS)) {
            val found = pm.queryIntentActivities(Intent(action).setPackage(app.packageName), 0).single().activityInfo
            assertEquals(action, ShowAlarmClockScreens::class.java.name, found.name)
            // A real activity, not an alias of the protected one (an alias does not inherit its permission).
            assertNull(action, found.targetActivity)
            assertNull(action, found.permission)
        }
        val activities = pm.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES).activities.orEmpty()
        val reachingTheHandler = activities.filter { (it.targetActivity ?: it.name) == AlarmClockIntentActivity::class.java.name }
        assertEquals(listOf(AlarmClockIntentActivity::class.java.name), reachingTheHandler.map { it.name })
        assertEquals(SET_ALARM, pm.getActivityInfo(ComponentName(app, AutomationActivity::class.java), 0).permission)
        assertEquals(SET_ALARM, pm.getReceiverInfo(ComponentName(app, AutomationReceiver::class.java), 0).permission)
    }

    @Test
    fun `snooze alarm uses the snooze length asked for`() {
        val alarm = Alarm(id = 3, time = AlarmTime(6, 0))
        graph.engine.ring.value = ActiveRing(
            ringId = "r3", kind = RingKind.ALARM, sourceId = alarm.id, alarm = alarm,
            occurrenceAt = graph.clock.now, startedAt = graph.clock.now, state = RingState.RINGING,
        )
        alarmClock(Intent(AlarmClockApi.ACTION_SNOOZE_ALARM).putExtra(AlarmClockApi.EXTRA_ALARM_SNOOZE_DURATION, 12))
        assertEquals(listOf("snooze:r3:12"), graph.engine.calls)
        assertEquals(graph.clock.now + 12 * 60_000L, graph.engine.activeRing.value?.snoozedUntil)
    }

    @Test
    fun `snooze alarm without a length uses the alarm's own`() {
        val alarm = Alarm(id = 3, time = AlarmTime(6, 0))
        graph.engine.ring.value = ActiveRing(
            ringId = "r3", kind = RingKind.ALARM, sourceId = alarm.id, alarm = alarm,
            occurrenceAt = graph.clock.now, startedAt = graph.clock.now, state = RingState.RINGING,
        )
        alarmClock(Intent(AlarmClockApi.ACTION_SNOOZE_ALARM))
        assertEquals(listOf("snooze:r3"), graph.engine.calls)
    }

    @Test
    fun `show timers opens the timer screen`() {
        assertTrue(showScreens(Intent(AlarmClockApi.ACTION_SHOW_TIMERS)))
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
    fun `tile long-press opens the alarm list`() {
        val controller = Robolectric.buildActivity(TilePreferencesActivity::class.java).setup()
        val started = startedActivity()!!
        assertEquals(MainIntents.MAIN_ACTIVITY_CLASS, started.component?.className)
        assertEquals(AlarmsRoute, MainIntents.destinationOf(started))
        assertTrue(controller.get().isFinishing)
    }

    private companion object {
        const val SET_ALARM = "com.android.alarm.permission.SET_ALARM"
    }
}
