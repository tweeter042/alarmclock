package io.github.tweeter042.alarmclock.feature.widgets.model

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NextAlarmMapperTest {
    private val clock = TestClock() // Sunday 29 Nov 2026 22:30, Bangkok
    private val tomorrow7 = clock.at(LocalDate.of(2026, 11, 30), 7, 0)
    private val daily = Alarm(id = 1, time = AlarmTime(7, 0), label = "Work", repeat = RepeatRule.Weekly(IsoDays.ALL))

    private fun map(next: NextAlarm?, alarms: List<Alarm> = listOf(daily), ring: ActiveRing? = null) =
        NextAlarmMapper.map(next, alarms, ring, clock.now, clock.zone)

    @Test
    fun `no next alarm`() {
        assertEquals(NextAlarmDisplay.None, map(null))
    }

    @Test
    fun `a repeating alarm can be skipped`() {
        val display = map(NextAlarm(RingKind.ALARM, 1, tomorrow7, "Work")) as NextAlarmDisplay.Upcoming
        assertEquals(AlarmTime(7, 0), display.time)
        assertEquals("Work", display.label)
        assertEquals(SkipAction.SKIP, display.skip)
        assertEquals(tomorrow7 - clock.now, display.remainingMillis)
        assertFalse(display.snoozed)
        assertNull(display.skippedEarlier)
    }

    @Test
    fun `a one-time alarm is turned off instead`() {
        val once = daily.copy(repeat = RepeatRule.Once())
        val display = map(NextAlarm(RingKind.ALARM, 1, tomorrow7, ""), listOf(once)) as NextAlarmDisplay.Upcoming
        assertEquals(SkipAction.TURN_OFF, display.skip)
        assertEquals("Work", display.label)
    }

    @Test
    fun `naps, calendar alarms and unknown alarms have no skip`() {
        assertEquals(SkipAction.NONE, (map(NextAlarm(RingKind.NAP, 1_000, clock.now + 600_000L, "")) as NextAlarmDisplay.Upcoming).skip)
        assertEquals(SkipAction.NONE, (map(NextAlarm(RingKind.CALENDAR, 3, tomorrow7, "Meeting")) as NextAlarmDisplay.Upcoming).skip)
        assertEquals(SkipAction.NONE, (map(NextAlarm(RingKind.ALARM, 42, tomorrow7, "")) as NextAlarmDisplay.Upcoming).skip)
    }

    @Test
    fun `the end of a snooze is shown as snoozed without skip`() {
        val snoozeEnd = clock.now + 300_000L
        val ring = ActiveRing("r", RingKind.ALARM, 1, daily, clock.now, clock.now, state = RingState.SNOOZED, snoozedUntil = snoozeEnd)
        val display = map(NextAlarm(RingKind.ALARM, 1, snoozeEnd, "Work"), ring = ring) as NextAlarmDisplay.Upcoming
        assertTrue(display.snoozed)
        assertEquals(SkipAction.NONE, display.skip)
    }

    @Test
    fun `a skip on an earlier alarm is offered for undo`() {
        val skippedAt = clock.at(LocalDate.of(2026, 11, 30), 6, 0)
        val early = Alarm(id = 2, time = AlarmTime(6, 0), repeat = RepeatRule.Weekly(IsoDays.ALL), skippedOccurrenceAt = skippedAt)
        val display = map(NextAlarm(RingKind.ALARM, 1, tomorrow7, "Work"), listOf(daily, early)) as NextAlarmDisplay.Upcoming
        assertEquals(SkippedRing(2, skippedAt, AlarmTime(6, 0)), display.skippedEarlier)
    }

    @Test
    fun `skips after the next alarm or of alarms that are off are ignored`() {
        val later = Alarm(id = 2, time = AlarmTime(8, 0), skippedOccurrenceAt = tomorrow7 + 3_600_000L)
        val off = Alarm(id = 3, enabled = false, time = AlarmTime(6, 0), skippedOccurrenceAt = tomorrow7 - 3_600_000L)
        val display = map(NextAlarm(RingKind.ALARM, 1, tomorrow7, "Work"), listOf(daily, later, off)) as NextAlarmDisplay.Upcoming
        assertNull(display.skippedEarlier)
    }

    @Test
    fun `a stale trigger is not shown`() {
        assertEquals(NextAlarmDisplay.None, map(NextAlarm(RingKind.ALARM, 1, clock.now - 120_000L, "")))
    }
}

class AlarmToggleMapperTest {
    @Test
    fun `alarms in the alarm list's order, at most six`() {
        val alarms = (1..8).map { Alarm(id = it.toLong(), time = AlarmTime(it % 3 + 5, it), label = "A$it") }
        val list = AlarmToggleMapper.map(alarms, emptyList(), now = 0L)
        assertEquals(6, list.items.size)
        assertEquals(2, list.hiddenCount)
        val minutes = list.items.map { it.time.minuteOfDay }
        assertEquals(minutes.sorted(), minutes)
    }

    @Test
    fun `group off and pending skips are flagged`() {
        val groups = listOf(AlarmGroup(id = 1, name = "Work", enabled = false))
        val alarms = listOf(
            Alarm(id = 1, time = AlarmTime(6, 0), groupId = 1),
            Alarm(id = 2, time = AlarmTime(7, 0), skippedOccurrenceAt = 5_000L),
            Alarm(id = 3, time = AlarmTime(8, 0), enabled = false, groupId = 1),
        )
        val items = AlarmToggleMapper.map(alarms, groups, now = 1_000L).items
        assertTrue(items[0].silencedByGroup)
        assertTrue(items[1].skipPending)
        assertFalse(items[2].silencedByGroup)
        assertTrue(AlarmToggleMapper.map(emptyList(), groups, 0L).isEmpty)
    }
}

