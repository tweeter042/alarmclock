package io.github.tweeter042.alarmclock.core.model

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngineHooks
import io.github.tweeter042.alarmclock.core.model.engine.IntegrityReport
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.entity.CalendarChoiceState
import io.github.tweeter042.alarmclock.core.model.entity.CalendarIdentity
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.restoredFrom
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.service.Briefing
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.service.PhoneClockControl
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeConnection
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.model.service.WatchTimers
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.model.settings.HolidaySettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Members and fields added after the first release: stored JSON of older builds still decodes, and
 * implementations written before (fakes in every module) get sensible defaults.
 */
class ContractAdditionsTest {

    // --- stored data ------------------------------------------------------------------------------

    @Test fun alarmsStoredByOlderBuildsDoNotDeleteThemselves() {
        val old = """{"id":4,"enabled":true,"time":{"hour":6,"minute":0},"label":"Old"}"""
        val alarm = ModelJson.decodeFromString(Alarm.serializer(), old)
        assertEquals(4L, alarm.id)
        assertFalse(alarm.deleteAfterDismiss)
        val oneShot = alarm.copy(deleteAfterDismiss = true)
        assertEquals(oneShot, ModelJson.decodeFromString(Alarm.serializer(), ModelJson.encodeToString(Alarm.serializer(), oneShot)))
        assertFalse("templates never delete themselves", AppSettings().alarmDefaults.deleteAfterDismiss)
    }

    @Test fun calendarChoicesStoredByOlderBuildsAreThisPhonesWithoutIdentities() {
        val rule = ModelJson.decodeFromString(CalendarAlarmRule.serializer(), """{"id":4,"name":"Work","calendarIds":[7]}""")
        assertEquals(listOf(7L), rule.calendarIds)
        assertEquals(emptyList<CalendarIdentity>(), rule.calendars)
        assertEquals(CalendarChoiceState.OK, rule.calendarState)
        val settings = ModelJson.decodeFromString(AppSettings.serializer(), """{"holidays":{"calendarIds":[9],"lastCalendarImportAt":5}}""")
        assertEquals(listOf(9L), settings.holidays.calendarIds)
        assertEquals(CalendarChoiceState.OK, settings.holidays.calendarState)
        assertEquals("", settings.deviceId)

        val withIdentity = rule.copy(calendars = listOf(CalendarIdentity(7, "com.google", "me@gmail.com", "team@group.calendar.google.com", "Work")))
        assertEquals(withIdentity, ModelJson.decodeFromString(CalendarAlarmRule.serializer(), ModelJson.encodeToString(CalendarAlarmRule.serializer(), withIdentity)))
    }

    @Test fun restoredCalendarChoicesAreFoundAgainOrMatchEveryCalendar() {
        val identity = CalendarIdentity(7, "com.google", "me@gmail.com", "team@group.calendar.google.com", "Work")
        val rule = CalendarAlarmRule(id = 1, calendarIds = listOf(7), calendars = listOf(identity))
        // Another phone (or one that does not say): its ids are not used until found again.
        assertEquals(rule.copy(calendarIds = emptyList(), calendarState = CalendarChoiceState.RESTORED), rule.restoredFrom(samePhone = false))
        assertEquals(rule.copy(calendarState = CalendarChoiceState.RESTORED), rule.restoredFrom(samePhone = true))
        // Saved without identities: only its own phone knows what the ids name.
        val legacy = CalendarAlarmRule(id = 2, calendarIds = listOf(7))
        assertEquals(legacy.copy(calendarIds = emptyList(), calendarState = CalendarChoiceState.CHOOSE_AGAIN), legacy.restoredFrom(samePhone = false))
        assertEquals(legacy, legacy.restoredFrom(samePhone = true))
        assertEquals(CalendarAlarmRule(id = 3), CalendarAlarmRule(id = 3).restoredFrom(samePhone = false))

        val holidays = HolidaySettings(calendarIds = listOf(9), calendars = listOf(identity.copy(id = 9)))
        assertEquals(holidays.copy(calendarIds = emptyList(), calendarState = CalendarChoiceState.RESTORED), holidays.restoredFrom(samePhone = false))
        assertEquals(HolidaySettings(calendarState = CalendarChoiceState.CHOOSE_AGAIN), HolidaySettings(calendarIds = listOf(9)).restoredFrom(samePhone = false))
        assertEquals(HolidaySettings(), HolidaySettings().restoredFrom(samePhone = false))
    }

    @Test fun calendarsListedByOlderSourcesHaveNoAccountDetails() {
        val info = CalendarInfo(1, "Work", "me@gmail.com", 0, looksLikeHolidays = false)
        assertEquals("", info.accountType)
        assertEquals("", info.ownerAccount)
    }

