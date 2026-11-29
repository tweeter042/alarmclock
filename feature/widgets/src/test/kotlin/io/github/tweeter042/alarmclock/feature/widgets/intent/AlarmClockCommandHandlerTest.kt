package io.github.tweeter042.alarmclock.feature.widgets.intent

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationConfig
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeTimerRepository
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestClock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmClockCommandHandlerTest {

    private val clock = TestClock() // Sunday 29 Nov 2026, 22:30 Bangkok
    private val defaults = Alarm(
        sound = SoundConfig(source = SoundSource.BuiltIn("marimba"), volumePercent = 70),
        vibration = VibrationConfig(enabled = false),
    )
    private val alarms = FakeAlarmRepository()
    private val timers = FakeTimerRepository()
    private val settings = FakeSettingsRepository(AppSettings(alarmDefaults = defaults))
    private val engine = FakeAlarmEngine(alarms, clock, timers)
    private var ringtoneTitle: String? = "Morning"
    private val handler = AlarmClockCommandHandler(alarms, timers, settings, engine, now = { clock.now }, ringtoneTitle = { ringtoneTitle })

    private fun setAlarm(
        time: AlarmTime?,
        label: String = "",
        days: Set<Int> = emptySet(),
        ringtone: RingtoneRequest = RingtoneRequest.Default,
        vibrate: Boolean? = null,
        skipUi: Boolean = true,
    ) = AlarmClockCommand.SetAlarm(time, label, days, ringtone, vibrate, skipUi)

    // --- SET_ALARM ------------------------------------------------------------------------------

    @Test
    fun `creates an enabled alarm from the alarm defaults`() = runTest {
        val result = handler.handle(setAlarm(AlarmTime(7, 0), label = "Work", days = IsoDays.WEEKDAYS))
        val alarm = alarms.getAlarms().single()
        assertTrue(alarm.enabled)
        assertEquals(AlarmTime(7, 0), alarm.time)
        assertEquals("Work", alarm.label)
        assertEquals(RepeatRule.Weekly(IsoDays.WEEKDAYS), alarm.repeat)
        assertEquals(defaults.sound, alarm.sound)
        assertEquals(defaults.vibration, alarm.vibration)
        assertTrue(result.success)
        val message = result.message as AlarmClockMessage.AlarmSet
        assertEquals(alarm.id, message.alarmId)
        assertFalse(message.reused)
        // Monday 30 November 07:00
        assertEquals(clock.at(java.time.LocalDate.of(2026, 11, 30), 7, 0), message.ringsAt)
        assertNull(result.open)
    }

    @Test
    fun `without skip ui the editor of the new alarm opens`() = runTest {
        val result = handler.handle(setAlarm(AlarmTime(6, 15), skipUi = false))
        assertEquals(OpenScreen.AlarmEditor(alarms.getAlarms().single().id), result.open)
    }

    @Test
    fun `without a time the new-alarm editor opens and nothing is created`() = runTest {
        val result = handler.handle(setAlarm(null, skipUi = true))
        assertEquals(OpenScreen.NewAlarm, result.open)
        assertTrue(alarms.getAlarms().isEmpty())
    }

    @Test
    fun `an identical alarm is switched on again instead of duplicated`() = runTest {
        alarms.upsert(Alarm(id = 5, enabled = false, time = AlarmTime(7, 0), label = "work", repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS), skippedOccurrenceAt = 123L))
        val result = handler.handle(setAlarm(AlarmTime(7, 0), label = "Work", days = IsoDays.WEEKDAYS))
        val alarm = alarms.getAlarms().single()
        assertEquals(5L, alarm.id)
        assertTrue(alarm.enabled)
        assertNull(alarm.skippedOccurrenceAt)
        assertTrue((result.message as AlarmClockMessage.AlarmSet).reused)
    }

    @Test
    fun `a one-time alarm set without the ui deletes itself after ringing`() = runTest {
        handler.handle(setAlarm(AlarmTime(7, 0), skipUi = true))
        val alarm = alarms.getAlarms().single()
        assertEquals(RepeatRule.Once(), alarm.repeat)
        assertTrue(alarm.deleteAfterDismiss)
    }

    @Test
    fun `repeating alarms and alarms shown in the editor are kept after ringing`() = runTest {
        // Even a template that asks for it: only a one-time alarm set without the UI deletes itself.
        settings.state.value = AppSettings(alarmDefaults = defaults.copy(deleteAfterDismiss = true))
        handler.handle(setAlarm(AlarmTime(7, 0), days = IsoDays.WEEKDAYS, skipUi = true))
        handler.handle(setAlarm(AlarmTime(8, 0), skipUi = false))
        val byTime = alarms.getAlarms().associateBy { it.time }
        assertFalse(byTime.getValue(AlarmTime(7, 0)).deleteAfterDismiss)
        assertFalse(byTime.getValue(AlarmTime(8, 0)).deleteAfterDismiss)
    }

    @Test
    fun `an alarm that is switched on again keeps whether it deletes itself`() = runTest {
        alarms.upsert(Alarm(id = 5, enabled = false, time = AlarmTime(7, 0), deleteAfterDismiss = false))
        alarms.upsert(Alarm(id = 6, enabled = false, time = AlarmTime(8, 0), deleteAfterDismiss = true))
        handler.handle(setAlarm(AlarmTime(7, 0), skipUi = true))
        handler.handle(setAlarm(AlarmTime(8, 0), skipUi = false))
        assertEquals(listOf(5L, 6L), alarms.getAlarms().map { it.id })
        assertFalse(alarms.getAlarm(5)!!.deleteAfterDismiss)
        assertTrue(alarms.getAlarm(6)!!.deleteAfterDismiss)
        assertTrue(alarms.getAlarms().all { it.enabled })
    }

    @Test
    fun `different days or label make a new alarm`() = runTest {
        alarms.upsert(Alarm(id = 5, time = AlarmTime(7, 0), label = "Work", repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS)))
        handler.handle(setAlarm(AlarmTime(7, 0), label = "Work", days = IsoDays.WEEKEND))
        handler.handle(setAlarm(AlarmTime(7, 0), label = "Gym", days = IsoDays.WEEKDAYS))
        assertEquals(3, alarms.getAlarms().size)
    }

    @Test
    fun `an identical alarm in a group that is off is not reused`() = runTest {
        alarms.upsertGroup(AlarmGroup(id = 1, name = "Holidays", enabled = false))
        alarms.upsert(Alarm(id = 5, time = AlarmTime(7, 0), groupId = 1))
        handler.handle(setAlarm(AlarmTime(7, 0)))
        val created = alarms.getAlarms().single { it.id != 5L }
        assertNull(created.groupId)
        assertTrue(created.enabled)
    }

    @Test
    fun `silent rings vibrate only and vibrates unless told not to`() = runTest {
        handler.handle(setAlarm(AlarmTime(7, 0), ringtone = RingtoneRequest.Silent))
        val alarm = alarms.getAlarms().single()
        assertTrue(alarm.sound.vibrateOnly)
        assertTrue(alarm.vibration.enabled)
    }

    @Test
    fun `vibrate extra overrides the defaults`() = runTest {
        handler.handle(setAlarm(AlarmTime(7, 0), vibrate = true))
        assertTrue(alarms.getAlarms().single().vibration.enabled)
    }

    @Test
    fun `a readable ringtone becomes the alarm sound`() = runTest {
        handler.handle(setAlarm(AlarmTime(7, 0), ringtone = RingtoneRequest.Uri("content://media/internal/audio/media/7")))
        assertEquals(SoundSource.SystemRingtone("content://media/internal/audio/media/7", "Morning"), alarms.getAlarms().single().sound.source)
    }

    @Test
    fun `an unreadable ringtone falls back to the default sound`() = runTest {
        ringtoneTitle = null
        handler.handle(setAlarm(AlarmTime(7, 0), ringtone = RingtoneRequest.Uri("content://nowhere/1")))
        assertEquals(defaults.sound, alarms.getAlarms().single().sound)
    }

    // --- SET_TIMER ------------------------------------------------------------------------------

    @Test
    fun `starts a new timer and schedules it`() = runTest {
        val result = handler.handle(AlarmClockCommand.SetTimer(lengthSeconds = 300, label = "Tea", skipUi = false))
        val timer = timers.timersState.value.single()
        assertEquals(TimerState.RUNNING, timer.state)
        assertEquals(300_000L, timer.durationMs)
        assertEquals(clock.now + 300_000L, timer.endAt)
        assertEquals("Tea", timer.label)
        assertTrue("scheduleTimer:${timer.id}@${clock.now + 300_000L}" in engine.calls)
        assertEquals(OpenScreen.Timers, result.open)
        assertEquals(AlarmClockMessage.TimerStarted(timer.id, 300_000L, "Tea"), result.message)
    }

    @Test
    fun `an identical idle timer is started instead of a new one`() = runTest {
        timers.upsert(TimerModel(id = 3, label = "tea", durationMs = 300_000L, state = TimerState.IDLE))
        handler.handle(AlarmClockCommand.SetTimer(lengthSeconds = 300, label = "Tea", skipUi = true))
        val timer = timers.timersState.value.single()
        assertEquals(3L, timer.id)
        assertEquals(TimerState.RUNNING, timer.state)
    }

    @Test
    fun `no length opens the timer screen`() = runTest {
        val result = handler.handle(AlarmClockCommand.SetTimer(null, "", skipUi = true))
        assertEquals(OpenScreen.Timers, result.open)
        assertTrue(timers.timersState.value.isEmpty())
    }

    // --- SHOW -----------------------------------------------------------------------------------

    @Test
    fun `show screens`() = runTest {
        assertEquals(OpenScreen.AlarmList, handler.handle(AlarmClockCommand.ShowAlarms).open)
        assertEquals(OpenScreen.Timers, handler.handle(AlarmClockCommand.ShowTimers).open)
    }

    // --- DISMISS_ALARM --------------------------------------------------------------------------

    private fun ringing(alarm: Alarm, kind: RingKind = RingKind.ALARM, state: RingState = RingState.RINGING) =
        ActiveRing(ringId = "r1", kind = kind, sourceId = alarm.id, alarm = alarm, occurrenceAt = clock.now, startedAt = clock.now, state = state)

    @Test
    fun `dismisses the ringing alarm`() = runTest {
        val alarm = Alarm(id = 1, time = AlarmTime(22, 30))
        engine.ring.value = ringing(alarm)
        val result = handler.handle(AlarmClockCommand.DismissAlarm(AlarmSearch.Unspecified))
        assertTrue("dismiss:r1" in engine.calls)
        assertEquals(AlarmClockMessage.AlarmsDismissed(1, AlarmTime(22, 30)), result.message)
    }

    @Test
    fun `a ringing alarm with a mission is not dismissed`() = runTest {
        val alarm = Alarm(id = 1, missions = listOf(MissionConfig(type = MissionType.MATH)))
        engine.ring.value = ringing(alarm)
        val result = handler.handle(AlarmClockCommand.DismissAlarm(AlarmSearch.Next))
        assertFalse(result.success)
        assertEquals(AlarmClockMessage.MissionRequired, result.message)
        assertTrue(engine.calls.none { it.startsWith("dismiss") })
    }

    @Test
    fun `the only upcoming alarm within a day is dismissed in advance`() = runTest {
        alarms.upsert(Alarm(id = 1, time = AlarmTime(7, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        val result = handler.handle(AlarmClockCommand.DismissAlarm(AlarmSearch.Unspecified))
        assertTrue("dismissUpcoming:1" in engine.calls)
        assertEquals(AlarmClockMessage.AlarmsDismissed(1, AlarmTime(7, 0)), result.message)
    }

    @Test
    fun `alarms more than a day away are not dismissed`() = runTest {
        // Wednesday only: about 2.5 days away.
        alarms.upsert(Alarm(id = 1, time = AlarmTime(7, 0), repeat = RepeatRule.Weekly(setOf(IsoDays.WEDNESDAY))))
        val result = handler.handle(AlarmClockCommand.DismissAlarm(AlarmSearch.Next))
        assertEquals(AlarmClockMessage.TooFarAhead(AlarmTime(7, 0)), result.message)
        assertTrue(engine.calls.none { it.startsWith("dismissUpcoming") })
    }

    @Test
    fun `several matches open the list to choose`() = runTest {
        alarms.upsert(Alarm(id = 1, time = AlarmTime(6, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        alarms.upsert(Alarm(id = 2, time = AlarmTime(7, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        val result = handler.handle(AlarmClockCommand.DismissAlarm(AlarmSearch.Unspecified))
        assertEquals(AlarmClockMessage.ChooseAlarm(2), result.message)
        assertEquals(OpenScreen.AlarmList, result.open)
    }

    @Test
    fun `next picks the earliest upcoming alarm`() = runTest {
        alarms.upsert(Alarm(id = 1, time = AlarmTime(8, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        alarms.upsert(Alarm(id = 2, time = AlarmTime(6, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        handler.handle(AlarmClockCommand.DismissAlarm(AlarmSearch.Next))
        assertEquals(listOf("dismissUpcoming:2"), engine.calls.filter { it.startsWith("dismissUpcoming") })
    }

    @Test
    fun `label and time searches`() = runTest {
        alarms.upsert(Alarm(id = 1, time = AlarmTime(6, 0), label = "Gym", repeat = RepeatRule.Weekly(IsoDays.ALL)))
        alarms.upsert(Alarm(id = 2, time = AlarmTime(7, 0), label = "Work", repeat = RepeatRule.Weekly(IsoDays.ALL)))
        handler.handle(AlarmClockCommand.DismissAlarm(AlarmSearch.Label("gym")))
        handler.handle(AlarmClockCommand.DismissAlarm(AlarmSearch.Time(7, 0, isPm = false)))
        assertEquals(listOf("dismissUpcoming:1", "dismissUpcoming:2"), engine.calls.filter { it.startsWith("dismissUpcoming") })
    }

    @Test
    fun `all dismisses every alarm within a day and the ringing one`() = runTest {
        alarms.upsert(Alarm(id = 1, time = AlarmTime(22, 30), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        alarms.upsert(Alarm(id = 2, time = AlarmTime(6, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        alarms.upsert(Alarm(id = 3, time = AlarmTime(7, 0), repeat = RepeatRule.Weekly(setOf(IsoDays.FRIDAY))))
        engine.ring.value = ringing(alarms.getAlarm(1)!!)
        val result = handler.handle(AlarmClockCommand.DismissAlarm(AlarmSearch.All))
        assertTrue("dismiss:r1" in engine.calls)
        // The ringing alarm's next ring (tomorrow 22:30) and Friday's alarm are left alone.
        assertEquals(listOf("dismissUpcoming:2"), engine.calls.filter { it.startsWith("dismissUpcoming") })
        assertEquals(AlarmClockMessage.AlarmsDismissed(2, null), result.message)
    }

    @Test
    fun `nothing to dismiss`() = runTest {
        assertEquals(AlarmClockMessage.NothingToDismiss, handler.handle(AlarmClockCommand.DismissAlarm(AlarmSearch.Unspecified)).message)
        alarms.upsert(Alarm(id = 1, enabled = false, time = AlarmTime(7, 0)))
        assertEquals(AlarmClockMessage.NothingToDismiss, handler.handle(AlarmClockCommand.DismissAlarm(AlarmSearch.Next)).message)
    }

    @Test
    fun `a ringing timer is not an alarm to dismiss`() = runTest {
        engine.ring.value = ringing(Alarm(id = 9), kind = RingKind.TIMER)
        handler.handle(AlarmClockCommand.DismissAlarm(AlarmSearch.Unspecified))
        assertTrue(engine.calls.none { it.startsWith("dismiss") })
    }

    // --- SNOOZE_ALARM ---------------------------------------------------------------------------

    @Test
    fun `snoozes the ringing alarm for the length asked for`() = runTest {
        engine.ring.value = ringing(Alarm(id = 1))
        val result = handler.handle(AlarmClockCommand.SnoozeAlarm(minutes = 10))
        assertEquals(listOf("snooze:r1:10"), engine.calls)
        assertTrue(result.success)
        assertEquals(AlarmClockMessage.Snoozed(clock.now + 10 * 60_000L), result.message)
    }

    @Test
    fun `without a length the alarm's own snooze length is used`() = runTest {
        engine.ring.value = ringing(Alarm(id = 1))
        val result = handler.handle(AlarmClockCommand.SnoozeAlarm(minutes = null))
        assertEquals(listOf("snooze:r1"), engine.calls)
        assertEquals(AlarmClockMessage.Snoozed(clock.now + FakeAlarmEngine.OWN_SNOOZE_MINUTES * 60_000L), result.message)
    }

    @Test
    fun `an alarm in its missions can be snoozed for a length`() = runTest {
        engine.ring.value = ringing(Alarm(id = 1), state = RingState.MISSION)
        val result = handler.handle(AlarmClockCommand.SnoozeAlarm(minutes = 1))
        assertEquals(listOf("snooze:r1:1"), engine.calls)
        assertEquals(AlarmClockMessage.Snoozed(clock.now + 60_000L), result.message)
    }

    @Test
    fun `the snooze time is read off the snoozed ring when another alarm takes over`() = runTest {
        engine.ring.value = ringing(Alarm(id = 1))
        engine.nextRingAfterSnooze = ringing(Alarm(id = 2)).copy(ringId = "r2")
        val result = handler.handle(AlarmClockCommand.SnoozeAlarm(minutes = 15))
        assertEquals("r2", engine.activeRing.value?.ringId)
        assertEquals(AlarmClockMessage.Snoozed(clock.now + 15 * 60_000L), result.message)
    }

    @Test
    fun `a refused snooze with a length is reported`() = runTest {
        engine.ring.value = ringing(Alarm(id = 1))
        engine.snoozeAllowed = false
        val result = handler.handle(AlarmClockCommand.SnoozeAlarm(minutes = 20))
        assertEquals(listOf("snooze:r1:20"), engine.calls)
        assertFalse(result.success)
        assertEquals(AlarmClockMessage.SnoozeNotAllowed, result.message)
    }

    @Test
    fun `snooze is a no-op without a ringing alarm and reports a refusal`() = runTest {
        assertEquals(AlarmClockMessage.NothingToSnooze, handler.handle(AlarmClockCommand.SnoozeAlarm(null)).message)
        engine.ring.value = ringing(Alarm(id = 1), state = RingState.SNOOZED)
        assertEquals(AlarmClockMessage.NothingToSnooze, handler.handle(AlarmClockCommand.SnoozeAlarm(null)).message)
        engine.ring.value = ringing(Alarm(id = 1))
        engine.snoozeAllowed = false
        assertEquals(AlarmClockMessage.SnoozeNotAllowed, handler.handle(AlarmClockCommand.SnoozeAlarm(null)).message)
    }

    // --- DISMISS_TIMER --------------------------------------------------------------------------

    @Test
    fun `stops the ringing timers`() = runTest {
        timers.upsert(TimerModel(id = 1, durationMs = 60_000L, state = TimerState.RINGING, endAt = clock.now - 1_000L))
        timers.upsert(TimerModel(id = 2, durationMs = 120_000L, state = TimerState.RINGING, endAt = clock.now - 500L))
        engine.ring.value = ringing(Alarm(), kind = RingKind.TIMER).copy(sourceId = 1)
        val result = handler.handle(AlarmClockCommand.DismissTimers)
        assertTrue("dismiss:r1" in engine.calls)
        assertTrue("cancelTimer:2" in engine.calls)
        assertEquals(TimerState.IDLE, timers.getTimer(2)?.state)
        assertEquals(AlarmClockMessage.TimersDismissed(2), result.message)
    }

    @Test
    fun `no timer ringing`() = runTest {
        assertEquals(AlarmClockMessage.NoTimerRinging, handler.handle(AlarmClockCommand.DismissTimers).message)
    }

    @Test
    fun `invalid requests are reported`() = runTest {
        val result = handler.handle(AlarmClockCommand.Invalid(InvalidReason.INVALID_TIME))
        assertFalse(result.success)
        assertEquals(AlarmClockMessage.Invalid(InvalidReason.INVALID_TIME), result.message)
    }
}
