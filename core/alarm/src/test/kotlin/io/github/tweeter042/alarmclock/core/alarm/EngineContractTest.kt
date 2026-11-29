package io.github.tweeter042.alarmclock.core.alarm

import android.app.NotificationManager
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.alarm.engine.TriggerResult
import io.github.tweeter042.alarmclock.core.alarm.notify.EngineChannels
import io.github.tweeter042.alarmclock.core.alarm.notify.NotificationActions
import io.github.tweeter042.alarmclock.core.alarm.notify.NotificationIds
import io.github.tweeter042.alarmclock.core.alarm.ring.AlarmRingService
import io.github.tweeter042.alarmclock.core.alarm.schedule.RequestCodes
import io.github.tweeter042.alarmclock.core.alarm.schedule.TriggerIdentities
import io.github.tweeter042.alarmclock.core.alarm.schedule.TriggerPayload
import io.github.tweeter042.alarmclock.core.alarm.schedule.extraPayload
import io.github.tweeter042.alarmclock.core.alarm.testing.EngineTestRule
import io.github.tweeter042.alarmclock.core.alarm.testing.TestEngineApp
import io.github.tweeter042.alarmclock.core.alarm.testing.TestRingUi
import io.github.tweeter042.alarmclock.core.alarm.testing.eventually
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.PreAlarmKind
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.entity.ScheduledTrigger
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.entity.TriggerKind
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The engine side of the integration-wave contract additions: every ring, custom snooze lengths,
 * re-announcing the ring screen, stopping a sunrise and watch confirmations.
 * (Self-deleting one-time alarms: DeleteAfterDismissTest.)
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestEngineApp::class)
class EngineContractTest {

    @get:Rule
    val rule = EngineTestRule()

    private val app get() = rule.app
    private val clock get() = app.clock
    private val notificationManager get() = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val notifications get() = notificationManager.allNotifications