    @Test fun theFallAsleepTimeIsPartOfTheSettingsDocument() {
        val old = ModelJson.decodeFromString(AppSettings.serializer(), """{"bedtime":{"enabled":true,"sleepGoalMinutes":420}}""")
        assertEquals(BedtimeSettings.DEFAULT_FALL_ASLEEP_MINUTES, old.bedtime.fallAsleepMinutes)
        assertEquals(15, old.bedtime.fallAsleepMinutes)
        val saved = old.copy(bedtime = old.bedtime.copy(fallAsleepMinutes = 25))
        assertEquals(25, ModelJson.decodeFromString(AppSettings.serializer(), ModelJson.encodeToString(AppSettings.serializer(), saved)).bedtime.fallAsleepMinutes)
        assertEquals(0..60, BedtimeSettings.FALL_ASLEEP_MINUTES_RANGE)
        assertEquals(60, BedtimeSettings(fallAsleepMinutes = 500).validFallAsleepMinutes)
        assertEquals(0, BedtimeSettings(fallAsleepMinutes = -5).validFallAsleepMinutes)
        assertEquals(30, BedtimeSettings(fallAsleepMinutes = 30).validFallAsleepMinutes)
    }

    @Test fun aStopwatchStoredByAnOlderBuildHasNoChangeTime() {
        val old = ModelJson.decodeFromString(StopwatchState.serializer(), """{"running":true,"startedAt":5,"accumulatedMs":10,"laps":[3]}""")
        assertEquals(StopwatchState(running = true, startedAt = 5, accumulatedMs = 10, laps = listOf(3), updatedAt = 0L), old)
        val saved = old.copy(updatedAt = 99)
        assertEquals(saved, ModelJson.decodeFromString(StopwatchState.serializer(), ModelJson.encodeToString(StopwatchState.serializer(), saved)))
    }

    @Test fun aWatchTimerLongPastItsEndIsStale() {
        val running = TimerModel(id = 1, durationMs = 60_000, state = TimerState.RUNNING, endAt = 1_000_000)
        assertFalse(WatchTimers.isStale(running, now = 1_000_000 + WatchTimers.STALE_AFTER_END_MILLIS))
        assertTrue(WatchTimers.isStale(running, now = 1_000_001 + WatchTimers.STALE_AFTER_END_MILLIS))
        assertFalse("ringing is what the watch said", WatchTimers.isStale(running.copy(state = TimerState.RINGING), now = 9_000_000))
        assertFalse(WatchTimers.isStale(running.copy(state = TimerState.PAUSED, endAt = null), now = 9_000_000))
        assertFalse(WatchTimers().connected)
    }

    @Test fun briefingsSayWhetherTheCalendarWasReadable() {
        assertTrue(Briefing("", null, emptyList(), null, emptyList()).eventsAvailable)
        assertFalse(Briefing("", null, emptyList(), null, emptyList(), eventsAvailable = false).eventsAvailable)
    }

    // --- default implementations ------------------------------------------------------------------

    private fun ring(id: String, state: RingState = RingState.RINGING) =
        ActiveRing(ringId = id, kind = RingKind.ALARM, sourceId = 1, alarm = Alarm(id = 1), occurrenceAt = 10, startedAt = 10, state = state)

    /** An engine written before the additions: only the original members. */
    private class OldEngine(initial: ActiveRing?) : AlarmEngine {
        val active = MutableStateFlow(initial)
        val snoozed = mutableListOf<String>()
        override val activeRing: StateFlow<ActiveRing?> = active
        override val nextAlarm: StateFlow<NextAlarm?> = MutableStateFlow(null)
        override suspend fun rescheduleAll(reason: String) = Unit
        override suspend fun nextOccurrenceOf(alarmId: Long): Long? = null
        override suspend fun skipNext(alarmId: Long) = Unit
        override suspend fun clearSkip(alarmId: Long) = Unit
        override suspend fun dismissUpcoming(alarmId: Long) = Unit
        override suspend fun startNap(minutes: Int, template: Alarm?): Long = 0L
        override suspend fun testRing(alarm: Alarm, delaySeconds: Int) = Unit
        override suspend fun snooze(ringId: String): Boolean {
            snoozed += ringId
            return true
        }
        override suspend fun dismiss(ringId: String, outcome: RingOutcome) = Unit
        override suspend fun startMission(ringId: String) = Unit
        override fun onMissionInteraction(ringId: String) = Unit
        override suspend fun completeMission(ringId: String) = Unit
        override suspend fun abandonMission(ringId: String) = Unit
        override suspend fun confirmAwake(ringId: String) = Unit
        override suspend fun scheduleTimer(timerId: Long, endAt: Long) = Unit
        override suspend fun cancelTimer(timerId: Long) = Unit
        override suspend fun triggerNow(kind: RingKind, sourceId: Long, alarm: Alarm) = Unit
        override suspend fun integrityReport(repair: Boolean) = IntegrityReport(0, 0, emptyList(), false, true, 0)
    }

