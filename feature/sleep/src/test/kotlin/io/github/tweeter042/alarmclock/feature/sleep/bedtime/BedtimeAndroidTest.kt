package io.github.tweeter042.alarmclock.feature.sleep.bedtime

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.sleep.testing.TestSleepApplication
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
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
@Config(sdk = [35], application = TestSleepApplication::class)
class BedtimeAndroidTest {
    private val app: TestSleepApplication = ApplicationProvider.getApplicationContext()
    private val alarmManager = app.getSystemService(AlarmManager::class.java)
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val zone = ZoneId.of("Asia/Bangkok")

    @Before
    fun setUp() {
        shadowOf(notifications).setNotificationsEnabled(true)
    }

    @Test
    fun `scheduler registers an exact while-idle alarm per kind and replaces it`() {
        val scheduler = AndroidBedtimeAlarmScheduler(app)
        val now = System.currentTimeMillis()
        scheduler.schedule(BedtimeTrigger(BedtimeTriggerKind.REMINDER, now + 60_000, now + 120_000))
        scheduler.schedule(BedtimeTrigger(BedtimeTriggerKind.REMINDER, now + 90_000, now + 150_000))
        scheduler.schedule(BedtimeTrigger(BedtimeTriggerKind.BEDTIME, now + 150_000, now + 150_000))
        val scheduled = shadowOf(alarmManager).scheduledAlarms
        assertEquals(2, scheduled.size)
        val reminder = scheduled.single { it.triggerAtMs == now + 90_000 }
        assertEquals(AlarmManager.RTC_WAKEUP, reminder.type)
        assertTrue(reminder.isAllowWhileIdle)

        scheduler.cancel(BedtimeTriggerKind.REMINDER)
        assertEquals(listOf(now + 150_000), shadowOf(alarmManager).scheduledAlarms.map { it.triggerAtMs })
    }

    @Test
    fun `trigger intents round-trip their kind and bedtime`() {
        val intent = AndroidBedtimeAlarmScheduler.intent(app, BedtimeTriggerKind.DND_RESTORE, 1234L)
        assertEquals(BedtimeTriggerKind.DND_RESTORE, AndroidBedtimeAlarmScheduler.kindOf(intent.action))
        assertEquals(1234L, intent.getLongExtra(AndroidBedtimeAlarmScheduler.EXTRA_BEDTIME_AT, 0))
        assertNull(AndroidBedtimeAlarmScheduler.kindOf("something.else"))
    }

    @Test
    fun `reminder notification shows the plan and offers sounds and the bedside clock`() {
        SleepChannels.ensure(app)
        val formatters = UiFormatters.from(app, RegionSettings(timeFormat = TimeFormatPref.H24))
        val bedtime = 1_795_966_200_000L // Sunday 29 Nov 2026, 22:30 in Bangkok
        val notification = BedtimeNotificationFactory(app, formatters, zone).reminder(
            ReminderContent(bedtimeAt = bedtime, minutesBefore = 30, alarmAt = bedtime + 8 * 3_600_000L, goalMinutes = 480),
        )
        assertEquals("Bedtime in 30 minutes", notification.extras.getString(NotificationCompat.EXTRA_TITLE))
        assertEquals("Be in bed by 22:30 for 8 h of sleep before your 06:30 alarm.", notification.extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString())
        assertEquals(listOf("Sleep sounds", "Bedside clock"), notification.actions.map { it.title.toString() })
        assertEquals(SleepChannels.BEDTIME, notification.channelId)
        assertNotNull(notification.contentIntent)
    }

    @Test
    fun `battery notification names the alarm`() {
        val formatters = UiFormatters.from(app, RegionSettings(timeFormat = TimeFormatPref.H24))
        val alarm = 1_795_966_200_000L + 8 * 3_600_000L
        val notification = BedtimeNotificationFactory(app, formatters, zone).lowBattery(12, alarm)
        assertEquals("Charge your phone", notification.extras.getString(NotificationCompat.EXTRA_TITLE))
        assertEquals("Battery is at 12%. Plug in now so your 06:30 alarm can ring.", notification.extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString())
        assertEquals(SleepChannels.BATTERY, notification.channelId)
    }

