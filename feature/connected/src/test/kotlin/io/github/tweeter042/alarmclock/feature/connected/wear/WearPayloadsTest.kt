package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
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
import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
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

    @Test
    fun `an alarm maps every field the watch needs`() {
        val wear = WearPayloads.alarm(weekdays, nextOccurrenceAt = 123L, summary = summary)
        assertEquals(1L, wear.id)
        assertTrue(wear.enabled)
        assertEquals(6, wear.hour)
        assertEquals(30, wear.minute)
        assertEquals("Work", wear.label)
        assertEquals("Weekdays", wear.repeatSummaryEn)
        assertEquals("วันธรรมดา", wear.repeatSummaryTh)
        assertEquals(123L, wear.nextOccurrenceAt)
        assertEquals(WatchRingMode.WATCH_ONLY, wear.watchMode)
        assertTrue(wear.watchSound)
        assertEquals(VibrationPattern.HEARTBEAT, wear.vibration)
        assertTrue(wear.snoozeAllowed)
        assertEquals(9, wear.snoozeMinutes)
        assertEquals(10, wear.ringDurationMinutes)
        assertEquals(listOf(MissionType.MATH), wear.missions)
        assertTrue(wear.smartWake)
        assertEquals(20, wear.smartWakeWindowMinutes)
    }

    @Test
    fun `disabled alarms have no occurrence, phone smart wake is not the watch's`() {
        val off = WearPayloads.alarm(weekdays.copy(enabled = false), nextOccurrenceAt = 123L, summary = summary)
        assertFalse(off.enabled)
        assertNull(off.nextOccurrenceAt)
        val phoneSmart = WearPayloads.alarm(weekdays.copy(smartWake = SmartWakeConfig(enabled = true, source = SmartWakeSource.PHONE)), 1L, summary)
        assertFalse(phoneSmart.smartWake)
    }

    @Test
    fun `snoozing on the watch follows the phone's rules`() {
        val missionToSnooze = weekdays.copy(snooze = SnoozeConfig(mode = SnoozeMode.MISSION_TO_SNOOZE))
        assertFalse(WearPayloads.alarm(missionToSnooze, null, summary).snoozeAllowed)
        assertFalse(WearPayloads.alarm(weekdays.copy(snooze = SnoozeConfig(enabled = false)), null, summary).snoozeAllowed)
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
        assertFalse(WearPayloads.ring(ring.copy(kind = RingKind.TIMER)).snoozeAllowed)
        assertEquals(WearPayloads.stopped("ring-1", 1, 5, RingOutcome.DISMISSED_ON_WATCH).outcome, RingOutcome.DISMISSED_ON_WATCH)
    }

    @Test
    fun `the payload lists saved alarms by time of day and round-trips through the codec`() {
        val early = weekdays.copy(id = 2, time = AlarmTime(5, 0), label = "Gym")
        val unsaved = weekdays.copy(id = 0)
        val next = NextAlarm(RingKind.ALARM, 2, 999L, "Gym")
        val payload = WearPayloads.alarms(
            alarms = listOf(weekdays, early, unsaved),
            occurrences = mapOf(1L to 100L, 2L to 50L),
            summaries = { summary },
            next = next,
            use24h = true,
            language = "th",
            now = now,
        )
        assertEquals(listOf(2L, 1L), payload.alarms.map { it.id })
        assertEquals(listOf(50L, 100L), payload.alarms.map { it.nextOccurrenceAt })
        assertEquals("th", payload.language)
        assertEquals(next, payload.next)
        val bytes = WearCodec.encode(WearAlarmsPayload.serializer(), payload)
        assertEquals(payload, WearCodec.decode(WearAlarmsPayload.serializer(), bytes))
        assertEquals("en", WearPayloads.alarms(emptyList(), emptyMap(), { summary }, null, false, "en-GB", now).language)
    }

    @Test
    fun `fingerprints ignore only the timestamp`() {
        val a = WearPayloads.alarms(listOf(weekdays), mapOf(1L to 100L), { summary }, null, true, "en", now)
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
    fun `handled occurrences (rung early, dismissed in advance, ringing now) are skipped`() {
        val monday = at(LocalDate.of(2026, 11, 30), 6, 30)
        val events = listOf(
            AlarmEvent(kind = RingKind.ALARM, sourceId = 1, occurrenceAt = monday, outcome = RingOutcome.DISMISSED_IN_ADVANCE),
            // No outcome yet: still pending.
            AlarmEvent(kind = RingKind.ALARM, sourceId = 1, occurrenceAt = at(LocalDate.of(2026, 12, 1), 6, 30)),
            // Another kind with the same id is not this alarm.
            AlarmEvent(kind = RingKind.TIMER, sourceId = 1, occurrenceAt = at(LocalDate.of(2026, 12, 1), 6, 30), outcome = RingOutcome.DISMISSED),
        )
        val handled = WearOccurrences.handled(events, active = null)
        assertEquals(at(LocalDate.of(2026, 12, 1), 6, 30), WearOccurrences.next(weekdays, now, zone, emptyList(), emptySet(), handled))

        val ringing = ActiveRing("r", RingKind.ALARM, 1, weekdays, occurrenceAt = monday, startedAt = monday)
        assertEquals(setOf(1L to monday), WearOccurrences.handled(emptyList(), ringing))
    }

    @Test
    fun `occurrences for every alarm, disabled ones are null`() {
        val off = weekdays.copy(id = 3, enabled = false)
        val map = WearOccurrences.all(listOf(weekdays, off), now, zone, emptyList(), emptySet(), emptySet())
        assertEquals(setOf(1L, 3L), map.keys)
        assertNull(map[3L])
    }
}