    private fun weekday(h: Int, m: Int, label: String = "Work") =
        Alarm(time = AlarmTime(h, m), repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS), label = label)

    private fun save(alarm: Alarm): Alarm = runBlocking { app.data.alarms.getAlarm(app.data.alarms.upsert(alarm))!! }

    private fun idleMain() = shadowOf(Looper.getMainLooper()).idle()

    private fun ledger() = runBlocking { app.data.scheduleLedger.all() }

    private fun events() = runBlocking { app.data.events.between(0, Long.MAX_VALUE) }

    private fun DefaultAlarmEngine.rings(): List<ActiveRing> = runBlocking { observeRings().first() }

    private fun DefaultAlarmEngine.ringing(alarm: Alarm): String {
        runBlocking { triggerNow(RingKind.ALARM, alarm.id, alarm) }
        return rings().last { it.sourceId == alarm.id }.ringId
    }

    private fun DefaultAlarmEngine.resumeSnoozed(ringId: String) {
        val entry = ledger().single { it.kind == TriggerKind.SNOOZE_END && it.extraPayload?.ringId == ringId }
        clock.now = entry.triggerAt
        assertEquals(TriggerResult.RESUMED, runBlocking { onRingTrigger(TriggerPayload.of(entry), ringId) })
    }

    // --- every ring -------------------------------------------------------------------------------

    @Test fun everyRingIsObservableNotOnlyTheCurrentOne() {
        val first = save(weekday(9, 0, "First"))
        val second = save(weekday(9, 5, "Second"))
        val engine = rule.startEngine()
        val a = engine.ringing(first)
        val b = engine.ringing(second)
        assertEquals("the current ring first, then the one waiting", listOf(a, b), engine.rings().map { it.ringId })
        assertEquals(a, engine.activeRing.value?.ringId)
        assertEquals(second.id, engine.ring(b)?.sourceId)

        // Two alarms snoozed at once: the later one is still there, with its own state.
        assertTrue(runBlocking { engine.snooze(a) })
        clock.now += 60_000
        assertTrue(runBlocking { engine.snooze(b) })
        val snoozed = engine.rings()
        assertEquals("due first, first", listOf(a, b), snoozed.map { it.ringId })
        assertTrue(snoozed.all { it.state == RingState.SNOOZED })
        assertEquals(a, engine.activeRing.value?.ringId)
        val later = runBlocking { engine.observeRing(b).first() }!!
        assertEquals(clock.now + 5 * 60_000L, later.snoozedUntil)
        assertEquals(later, engine.ring(b))

        // Persisted: a new process sees both.
        val reborn = app.replaceEngine()
        reborn.start()
        runBlocking { reborn.awaitStartup() }
        assertEquals(listOf(a, b), reborn.rings().map { it.ringId })

        runBlocking { reborn.dismiss(b) }
        assertNull(reborn.ring(b))
        assertNull(runBlocking { reborn.observeRing(b).first() })
        assertEquals(listOf(a), reborn.rings().map { it.ringId })
        runBlocking { reborn.dismiss(a) }
        assertEquals(emptyList<ActiveRing>(), reborn.rings())
    }

    // --- custom snooze ------------------------------------------------------------------------------

    @Test fun aCustomSnoozeLengthIsHonouredAndCountsTowardTheMaximum() {
        val alarm = save(weekday(9, 0).copy(snooze = SnoozeConfig(durationMinutes = 5, maxCount = 2)))
        val engine = rule.startEngine()
        val ringId = engine.ringing(alarm)

        assertTrue(runBlocking { engine.snooze(ringId, 12) })
        val snoozed = engine.ring(ringId)!!
        assertEquals(RingState.SNOOZED, snoozed.state)
        assertEquals(clock.now + 12 * 60_000L, snoozed.snoozedUntil)
        assertEquals(snoozed.snoozedUntil, ledger().single { it.kind == TriggerKind.SNOOZE_END }.triggerAt)

        engine.resumeSnoozed(ringId)
        assertTrue("clamped to an hour", runBlocking { engine.snooze(ringId, 500) })
        assertEquals(clock.now + 60 * 60_000L, engine.ring(ringId)?.snoozedUntil)

        engine.resumeSnoozed(ringId)
        assertFalse("two snoozes allowed", runBlocking { engine.snooze(ringId, 5) })
        assertEquals(RingState.RINGING, engine.ring(ringId)?.state)
        assertEquals(2, events().single().snoozeCount)
    }

    @Test fun aCustomSnoozeOfAMissionToSnoozeAlarmIsRefused() {
        val alarm = save(
            weekday(9, 0).copy(
                missions = listOf(MissionConfig(MissionType.MATH)),
                snooze = SnoozeConfig(mode = SnoozeMode.MISSION_TO_SNOOZE),
            ),
        )
        val engine = rule.startEngine()
        val ringId = engine.ringing(alarm)
        assertFalse(runBlocking { engine.snooze(ringId, 10) })
        assertEquals(RingState.RINGING, engine.ring(ringId)?.state)
        // Not remembered: the missions, done to dismiss, dismiss.
        runBlocking {
            engine.startMission(ringId)
            engine.completeMission(ringId)
        }
        assertNull(engine.ring(ringId))
        assertEquals(RingOutcome.DISMISSED, events().single().outcome)
    }

    @Test fun aCustomSnoozeRunsATimerForThatLong() {
        val engine = rule.startEngine()
        val timerId = runBlocking { app.data.timers.upsert(TimerModel(label = "Tea", durationMs = 180_000, state = TimerState.RUNNING, endAt = clock.now)) }
        val trigger = ScheduledTrigger(RequestCodes.preferred(TriggerIdentities.timer(timerId)), TriggerKind.TIMER, timerId, clock.now, clock.now)
        assertEquals(TriggerResult.RANG, runBlocking { engine.onRingTrigger(TriggerPayload.of(trigger), null) })
        val ring = engine.activeRing.value!!
        assertEquals(RingKind.TIMER, ring.kind)

        assertTrue(runBlocking { engine.snooze(ring.ringId, 5) })
        assertNull(engine.ring(ring.ringId))
        val timer = runBlocking { app.data.timers.getTimer(timerId) }!!
        assertEquals(TimerState.RUNNING, timer.state)
        assertEquals(clock.now + 5 * 60_000L, timer.endAt)
        assertEquals(clock.now + 5 * 60_000L, ledger().single { it.kind == TriggerKind.TIMER }.triggerAt)
    }

    // --- re-announce --------------------------------------------------------------------------------

    @Test fun reannouncingPostsTheRingNotificationAgainWithANewFullScreenIntent() {
        val alarm = save(weekday(9, 30).copy(sound = SoundConfig(vibrateOnly = true)))
        val engine = rule.startEngine()
        val ringId = engine.ringing(alarm)
        val start = generateSequence { shadowOf(app).nextStartedService }.last { it.component?.className == AlarmRingService::class.java.name }
        val controller = Robolectric.buildService(AlarmRingService::class.java, start).create().startCommand(0, 1)
        try {
            val service = shadowOf(controller.get())
            eventually {
                idleMain()
                assertEquals(NotificationIds.ring(ringId, 0), service.lastForegroundNotificationId)
            }

            engine.reannounceRing(ringId)
            eventually {
                idleMain()
                assertEquals("a new notification relaunches the ring screen", NotificationIds.ring(ringId, 1), service.lastForegroundNotificationId)
            }
            val screen = service.lastForegroundNotification.fullScreenIntent
            assertEquals(ringId, shadowOf(screen).savedIntent.getStringExtra(TestRingUi.EXTRA_RING_ID))
            assertNull("the previous one is gone", notificationManager.getNotification(NotificationIds.ring(ringId, 0)))

            // Only the sounding ring: a snoozed ring is left alone.
            runBlocking { engine.snooze(ringId) }
            engine.reannounceRing(ringId)
            engine.reannounceRing("unknown")
            assertEquals(1, engine.ringGeneration(ringId))
        } finally {
            controller.destroy()
        }
    }

    @Test fun withoutTheRingServiceTheEngineRepostsTheNotificationItself() {
        val alarm = save(weekday(9, 30))
        val engine = rule.startEngine()
        val ringId = engine.ringing(alarm)
        assertFalse(AlarmRingService.isRunning)

        engine.reannounceRing(ringId)
        val reposted = eventually { notificationManager.getNotification(NotificationIds.ring(ringId, 1))!! }
        assertEquals(EngineChannels.ALARMS, reposted.channelId)
        assertEquals(ringId, shadowOf(reposted.fullScreenIntent).savedIntent.getStringExtra(TestRingUi.EXTRA_RING_ID))
    }

    @Test fun swipingTheRingNotificationAwayPostsItAgain() {
        val alarm = save(weekday(9, 30))
        val engine = rule.startEngine()
        val ringId = engine.ringing(alarm)
        val ring = engine.activeRing.value!!
        // Android 14+: the heads-up of a sounding alarm can be swiped away while the phone is in use.
        val ringNotifications = listOf(
            engine.notifier.ring(ring, engine.settingsSnapshot()),
            engine.notifier.ring(ring.copy(state = RingState.MISSION), engine.settingsSnapshot()),
            engine.notifier.ring(ring.copy(state = RingState.AWAKE_CHECK, awakePromptShowing = true), engine.settingsSnapshot()),
            engine.notifier.starting(null, ringId, engine.settingsSnapshot()),
        )
        ringNotifications.forEach { notification ->
            val swiped = shadowOf(notification.deleteIntent).savedIntent
            assertEquals(NotificationActions.ACTION_REANNOUNCE, swiped.action)
            assertEquals(ringId, swiped.getStringExtra(NotificationActions.EXTRA_RING_ID))
        }

        app.sendBroadcast(shadowOf(ringNotifications.first().deleteIntent).savedIntent)
        idleMain()
        val reposted = eventually { notificationManager.getNotification(NotificationIds.ring(ringId, 1))!! }
        assertEquals("posted again: Snooze and Dismiss are back", ringId, shadowOf(reposted.fullScreenIntent).savedIntent.getStringExtra(TestRingUi.EXTRA_RING_ID))
        assertEquals(1, engine.ringGeneration(ringId))
    }

    // --- sunrise ------------------------------------------------------------------------------------

    @Test fun stoppingTheSunriseRemovesItForThatOccurrenceButTheAlarmStillRings() {
        val alarm = save(weekday(9, 30).copy(sunrise = SunriseConfig(enabled = true, durationMinutes = 15)))
        val engine = rule.startEngine()
        val occurrence = clock.at(2026, 11, 27, 9, 30)
        val sunrise = ledger().single { it.kind == TriggerKind.PRE_ALARM && it.extraPayload?.preAlarm == PreAlarmKind.SUNRISE_START }
        assertEquals(occurrence - 15 * 60_000L, sunrise.triggerAt)
        clock.now = sunrise.triggerAt
        runBlocking { engine.onPreAlarmTrigger(TriggerPayload.of(sunrise)) }
        assertTrue(notifications.any { it.channelId == EngineChannels.SUNRISE })
        assertTrue(app.hooks.calls.contains("preAlarm:SUNRISE_START"))

        runBlocking { engine.stopSunrise(alarm.id, occurrence + 24 * 60 * 60_000L) }
        assertTrue("another occurrence's stop leaves this sunrise alone", notifications.any { it.channelId == EngineChannels.SUNRISE })

        runBlocking { engine.stopSunrise(alarm.id, occurrence) }
        assertTrue(notifications.none { it.channelId == EngineChannels.SUNRISE })
        eventually { assertTrue(app.hooks.calls.contains("sunriseStopped:${alarm.id}:$occurrence")) }

        // A repeated SUNRISE_START of that occurrence (late delivery, a new process) starts nothing.
        app.hooks.calls.clear()
        val reborn = app.replaceEngine()
        reborn.start()
        runBlocking { reborn.awaitStartup() }
        runBlocking { reborn.onPreAlarmTrigger(TriggerPayload.of(sunrise)) }
        assertTrue(notifications.none { it.channelId == EngineChannels.SUNRISE })
        assertFalse(app.hooks.calls.contains("preAlarm:SUNRISE_START"))

        // The alarm itself still rings at its time.
        assertEquals(occurrence, ledger().single { it.kind == TriggerKind.RING && it.sourceId == alarm.id }.triggerAt)
        clock.now = occurrence
        val ring = ScheduledTrigger(RequestCodes.preferred(TriggerIdentities.ring(alarm.id)), TriggerKind.RING, alarm.id, occurrence, occurrence)
        assertEquals(TriggerResult.RANG, runBlocking { reborn.onRingTrigger(TriggerPayload.of(ring), null) })
    }

    // --- watch confirmations ------------------------------------------------------------------------

    private class ConfirmingBridge(private val confirms: Boolean) : WearBridge {
        val reports = MutableSharedFlow<String>(extraBufferCapacity = 16)
        override val confirmsRinging: Boolean get() = confirms
        override fun watchRinging(): Flow<String> = reports
        override val nodes: Flow<List<WearNode>> = flowOf(emptyList())
        override suspend fun refreshNodes(): List<WearNode> = listOf(WearNode("node", "Galaxy Watch5", nearby = true))
        override suspend fun syncAlarms(alarms: List<Alarm>, next: NextAlarm?) = Unit
        override suspend fun syncAppearance(themeId: ThemeId, paletteId: String, dark: Boolean) = Unit
        override suspend fun ringStarted(ring: ActiveRing) = Unit
        override suspend fun ringSnoozed(ringId: String, until: Long) = Unit
        override suspend fun ringStopped(ringId: String, outcome: RingOutcome) = Unit
        override suspend fun startSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long) = Unit
    }

    @Test fun theEngineListensForWatchReportsFromTheStart() {
        val bridge = ConfirmingBridge(confirms = true)
        app.dependencies = { it.copy(wear = bridge) }
        val engine = rule.startEngine()
        eventually { assertEquals(1, bridge.reports.subscriptionCount.value) }
        assertTrue(bridge.reports.tryEmit("ring-1"))
        eventually { assertEquals(clock.now, engine.watchConfirmations.reportedAt("ring-1")) }
        assertNull(engine.watchConfirmations.reportedAt("ring-2"))
    }

    @Test fun reportsOfABridgeThatDoesNotConfirmAreNotCollected() {
        val bridge = ConfirmingBridge(confirms = false)
        app.dependencies = { it.copy(wear = bridge) }
        rule.startEngine()
        Thread.sleep(300)
        assertEquals(0, bridge.reports.subscriptionCount.value)
    }
}
