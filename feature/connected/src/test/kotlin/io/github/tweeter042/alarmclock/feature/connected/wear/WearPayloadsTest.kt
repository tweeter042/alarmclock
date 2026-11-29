package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.alarm.DismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationConfig
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.entity.AlarmEvent
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.shared.wear.WearAlarm
import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearMission
import io.github.tweeter042.alarmclock.shared.wear.WearTestVibration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class WearPayloadsTest {

    private val zone = ZoneId.of("Asia/Bangkok")

    /** Sunday 29 November 2026, 22:30 in Bangkok. */
    private val now = ZonedDateTime.of(2026, 11, 29, 22, 30, 0, 0, zone).toInstant().toEpochMilli()

    private fun at(date: LocalDate, hour: Int, minute: Int) = ZonedDateTime.of(date.atTime(hour, minute), zone).toInstant().toEpochMilli()

    private val summary = RepeatSummary("Weekdays", "วันธรรมดา")

    private val weekdays = Alarm(
        id = 1,
        time = AlarmTime(6, 30),
        label = "Work",
        repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS),
        vibration = VibrationConfig(pattern = VibrationPattern.HEARTBEAT),
        snooze = SnoozeConfig(durationMinutes = 9, maxCount = 3),
        missions = listOf(MissionConfig(type = MissionType.MATH)),
        smartWake = SmartWakeConfig(enabled = true, windowMinutes = 20, source = SmartWakeSource.WATCH),
        watch = WatchConfig(mode = WatchRingMode.WATCH_ONLY, watchSound = true),
    )

    private val monday = LocalDate.of(2026, 11, 30)

    @Test
    fun `an alarm maps every field the watch needs`() {
        val upcoming = listOf(at(monday, 6, 30), at(monday.plusDays(1), 6, 30))
        val wear = WearPayloads.alarm(weekdays, upcoming = upcoming, summary = summary, now = now)
        assertEquals(1L, wear.id)
        assertTrue(wear.enabled)
        assertEquals(6, wear.hour)
        assertEquals(30, wear.minute)
        assertEquals("Work", wear.label)
        assertEquals("Weekdays", wear.repeatSummaryEn)
        assertEquals("วันธรรมดา", wear.repeatSummaryTh)
        assertEquals(upcoming.first(), wear.nextOccurrenceAt)
        assertEquals(upcoming, wear.upcomingOccurrences)
        assertEquals(WatchRingMode.WATCH_ONLY, wear.watchMode)
        assertTrue(wear.watchSound)
        assertEquals(VibrationPattern.HEARTBEAT, wear.vibration)
        assertTrue(wear.snoozeAllowed)
        assertEquals(9, wear.snoozeMinutes)
        assertEquals(10, wear.ringDurationMinutes)
        assertEquals(listOf(MissionType.MATH), wear.missions)
        assertEquals(listOf(WearMission(MissionType.MATH, MissionDifficulty.MEDIUM, 3)), wear.missionConfigs)
        assertTrue(wear.smartWake)
        assertEquals(20, wear.smartWakeWindowMinutes)
        assertEquals(AutoAction.SNOOZE, wear.autoAction)
        assertEquals(true, wear.snoozeEnabled)
        assertEquals(3, wear.snoozeMaxCount)
        assertEquals(SnoozeConfig(durationMinutes = 9, maxCount = 3), wear.snoozeConfig())
    }

    @Test
    fun `missions keep their settings and order, phone-only ones are listed without their codes`() {
        val alarm = weekdays.copy(
            missions = listOf(
                MissionConfig(MissionType.SHAKE, MissionDifficulty.HARD, count = 60),
                MissionConfig(MissionType.BARCODE, targetIds = listOf(4L, 5L)),
                MissionConfig(MissionType.MATH, MissionDifficulty.EXPERT, count = 50),
            ),
            snooze = SnoozeConfig(enabled = false, maxCount = 0, mode = SnoozeMode.HARDER_EACH_TIME),
            dismiss = DismissConfig(ringDurationMinutes = 5, autoAction = AutoAction.DISMISS),
        )
        val wear = WearPayloads.alarm(alarm, emptyList(), summary, now)
        assertEquals(
            listOf(
                WearMission(MissionType.SHAKE, MissionDifficulty.HARD, 60),
                WearMission(MissionType.BARCODE, MissionDifficulty.MEDIUM, 1),
                // Clamped to the editor's range.
                WearMission(MissionType.MATH, MissionDifficulty.EXPERT, 10),
            ),
            wear.missionConfigs,
        )
        assertEquals(wear.missions, wear.missionConfigs.map { it.type })
        assertEquals(AutoAction.DISMISS, wear.autoAction)
        assertEquals(false, wear.snoozeEnabled)
        assertEquals(0, wear.snoozeMaxCount)
        assertEquals(SnoozeMode.HARDER_EACH_TIME, wear.snoozeMode)
        assertEquals(5, wear.ringDurationMinutes)
        // The watch's automatic action follows the phone's: stop, never snooze.
        assertNull(wear.autoSnoozeMinutes(0))
    }

    @Test
    fun `disabled alarms have no occurrence, an old phone smart wake is the watch's`() {
        val off = WearPayloads.alarm(weekdays.copy(enabled = false), upcoming = listOf(at(monday, 6, 30)), summary = summary, now = now)
        assertFalse(off.enabled)
        assertNull(off.nextOccurrenceAt)
        assertTrue(off.upcomingOccurrences.isEmpty())
        // The phone source is no longer offered: an alarm saved with it uses the watch.
        val phoneSmart = WearPayloads.alarm(weekdays.copy(smartWake = SmartWakeConfig(enabled = true, source = SmartWakeSource.PHONE)), listOf(at(monday, 6, 30)), summary, now)
        assertTrue(phoneSmart.smartWake)
        assertFalse(WearPayloads.alarm(weekdays.copy(smartWake = SmartWakeConfig(enabled = false)), listOf(at(monday, 6, 30)), summary, now).smartWake)
    }

    @Test
    fun `an occurrence more than two weeks ahead is the next one but not in the watch's list`() {
        val far = at(monday.plusDays(20), 6, 30)
        val wear = WearPayloads.alarm(weekdays, upcoming = listOf(far), summary = summary, now = now)
        assertEquals(far, wear.nextOccurrenceAt)
        assertTrue(wear.upcomingOccurrences.isEmpty())
    }

    @Test
    fun `snoozing on the watch follows the phone's rules`() {
        val missionToSnooze = weekdays.copy(snooze = SnoozeConfig(mode = SnoozeMode.MISSION_TO_SNOOZE))
        val mission = WearPayloads.alarm(missionToSnooze, emptyList(), summary, now)
        assertFalse(mission.snoozeAllowed)
        // Snoozing by hand needs the missions, but the automatic action may still snooze.
        assertEquals(5, mission.autoSnoozeMinutes(0))
        assertFalse(WearPayloads.alarm(weekdays.copy(snooze = SnoozeConfig(enabled = false)), emptyList(), summary, now).snoozeAllowed)
        val ring = ActiveRing("ring-1", RingKind.ALARM, 1, weekdays, occurrenceAt = 5L, startedAt = 6L, snoozeCount = 3)
        // Snoozed three times already (the maximum).
        assertFalse(WearPayloads.ring(ring).snoozeAllowed)
        val decreasing = weekdays.copy(snooze = SnoozeConfig(durationMinutes = 10, mode = SnoozeMode.DECREASING, decreaseStepMinutes = 2, maxCount = 0))
        assertEquals(6, WearPayloads.ring(ring.copy(alarm = decreasing, snoozeCount = 2)).snoozeMinutes)
    }

    @Test
    fun `ring payload correlates by alarm and occurrence`() {
        val ring = ActiveRing("ring-1", RingKind.ALARM, 1, weekdays, occurrenceAt = 5L, startedAt = 6L)
        val payload = WearPayloads.ring(ring)
        assertEquals("ring-1", payload.ringId)
        assertEquals(1L, payload.alarmId)
        assertEquals(5L, payload.occurrenceAt)
        assertEquals(6L, payload.startedAt)
        assertEquals("Work", payload.label)
        assertTrue(payload.watchSound)
        assertEquals(WearPayloads.stopped("ring-1", 1, 5, RingOutcome.DISMISSED_ON_WATCH).outcome, RingOutcome.DISMISSED_ON_WATCH)
        assertEquals(listOf(WearMission(MissionType.MATH, MissionDifficulty.MEDIUM, 3)), payload.missionConfigs)
        assertEquals(0, payload.snoozeCount)
        assertEquals(weekdays.watch.mode, payload.watchMode)
    }

    @Test
    fun `a phone timer ring tells the watch whether to ring it too`() {
        val timer = ActiveRing("ring-t", RingKind.TIMER, 7, Alarm(id = 7, watch = WatchConfig(WatchRingMode.PHONE_AND_WATCH)), occurrenceAt = 5L, startedAt = 5L)
        // The phone rings its timer; the watch shows it under "On phone" with one vibration.
        assertFalse(WearPayloads.ring(timer).ringsOnWatch())
        // WATCH_ONLY (from the alarm defaults): the phone stays silent while the watch rings it.
        assertTrue(WearPayloads.ring(timer.copy(alarm = timer.alarm.copy(watch = WatchConfig(WatchRingMode.WATCH_ONLY)))).ringsOnWatch())
        assertTrue(WearPayloads.ring(timer.copy(kind = RingKind.ALARM)).ringsOnWatch())
    }

    @Test
    fun `a phone timer the watch rings itself offers +1 min there, one the phone rings does not`() {
        val timer = ActiveRing("ring-t", RingKind.TIMER, 7, Alarm(id = 7, watch = WatchConfig(WatchRingMode.WATCH_ONLY)), occurrenceAt = 5L, startedAt = 5L)
        // WATCH_ONLY: the watch rings it, so its ring screen and notification offer +1 min (MSG_WATCH_SNOOZE).
        assertTrue(WearPayloads.ring(timer).snoozeAllowed)
        // Elsewhere the phone rings it and the watch only shows it (with +1 min under "On phone").
        assertFalse(WearPayloads.ring(timer.copy(alarm = timer.alarm.copy(watch = WatchConfig(WatchRingMode.PHONE_AND_WATCH)))).snoozeAllowed)
        assertFalse(WearPayloads.ring(timer.copy(alarm = timer.alarm.copy(watch = WatchConfig(WatchRingMode.PHONE_ONLY)))).snoozeAllowed)
        // Even with snoozing off in the alarm defaults: a timer's +1 min is not a snooze of an alarm.
        val noSnooze = timer.copy(alarm = timer.alarm.copy(snooze = SnoozeConfig(enabled = false)))
        assertTrue(WearPayloads.ring(noSnooze).snoozeAllowed)
    }

    @Test
    fun `a ring's missions get harder with every snooze when the alarm says so`() {
        val harder = weekdays.copy(
            missions = listOf(MissionConfig(MissionType.MATH, MissionDifficulty.MEDIUM, count = 4), MissionConfig(MissionType.SHAKE, MissionDifficulty.EASY, count = 40)),
            snooze = SnoozeConfig(mode = SnoozeMode.HARDER_EACH_TIME, maxCount = 0),
        )
        val ring = ActiveRing("ring-1", RingKind.ALARM, 1, harder, occurrenceAt = 5L, startedAt = 6L, snoozeCount = 2)
        val payload = WearPayloads.ring(ring)
        assertEquals(listOf(MissionDifficulty.EXPERT, MissionDifficulty.HARD), payload.missionConfigs.map { it.difficulty })
        assertEquals(listOf(4, 40), payload.missionConfigs.map { it.count })
        assertEquals(2, payload.snoozeCount)
        assertEquals(payload.missionConfigs, payload.effectiveMissions())
        // A fixed snooze keeps the difficulty.
        val fixed = WearPayloads.ring(ring.copy(alarm = harder.copy(snooze = SnoozeConfig())))
        assertEquals(listOf(MissionDifficulty.MEDIUM, MissionDifficulty.EASY), fixed.missionConfigs.map { it.difficulty })
    }

    @Test
    fun `the test vibration is a short buzz with the label`() {
        val test = WearPayloads.testVibration("Test alarm", now)
        assertEquals("Test alarm", test.label)
        assertEquals(VibrationPattern.BASIC, test.vibration)
        assertEquals(WearTestVibration.DEFAULT_DURATION_MILLIS, test.safeDurationMillis)
        assertEquals(now, test.sentAt)
        assertEquals(test, WearCodec.decode(WearTestVibration.serializer(), WearCodec.encode(WearTestVibration.serializer(), test)))
    }

    @Test
    fun `the payload lists saved alarms by time of day and round-trips through the codec`() {
        val early = weekdays.copy(id = 2, time = AlarmTime(5, 0), label = "Gym")
        val unsaved = weekdays.copy(id = 0)
        val next = NextAlarm(RingKind.ALARM, 2, 999L, "Gym")
        val gym = at(monday, 5, 0)
        val work = at(monday, 6, 30)
        val payload = WearPayloads.alarms(
            alarms = listOf(weekdays, early, unsaved),
            occurrences = mapOf(1L to listOf(work, work + DAY), 2L to listOf(gym)),
            summaries = { summary },
            next = next,
            use24h = true,
            language = "th",
            now = now,
        )
        assertEquals(listOf(2L, 1L), payload.alarms.map { it.id })
        assertEquals(listOf(gym, work), payload.alarms.map { it.nextOccurrenceAt })
        assertEquals(listOf(listOf(gym), listOf(work, work + DAY)), payload.alarms.map { it.upcomingOccurrences })
        assertEquals("th", payload.language)
        assertEquals(next, payload.next)
        val bytes = WearCodec.encode(WearAlarmsPayload.serializer(), payload)
        assertEquals(payload, WearCodec.decode(WearAlarmsPayload.serializer(), bytes))
        assertEquals("en", WearPayloads.alarms(emptyList(), emptyMap(), { summary }, null, false, "en-GB", now).language)
    }

    @Test
    fun `fingerprints ignore only the timestamp`() {
        val a = WearPayloads.alarms(listOf(weekdays), mapOf(1L to listOf(at(monday, 6, 30))), { summary }, null, true, "en", now)
        val b = a.copy(generatedAt = now + 5_000L)
        assertEquals(WearPayloads.fingerprint(a), WearPayloads.fingerprint(b))
        assertTrue(WearPayloads.fingerprint(a) != WearPayloads.fingerprint(a.copy(use24h = false)))
    }

    // --- occurrences, like the engine -----------------------------------------------------------

    @Test
    fun `next occurrence is the next weekday at the alarm time`() {
        // Sunday 22:30 → Monday 30 November 06:30.
        assertEquals(at(LocalDate.of(2026, 11, 30), 6, 30), WearOccurrences.next(weekdays, now, zone, emptyList(), emptySet(), emptySet()))
    }

    @Test
    fun `holidays are skipped for alarms that skip holidays`() {
        val holiday = setOf(LocalDate.of(2026, 11, 30))
        val skipping = weekdays.copy(skipHolidays = true)
        assertEquals(at(LocalDate.of(2026, 12, 1), 6, 30), WearOccurrences.next(skipping, now, zone, emptyList(), holiday, emptySet()))
        assertEquals(at(LocalDate.of(2026, 11, 30), 6, 30), WearOccurrences.next(weekdays, now, zone, emptyList(), holiday, emptySet()))
    }

    @Test
    fun `an alarm in a disabled group has no occurrence`() {
        val grouped = weekdays.copy(groupId = 7)
        assertNull(WearOccurrences.next(grouped, now, zone, listOf(AlarmGroup(id = 7, name = "Work", enabled = false)), emptySet(), emptySet()))
        assertEquals(at(LocalDate.of(2026, 11, 30), 6, 30), WearOccurrences.next(grouped, now, zone, listOf(AlarmGroup(id = 7, name = "Work")), emptySet(), emptySet()))
    }

    @Test
    fun `handled occurrences (rung early, ringing now) are skipped`() {
        val monday = at(LocalDate.of(2026, 11, 30), 6, 30)
        val events = listOf(
            // Rung early (smart wake): that occurrence is over.
            AlarmEvent(kind = RingKind.ALARM, sourceId = 1, occurrenceAt = monday, outcome = RingOutcome.DISMISSED),
            // No outcome yet: still pending.
            AlarmEvent(kind = RingKind.ALARM, sourceId = 1, occurrenceAt = at(LocalDate.of(2026, 12, 1), 6, 30)),
            // Another kind with the same id is not this alarm.
            AlarmEvent(kind = RingKind.TIMER, sourceId = 1, occurrenceAt = at(LocalDate.of(2026, 12, 1), 6, 30), outcome = RingOutcome.DISMISSED),
        )
        val handled = WearOccurrences.handled(events, rings = emptyList())
        assertEquals(at(LocalDate.of(2026, 12, 1), 6, 30), WearOccurrences.next(weekdays, now, zone, emptyList(), emptySet(), handled))

        // Every ring the engine holds counts (ringing, snoozed); timers do not.
        val ringing = ActiveRing("r", RingKind.ALARM, 1, weekdays, occurrenceAt = monday, startedAt = monday)
        val snoozed = ringing.copy(ringId = "s", sourceId = 2, state = RingState.SNOOZED)
        val timer = ringing.copy(ringId = "t", kind = RingKind.TIMER, sourceId = 3)
        assertEquals(setOf(1L to monday, 2L to monday), WearOccurrences.handled(emptyList(), listOf(ringing, snoozed, timer)))
    }

    @Test
    fun `a dismissal in advance is left to the alarm's skip, so Unskip brings the occurrence back`() {
        val monday = at(LocalDate.of(2026, 11, 30), 6, 30)
        val inAdvance = listOf(AlarmEvent(kind = RingKind.ALARM, sourceId = 1, occurrenceAt = monday, outcome = RingOutcome.DISMISSED_IN_ADVANCE))
        val handled = WearOccurrences.handled(inAdvance, rings = emptyList())
        assertTrue(handled.isEmpty())
        // Dismissed in advance: the engine skips Monday through the alarm's skip.
        val skipped = weekdays.copy(skippedOccurrenceAt = monday)
        assertEquals(at(LocalDate.of(2026, 12, 1), 6, 30), WearOccurrences.next(skipped, now, zone, emptyList(), emptySet(), handled))
        // Unskip: Monday rings again, on the watch as on the phone.
        assertEquals(monday, WearOccurrences.next(weekdays, now, zone, emptyList(), emptySet(), handled))
    }

    @Test
    fun `occurrences for every alarm, disabled ones have none`() {
        val off = weekdays.copy(id = 3, enabled = false)
        val map = WearOccurrences.all(listOf(weekdays, off), now, zone, emptyList(), emptySet(), emptySet())
        assertEquals(setOf(1L, 3L), map.keys)
        assertEquals(WearAlarm.MAX_UPCOMING_OCCURRENCES, map.getValue(1L).size)
        assertTrue(map.getValue(3L).isEmpty())
    }

    // --- the next occurrences the watch schedules ------------------------------------------------

    private fun upcoming(
        alarm: Alarm,
        holidays: Set<LocalDate> = emptySet(),
        handled: Set<Pair<Long, Long>> = emptySet(),
        groups: List<AlarmGroup> = emptyList(),
    ) = WearOccurrences.upcoming(alarm, now, zone, groups, holidays, handled)

    /** What the watch gets: the occurrences of the next two weeks, at most seven. */
    private fun forWatch(alarm: Alarm, holidays: Set<LocalDate> = emptySet(), handled: Set<Pair<Long, Long>> = emptySet()) =
        WearPayloads.alarm(alarm, upcoming(alarm, holidays, handled), summary, now).upcomingOccurrences

    private fun days(vararg offsets: Long, hour: Int = 6, minute: Int = 30) = offsets.map { at(monday.plusDays(it), hour, minute) }

    @Test
    fun `a weekday alarm gets its next seven weekdays`() {
        // Mon 30 Nov … Fri 4 Dec, then Mon 7 and Tue 8 Dec.
        assertEquals(days(0, 1, 2, 3, 4, 7, 8), forWatch(weekdays))
    }

    @Test
    fun `a weekly alarm gets the occurrences of the next two weeks only`() {
        val mondays = weekdays.copy(repeat = RepeatRule.Weekly(setOf(1)))
        // Mon 14 Dec 06:30 is more than 14 days after Sun 29 Nov 22:30.
        assertEquals(days(0, 7), forWatch(mondays))
        // The phone still knows (and sends) the next occurrence beyond the window.
        assertEquals(days(0, 7, 14, 21, 28, 35, 42), upcoming(mondays))
    }

    @Test
    fun `a one-time alarm rings once`() {
        val once = weekdays.copy(repeat = RepeatRule.Once())
        assertEquals(days(0), forWatch(once))
        val onDate = weekdays.copy(repeat = RepeatRule.Once(LocalDate.of(2026, 12, 3)))
        assertEquals(days(3), forWatch(onDate))
        // Dismissed in advance: the engine switches it off, nothing is left to ring.
        val handled = setOf(1L to at(monday.plusDays(3), 6, 30))
        assertTrue(forWatch(onDate, handled = handled).isEmpty())
    }

    @Test
    fun `a rotation follows its cycle`() {
        // Two days on, one off from Monday 30 November (weekends included): on 30 Nov and 1 Dec,
        // off 2 Dec, on 3 and 4 Dec, off 5 Dec …
        val shifts = weekdays.copy(repeat = RepeatRule.Rotation(monday, listOf(true, true, false)))
        assertEquals(days(0, 1, 3, 4, 6, 7, 9), forWatch(shifts))
    }

    @Test
    fun `holidays are left out for alarms that skip them`() {
        val holidays = setOf(monday, monday.plusDays(2))
        assertEquals(days(1, 3, 4, 7, 8, 9, 10), forWatch(weekdays.copy(skipHolidays = true), holidays))
        assertEquals(days(0, 1, 2, 3, 4, 7, 8), forWatch(weekdays, holidays))
    }

    @Test
    fun `skip next leaves out exactly the skipped occurrence`() {
        val skipping = weekdays.copy(skippedOccurrenceAt = at(monday, 6, 30))
        assertEquals(days(1, 2, 3, 4, 7, 8, 9), forWatch(skipping))
        // Skipping a later one (the phone's skip of a future occurrence) only removes that one.
        val later = weekdays.copy(skippedOccurrenceAt = at(monday.plusDays(2), 6, 30))
        assertEquals(days(0, 1, 3, 4, 7, 8, 9), forWatch(later))
    }

    @Test
    fun `handled occurrences are left out and the list still has seven`() {
        val handled = setOf(1L to at(monday, 6, 30), 1L to at(monday.plusDays(1), 6, 30), 2L to at(monday.plusDays(2), 6, 30))
        assertEquals(days(2, 3, 4, 7, 8, 9, 10), forWatch(weekdays, handled = handled))
    }

    @Test
    fun `a disabled group or alarm has nothing to ring`() {
        val grouped = weekdays.copy(groupId = 7)
        assertTrue(upcoming(grouped, groups = listOf(AlarmGroup(id = 7, name = "Work", enabled = false))).isEmpty())
        assertTrue(forWatch(weekdays.copy(enabled = false)).isEmpty())
    }

    @Test
    fun `the alarms item stays small with a week of occurrences per alarm`() {
        val many = (1L..30L).map { id -> weekdays.copy(id = id, label = "Alarm $id", time = AlarmTime((id % 24).toInt(), 15)) }
        val payload = WearPayloads.alarms(
            alarms = many,
            occurrences = WearOccurrences.all(many, now, zone, emptyList(), emptySet(), emptySet()),
            summaries = { summary },
            next = null,
            use24h = true,
            language = "en",
            now = now,
        )
        assertTrue(payload.alarms.all { it.upcomingOccurrences.size == WearAlarm.MAX_UPCOMING_OCCURRENCES })
        val bytes = WearCodec.encode(WearAlarmsPayload.serializer(), payload).size
        // Data Layer items may hold 100 KB; thirty alarms stay far below that.
        assertTrue("$bytes bytes", bytes < 40_000)
    }
}

private const val DAY = 24 * 60 * 60_000L
