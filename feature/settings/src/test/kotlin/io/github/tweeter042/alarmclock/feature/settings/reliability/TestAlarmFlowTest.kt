package io.github.tweeter042.alarmclock.feature.settings.reliability

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.alarm.DismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TestAlarmFlowTest {
    private fun ring(id: String, kind: RingKind = RingKind.TEST) = ActiveRing(ringId = id, kind = kind, sourceId = 0, alarm = Alarm(), occurrenceAt = 0, startedAt = 0)

    @Test
    fun startSchedulesTenSecondsAhead() {
        assertEquals(TestAlarmState.Scheduled(11_000L), TestAlarmFlow.start(1_000L))
    }

    @Test
    fun aTestRingThatStartsAndEndsAsksWhetherItRang() {
        var state: TestAlarmState = TestAlarmFlow.start(0L)
        state = TestAlarmFlow.onActiveRing(state, null)
        assertTrue(state is TestAlarmState.Scheduled)
        state = TestAlarmFlow.onActiveRing(state, ring("a"))
        assertEquals(TestAlarmState.Ringing("a"), state)
        state = TestAlarmFlow.onActiveRing(state, ring("a"))
        assertEquals(TestAlarmState.Ringing("a"), state)
        state = TestAlarmFlow.onActiveRing(state, null)
        assertEquals(TestAlarmState.AskResult(observedRing = true), state)
    }

    @Test
    fun aRealAlarmRingingMeanwhileIsNotTheTest() {
        val state = TestAlarmFlow.onActiveRing(TestAlarmFlow.start(0L), ring("b", RingKind.ALARM))
        assertTrue(state is TestAlarmState.Scheduled)
    }

    @Test
    fun anotherRingReplacingTheTestEndsIt() {
        val state = TestAlarmFlow.onActiveRing(TestAlarmState.Ringing("a"), ring("b", RingKind.ALARM))
        assertEquals(TestAlarmState.AskResult(observedRing = true), state)
    }

    @Test
    fun noRingWithinTheGraceTimeStillAsks() {
        val scheduled = TestAlarmFlow.start(0L) as TestAlarmState.Scheduled
        assertEquals(scheduled, TestAlarmFlow.onTick(scheduled, scheduled.ringsAt + 30_000L))
        assertEquals(TestAlarmState.AskResult(observedRing = false), TestAlarmFlow.onTick(scheduled, scheduled.ringsAt + TestAlarmFlow.GRACE_MILLIS))
        assertEquals(TestAlarmState.Idle, TestAlarmFlow.onTick(TestAlarmState.Idle, Long.MAX_VALUE))
    }

    @Test
    fun theTestAlarmIsAPlainPhoneRingWithTheDefaultSound() {
        val defaults = Alarm(
            label = "ignored",
            sound = SoundConfig(source = SoundSource.BuiltIn("marimba"), volumePercent = 60),
            missions = listOf(MissionConfig(MissionType.MATH)),
            dismiss = DismissConfig(ringDurationMinutes = 20, autoAction = AutoAction.SNOOZE, antiCheat = true),
            watch = WatchConfig(mode = WatchRingMode.WATCH_ONLY),
        )
        val test = TestAlarmFlow.testAlarm(defaults, "Test alarm")
        assertEquals("Test alarm", test.label)
        assertEquals(defaults.sound, test.sound)
        assertTrue(test.missions.isEmpty())
        assertFalse(test.snooze.enabled)
        assertEquals(1, test.dismiss.ringDurationMinutes)
        assertEquals(AutoAction.DISMISS, test.dismiss.autoAction)
        assertFalse(test.dismiss.antiCheat)
        // The phone must ring in a test, even if the defaults say "watch only".
        assertEquals(WatchRingMode.PHONE_AND_WATCH, test.watch.mode)
    }
}
