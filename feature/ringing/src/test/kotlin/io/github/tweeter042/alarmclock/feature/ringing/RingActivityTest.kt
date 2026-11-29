package io.github.tweeter042.alarmclock.feature.ringing

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.AppGraphProvider
import io.github.tweeter042.alarmclock.core.model.alarm.ButtonAction
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.feature.ringing.platform.ObsoleteChannels
import io.github.tweeter042.alarmclock.feature.ringing.support.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.ringing.support.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.ringing.support.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples
import io.github.tweeter042.alarmclock.feature.ringing.support.TestAppGraph
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.TimeZone

/** The Application of these tests: provides the graph the activities read through appGraph(). */
class RingTestApplication : Application(), AppGraphProvider {
    override val appGraph: AppGraph get() = graph

    companion object {
        lateinit var graph: TestAppGraph
    }
}

/** The activity finished itself (Robolectric keeps a finished, resumed activity in RESUMED). */
internal fun ActivityScenario<*>.finished(): Boolean {
    if (state == Lifecycle.State.DESTROYED) return true
    var finishing = false
    onActivity { finishing = it.isFinishing }
    return finishing
}

/** Reduce motion: no infinite ambient animations, so Compose can go idle in tests. */
internal fun calmSettings() = FakeSettingsRepository(AppSettings(accessibility = AccessibilitySettings(reduceMotion = true)))

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = RingTestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
class RingActivityTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private lateinit var engine: FakeAlarmEngine

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
        engine = FakeAlarmEngine()
        RingTestApplication.graph = TestAppGraph(engine = engine, settings = calmSettings())
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun launch(ringId: String = "ring-1"): ActivityScenario<RingActivity> {
        val scenario = ActivityScenario.launch<RingActivity>(RingScreens.ringIntent(context, ringId))
        idle()
        return scenario
    }

    private fun idle() {
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private fun key(scenario: ActivityScenario<RingActivity>, code: Int): Pair<Boolean, Boolean> {
        var down = false
        var up = false
        scenario.onActivity {
            down = it.onKeyDown(code, KeyEvent(KeyEvent.ACTION_DOWN, code))
            up = it.onKeyUp(code, KeyEvent(KeyEvent.ACTION_UP, code))
        }
        idle()
        return down to up
    }

    @Test
    fun `the intent is explicit and carries the ring`() {
        val intent = RingScreens.ringIntent(context, "abc")
        assertEquals(RingActivity::class.java.name, intent.component?.className)
        assertEquals("abc", intent.getStringExtra(RingScreens.EXTRA_RING_ID))
        val sunrise = RingScreens.sunriseIntent(context, 7, 1234L)
        assertEquals(SunriseActivity::class.java.name, sunrise.component?.className)
        assertEquals(7L, sunrise.getLongExtra(RingScreens.EXTRA_ALARM_ID, 0))
        assertEquals(1234L, sunrise.getLongExtra(RingScreens.EXTRA_OCCURRENCE_AT, 0))
        // Different rings never share a PendingIntent identity.
        assertFalse(intent.filterEquals(RingScreens.ringIntent(context, "other")))
    }

    @Test
    fun `shows the ring, keeps the screen on and back does not escape`() {
        engine.ring = Samples.ring()
        val scenario = launch()
        compose.onNodeWithText("Dismiss").assertExists()
        compose.onNodeWithText("Wake up").assertExists()
        scenario.onActivity {
            assertTrue(it.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
            it.onBackPressedDispatcher.onBackPressed()
        }
        idle()
        assertFalse(scenario.finished())
    }

    @Test
    fun `a full-screen intent that arrives early waits for its ring`() {
        val scenario = launch()
        assertFalse("still waiting", scenario.finished())
        engine.ring = Samples.ring()
        idle()
        compose.onNodeWithText("Dismiss").assertExists()
    }

    @Test
    fun `volume keys snooze as configured and never change the volume while ringing`() {
        val alarm = Samples.alarm.copy(dismiss = Samples.alarm.dismiss.copy(volumeButtons = ButtonAction.SNOOZE))
        engine.ring = Samples.ring(alarm = alarm)
        val scenario = launch()
        assertEquals(true to true, key(scenario, KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(listOf("snooze:ring-1"), engine.calls)
        compose.onNodeWithText("Snoozed").assertExists()
    }

    @Test
    fun `a volume key with nothing configured is swallowed without acting`() {
        val alarm = Samples.alarm.copy(dismiss = Samples.alarm.dismiss.copy(volumeButtons = ButtonAction.NONE))
        engine.ring = Samples.ring(alarm = alarm)
        val scenario = launch()
        assertEquals(true to true, key(scenario, KeyEvent.KEYCODE_VOLUME_UP))
        assertTrue(engine.calls.isEmpty())
    }

    @Test
    fun `dismissing shows the morning screen, closing ends the screen`() {
        engine.ring = Samples.ring()
        val scenario = launch()
        compose.onNodeWithText("Dismiss").performClick()
        idle()
        assertEquals(listOf("dismiss:ring-1"), engine.calls)
        // The morning screen (its greeting follows the hour the test runs at).
        compose.onNodeWithText("Today's events").assertExists()
        scenario.onActivity {
            assertTrue("the screen may sleep again", it.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON == 0)
        }
        compose.onNodeWithText("Close").performClick()
        idle()
        assertTrue("finished", scenario.finished())
    }

    @Test
    fun `the screen closes when the ring ends elsewhere`() {
        engine.ring = Samples.ring()
        val scenario = launch()
        engine.ring = null
        idle()
        assertTrue("finished", scenario.finished())
    }

    @Test
    fun `back from a mission returns to the ring view`() {
        engine.ring = Samples.ring(alarm = Samples.withMissions(Samples.math), state = RingState.MISSION)
        val scenario = launch()
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        idle()
        assertEquals(listOf("abandonMission:ring-1"), engine.calls)
        compose.onNodeWithText("Start mission").assertExists()
    }

    @Test
    fun `leaving an anti-cheat alarm brings the screen back through the engine, again when the display turns on`() {
        engine.ring = Samples.ring(alarm = Samples.antiCheatAlarm, state = RingState.MISSION)
        val scenario = launch()
        scenario.moveToState(Lifecycle.State.CREATED)
        idle()
        assertTrue("the mission is left", "abandonMission:ring-1" in engine.calls)
        assertEquals(1, engine.calls.count { it == "reannounce:ring-1" })
        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue("the engine's own ring notification does it", shadowOf(manager).allNotifications.isEmpty())

        context.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
        idle()
        assertEquals(2, engine.calls.count { it == "reannounce:ring-1" })

        scenario.moveToState(Lifecycle.State.RESUMED)
        idle()
        context.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
        idle()
        assertEquals("back on screen: no more", 2, engine.calls.count { it == "reannounce:ring-1" })
    }

    @Test
    fun `the anti-cheat channel of earlier versions is removed`() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(ObsoleteChannels.RING_RETURN, "Back to the alarm", NotificationManager.IMPORTANCE_HIGH))
        engine.ring = Samples.ring()
        val scenario = launch()
        engine.ring = null
        idle()
        assertTrue("finished", scenario.finished())
        scenario.close()
        assertNull(manager.getNotificationChannel(ObsoleteChannels.RING_RETURN))
    }

    @Test
    fun `leaving a plain alarm only leaves`() {
        engine.ring = Samples.ring()
        val scenario = launch()
        scenario.moveToState(Lifecycle.State.CREATED)
        idle()
        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
        assertTrue(engine.calls.isEmpty())
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = RingTestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
class SunriseActivityTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private lateinit var engine: FakeAlarmEngine
    private val alarm = Samples.alarm.copy(sunrise = SunriseConfig(enabled = true, durationMinutes = 15, maxBrightnessPercent = 80))

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
        engine = FakeAlarmEngine()
        RingTestApplication.graph = TestAppGraph(engine = engine, settings = calmSettings(), alarms = FakeAlarmRepository(listOf(alarm)))
    }

    private val occurrence = System.currentTimeMillis() + 15 * Samples.MINUTE

    private fun launch(): ActivityScenario<SunriseActivity> {
        val scenario = ActivityScenario.launch<SunriseActivity>(RingScreens.sunriseIntent(context, alarm.id, occurrence))
        idle()
        return scenario
    }

    private fun idle() {
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    @Test
    fun `starts dim, keeps the screen on and closes when the alarm rings`() {
        val scenario = launch()
        scenario.onActivity {
            val attributes = it.window.attributes
            assertEquals(0.01f, attributes.screenBrightness, 0.005f)
            assertTrue(attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
        }
        compose.onNodeWithText("Stop sunrise").assertExists()
        engine.ring = Samples.ring(alarm = alarm)
        idle()
        assertTrue("finished", scenario.finished())
    }

    @Test
    fun `stop sunrise stops it in the engine and closes the screen`() {
        val scenario = launch()
        compose.onNodeWithText("Stop sunrise").performClick()
        idle()
        assertEquals(listOf("stopSunrise:${alarm.id}@$occurrence"), engine.calls)
        assertTrue("finished", scenario.finished())
    }
}
