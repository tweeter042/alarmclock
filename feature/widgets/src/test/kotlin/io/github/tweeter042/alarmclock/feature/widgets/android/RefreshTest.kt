package io.github.tweeter042.alarmclock.feature.widgets.android

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.UserManager
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.widgets.WidgetsApi
import io.github.tweeter042.alarmclock.feature.widgets.glance.NextAlarmWidgetReceiver
import io.github.tweeter042.alarmclock.feature.widgets.model.WidgetTicks
import io.github.tweeter042.alarmclock.feature.widgets.refresh.WidgetPreviews
import io.github.tweeter042.alarmclock.feature.widgets.refresh.WidgetTicker
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestWidgetsApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestWidgetsApplication::class)
class RefreshTest {
    private val app: TestWidgetsApplication = ApplicationProvider.getApplicationContext()
    private val graph = FakeAppGraph(alarms = FakeAlarmRepository(groups = listOf(AlarmGroup(id = 1, name = "Work days"))))
    private val alarmManager get() = app.getSystemService(AlarmManager::class.java)

    @Before
    fun graph() {
        app.graph = graph
    }

    @Test
    fun `refresh all publishes the group shortcuts and never throws`() = runBlocking {
        WidgetsApi.refreshAll(app)
        assertEquals(listOf("group_1"), ShortcutManagerCompat.getDynamicShortcuts(app).map { it.id })
    }

    @Test
    fun `nothing happens before the first unlock`() = runBlocking {
        shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(false)
        WidgetsApi.refreshAll(app)
        assertTrue(ShortcutManagerCompat.getDynamicShortcuts(app).isEmpty())
    }

    @Test
    fun `no widget, no tick`() = runBlocking {
        WidgetTicker.schedule(app, graph)
        assertNull(shadowOf(alarmManager).nextScheduledAlarm)
    }

    @Test
    fun `a next-alarm widget ticks when its countdown changes, without waking the phone`() = runBlocking {
        val widgets = AppWidgetManager.getInstance(app)
        shadowOf(widgets).setAllowedToBindAppWidgets(true)
        assertTrue(widgets.bindAppWidgetIdIfAllowed(7, ComponentName(app, NextAlarmWidgetReceiver::class.java)))
        val now = System.currentTimeMillis()
        val trigger = now + 3 * 60 * 60_000L + 90_000L
        graph.engine.next.value = NextAlarm(RingKind.ALARM, 1, trigger, "")
        WidgetTicker.schedule(app, graph)
        val alarm = shadowOf(alarmManager).nextScheduledAlarm
        assertNotNull(alarm)
        assertEquals(AlarmManager.RTC, alarm!!.type)
        val expected = WidgetTicks.nextCountdownChange(trigger, now)!! + WidgetTicks.MARGIN_MILLIS
        assertTrue("tick ${alarm.triggerAtTime} vs $expected", kotlin.math.abs(alarm.triggerAtTime - expected) < 60_000L)
        assertTrue(alarm.triggerAtTime <= WidgetTicks.nextMidnight(now, ZoneId.systemDefault()) + WidgetTicks.MARGIN_MILLIS)
    }

    @Test
    fun `preview fingerprint follows what the previews show`() {
        val context: Context = app
        val minimal = WidgetPreviews.fingerprint(context, AppSettings(), versionCode = 1)
        assertEquals(minimal, WidgetPreviews.fingerprint(context, AppSettings(), versionCode = 1))
        assertNotEquals(minimal, WidgetPreviews.fingerprint(context, AppSettings(appearance = AppearanceSettings(themeId = ThemeId.BRUTAL)), versionCode = 1))
        assertNotEquals(minimal, WidgetPreviews.fingerprint(context, AppSettings(), versionCode = 2))
    }
}
