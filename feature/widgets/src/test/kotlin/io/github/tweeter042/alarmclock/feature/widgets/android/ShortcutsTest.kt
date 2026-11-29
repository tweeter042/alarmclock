package io.github.tweeter042.alarmclock.feature.widgets.android

import android.content.ComponentName
import android.content.Context
import android.content.res.XmlResourceParser
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationActivity
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationContract
import io.github.tweeter042.alarmclock.feature.widgets.shortcut.AppShortcuts
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestWidgetsApplication
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestWidgetsApplication::class)
class ShortcutsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private val groups = listOf(
        AlarmGroup(id = 3, name = "Weekend", enabled = false, sortOrder = 2),
        AlarmGroup(id = 1, name = "Work days", enabled = true, sortOrder = 1),
        AlarmGroup(id = 9, name = "  ", enabled = true, sortOrder = 0),
    )

    @Test
    fun `group shortcuts say what a tap does and run the automation action`() {
        val launcher = ComponentName(context, "io.github.tweeter042.alarmclock.launcher.Default")
        val shortcuts = AppShortcuts.groupShortcuts(context, groups, launcher)
        assertEquals(listOf("group_1", "group_3"), shortcuts.map { it.id })

        val work = shortcuts[0]
        assertEquals("Work days off", work.shortLabel.toString())
        assertEquals("Turn off “Work days” alarms", work.longLabel.toString())
        assertEquals(AutomationContract.ACTION_DISABLE_GROUP, work.intent.action)
        assertEquals(1L, work.intent.getLongExtra(AutomationContract.EXTRA_GROUP_ID, -1))
        assertEquals(AutomationActivity::class.java.name, work.intent.component?.className)
        assertEquals(launcher, work.activity)
        assertEquals(0, work.rank)

        val weekend = shortcuts[1]
        assertEquals("Weekend on", weekend.shortLabel.toString())
        assertEquals(AutomationContract.ACTION_ENABLE_GROUP, weekend.intent.action)
        assertEquals(1, weekend.rank)
    }

    @Test
    fun `no more than the limit`() {
        val many = (1L..10L).map { AlarmGroup(id = it, name = "G$it", sortOrder = it.toInt()) }
        assertEquals(AppShortcuts.MAX_GROUP_SHORTCUTS, AppShortcuts.groupShortcuts(context, many, null).size)
        assertEquals(2, AppShortcuts.groupShortcuts(context, many, null, max = 2).size)
    }

    @Test
    fun `refresh publishes, updates and drops deleted groups`() = runTest {
        val alarms = FakeAlarmRepository(groups = groups)
        val graph = FakeAppGraph(alarms = alarms)
        AppShortcuts.refresh(context, graph)
        assertEquals(setOf("group_1", "group_3"), ShortcutManagerCompat.getDynamicShortcuts(context).map { it.id }.toSet())

        alarms.setGroupEnabled(1, false)
        AppShortcuts.refresh(context, graph)
        val work = ShortcutManagerCompat.getDynamicShortcuts(context).first { it.id == "group_1" }
        assertEquals("Work days on", work.shortLabel.toString())

        alarms.deleteGroup(3)
        AppShortcuts.refresh(context, graph)
        assertEquals(listOf("group_1"), ShortcutManagerCompat.getDynamicShortcuts(context).map { it.id })
    }

    @Test
    fun `unchanged shortcuts are not published again`() {
        val a = AppShortcuts.groupShortcuts(context, groups, null)
        val b = AppShortcuts.groupShortcuts(context, groups, null)
        assertTrue(AppShortcuts.sameShortcuts(a, b))
        val renamed = AppShortcuts.groupShortcuts(context, groups.map { if (it.id == 1L) it.copy(name = "Office") else it }, null)
        assertFalse(AppShortcuts.sameShortcuts(a, renamed))
    }

    /** The static shortcuts the launcher aliases point at (res/xml/widget_shortcuts.xml). */
    @Test
    fun `static shortcuts open the right screens`() {
        val parser: XmlResourceParser = context.resources.getXml(R.xml.widget_shortcuts)
        data class Static(val id: String, val action: String?, val target: String?, val extras: MutableMap<String, String> = mutableMapOf())
        val found = mutableListOf<Static>()
        var current: Static? = null
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            fun attr(name: String) = parser.getAttributeValue("http://schemas.android.com/apk/res/android", name)
            when (parser.name) {
                "shortcut" -> current = Static(attr("shortcutId"), null, null).also { found += it }
                "intent" -> {
                    val index = found.indexOf(current)
                    current = current!!.copy(action = attr("action"), target = attr("targetClass"))
                    found[index] = current
                }
                "extra" -> current!!.extras[attr("name")] = attr("value")
            }
        }
        assertEquals(listOf("new_alarm", "nap_20", "timer", "stopwatch", "bedside"), found.map { it.id })
        val routes = found.filter { it.target == MainIntents.MAIN_ACTIVITY_CLASS }.associate { it.id to it.extras[MainIntents.EXTRA_OPEN_ROUTE] }
        assertEquals(
            mapOf(
                "new_alarm" to MainIntents.ROUTE_NEW_ALARM,
                "timer" to MainIntents.ROUTE_TIMER,
                "stopwatch" to MainIntents.ROUTE_STOPWATCH,
                "bedside" to MainIntents.ROUTE_BEDSIDE,
            ),
            routes,
        )
        val nap = found.single { it.id == "nap_20" }
        assertEquals(AutomationContract.ACTION_START_NAP, nap.action)
        assertEquals(AutomationActivity::class.java.name, nap.target)
        assertEquals("20", nap.extras[AutomationContract.EXTRA_MINUTES])
        assertEquals(AppShortcuts.STATIC_COUNT, found.size)
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "th", application = TestWidgetsApplication::class)
class ShortcutsThaiTest {
    @Test
    fun `group shortcut labels in Thai`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val shortcut = AppShortcuts.groupShortcuts(context, listOf(AlarmGroup(id = 1, name = "วันทำงาน", enabled = true)), null).single()
        assertEquals("ปิด วันทำงาน", shortcut.shortLabel.toString())
        assertEquals("ปิดการปลุกกลุ่ม “วันทำงาน”", shortcut.longLabel.toString())
    }
}
