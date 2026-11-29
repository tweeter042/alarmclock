package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.BriefingConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmListLogicTest {

    private fun alarm(id: Long, h: Int, m: Int, label: String = "", group: Long? = null, enabled: Boolean = true) =
        Alarm(id = id, time = AlarmTime(h, m), label = label, groupId = group, enabled = enabled)

    private val work = AlarmGroup(id = 1, name = "Work", sortOrder = 1)
    private val gym = AlarmGroup(id = 2, name = "Gym", sortOrder = 0, enabled = false)
    private val empty = AlarmGroup(id = 3, name = "Empty", sortOrder = 2)

    @Test
    fun `groups come first in their order, then ungrouped alarms`() {
        val alarms = listOf(
            alarm(1, 7, 0),
            alarm(2, 6, 30, group = 1),
            alarm(3, 5, 45, group = 1),
            alarm(4, 18, 0, group = 2),
            alarm(5, 6, 0),
        )
        val sections = AlarmListLogic.sections(alarms, listOf(work, gym, empty), collapsed = setOf(2L))
        assertEquals(3, sections.size)
        val first = sections[0] as AlarmSection.Group
        assertEquals("Gym", first.group.name)
        assertTrue(first.collapsed)
        val second = sections[1] as AlarmSection.Group
        assertEquals(listOf(3L, 2L), second.alarms.map { it.id })
        assertFalse(second.collapsed)
        val rest = sections[2] as AlarmSection.Ungrouped
        assertEquals(listOf(5L, 1L), rest.alarms.map { it.id })
        assertTrue(rest.showHeader)
    }

    @Test
    fun `empty groups are left out and a missing group counts as ungrouped`() {
        val sections = AlarmListLogic.sections(listOf(alarm(1, 7, 0, group = 99)), listOf(empty), emptySet())
        assertEquals(1, sections.size)
        val only = sections.single() as AlarmSection.Ungrouped
        assertFalse(only.showHeader)
        assertEquals(listOf(1L), only.alarms.map { it.id })
    }

    @Test
    fun `no alarms means no sections`() {
        assertEquals(emptyList<AlarmSection>(), AlarmListLogic.sections(emptyList(), listOf(work), emptySet()))
    }

    @Test
    fun `alarms at the same time are ordered by label, then age`() {
        val sorted = listOf(alarm(3, 7, 0, "b"), alarm(2, 7, 0, "A"), alarm(1, 7, 0, "b"), alarm(4, 6, 0, "z")).sortedWith(AlarmListLogic.alarmOrder)
        assertEquals(listOf(4L, 2L, 1L, 3L), sorted.map { it.id })
    }

    @Test
    fun `group section counts enabled alarms`() {
        val section = AlarmSection.Group(work, listOf(alarm(1, 6, 0, group = 1), alarm(2, 7, 0, group = 1, enabled = false)), collapsed = false)
        assertEquals(1, section.enabledCount)
        assertEquals("group-1", section.key)
    }

    @Test
    fun `alarms in a switched-off group are silenced`() {
        assertTrue(AlarmListLogic.silencedByGroup(alarm(1, 6, 0, group = 2), listOf(work, gym)))
        assertFalse(AlarmListLogic.silencedByGroup(alarm(1, 6, 0, group = 1), listOf(work, gym)))
        assertFalse(AlarmListLogic.silencedByGroup(alarm(1, 6, 0), listOf(work, gym)))
        assertFalse(AlarmListLogic.silencedByGroup(alarm(1, 6, 0, group = 99), listOf(work, gym)))
    }

    @Test
    fun `features are listed in a fixed order`() {
        val full = alarm(1, 6, 0).copy(
            missions = listOf(MissionConfig(MissionType.MATH)),
            smartWake = SmartWakeConfig(enabled = true),
            sunrise = SunriseConfig(enabled = true),
            watch = WatchConfig(mode = WatchRingMode.WATCH_ONLY),
            skipHolidays = true,
            repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS),
            briefing = BriefingConfig(enabled = true),
        )
        assertEquals(
            listOf(AlarmFeature.MISSIONS, AlarmFeature.SMART_WAKE, AlarmFeature.SUNRISE, AlarmFeature.WATCH_ONLY, AlarmFeature.HOLIDAYS, AlarmFeature.BRIEFING),
            AlarmListLogic.features(full),
        )
        assertEquals(emptyList<AlarmFeature>(), AlarmListLogic.features(alarm(2, 6, 0)))
        assertEquals(listOf(AlarmFeature.PHONE_ONLY), AlarmListLogic.features(alarm(3, 6, 0).copy(watch = WatchConfig(mode = WatchRingMode.PHONE_ONLY))))
    }

    @Test
    fun `holiday skipping applies to recurring days only`() {
        assertTrue(AlarmListLogic.holidaySkipApplies(RepeatRule.Once()))
        assertFalse(AlarmListLogic.holidaySkipApplies(RepeatRule.Once(LocalDate.of(2026, 12, 1))))
        assertTrue(AlarmListLogic.holidaySkipApplies(RepeatRule.Weekly(IsoDays.ALL)))
        assertTrue(AlarmListLogic.holidaySkipApplies(RepeatRule.Rotation(LocalDate.of(2026, 1, 1), listOf(true))))
        assertFalse(AlarmListLogic.holidaySkipApplies(RepeatRule.SpecificDates(listOf(LocalDate.of(2026, 12, 1)))))
        val dated = alarm(1, 6, 0).copy(skipHolidays = true, repeat = RepeatRule.SpecificDates(listOf(LocalDate.of(2026, 12, 1))))
        assertFalse(AlarmFeature.HOLIDAYS in AlarmListLogic.features(dated))
    }

    @Test
    fun `only enabled repeating alarms can skip their next ring`() {
        val weekly = alarm(1, 6, 0).copy(repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS))
        assertTrue(AlarmListLogic.canSkip(weekly))
        assertFalse(AlarmListLogic.canSkip(weekly.copy(enabled = false)))
        assertFalse(AlarmListLogic.canSkip(alarm(2, 6, 0)))
    }

    @Test
    fun `a skip in the past is not pending`() {
        val skipped = alarm(1, 6, 0).copy(skippedOccurrenceAt = 1_000L)
        assertEquals(1_000L, AlarmListLogic.pendingSkip(skipped, 999L))
        assertNull(AlarmListLogic.pendingSkip(skipped, 1_000L))
        assertNull(AlarmListLogic.pendingSkip(alarm(2, 6, 0), 0L))
    }

    @Test
    fun `duplicates are new alarms without a skip`() {
        val original = alarm(5, 6, 0, "Run", group = 1).copy(skippedOccurrenceAt = 9L, createdAt = 3L, updatedAt = 4L)
        val copy = AlarmListLogic.duplicate(original)
        assertEquals(0L, copy.id)
        assertNull(copy.skippedOccurrenceAt)
        assertEquals("Run", copy.label)
        assertEquals(1L, copy.groupId)
        assertEquals(0L, copy.createdAt)
    }

    // --- Next ring and bedtime (S Pen hover card, TalkBack state) -------------------------------

    private val bangkok: ZoneId = ZoneId.of("Asia/Bangkok")

    /** Friday 27 November 2026 at [hour]:[minute] in Bangkok. */
    private fun friday(hour: Int, minute: Int = 0) = ZonedDateTime.of(2026, 11, 27, hour, minute, 0, 0, bangkok)

    private fun millis(z: ZonedDateTime) = z.toInstant().toEpochMilli()

    @Test
    fun `the next ring passes over a skip and holidays, and an alarm of a group that is off has none`() {
        val weekdays = alarm(1, 6, 30, group = 1).copy(repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS))
        val now = friday(7)
        // Friday 07:00: the next weekday ring is Monday 30 November.
        assertEquals(millis(friday(6, 30).plusDays(3)), AlarmListLogic.nextRing(weekdays, listOf(work), emptySet(), now))
        val skipped = weekdays.copy(skippedOccurrenceAt = millis(friday(6, 30).plusDays(3)))
        assertEquals(millis(friday(6, 30).plusDays(4)), AlarmListLogic.nextRing(skipped, listOf(work), emptySet(), now))
        val holiday = weekdays.copy(skipHolidays = true)
        assertEquals(millis(friday(6, 30).plusDays(4)), AlarmListLogic.nextRing(holiday, listOf(work), setOf(LocalDate.of(2026, 11, 30)), now))
        assertNull(AlarmListLogic.nextRing(weekdays.copy(groupId = 2), listOf(work, gym), emptySet(), now))
        assertNull(AlarmListLogic.nextRing(weekdays.copy(enabled = false), listOf(work), emptySet(), now))
    }

    @Test
    fun `a snoozed alarm rings next at the end of its snooze, as the engine rings it`() {
        val daily = alarm(1, 6, 30, group = 1).copy(repeat = RepeatRule.Weekly(IsoDays.ALL))
        val now = friday(6, 31)
        val snooze = AlarmSnooze(until = millis(friday(6, 40)), occurrenceAt = millis(friday(6, 30)))
        // Without the engine's ring: tomorrow's 06:30. Snoozed: 06:40 today.
        assertEquals(millis(friday(6, 30).plusDays(1)), AlarmListLogic.nextRing(daily, listOf(work), emptySet(), now))
        assertEquals(millis(friday(6, 40)), AlarmListLogic.nextRing(daily, listOf(work), emptySet(), now, snooze))
        // A one-time alarm: the snooze, not a ring tomorrow (or none for a date that has passed).
        val once = alarm(2, 6, 30)
        assertEquals(millis(friday(6, 40)), AlarmListLogic.nextRing(once, emptyList(), emptySet(), now, snooze))
        val onDate = once.copy(repeat = RepeatRule.Once(LocalDate.of(2026, 11, 27)))
        assertNull(AlarmListLogic.nextRing(onDate, emptyList(), emptySet(), now))
        assertEquals(millis(friday(6, 40)), AlarmListLogic.nextRing(onDate, emptyList(), emptySet(), now, snooze))
        // A smart-wake ring at 06:12 snoozed until 06:35: the 06:30 occurrence is that ring's, it
        // does not ring again.
        val early = AlarmSnooze(until = millis(friday(6, 35)), occurrenceAt = millis(friday(6, 30)))
        assertEquals(millis(friday(6, 35)), AlarmListLogic.nextRing(daily, listOf(work), emptySet(), friday(6, 25), early))
        // The engine cancels the snooze of an alarm switched off or whose group is off; an
        // ended snooze is about to ring as the current ring.
        assertNull(AlarmListLogic.nextRing(daily.copy(enabled = false), listOf(work), emptySet(), now, snooze))
        assertNull(AlarmListLogic.nextRing(daily.copy(groupId = 2), listOf(work, gym), emptySet(), now, snooze))
        assertEquals(millis(friday(6, 30).plusDays(1)), AlarmListLogic.nextRing(daily, listOf(work), emptySet(), friday(6, 41), snooze))
    }

    @Test
    fun `snoozes come from the engine's snoozed alarm rings only`() {
        val alarm = alarm(1, 6, 30)
        fun ring(id: String, kind: RingKind, sourceId: Long, state: RingState, until: Long? = null, check: Long? = null) = ActiveRing(
            ringId = id, kind = kind, sourceId = sourceId, alarm = alarm, occurrenceAt = millis(friday(6, 30)), startedAt = 0L,
            state = state, snoozedUntil = until, awakeCheckDueAt = check,
        )
        val rings = listOf(
            ring("ringing", RingKind.ALARM, 1, RingState.RINGING),
            ring("snoozed", RingKind.ALARM, 2, RingState.SNOOZED, until = millis(friday(6, 40))),
            ring("snoozed-earlier", RingKind.ALARM, 2, RingState.SNOOZED, until = millis(friday(6, 35))),
            // An awake check rings again only if left unanswered (the engine's next alarm skips it too).
            ring("awake", RingKind.ALARM, 3, RingState.AWAKE_CHECK, check = millis(friday(6, 45))),
            ring("timer", RingKind.TIMER, 4, RingState.SNOOZED, until = millis(friday(6, 41))),
            ring("nap", RingKind.NAP, 0, RingState.SNOOZED, until = millis(friday(6, 42))),
            ring("calendar", RingKind.CALENDAR, 5, RingState.SNOOZED, until = millis(friday(6, 43))),
        )
        assertEquals(
            mapOf(2L to AlarmSnooze(millis(friday(6, 35)), millis(friday(6, 30)))),
            AlarmListLogic.snoozes(rings),
        )
        assertEquals(emptyMap<Long, AlarmSnooze>(), AlarmListLogic.snoozes(emptyList()))
    }

    @Test
    fun `the name of a group that is off`() {
        assertEquals("Gym", AlarmListLogic.groupOffName(alarm(1, 6, 0, group = 2), listOf(work, gym)))
        assertNull(AlarmListLogic.groupOffName(alarm(1, 6, 0, group = 1), listOf(work, gym)))
        assertNull(AlarmListLogic.groupOffName(alarm(1, 6, 0), listOf(work, gym)))
        assertNull(AlarmListLogic.groupOffName(alarm(1, 6, 0, group = 99), listOf(work, gym)))
    }

    @Test
    fun `the bedtime reminder belongs to the alarm that ends the night`() {
        val bedtime = BedtimeSettings(enabled = true, time = AlarmTime(22, 30), reminderMinutesBefore = 30)
        val morning = alarm(1, 6, 30).copy(repeat = RepeatRule.Weekly(IsoDays.ALL))
        val ring = millis(friday(6, 30).plusDays(1))
        fun reminder(settings: BedtimeSettings = bedtime, alarms: List<Alarm> = listOf(morning), at: Long = ring) =
            AlarmListLogic.bedtimeReminderFor(settings, morning, at, alarms, emptyList(), emptySet(), bangkok)

        // Saturday 06:30 ends the night that starts with Friday's 22:30 bedtime: reminder at 22:00.
        assertEquals(millis(friday(22)), reminder())
        assertEquals(millis(friday(22, 30)), reminder(bedtime.copy(reminderMinutesBefore = 0)))
        assertNull(reminder(bedtime.copy(enabled = false)))
        // No bedtime on Fridays (and Saturday's is after the ring): no reminder.
        assertNull(reminder(bedtime.copy(days = setOf(1, 2, 3, 4, 7))))
        // A bedtime after midnight belongs to the day it falls on.
        assertEquals(millis(friday(0, 45).plusDays(1)), reminder(bedtime.copy(time = AlarmTime(1, 15))))
        // Another alarm rings first (05:00): that one ends the night.
        val early = alarm(2, 5, 0).copy(repeat = RepeatRule.Weekly(IsoDays.ALL))
        assertNull(reminder(alarms = listOf(morning, early)))
        // An alarm switched off does not.
        assertEquals(millis(friday(22)), reminder(alarms = listOf(morning, early.copy(enabled = false))))
        // A ring more than 18 hours after the bedtime is not that night's (Saturday 17:00).
        assertNull(reminder(at = millis(friday(17).plusDays(1))))
    }
}