    @Test fun olderEnginesExposeTheirCurrentRingAsTheOnlyRing() = runTest {
        val engine = OldEngine(ring("a"))
        assertEquals(listOf(ring("a")), engine.observeRings().first())
        assertEquals(ring("a"), engine.ring("a"))
        assertNull(engine.ring("b"))
        assertEquals(ring("a"), engine.observeRing("a").first())
        assertNull(engine.observeRing("b").first())

        engine.active.value = null
        assertEquals(emptyList<ActiveRing>(), engine.observeRings().first())
        assertNull(engine.observeRing("a").first())
    }

    @Test fun olderEnginesSnoozeWithTheirOwnLengthAndIgnoreTheRest() = runTest {
        val engine = OldEngine(ring("a"))
        assertTrue(engine.snooze("a", 10))
        assertEquals(listOf("a"), engine.snoozed)
        engine.reannounceRing("a")
        engine.stopSunrise(alarmId = 1, occurrenceAt = 10)
        object : AlarmEngineHooks {}.onSunriseStopped(alarmId = 1, occurrenceAt = 10)
    }

    @Test fun olderWearBridgesDoNotConfirmRinging() = runTest {
        val bridge = object : WearBridge {
            override val nodes: Flow<List<WearNode>> = flowOf(emptyList())
            override suspend fun refreshNodes(): List<WearNode> = emptyList()
            override suspend fun syncAlarms(alarms: List<Alarm>, next: NextAlarm?) = Unit
            override suspend fun syncAppearance(themeId: ThemeId, paletteId: String, dark: Boolean) = Unit
            override suspend fun ringStarted(ring: ActiveRing) = Unit
            override suspend fun ringSnoozed(ringId: String, until: Long) = Unit
            override suspend fun ringStopped(ringId: String, outcome: RingOutcome) = Unit
            override suspend fun startSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long) = Unit
        }
        assertFalse(bridge.confirmsRinging)
        assertEquals(emptyList<String>(), bridge.watchRinging().toList())
        // No watch timers and nobody to ask.
        assertEquals(listOf(WatchTimers()), bridge.watchTimers().toList())
        assertFalse(bridge.sendWatchTimerAction(timerId = 1, action = RemoteTimerAction.PAUSE))
    }

    @Test fun withoutTheClockFeatureTheWatchChangesNothingOnThePhone() = runTest {
        RemoteTimerAction.entries.forEach { assertFalse(PhoneClockControl.None.applyTimerAction(1, it)) }
        assertFalse(PhoneClockControl.None.adoptStopwatch(StopwatchState(running = true, startedAt = 1, updatedAt = 2)))
        assertFalse(object : PhoneClockControl {}.adoptStopwatch(StopwatchState()))
    }

    @Test fun olderSmartHomeControllersReportTheirConnectionFromTheSetupAlone() = runTest {
        fun controller(configured: Boolean) = object : SmartHomeController {
            override val isConfigured: Flow<Boolean> = flowOf(configured)
            override suspend fun testConnection(): Result<Unit> = Result.success(Unit)
            override suspend fun devices(): Result<List<SmartDevice>> = Result.success(emptyList())
            override suspend fun scenes(): Result<List<SmartScene>> = Result.success(emptyList())
            override suspend fun runScene(sceneId: String): Result<Unit> = Result.success(Unit)
            override suspend fun setSwitch(deviceIds: List<String>, on: Boolean): Result<Unit> = Result.success(Unit)
            override suspend fun setLevel(deviceIds: List<String>, percent: Int): Result<Unit> = Result.success(Unit)
            override suspend fun setColorTemperature(deviceIds: List<String>, kelvin: Int): Result<Unit> = Result.success(Unit)
        }
        assertEquals(SmartHomeConnection.CONNECTED, controller(configured = true).connection.first())
        assertEquals(SmartHomeConnection.NOT_SET_UP, controller(configured = false).connection.first())
    }

    @Test fun errorsWrittenBeforeMayPassByThemselves() {
        // The health check reports such failures as warnings, never as "connect again".
        val older = object : Exception("backup folder gone"), LocalizedError {
            override val messageRes: Int = 1
        }
        assertFalse(older.needsUserAction)
    }
}
