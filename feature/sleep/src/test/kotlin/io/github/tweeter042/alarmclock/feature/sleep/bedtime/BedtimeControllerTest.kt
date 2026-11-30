package io.github.tweeter042.alarmclock.feature.sleep.bedtime

import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.entity.SleepSource
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.model.settings.ReliabilitySettings
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeBattery
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeDnd
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeEventLogRepository
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeNotifier
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeScheduler
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeSmartHome
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeStateStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class BedtimeControllerTest {
    private val zone = ZoneId.of("Asia/Bangkok")
    private fun at(d: Int, h: Int, m: Int): Long = ZonedDateTime.of(LocalDateTime.of(2026, 11, d, h, m), zone).toInstant().toEpochMilli()

    private val bedtime = BedtimeSettings(
        enabled = true,
        time = AlarmTime(22, 30),
        days = IsoDays.ALL,
        reminderMinutesBefore = 30,
        enableDnd = true,
        disableDndAtAlarm = true,
        batteryCheck = true,
        dimLights = true,
        dimDeviceIds = listOf("lamp-1", "lamp-2"),
    )
    private val tonight = at(29, 22, 30)
    private val alarm = NextAlarm(RingKind.ALARM, 7, at(30, 6, 30), "Work")

    private val settings = FakeSettingsRepository(AppSettings(bedtime = bedtime, reliability = ReliabilitySettings(lowBatteryPercent = 20)))
    private val events = FakeEventLogRepository()
    private val home = FakeSmartHome(configured = true)
    private val scheduler = FakeScheduler()
    private val notifier = FakeNotifier()
    private val dnd = FakeDnd()
    private val battery = FakeBattery()
    private val store = FakeStateStore()
    private var now = at(29, 20, 0)
    private var next: NextAlarm? = alarm

    private val controller = BedtimeController(
        settings = settings,
        events = events,
        smartHome = { home },
        nextAlarm = { next },
        scheduler = scheduler,
        notifier = notifier,
        dnd = dnd,
        battery = battery,
        state = store,
        clock = { now },
        zone = { zone },
    )

    @Test
    fun `reschedule registers the reminder and bedtime`() = runTest {
        controller.reschedule()
        assertEquals(at(29, 22, 0), scheduler.scheduled[BedtimeTriggerKind.REMINDER]!!.triggerAt)
        assertEquals(tonight, scheduler.scheduled[BedtimeTriggerKind.BEDTIME]!!.triggerAt)
    }

    @Test
    fun `turning bedtime off cancels everything and clears the reminder`() = runTest {
        controller.reschedule()
        controller.reschedule(bedtime.copy(enabled = false))
        assertTrue(scheduler.scheduled.isEmpty())
        assertTrue(BedtimeTriggerKind.REMINDER in scheduler.cancelled)
        assertTrue(BedtimeTriggerKind.BEDTIME in scheduler.cancelled)
        assertEquals(1, notifier.cancels)
    }

    @Test
    fun `reminder shows the alarm and time left, then the next reminder is registered`() = runTest {
        now = at(29, 22, 0)
        controller.onReminder(tonight)
        val content = notifier.reminders.single()
        assertEquals(30, content.minutesBefore)
        assertEquals(alarm.triggerAt, content.alarmAt)
        assertEquals(at(30, 22, 0), scheduler.scheduled[BedtimeTriggerKind.REMINDER]!!.triggerAt)
    }

    @Test
    fun `a stale reminder (bedtime changed since) is ignored`() = runTest {
        now = at(29, 22, 0)
        settings.state.value = settings.state.value.copy(bedtime = bedtime.copy(time = AlarmTime(23, 30)))
        controller.onReminder(tonight)
        assertTrue(notifier.reminders.isEmpty())
        assertEquals(at(29, 23, 0), scheduler.scheduled[BedtimeTriggerKind.REMINDER]!!.triggerAt)
    }

    @Test
    fun `bedtime turns on dnd, dims the lights, checks the battery and logs the night`() = runTest {
        now = tonight
        battery.status = BatteryStatus(14, charging = false)
        controller.onBedtime(tonight)

        assertEquals(listOf(InterruptionMode.PRIORITY), dnd.sets)
        assertEquals(InterruptionMode.PRIORITY, store.ownedDndMode)
        assertEquals(alarm.triggerAt + NightPlan.DND_SAFETY_MARGIN_MILLIS, scheduler.scheduled[BedtimeTriggerKind.DND_RESTORE]!!.triggerAt)
        // The lights dim slowly (SmartThings ramps them down); nothing jumps straight to 10 %.
        assertEquals(listOf(Triple(listOf("lamp-1", "lamp-2"), BedtimeController.DIM_LEVEL_PERCENT, BedtimeController.DIM_MINUTES)), home.dimCalls)
        assertTrue(home.levelCalls.isEmpty())
        assertEquals(listOf(14 to alarm.triggerAt), notifier.batteryWarnings)
        val log = events.logsState.value.single()
        assertEquals(tonight, log.bedtimeAt)
        assertEquals(alarm.triggerAt, log.wakeAt)
        assertEquals(SleepSource.APP, log.source)
        // No separate notification at bedtime when there was a reminder before.
        assertTrue(notifier.reminders.isEmpty())
        // Tomorrow is registered.
        assertEquals(at(30, 22, 30), scheduler.scheduled[BedtimeTriggerKind.BEDTIME]!!.triggerAt)
    }

    @Test
    fun `a repeated bedtime trigger runs the actions once`() = runTest {
        now = tonight
        controller.onBedtime(tonight)
        dnd.mode = InterruptionMode.ALL
        controller.onBedtime(tonight)
        assertEquals(1, dnd.sets.size)
        assertEquals(1, home.dimCalls.size)
        assertEquals(1, events.logsState.value.size)
    }

    @Test
    fun `bedtime with a 0-minute reminder notifies at bedtime`() = runTest {
        settings.state.value = settings.state.value.copy(bedtime = bedtime.copy(reminderMinutesBefore = 0))
        now = tonight
        controller.onBedtime(tonight)
        assertEquals(0, notifier.reminders.single().minutesBefore)
    }

    @Test
    fun `an active dnd mode is left alone and never undone`() = runTest {
        dnd.mode = InterruptionMode.ALARMS
        now = tonight
        controller.onBedtime(tonight)
        assertTrue(dnd.sets.isEmpty())
        assertNull(store.ownedDndMode)
        controller.onRingFinished(RingKind.ALARM, RingOutcome.DISMISSED)
        assertTrue(dnd.sets.isEmpty())
    }

    @Test
    fun `without access nothing is switched but everything else still runs`() = runTest {
        dnd.access = false
        battery.status = BatteryStatus(10, charging = false)
        now = tonight
        controller.onBedtime(tonight)
        assertTrue(dnd.sets.isEmpty())
        assertEquals(1, notifier.batteryWarnings.size)
        assertEquals(1, events.logsState.value.size)
    }

    @Test
    fun `failing lights never stop the other bedtime steps`() = runTest {
        home.failWith = IllegalStateException("offline")
        now = tonight
        controller.onBedtime(tonight)
        assertEquals(1, home.dimCalls.size)
        assertEquals(1, events.logsState.value.size)
        assertEquals(InterruptionMode.PRIORITY, store.ownedDndMode)
    }

    @Test
    fun `charging or a full battery gives no warning`() = runTest {
        battery.status = BatteryStatus(10, charging = true)
        now = tonight
        controller.onBedtime(tonight)
        assertTrue(notifier.batteryWarnings.isEmpty())
    }

    @Test
    fun `dismissing the morning alarm switches our dnd off`() = runTest {
        now = tonight
        controller.onBedtime(tonight)
        now = alarm.triggerAt + 60_000
        controller.onRingFinished(RingKind.ALARM, RingOutcome.DISMISSED)
        assertEquals(listOf(InterruptionMode.PRIORITY, InterruptionMode.ALL), dnd.sets)
        assertNull(store.ownedDndMode)
        assertFalse(BedtimeTriggerKind.DND_RESTORE in scheduler.scheduled)
    }

    @Test
    fun `a timer finishing does not end the night`() = runTest {
        now = tonight
        controller.onBedtime(tonight)
        controller.onRingFinished(RingKind.TIMER, RingOutcome.DISMISSED)
        assertEquals(InterruptionMode.PRIORITY, store.ownedDndMode)
        assertEquals(1, dnd.sets.size)
    }

    @Test
    fun `the safety net switches dnd off when no alarm did`() = runTest {
        now = tonight
        controller.onBedtime(tonight)
        now = alarm.triggerAt + NightPlan.DND_SAFETY_MARGIN_MILLIS
        controller.onDndRestoreDue()
        assertEquals(InterruptionMode.ALL, dnd.mode)
        assertNull(store.ownedDndMode)
    }

    @Test
    fun `a user who changed dnd keeps their choice`() = runTest {
        now = tonight
        controller.onBedtime(tonight)
        dnd.mode = InterruptionMode.NONE
        controller.onRingFinished(RingKind.ALARM, RingOutcome.DISMISSED)
        assertEquals(InterruptionMode.NONE, dnd.mode)
        assertNull(store.ownedDndMode)
    }

    @Test
    fun `without an alarm the night is logged with the sleep goal and dnd ends with it`() = runTest {
        next = null
        now = tonight
        controller.onBedtime(tonight)
        assertEquals(tonight + 8 * 3_600_000L, events.logsState.value.single().wakeAt)
        assertEquals(tonight + 8 * 3_600_000L, scheduler.scheduled[BedtimeTriggerKind.DND_RESTORE]!!.triggerAt)
        assertTrue(notifier.batteryWarnings.isEmpty())
    }
}