    @Test
    fun `channels are created with the module prefix`() {
        SleepChannels.ensure(app)
        val ids = notifications.notificationChannels.map { it.id }.toSet()
        assertTrue(ids.containsAll(setOf("sleep_bedtime", "sleep_battery", "sleep_sounds")))
        assertEquals(NotificationManager.IMPORTANCE_LOW, notifications.getNotificationChannel(SleepChannels.SOUNDS).importance)
    }

    @Test
    fun `the reminder receiver posts the notification and registers the next night`() {
        val now = System.currentTimeMillis()
        // A bedtime 30 minutes from now, every day.
        val bedtimeAt = now + 30 * 60_000L
        val local = java.time.Instant.ofEpochMilli(bedtimeAt).atZone(ZoneId.systemDefault()).toLocalTime()
        val settings = AppSettings(bedtime = BedtimeSettings(enabled = true, time = AlarmTime(local.hour, local.minute), days = IsoDays.ALL, reminderMinutesBefore = 30))
        app.graph = FakeAppGraph(settings = FakeSettingsRepository(settings), engine = FakeAlarmEngine(NextAlarm(RingKind.ALARM, 1, bedtimeAt + 8 * 3_600_000L, "")))
        val exactBedtime = java.time.ZonedDateTime.of(java.time.LocalDate.ofInstant(java.time.Instant.ofEpochMilli(bedtimeAt), ZoneId.systemDefault()), java.time.LocalTime.of(local.hour, local.minute), ZoneId.systemDefault()).toInstant().toEpochMilli()

        BedtimeReceiver().onReceive(app, AndroidBedtimeAlarmScheduler.intent(app, BedtimeTriggerKind.REMINDER, exactBedtime))
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        waitFor { shadowOf(notifications).allNotifications.isNotEmpty() }

        val posted = shadowOf(notifications).allNotifications.single()
        assertEquals(SleepChannels.BEDTIME, posted.channelId)
        assertTrue(shadowOf(alarmManager).scheduledAlarms.isNotEmpty())
    }

    @Test
    fun `boot receiver re-registers bedtime`() {
        val settings = AppSettings(bedtime = BedtimeSettings(enabled = true, time = AlarmTime(22, 30), days = IsoDays.ALL, reminderMinutesBefore = 30))
        app.graph = FakeAppGraph(settings = FakeSettingsRepository(settings))
        SleepBootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        waitFor { shadowOf(alarmManager).scheduledAlarms.size == 2 }
        assertEquals(2, shadowOf(alarmManager).scheduledAlarms.size)
        // Unrelated broadcasts are ignored.
        SleepBootReceiver().onReceive(app, Intent("io.github.tweeter042.alarmclock.UNRELATED"))
    }

    @Test
    fun `sleep services keep the triggers in line with the settings and their hooks never throw`() {
        val settings = FakeSettingsRepository(
            AppSettings(bedtime = BedtimeSettings(enabled = true, time = AlarmTime(22, 30), days = IsoDays.ALL, reminderMinutesBefore = 30)),
        )
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined)
        val services = io.github.tweeter042.alarmclock.feature.sleep.SleepServices(
            app,
            io.github.tweeter042.alarmclock.feature.sleep.SleepDependencies(settings, FakeAppGraph().events, smartHome = { null }, engine = { null }),
            scope,
        )
        services.start()
        services.start() // idempotent
        waitFor { shadowOf(alarmManager).scheduledAlarms.size == 2 }
        assertEquals(2, shadowOf(alarmManager).scheduledAlarms.size)

        settings.state.value = settings.state.value.copy(bedtime = settings.state.value.bedtime.copy(reminderMinutesBefore = 0))
        waitFor { shadowOf(alarmManager).scheduledAlarms.size == 1 }
        assertEquals(1, shadowOf(alarmManager).scheduledAlarms.size)

        settings.state.value = settings.state.value.copy(bedtime = settings.state.value.bedtime.copy(enabled = false))
        waitFor { shadowOf(alarmManager).scheduledAlarms.isEmpty() }
        assertTrue(shadowOf(alarmManager).scheduledAlarms.isEmpty())

        val ring = io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing("r", RingKind.ALARM, 1, io.github.tweeter042.alarmclock.core.model.alarm.Alarm(), 0L, 0L)
        kotlinx.coroutines.runBlocking { services.hooks.onRingFinished(ring, io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome.DISMISSED) }
        scope.cancel()
    }

    private fun waitFor(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition() && System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
    }
}