class TimerWidgetMapperTest {
    @Test
    fun `active timers ringing first, presets in order`() {
        val timers = listOf(
            TimerModel(id = 1, durationMs = 60_000L, state = TimerState.PAUSED, remainingMs = 30_000L),
            TimerModel(id = 2, durationMs = 60_000L, state = TimerState.RUNNING, endAt = 50_000L),
            TimerModel(id = 3, durationMs = 60_000L, state = TimerState.RINGING, endAt = 10_000L),
            TimerModel(id = 4, durationMs = 60_000L, state = TimerState.IDLE),
        )
        val presets = listOf(TimerPreset(id = 1, label = "b", durationMs = 1, sortOrder = 2), TimerPreset(id = 2, label = "a", durationMs = 1, sortOrder = 1))
        val state = TimerWidgetMapper.map(timers, presets)
        assertEquals(listOf(3L, 2L), state.active.map { it.id })
        assertEquals(1, state.activeHidden)
        assertEquals(listOf(2L, 1L), state.presets.map { it.id })
    }

    @Test
    fun `next end of a running timer`() {
        val timers = listOf(
            TimerModel(id = 1, durationMs = 1, state = TimerState.RUNNING, endAt = 9_000L),
            TimerModel(id = 2, durationMs = 1, state = TimerState.RUNNING, endAt = 4_000L),
            TimerModel(id = 3, durationMs = 1, state = TimerState.RUNNING, endAt = 500L),
            TimerModel(id = 4, durationMs = 1, state = TimerState.PAUSED, endAt = 2_000L),
        )
        assertEquals(4_000L, TimerWidgetMapper.nextEnd(timers, now = 1_000L))
        assertNull(TimerWidgetMapper.nextEnd(emptyList(), 0L))
    }
}

class NapOptionsTest {
    @Test
    fun `pending nap`() {
        assertEquals(listOf(10, 20, 30), NapOptions.WIDGET_MINUTES)
        assertEquals(5_000L, NapOptions.pendingNapAt(NextAlarm(RingKind.NAP, 1, 5_000L, ""), now = 1_000L))
        assertNull(NapOptions.pendingNapAt(NextAlarm(RingKind.ALARM, 1, 5_000L, ""), now = 1_000L))
        assertNull(NapOptions.pendingNapAt(NextAlarm(RingKind.NAP, 1, 500L, ""), now = 1_000L))
        assertNull(NapOptions.pendingNapAt(null, 0L))
    }
}

class WidgetTicksTest {
    private val minute = 60_000L
    private val clock = TestClock()

    @Test
    fun `countdown changes at every minute boundary of the remaining time`() {
        val trigger = 10_000_000L * minute
        // 7 h 23 min left exactly: the text shows 443 min until 442 min are left.
        val now = trigger - 443 * minute
        assertEquals(trigger - 442 * minute, WidgetTicks.nextCountdownChange(trigger, now))
        // 30 s into the minute (rounded up to 443): still changes at 442 min left.
        assertEquals(trigger - 442 * minute, WidgetTicks.nextCountdownChange(trigger, now + 30_000L))
    }

    @Test
    fun `from one day on only the hours count`() {
        val trigger = 10_000_000L * minute
        val now = trigger - (25 * 60 + 30) * minute // 1 day 1 h 30 min: shows "1 day 1 h"
        assertEquals(trigger - (25 * 60 - 1) * minute, WidgetTicks.nextCountdownChange(trigger, now))
        val exactDay = trigger - 24 * 60 * minute // "1 day" until 23 h 59 min are left
        assertEquals(trigger - (24 * 60 - 1) * minute, WidgetTicks.nextCountdownChange(trigger, exactDay))
    }

    @Test
    fun `last minute and past triggers`() {
        val trigger = 10_000_000L * minute
        assertEquals(trigger, WidgetTicks.nextCountdownChange(trigger, trigger - 20_000L))
        assertEquals(trigger - minute + 1, WidgetTicks.nextCountdownChange(trigger, trigger - minute))
        assertNull(WidgetTicks.nextCountdownChange(trigger, trigger))
    }

    @Test
    fun `next midnight in the zone`() {
        assertEquals(clock.at(LocalDate.of(2026, 11, 30), 0, 0), WidgetTicks.nextMidnight(clock.now, clock.zone))
    }

    @Test
    fun `next tick is the earliest need plus a margin`() {
        val now = clock.now
        val trigger = now + 90 * minute + 30_000L
        val countdown = WidgetTicks.nextCountdownChange(trigger, now)!!
        assertEquals(countdown + WidgetTicks.MARGIN_MILLIS, WidgetTicks.nextTick(now, clock.zone, trigger, dates = true, timerEnd = null, everyMinute = false))
        assertEquals(now + 5_000L + WidgetTicks.MARGIN_MILLIS, WidgetTicks.nextTick(now, clock.zone, trigger, dates = true, timerEnd = now + 5_000L, everyMinute = false))
        assertEquals(WidgetTicks.nextMinute(now) + WidgetTicks.MARGIN_MILLIS, WidgetTicks.nextTick(now, clock.zone, null, dates = true, timerEnd = null, everyMinute = true))
        assertEquals(WidgetTicks.nextMidnight(now, clock.zone) + WidgetTicks.MARGIN_MILLIS, WidgetTicks.nextTick(now, clock.zone, null, dates = true, timerEnd = null, everyMinute = false))
        assertNull(WidgetTicks.nextTick(now, clock.zone, null, dates = false, timerEnd = null, everyMinute = false))
    }

    @Test
    fun `ticks are never sooner than a second`() {
        val now = clock.now
        assertEquals(now + 1_000L, WidgetTicks.nextTick(now, clock.zone, null, dates = false, timerEnd = now + 10L, everyMinute = false))
    }
}
