package io.github.tweeter042.alarmclock.feature.connected

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.PreAlarmEvent
import io.github.tweeter042.alarmclock.core.model.alarm.PreAlarmKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SmartHomeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class ConnectedHooksTest {

    private class FakeHome(var result: Result<Unit> = Result.success(Unit), var hang: Boolean = false) : SmartHomeController {
        val scenes = CopyOnWriteArrayList<String>()
        override val isConfigured: Flow<Boolean> = flowOf(true)
        override suspend fun testConnection(): Result<Unit> = Result.success(Unit)
        override suspend fun devices(): Result<List<SmartDevice>> = Result.success(emptyList())
        override suspend fun scenes(): Result<List<SmartScene>> = Result.success(emptyList())
        override suspend fun runScene(sceneId: String): Result<Unit> {
            scenes += sceneId
            if (hang) awaitCancellation()
            return result
        }
        override suspend fun setSwitch(deviceIds: List<String>, on: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun setLevel(deviceIds: List<String>, percent: Int): Result<Unit> = Result.success(Unit)
        override suspend fun setColorTemperature(deviceIds: List<String>, kelvin: Int): Result<Unit> = Result.success(Unit)
    }

    private class RecordingTargets(var throwOnWatch: Boolean = false) : ConnectedTargets {
        val events = CopyOnWriteArrayList<String>()
        val failures = CopyOnWriteArrayList<Throwable>()
        override suspend fun watchRingStarted(ring: ActiveRing) {
            if (throwOnWatch) throw IllegalStateException("watch down")
            events += "watch:start:${ring.ringId}"
        }
        override suspend fun watchRingSnoozed(ring: ActiveRing) {
            events += "watch:snooze:${ring.ringId}"
        }
        override suspend fun watchRingStopped(ring: ActiveRing, outcome: RingOutcome) {
            events += "watch:stop:${ring.ringId}:$outcome"
        }
        override suspend fun watchSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long) {
            events += "watch:smart:$alarmId:$occurrenceAt:$windowStartAt"
        }
        override fun syncWatchAlarms(alarms: List<Alarm>, next: NextAlarm?) {
            events += "watch:sync:${alarms.size}"
        }
        override suspend fun beginSunrise(alarm: Alarm, occurrenceAt: Long) {
            events += "sunrise:begin:${alarm.id}"
        }
        override fun sunriseRingStarted(alarmId: Long) {
            events += "sunrise:full:$alarmId"
        }
        override fun stopSunrise(alarmId: Long) {
            events += "sunrise:stop:$alarmId"
        }
        override fun sunriseStopped(alarmId: Long, occurrenceAt: Long) {
            events += "sunrise:stopped:$alarmId:$occurrenceAt"
        }
        override fun sceneFailed(error: Throwable) {
            failures += error
        }
    }

    private val alarm = Alarm(id = 7, label = "Work", smartHome = SmartHomeConfig(onRingSceneId = "scene-ring", onDismissSceneId = "scene-dismiss"))
    private val ring = ActiveRing("ring-1", RingKind.ALARM, sourceId = 7, alarm = alarm, occurrenceAt = 1_000L, startedAt = 1_000L)

    @Test
    fun `ring start - watch rings, the ring scene runs, sunrise lights go to full`() = runTest {
        val home = FakeHome()
        val targets = RecordingTargets()
        ConnectedHooks(home, targets).onRingStarted(ring)
        assertEquals(listOf("scene-ring"), home.scenes.toList())
        assertTrue(targets.events.containsAll(listOf("sunrise:full:7", "watch:start:ring-1")))
    }

    @Test
    fun `previews and timers run no scenes`() = runTest {
        val home = FakeHome()
        val hooks = ConnectedHooks(home, RecordingTargets())
        hooks.onRingStarted(ring.copy(kind = RingKind.TEST))
        hooks.onRingStarted(ring.copy(ringId = "t", kind = RingKind.TIMER))
        hooks.onRingFinished(ring.copy(kind = RingKind.TEST), RingOutcome.DISMISSED)
        assertTrue(home.scenes.isEmpty())
    }

    @Test
    fun `snooze and resume reach the watch`() = runTest {
        val targets = RecordingTargets()
        val hooks = ConnectedHooks(FakeHome(), targets)
        hooks.onRingUpdated(ring.copy(state = RingState.SNOOZED, snoozedUntil = 2_000L, snoozeCount = 1))
        hooks.onRingUpdated(ring.copy(state = RingState.RINGING, snoozeCount = 1))
        hooks.onRingUpdated(ring.copy(state = RingState.MISSION))
        assertEquals(listOf("watch:snooze:ring-1", "watch:start:ring-1"), targets.events.toList())
    }

    @Test
    fun `dismissed with an awake check - stop and dismiss scene once, at the dismissal`() = runTest {
        val home = FakeHome()
        val targets = RecordingTargets()
        val hooks = ConnectedHooks(home, targets)
        hooks.onRingUpdated(ring.copy(state = RingState.AWAKE_CHECK, awakePromptShowing = false))
        // The prompt itself is not another dismissal.
        hooks.onRingUpdated(ring.copy(state = RingState.AWAKE_CHECK, awakePromptShowing = true))
        hooks.onRingFinished(ring.copy(state = RingState.AWAKE_CHECK), RingOutcome.DISMISSED)

        assertEquals(listOf("scene-dismiss"), home.scenes.toList())
        assertEquals(1, targets.events.count { it.startsWith("watch:stop") })
        assertEquals("watch:stop:ring-1:DISMISSED", targets.events.first { it.startsWith("watch:stop") })
        assertTrue("sunrise:stop:7" in targets.events)
    }

    @Test
    fun `dismissed on the watch runs the dismiss scene, auto-dismissed or cancelled does not`() = runTest {
        val home = FakeHome()
        val hooks = ConnectedHooks(home, RecordingTargets())
        hooks.onRingFinished(ring, RingOutcome.DISMISSED_ON_WATCH)
        hooks.onRingFinished(ring.copy(ringId = "ring-2"), RingOutcome.AUTO_DISMISSED)
        hooks.onRingFinished(ring.copy(ringId = "ring-3"), RingOutcome.CANCELLED)
        assertEquals(listOf("scene-dismiss"), home.scenes.toList())
    }

    @Test
    fun `a ring that rings again after the awake check reports its stop again`() = runTest {
        val targets = RecordingTargets()
        val hooks = ConnectedHooks(FakeHome(), targets)
        hooks.onRingUpdated(ring.copy(state = RingState.AWAKE_CHECK))
        hooks.onRingUpdated(ring.copy(state = RingState.RINGING))
        hooks.onRingFinished(ring, RingOutcome.DISMISSED)
        assertEquals(2, targets.events.count { it.startsWith("watch:stop") })
    }

    @Test
    fun `a failing scene is reported, unless SmartThings is just off`() = runTest {
        val home = FakeHome(result = Result.failure(SmartThingsException(SmartThingsException.Kind.UNAUTHORIZED, 401)))
        val targets = RecordingTargets()
        ConnectedHooks(home, targets).onRingStarted(ring)
        assertEquals(SmartThingsException.Kind.UNAUTHORIZED, (targets.failures.single() as SmartThingsException).kind)

        val off = FakeHome(result = Result.failure(SmartThingsException(SmartThingsException.Kind.NOT_CONFIGURED)))
        val quiet = RecordingTargets()
        ConnectedHooks(off, quiet).onRingStarted(ring)
        assertTrue(quiet.failures.isEmpty())
    }

    @Test
    fun `a scene that hangs is cut off by the timeout and reported`() = runTest {
        val targets = RecordingTargets()
        ConnectedHooks(FakeHome(hang = true), targets).onRingStarted(ring)
        assertEquals(SmartThingsException.Kind.NETWORK, (targets.failures.single() as SmartThingsException).kind)
    }

    @Test
    fun `hooks never throw, even when a target does`() = runTest {
        val targets = RecordingTargets(throwOnWatch = true)
        val home = FakeHome()
        ConnectedHooks(home, targets).onRingStarted(ring)
        // The scene still ran.
        assertEquals(listOf("scene-ring"), home.scenes.toList())
    }

    @Test
    fun `pre-alarm events start the sunrise lights and the watch's smart wake window`() = runTest {
        val targets = RecordingTargets()
        val hooks = ConnectedHooks(FakeHome(), targets)
        val occurrence = 10_000_000L
        hooks.onPreAlarm(PreAlarmEvent(PreAlarmKind.SUNRISE_START, 7, occurrence, occurrence - 900_000L), alarm)
        val smart = alarm.copy(smartWake = SmartWakeConfig(enabled = true, windowMinutes = 30, source = SmartWakeSource.WATCH))
        hooks.onPreAlarm(PreAlarmEvent(PreAlarmKind.SMART_WAKE_START, 7, occurrence, occurrence - 1_800_000L), smart)
        // An alarm saved with the old phone source uses the watch too (nothing on the phone reads
        // sensors for smart wake); smart wake off and other kinds are not the watch's business.
        val phone = smart.copy(smartWake = smart.smartWake.copy(source = SmartWakeSource.PHONE, windowMinutes = 20))
        hooks.onPreAlarm(PreAlarmEvent(PreAlarmKind.SMART_WAKE_START, 7, occurrence, occurrence - 1_200_000L), phone)
        hooks.onPreAlarm(PreAlarmEvent(PreAlarmKind.SMART_WAKE_START, 7, occurrence, 0L), smart.copy(smartWake = smart.smartWake.copy(enabled = false)))
        hooks.onPreAlarm(PreAlarmEvent(PreAlarmKind.UPCOMING_NOTICE, 7, occurrence, 0L), alarm)
        assertEquals(
            listOf(
                "sunrise:begin:7",
                "watch:smart:7:$occurrence:${occurrence - 1_800_000L}",
                "watch:smart:7:$occurrence:${occurrence - 1_200_000L}",
            ),
            targets.events.toList(),
        )
    }

    @Test
    fun `stop sunrise stops that occurrence's light ramp and nothing else`() = runTest {
        val home = FakeHome()
        val targets = RecordingTargets()
        ConnectedHooks(home, targets).onSunriseStopped(alarmId = 7, occurrenceAt = 1_000L)
        assertEquals(listOf("sunrise:stopped:7:1000"), targets.events.toList())
        // The watch and the scenes are not involved: the alarm still rings at its time.
        assertTrue(home.scenes.isEmpty())
    }

    @Test
    fun `every reschedule syncs the watch`() = runTest {
        val targets = RecordingTargets()
        ConnectedHooks(FakeHome(), targets).onScheduleChanged(null, listOf(alarm, alarm.copy(id = 8)))
        assertEquals(listOf("watch:sync:2"), targets.events.toList())
    }
}
