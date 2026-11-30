package io.github.tweeter042.alarmclock.feature.widgets.android

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationError
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationResult
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationTexts
import io.github.tweeter042.alarmclock.feature.widgets.intent.AlarmClockMessage
import io.github.tweeter042.alarmclock.feature.widgets.intent.AlarmClockTexts
import io.github.tweeter042.alarmclock.feature.widgets.intent.InvalidReason
import io.github.tweeter042.alarmclock.feature.widgets.model.NextAlarmDisplay
import io.github.tweeter042.alarmclock.feature.widgets.model.SkipAction
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestClock
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestWidgetsApplication
import io.github.tweeter042.alarmclock.feature.widgets.tile.TileTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

private val clock = TestClock() // Sunday 29 November 2026, 22:30 Bangkok
private val tomorrow7 = clock.at(LocalDate.of(2026, 11, 30), 7, 0)

private fun upcoming(snoozed: Boolean = false) = NextAlarmDisplay.Upcoming(
    kind = RingKind.ALARM, sourceId = 1, triggerAt = tomorrow7, time = AlarmTime(7, 0), label = "Work",
    skip = SkipAction.SKIP, snoozed = snoozed, skippedEarlier = null, remainingMillis = tomorrow7 - clock.now,
)

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestWidgetsApplication::class)
class TextsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val f = UiFormatters.from(context, RegionSettings(timeFormat = TimeFormatPref.H12))

    @Test
    fun `next alarm tile`() {
        val tile = TileTexts.nextAlarm(context, f, upcoming(), clock.now, clock.zone)
        assertTrue(tile.active)
        assertEquals("Next alarm", tile.label)
        assertEquals("Tomorrow 7:00 AM", tile.subtitle)
        assertEquals("Next alarm, Tomorrow at 7:00 AM, Work", tile.description)
        val none = TileTexts.nextAlarm(context, f, NextAlarmDisplay.None, clock.now, clock.zone)
        assertFalse(none.active)
        assertEquals("No alarms on", none.subtitle)
        assertEquals("Snoozed", TileTexts.nextAlarm(context, f, upcoming(snoozed = true), clock.now, clock.zone).label)
    }

    @Test
    fun `nap tile`() {
        val idle = TileTexts.nap(context, f, pendingAt = null, zone = clock.zone)
        assertFalse(idle.active)
        assertEquals("Nap 20 min", idle.label)
        assertEquals("Tap to start", idle.subtitle)
        val set = TileTexts.nap(context, f, pendingAt = clock.now + 20 * 60_000L, zone = clock.zone)
        assertTrue(set.active)
        assertEquals("Rings at 10:50 PM", set.subtitle)
    }

    @Test
    fun `alarm clock replies`() {
        val texts = AlarmClockTexts(context, f, clock.zone, clock.now)
        assertEquals("Alarm set: Tomorrow at 7:00 AM", texts.text(AlarmClockMessage.AlarmSet(1, AlarmTime(7, 0), tomorrow7, reused = false)))
        assertEquals("Timer started: 5 min", texts.text(AlarmClockMessage.TimerStarted(1, 300_000L, "")))
        assertEquals("Tea timer started: 3 min", texts.text(AlarmClockMessage.TimerStarted(1, 180_000L, "Tea")))
        assertEquals("7:00 AM alarm dismissed", texts.text(AlarmClockMessage.AlarmsDismissed(1, AlarmTime(7, 0))))
        assertEquals("3 alarms dismissed", texts.text(AlarmClockMessage.AlarmsDismissed(3, null)))
        assertEquals("Finish the wake-up mission to turn off this alarm", texts.text(AlarmClockMessage.MissionRequired))
        assertEquals("Snoozed until 10:40 PM", texts.text(AlarmClockMessage.Snoozed(clock.now + 600_000L)))
        assertEquals("That time isn't valid", texts.text(AlarmClockMessage.Invalid(InvalidReason.INVALID_TIME)))
        assertEquals("2 timers stopped", texts.text(AlarmClockMessage.TimersDismissed(2)))
        assertEquals(null, texts.text(null))
    }

    @Test
    fun `automation results`() {
        val texts = AutomationTexts(context, f, clock.zone, clock.now)
        assertEquals("“Work days” alarms turned off", texts.text(AutomationResult.GroupChanged("Work days", false, 1, true)))
        assertEquals("4 alarms turned off", texts.text(AutomationResult.AllAlarmsChanged(false, 4)))
        assertEquals("1 alarm turned on", texts.text(AutomationResult.AllAlarmsChanged(true, 1)))
        assertEquals("All alarms are already off", texts.text(AutomationResult.AllAlarmsChanged(false, 0)))
        assertEquals("Nap set: rings at 10:50 PM", texts.text(AutomationResult.NapStarted(20, clock.now + 20 * 60_000L)))
        assertEquals("Alarm skipped: Tomorrow at 7:00 AM", texts.text(AutomationResult.Skipped(1, AlarmTime(7, 0), tomorrow7, turnedOff = false)))
        assertEquals("No alarm group has that name", texts.text(AutomationResult.Failed(AutomationError.GROUP_NOT_FOUND)))
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "th", application = TestWidgetsApplication::class)
class ThaiTextsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val f = UiFormatters.from(context, RegionSettings(timeFormat = TimeFormatPref.H24))

    @Test
    fun `tiles and replies in Thai`() {
        assertEquals("ปลุกครั้งถัดไป", TileTexts.nextAlarm(context, f, upcoming(), clock.now, clock.zone).label)
        assertEquals("พรุ่งนี้ 07:00", TileTexts.nextAlarm(context, f, upcoming(), clock.now, clock.zone).subtitle)
        assertEquals("งีบ 20 นาที", TileTexts.nap(context, f, null, clock.zone).label)
        assertEquals("ตั้งปลุกแล้ว: พรุ่งนี้ เวลา 07:00", AlarmClockTexts(context, f, clock.zone, clock.now).text(AlarmClockMessage.AlarmSet(1, AlarmTime(7, 0), tomorrow7, false)))
        assertEquals("ปิดการปลุก 4 รายการแล้ว", AutomationTexts(context, f, clock.zone, clock.now).text(AutomationResult.AllAlarmsChanged(false, 4)))
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "th", application = TestWidgetsApplication::class)
class ThaiNumeralsTextsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val f = UiFormatters.from(context, RegionSettings(timeFormat = TimeFormatPref.H24, numerals = NumeralStyle.THAI))

    @Test
    fun `counts use the numerals of the times`() {
        val automation = AutomationTexts(context, f, clock.zone, clock.now)
        assertEquals("ปิดการปลุก ๔ รายการแล้ว", automation.text(AutomationResult.AllAlarmsChanged(false, 4)))
        assertEquals("เปิดการปลุก ๑๒ รายการแล้ว", automation.text(AutomationResult.AllAlarmsChanged(true, 12)))
        assertEquals("ตั้งงีบแล้ว จะปลุกเวลา ๒๒:๕๐", automation.text(AutomationResult.NapStarted(20, clock.now + 20 * 60_000L)))
        val replies = AlarmClockTexts(context, f, clock.zone, clock.now)
        assertEquals("ปิดการปลุก ๓ รายการแล้ว", replies.text(AlarmClockMessage.AlarmsDismissed(3, null)))
        assertEquals("หยุดตัวจับเวลา ๒ รายการแล้ว", replies.text(AlarmClockMessage.TimersDismissed(2)))
        assertEquals("ตั้งปลุกแล้ว: พรุ่งนี้ เวลา ๐๗:๐๐", replies.text(AlarmClockMessage.AlarmSet(1, AlarmTime(7, 0), tomorrow7, false)))
    }
}
