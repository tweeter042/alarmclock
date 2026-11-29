package io.github.tweeter042.alarmclock.feature.alarms.details

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AwakeCheckConfig
import io.github.tweeter042.alarmclock.core.model.alarm.BriefingConfig
import io.github.tweeter042.alarmclock.core.model.alarm.BriefingTiming
import io.github.tweeter042.alarmclock.core.model.alarm.BuiltInTones
import io.github.tweeter042.alarmclock.core.model.alarm.DismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.AfterDismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.SmartHomeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationConfig
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherAdjustConfig
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmListLogic
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmRules
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmSnooze
import io.github.tweeter042.alarmclock.feature.alarms.testing.SampleData
import io.github.tweeter042.alarmclock.feature.alarms.testing.TestTime
import io.github.tweeter042.alarmclock.feature.alarms.testing.formattersFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * The hover card's text (Alarm + next ring + settings → lines) with the real English and Thai
 * resources. "Now" is Saturday 28 November 2026, 23:36 in Bangkok.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AlarmDetailsFormatterTest {

    private val zone = TestTime.ZONE
    private val now = TestTime.NOW_MILLIS
    private val en = AlarmDetailsFormatter(formattersFor("en"))
    private val list = AlarmListContext(SampleData.alarms, SampleData.groups)
    private val settings = AppSettings()

    private fun at(day: Int, hour: Int, minute: Int = 0, month: Int = 11): Long =
        ZonedDateTime.of(2026, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private fun nextRing(alarm: Alarm, from: Long = now): Long? =
        AlarmListLogic.nextRing(alarm, SampleData.groups, emptySet(), java.time.Instant.ofEpochMilli(from).atZone(zone))

    private fun AlarmDetailsFormatter.of(alarm: Alarm, settings: AppSettings = this@AlarmDetailsFormatterTest.settings, list: AlarmListContext = this@AlarmDetailsFormatterTest.list, from: Long = now) =
        alarm(alarm, nextRing(alarm, from), settings, from, zone, list)

    private fun AlarmDetails.texts() = lines.map { it.text }

    @Test
    fun `a repeating alarm - skip, next ring, repeat, sound, vibration, snooze, missions and the extras that are on`() {
        val details = en.of(SampleData.wakeUp)
        assertEquals("06:30", details.title)
        assertEquals("Wake up", details.subtitle)
        assertEquals(
            listOf(
                "Tuesday at 06:30 · in 2 days 6 h",
                "Skips next: Monday at 06:30",
                "Weekdays · skips public holidays",
                "Sunrise chime · 80% · fades in over 30 s",
                "Vibration: Basic",
                "Snooze 5 min, up to 3 times · Shorter each time",
                "Math · Medium · 3 problems",
                "Shake · Medium · 30 shakes",
                "Sunrise starts 20 min before · screen",
                "Morning briefing after you dismiss",
            ),
            details.texts(),
        )
        assertEquals(
            listOf(
                DetailKind.NEXT_RING, DetailKind.SKIPPED, DetailKind.REPEAT, DetailKind.SOUND, DetailKind.VIBRATION,
                DetailKind.SNOOZE, DetailKind.MISSION, DetailKind.MISSION, DetailKind.SUNRISE, DetailKind.BRIEFING,
            ),
            details.lines.map { it.kind },
        )
        assertEquals(listOf(true), details.lines.filter { it.emphasized }.map { it.kind == DetailKind.NEXT_RING })
        assertEquals(listOf(MissionType.MATH, MissionType.SHAKE), details.lines.mapNotNull { it.mission })
    }

    @Test
    fun `in Thai with Thai numerals`() {
        val th = AlarmDetailsFormatter(formattersFor("th", numerals = NumeralStyle.THAI))
        val details = th.of(SampleData.wakeUp)
        assertEquals("๐๖:๓๐", details.title)
        assertEquals(
            listOf(
                "วันอังคาร เวลา ๐๖:๓๐ · อีก ๒ วัน ๖ ชม.",
                "ข้ามครั้งถัดไป: วันจันทร์ เวลา ๐๖:๓๐",
                "วันทำงาน · ข้ามวันหยุดนักขัตฤกษ์",
                "ระฆังรุ่งอรุณ · ๘๐% · ค่อย ๆ ดังขึ้นใน ๓๐ วินาที",
                "การสั่น: พื้นฐาน",
                "เลื่อนปลุกครั้งละ ๕ นาที สูงสุด ๓ ครั้ง · สั้นลงทุกครั้ง",
                "โจทย์เลข · ปานกลาง · ๓ ข้อ",
                "เขย่า · ปานกลาง · ๓๐ ครั้ง",
                "แสงรุ่งอรุณเริ่มก่อนปลุก ๒๐ นาที · หน้าจอ",
                "สรุปยามเช้าหลังปิดปลุก",
            ),
            details.texts(),
        )
    }

    @Test
    fun `12-hour clock`() {
        val details = AlarmDetailsFormatter(formattersFor("en", use24h = false)).of(SampleData.wakeUp)
        assertEquals("6:30 AM", details.title)
        assertEquals("Tuesday at 6:30 AM · in 2 days 6 h", details.lines[0].text)
    }

    @Test
    fun `an alarm that is off says so instead of a next ring`() {
        val details = en.of(SampleData.gym)
        assertEquals(DetailKind.NOT_RINGING, details.lines.first().kind)
        assertEquals("Off, it won't ring", details.lines.first().text)
        assertEquals("Tue, Thu", details.lines[1].text)
        assertTrue(details.lines.none { it.kind == DetailKind.NEXT_RING || it.kind == DetailKind.SKIPPED })
    }

    @Test
    fun `an alarm whose group is off, a shift rotation and the watch`() {
        val details = en.of(SampleData.nightShift)
        assertEquals(
            listOf(
                "Group Hospital shifts is off",
                "4 on / 2 off from 26 Nov",
                "Sunrise chime · 80% · fades in over 30 s",
                "Vibration: Basic",
                "Snooze 5 min, up to 3 times",
                "Watch only",
            ),
            details.texts(),
        )
    }

    @Test
    fun `one-time alarms name their date, and one that deletes itself says so first`() {
        assertEquals("Once", en.of(SampleData.nap).lines[1].text)
        assertEquals("Tomorrow at 07:15 · in 7 h 39 min", en.of(SampleData.nap).lines[0].text)
        assertEquals("Smart wake up to 30 min early · Galaxy Watch", en.of(SampleData.nap).lines.last().text)

        val onDate = Alarm(id = 20, time = AlarmTime(9, 0), repeat = RepeatRule.Once(LocalDate.of(2026, 12, 2)))
        assertEquals("Once, on Wed, 2 Dec", en.of(onDate).lines[1].text)
        assertEquals("Once, on Sat, 12 Dec", en.of(SampleData.flight).lines[1].text)
        assertEquals("Sat, 12 Dec at 04:20 · in 13 days 4 h", en.of(SampleData.flight).lines[0].text)

        val pasta = en.of(SampleData.pasta)
        assertEquals("Pasta", pasta.subtitle)
        assertEquals(DetailKind.DELETES_ITSELF, pasta.lines[5].kind)
        assertEquals("Deletes itself after it rings", pasta.lines[5].text)

        val passed = Alarm(id = 21, time = AlarmTime(9, 0), repeat = RepeatRule.Once(LocalDate.of(2026, 11, 20)))
        assertEquals("No ring coming up", en.of(passed).lines[0].text)
    }

    @Test
    fun `sound sources, vibration and snooze`() {
        val alarm = Alarm(
            id = 30,
            time = AlarmTime(5, 0),
            sound = SoundConfig(source = SoundSource.SystemRingtone("content://ringtone/1", "Morning Flower"), volumePercent = 55, fadeInSeconds = 0),
            vibration = VibrationConfig(enabled = true, pattern = VibrationPattern.HEARTBEAT),
            snooze = SnoozeConfig(durationMinutes = 10, maxCount = 0, mode = SnoozeMode.MISSION_TO_SNOOZE),
        )
        val lines = en.of(alarm).texts()
        assertEquals("Morning Flower · 55%", lines[2])
        assertEquals("Vibration: Heartbeat", lines[3])
        assertEquals("Snooze 10 min, as often as you like · Mission to snooze", lines[4])

        val quiet = alarm.copy(
            sound = SoundConfig(source = SoundSource.BuiltIn(BuiltInTones.DEFAULT_ID), vibrateOnly = true),
            vibration = VibrationConfig(enabled = false),
            snooze = SnoozeConfig(enabled = false),
        )
        assertEquals(listOf("Vibrate only", "No vibration", "No snoozing"), en.of(quiet).texts().subList(2, 5))
    }

    @Test
    fun `long lists end with +N more`() {
        val alarm = Alarm(
            id = 40,
            time = AlarmTime(6, 0),
            repeat = RepeatRule.Weekly(IsoDays.ALL),
            missions = listOf(
                MissionConfig(MissionType.HANDWRITING, MissionDifficulty.HARD, count = 2, stylusOnly = true),
                MissionConfig(MissionType.STEPS, count = 50),
                MissionConfig(MissionType.BARCODE),
                MissionConfig(MissionType.MEMORY, MissionDifficulty.EXPERT),
                MissionConfig(MissionType.TYPING, MissionDifficulty.EASY, count = 1),
            ),
            // Saved with the phone source, which is no longer offered: it uses the watch.
            smartWake = SmartWakeConfig(enabled = true, windowMinutes = 20, source = SmartWakeSource.PHONE),
            sunrise = SunriseConfig(enabled = true, durationMinutes = 30, useScreen = true, useLights = true),
            watch = WatchConfig(WatchRingMode.WATCH_ONLY, watchSound = true),
            weatherAdjust = WeatherAdjustConfig(enabled = true, conditions = AlarmRules.WEATHER_CHOICES.toSet(), minutesEarlier = 20),
            awakeCheck = AwakeCheckConfig(enabled = true, delayMinutes = 5),
            briefing = BriefingConfig(enabled = true, timing = BriefingTiming.DURING_RING),
            smartHome = SmartHomeConfig(onRingSceneId = "s1", onRingSceneName = "Good morning", onDismissSceneId = "s2"),
            afterDismiss = AfterDismissConfig(openApp = OpenAppTarget("com.spotify.music", "Spotify"), showMorningRoutine = true),
            dismiss = DismissConfig(antiCheat = true),
        )
        val lines = en.of(alarm).lines
        val missions = lines.filter { it.kind == DetailKind.MISSION || it.kind == DetailKind.MORE }.take(3).map { it.text }
        assertEquals(listOf("Handwriting · Hard · 2 words · S Pen only", "Steps · 50 steps", "+3 more missions"), missions)
        val extras = lines.dropWhile { it.kind != DetailKind.SMART_WAKE }.map { it.text }
        assertEquals(
            listOf(
                "Smart wake up to 20 min early · Galaxy Watch",
                "Sunrise starts 30 min before · screen and SmartThings lights",
                "Watch only · Sound on the watch",
                "+8 more",
            ),
            extras,
        )
        // Every extra on its own, uncut, in order:
        val all = AlarmDetailsFormatter(formattersFor("en")).of(alarm.copy(missions = emptyList()))
        assertEquals(DetailKind.MORE, all.lines.last().kind)
        assertEquals(AlarmDetailsFormatter.MAX_EXTRAS, all.lines.dropWhile { it.kind != DetailKind.SMART_WAKE }.size)
    }

    @Test
    fun `every extra has its own words`() {
        fun extra(alarm: Alarm) = en.of(alarm.copy(id = 50, time = AlarmTime(6, 0))).lines.last().text
        val base = Alarm()
        assertEquals("Rings up to 20 min earlier · Clear, Partly cloudy +7 more", extra(base.copy(weatherAdjust = WeatherAdjustConfig(enabled = true, conditions = AlarmRules.WEATHER_CHOICES.toSet(), minutesEarlier = 20))))
        assertEquals("Rings up to 15 min earlier · Rain, Heavy rain, Thunderstorm", extra(base.copy(weatherAdjust = WeatherAdjustConfig(enabled = true))))
        assertEquals("Are you awake? check 5 min after you dismiss", extra(base.copy(awakeCheck = AwakeCheckConfig(enabled = true))))
        assertEquals("Morning briefing while it rings", extra(base.copy(briefing = BriefingConfig(enabled = true, timing = BriefingTiming.DURING_RING))))
        assertEquals("SmartThings: Good morning when it rings", extra(base.copy(smartHome = SmartHomeConfig(onRingSceneId = "a", onRingSceneName = "Good morning"))))
        assertEquals("SmartThings: a scene when you dismiss", extra(base.copy(smartHome = SmartHomeConfig(onDismissSceneId = "b"))))
        assertEquals("Opens Spotify after you dismiss", extra(base.copy(afterDismiss = AfterDismissConfig(openApp = OpenAppTarget("p", "Spotify")))))
        assertEquals("Morning routine after you dismiss", extra(base.copy(afterDismiss = AfterDismissConfig(showMorningRoutine = true))))
        assertEquals("Anti-cheat mode", extra(base.copy(dismiss = DismissConfig(antiCheat = true))))
        assertEquals("Phone only", extra(base.copy(watch = WatchConfig(WatchRingMode.PHONE_ONLY))))
        assertEquals("Phone and watch · Sound on the watch", extra(base.copy(watch = WatchConfig(watchSound = true))))
        assertEquals("Sunrise starts 15 min before · SmartThings lights", extra(base.copy(sunrise = SunriseConfig(enabled = true, useScreen = false, useLights = true))))
        // Nothing is on: the card ends with the snooze rule.
        assertEquals("Snooze 5 min, up to 3 times", extra(base))
    }

    @Test
    fun `the bedtime reminder shows on the alarm that ends its night`() {
        val evening = at(28, 20, 0)
        val bedtime = AppSettings(bedtime = BedtimeSettings(enabled = true, time = AlarmTime(22, 30), reminderMinutesBefore = 30))
        // Saturday 20:00: tonight's alarm is the 07:15 one (Sunday); its reminder is at 22:00.
        val nap = en.of(SampleData.nap, settings = bedtime, from = evening)
        assertEquals("Bedtime reminder: Today at 22:00", nap.lines.single { it.kind == DetailKind.BEDTIME }.text)
        // The 13:00 alarm rings after another alarm ended the night: no reminder on it.
        val medicine = en.of(SampleData.medicine, settings = bedtime, from = evening)
        assertTrue(medicine.lines.none { it.kind == DetailKind.BEDTIME })
        // Off: no reminder; days without a bedtime: none either.
        assertTrue(en.of(SampleData.nap, settings = AppSettings(), from = evening).lines.none { it.kind == DetailKind.BEDTIME })
        val weekdaysOnly = AppSettings(bedtime = BedtimeSettings(enabled = true, days = IsoDays.WEEKDAYS))
        assertTrue(en.of(SampleData.nap, settings = weekdaysOnly, from = evening).lines.none { it.kind == DetailKind.BEDTIME })
        // A reminder that already went off is not shown.
        assertTrue(en.of(SampleData.nap, settings = bedtime).lines.none { it.kind == DetailKind.BEDTIME })
    }

    @Test
    fun `the header names a calendar rule's alarm with the rule and its template`() {
        val rule = CalendarAlarmRule(
            id = 9,
            name = "Work meetings",
            minutesBefore = 60,
            days = IsoDays.WEEKDAYS,
            template = Alarm(label = "", missions = listOf(MissionConfig(MissionType.MATH)), deleteAfterDismiss = true),
        )
        val next = NextAlarm(RingKind.CALENDAR, 9, at(30, 7, 0), "Team stand-up")
        val details = en.next(next, settings, now, zone, list, calendarRules = listOf(rule))
        assertEquals("07:00", details.title)
        assertEquals("Team stand-up", details.subtitle)
        assertEquals(
            listOf(
                "Monday at 07:00 · in 1 day 7 h",
                "From your calendar, 1 h before the first event · Weekdays",
                "Sunrise chime · 80% · fades in over 30 s",
                "Vibration: Basic",
                "Snooze 5 min, up to 3 times",
                "Math · Medium · 3 problems",
            ),
            details.texts(),
        )
        val atStart = en.next(next, settings, now, zone, list, listOf(rule.copy(minutesBefore = 0, days = IsoDays.ALL)))
        assertEquals("From your calendar, when the first event starts", atStart.lines[1].text)
        // Without the rule (not loaded yet) the card tells what the header knows.
        assertEquals(listOf("Monday at 07:00 · in 1 day 7 h", "Set by a calendar rule"), en.next(next, settings, now, zone, list).texts())
    }

    @Test
    fun `a snoozed alarm's row rings at the end of the snooze, not at its next time`() {
        // 23:30 rang and was snoozed until 23:45; now is 23:36.
        val snooze = AlarmSnooze(until = at(28, 23, 45), occurrenceAt = at(28, 23, 30))
        fun card(alarm: Alarm, language: AlarmDetailsFormatter = en): AlarmDetails {
            val next = AlarmListLogic.nextRing(alarm, SampleData.groups, emptySet(), java.time.Instant.ofEpochMilli(now).atZone(zone), snooze)
            return language.alarm(alarm, next, settings, now, zone, list, snoozedUntil = snooze.until.takeIf { it == next })
        }
        val daily = Alarm(id = 20, time = AlarmTime(23, 30), label = "Late shift", repeat = RepeatRule.Weekly(IsoDays.ALL))
        assertEquals(listOf("Today at 23:45 · in 9 min", "Snoozed until 23:45", "Every day"), card(daily).texts().take(3))
        assertEquals(listOf(DetailKind.NEXT_RING, DetailKind.SNOOZED, DetailKind.REPEAT), card(daily).lines.take(3).map { it.kind })
        // A one-time alarm rings once more, at the end of the snooze (not tomorrow at 23:30).
        val once = daily.copy(repeat = RepeatRule.Once())
        assertEquals(listOf("Today at 23:45 · in 9 min", "Snoozed until 23:45", "Once"), card(once).texts().take(3))
        val th = AlarmDetailsFormatter(formattersFor("th", numerals = NumeralStyle.THAI))
        assertEquals(listOf("วันนี้ เวลา ๒๓:๔๕ · อีก ๙ นาที", "เลื่อนปลุกไปถึง ๒๓:๔๕"), card(daily, th).texts().take(2))
        // Without the snooze the row says when the alarm itself rings next.
        assertEquals("Tomorrow at 23:30 · in 23 h 54 min", en.of(daily).lines.first().text)
        assertTrue(en.of(daily).lines.none { it.kind == DetailKind.SNOOZED })

        // The header's card of the same ring says so too.
        val header = en.next(NextAlarm(RingKind.ALARM, daily.id, snooze.until, "Late shift"), settings, now, zone, AlarmListContext(listOf(daily)), snoozedUntil = snooze.until)
        assertEquals(listOf("Today at 23:45 · in 9 min", "Snoozed until 23:45", "Every day"), header.texts().take(3))
    }

    @Test
    fun `the header names a nap or a list alarm at the engine's ring time`() {
        val nap = en.next(NextAlarm(RingKind.NAP, 0, now + 25 * 60_000L, ""), settings, now, zone, list)
        assertEquals("00:01", nap.title)
        assertNull(nap.subtitle)
        assertEquals(listOf("Tomorrow at 00:01 · in 25 min", "Nap, rings once"), nap.texts())

        // The 13:00 alarm, snoozed until 13:10 tomorrow: the header's ring time is its next ring.
        val snoozed = en.next(NextAlarm(RingKind.ALARM, SampleData.medicine.id, at(29, 13, 10), "Medicine"), settings, now, zone, list)
        assertEquals("13:00", snoozed.title)
        assertEquals("Medicine", snoozed.subtitle)
        assertEquals("Tomorrow at 13:10 · in 13 h 34 min", snoozed.lines.first().text)
        assertEquals("Every day", snoozed.lines[1].text)
    }
}
