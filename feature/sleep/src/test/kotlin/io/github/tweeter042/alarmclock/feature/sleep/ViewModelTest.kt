package io.github.tweeter042.alarmclock.feature.sleep

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.test
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.entity.AlarmEvent
import io.github.tweeter042.alarmclock.core.model.entity.SleepLog
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.core.model.settings.SleepSoundSettings
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.sleep.calculator.WakeCalculatorViewModel
import io.github.tweeter042.alarmclock.feature.sleep.home.LastNightState
import io.github.tweeter042.alarmclock.feature.sleep.home.SleepViewModel
import io.github.tweeter042.alarmclock.feature.sleep.settings.BedtimeSettingsViewModel
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SleepSoundsViewModel
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundPlaybackState
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundStatus
import io.github.tweeter042.alarmclock.feature.sleep.stats.HealthLink
import io.github.tweeter042.alarmclock.feature.sleep.stats.NightSource
import io.github.tweeter042.alarmclock.feature.sleep.stats.SleepStatsViewModel
import io.github.tweeter042.alarmclock.feature.sleep.stats.StatsPeriod
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeEventLogRepository
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeHealthSleepSource
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeSleepSoundPlayer
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeWearBridge
import io.github.tweeter042.alarmclock.feature.sleep.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val zone = ZoneId.of("Asia/Bangkok")
    private fun at(d: Int, h: Int, m: Int): Long = ZonedDateTime.of(LocalDateTime.of(2026, 11, d, h, m), zone).toInstant().toEpochMilli()

    // --- Sleep tab -----------------------------------------------------------------------------

    private fun sleepVm(
        health: FakeHealthSleepSource = FakeHealthSleepSource(),
        engine: FakeAlarmEngine = FakeAlarmEngine(),
        alarms: FakeAlarmRepository = FakeAlarmRepository(),
        wear: FakeWearBridge = FakeWearBridge(),
        player: FakeSleepSoundPlayer = FakeSleepSoundPlayer(),
    ) = SleepViewModel(FakeSettingsRepository(), engine, alarms, health, wear, player, clock = { at(30, 8, 0) }, io = main.dispatcher)

    @Test
    fun `sleep tab shows last night from health connect`() = runTest {
        val session = SleepSessionInfo(at(29, 23, 0), at(30, 6, 30), null, emptyList(), "com.sec.android.app.shealth")
        val vm = sleepVm(health = FakeHealthSleepSource(sessions = listOf(session)))
        vm.state.test {
            val ready = expectMostRecentItem().lastNight
            assertTrue(ready is LastNightState.Ready)
            assertEquals(450, (ready as LastNightState.Ready).night.asleepMinutes)
        }
    }

    @Test
    fun `sleep tab asks to connect without permission and says when unsupported`() = runTest {
        sleepVm(health = FakeHealthSleepSource(permitted = false)).state.test {
            assertEquals(LastNightState.NotConnected, expectMostRecentItem().lastNight)
        }
        sleepVm(health = FakeHealthSleepSource(availability = HealthAvailability.NOT_SUPPORTED)).state.test {
            assertEquals(LastNightState.Unavailable, expectMostRecentItem().lastNight)
        }
        sleepVm(health = FakeHealthSleepSource(failure = IllegalStateException("binder"))).state.test {
            assertEquals(LastNightState.Error, expectMostRecentItem().lastNight)
        }
        sleepVm(health = FakeHealthSleepSource(sessions = emptyList())).state.test {
            assertEquals(LastNightState.NoData, expectMostRecentItem().lastNight)
        }
    }

    @Test
    fun `sleep tab follows the next alarm, its smart wake and the watch`() = runTest {
        val alarm = Alarm(id = 5, time = AlarmTime(6, 30), smartWake = SmartWakeConfig(enabled = true, windowMinutes = 20))
        val engine = FakeAlarmEngine(NextAlarm(RingKind.ALARM, 5, at(30, 6, 30), ""))
        val wear = FakeWearBridge(listOf(WearNode("n1", "Galaxy Watch5", nearby = true)))
        val player = FakeSleepSoundPlayer(SoundPlaybackState(status = SoundStatus.PLAYING, sound = SleepSound.OCEAN))
        val vm = sleepVm(engine = engine, alarms = FakeAlarmRepository(listOf(alarm)), wear = wear, player = player)
        vm.state.test {
            val state = expectMostRecentItem()
            assertEquals(20, state.nextAlarmConfig?.smartWake?.windowMinutes)
            assertEquals("Galaxy Watch5", state.watches.single().displayName)
            assertEquals(SleepSound.OCEAN, state.playback.sound)
            // A nap is not an alarm with smart wake settings.
            engine.next.value = NextAlarm(RingKind.NAP, 9, at(30, 1, 0), "")
            assertNull(awaitItem().nextAlarmConfig)
        }
        vm.stopSound()
        assertEquals("stop", player.commands.last())
    }

    @Test
    fun `refreshing last night reads health connect again`() = runTest {
        val health = FakeHealthSleepSource()
        val vm = sleepVm(health = health)
        vm.state.first { it.lastNight != LastNightState.Loading }
        val before = health.reads
        vm.refreshLastNight()
        vm.state.first { it.lastNight != LastNightState.Loading }
        assertEquals(before + 1, health.reads)
    }

    // --- Calculator ----------------------------------------------------------------------------

    private fun settingsWithFallAsleep(minutes: Int) =
        FakeSettingsRepository(AppSettings(bedtime = BedtimeSettings(fallAsleepMinutes = minutes)))

    @Test
    fun `calculator shows the time to fall asleep from the settings and prefills the next alarm`() = runTest {
        val settings = settingsWithFallAsleep(20)
        val engine = FakeAlarmEngine(NextAlarm(RingKind.ALARM, 1, at(30, 6, 45), ""))
        val vm = WakeCalculatorViewModel(settings, engine) { zone }
        vm.state.test {
            val state = expectMostRecentItem()
            assertTrue(state.loaded)
            assertEquals(20, state.fallAsleepMinutes)
            assertEquals(AlarmTime(6, 45), state.suggestedWake)
            vm.setFallAsleepMinutes(30)
            assertEquals(30, awaitItem().fallAsleepMinutes)
        }
        // Saved in the settings (backed up with them), nowhere else.
        assertEquals(30, settings.state.value.bedtime.fallAsleepMinutes)
    }

    @Test
    fun `the time to fall asleep stays in its valid range`() = runTest {
        val settings = settingsWithFallAsleep(15)
        val vm = WakeCalculatorViewModel(settings, FakeAlarmEngine()) { zone }
        vm.setFallAsleepMinutes(90)
        assertEquals(BedtimeSettings.FALL_ASLEEP_MINUTES_RANGE.last, settings.state.value.bedtime.fallAsleepMinutes)
        vm.setFallAsleepMinutes(-5)
        assertEquals(0, settings.state.value.bedtime.fallAsleepMinutes)
        // A hand-edited backup is shown within the range too.
        settings.state.value = AppSettings(bedtime = BedtimeSettings(fallAsleepMinutes = 500))
        assertEquals(60, vm.state.first { it.loaded }.fallAsleepMinutes)
    }

    @Test
    fun `the calculator shows and saves the time only after the old preference moved`() = runTest {
        val settings = settingsWithFallAsleep(BedtimeSettings.DEFAULT_FALL_ASLEEP_MINUTES)
        val gate = CompletableDeferred<Unit>()
        val vm = WakeCalculatorViewModel(
            settings,
            FakeAlarmEngine(),
            migrateFallAsleep = {
                gate.await()
                settings.update { it.copy(bedtime = it.bedtime.copy(fallAsleepMinutes = 25)) }
            },
        ) { zone }
        vm.state.test {
            assertFalse(expectMostRecentItem().loaded)
            // A choice made meanwhile is saved after the move, so the move cannot replace it.
            vm.setFallAsleepMinutes(10)
            assertEquals(BedtimeSettings.DEFAULT_FALL_ASLEEP_MINUTES, settings.state.value.bedtime.fallAsleepMinutes)
            gate.complete(Unit)
            assertEquals(10, expectMostRecentItem().fallAsleepMinutes)
        }
        assertEquals(10, settings.state.value.bedtime.fallAsleepMinutes)
    }

    @Test
    fun `a failed move of the old preference does not stop the calculator`() = runTest {
        val settings = settingsWithFallAsleep(20)
        val vm = WakeCalculatorViewModel(settings, FakeAlarmEngine(), migrateFallAsleep = { error("disk full") }) { zone }
        val state = vm.state.first { it.loaded }
        assertEquals(20, state.fallAsleepMinutes)
        vm.setFallAsleepMinutes(5)
        assertEquals(5, settings.state.value.bedtime.fallAsleepMinutes)
    }

    @Test
    fun `using a suggestion as bedtime turns the reminder on and can be undone`() = runTest {
        val settings = FakeSettingsRepository(AppSettings(bedtime = BedtimeSettings(enabled = false, time = AlarmTime(23, 0), days = emptySet())))
        val vm = WakeCalculatorViewModel(settings, FakeAlarmEngine()) { zone }
        var previous: BedtimeSettings? = null
        vm.useAsBedtime(AlarmTime(22, 15)) { previous = it }
        val bedtime = settings.state.value.bedtime
        assertTrue(bedtime.enabled)
        assertEquals(AlarmTime(22, 15), bedtime.time)
        assertEquals(7, bedtime.days.size)
        vm.restoreBedtime(previous!!)
        assertFalse(settings.state.value.bedtime.enabled)
        assertEquals(AlarmTime(23, 0), settings.state.value.bedtime.time)
    }

    // --- Bedtime settings ----------------------------------------------------------------------

    @Test
    fun `bedtime settings save at once and re-read the dnd access`() = runTest {
        val settings = FakeSettingsRepository()
        var access = false
        val vm = BedtimeSettingsViewModel(settings, FakeAlarmEngine()) { access }
        vm.state.test {
            assertFalse(expectMostRecentItem().dndAccess)
            vm.update { it.copy(enabled = true, enableDnd = true) }
            assertTrue(awaitItem().bedtime.enableDnd)
            access = true
            vm.refreshAccess()
            assertTrue(awaitItem().dndAccess)
        }
        assertTrue(settings.state.value.bedtime.enabled)
    }

    // --- Sounds ---------------------------------------------------------------------------------

    @Test
    fun `tapping a sound plays it when idle and crossfades when playing`() = runTest {
        val settings = FakeSettingsRepository(AppSettings(sleepSounds = SleepSoundSettings(lastSound = SleepSound.RAIN, volumePercent = 40, timerMinutes = 45)))
        val player = FakeSleepSoundPlayer()
        val vm = SleepSoundsViewModel(settings, player)
        vm.state.test {
            expectMostRecentItem()
            vm.selectSound(SleepSound.OCEAN)
            assertEquals("play:OCEAN", player.commands.last())
            assertEquals(SleepSound.OCEAN, settings.state.value.sleepSounds.lastSound)
            assertEquals(45, player.state.value.timerMinutes)
            vm.selectSound(SleepSound.FAN)
            assertEquals("sound:FAN", player.commands.last())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `volume follows the slider live and is remembered when released`() = runTest {
        val settings = FakeSettingsRepository()
        val player = FakeSleepSoundPlayer(SoundPlaybackState(status = SoundStatus.PLAYING))
        val vm = SleepSoundsViewModel(settings, player)
        vm.previewVolume(70)
        assertEquals("volume:70", player.commands.last())
        assertEquals(50, settings.state.value.sleepSounds.volumePercent)
        vm.commitVolume(72)
        assertEquals(72, settings.state.value.sleepSounds.volumePercent)
    }

    @Test
    fun `timer and fade changes apply to the playing sound and are remembered`() = runTest {
        val settings = FakeSettingsRepository()
        val player = FakeSleepSoundPlayer()
        val vm = SleepSoundsViewModel(settings, player)
        vm.setTimer(90)
        // Nothing plays: only remembered.
        assertTrue(player.commands.isEmpty())
        assertEquals(90, settings.state.value.sleepSounds.timerMinutes)
        vm.play()
        vm.setTimer(0)
        vm.setFadeOut(180)
        assertEquals(listOf("play:RAIN", "timer:0", "fade:180"), player.commands)
        assertEquals(180, settings.state.value.sleepSounds.fadeOutSeconds)
    }

    @Test
    fun `leaving the sounds screen disconnects but keeps playing`() {
        val player = FakeSleepSoundPlayer()
        val store = ViewModelStore()
        val vm = ViewModelProvider.create(store, viewModelFactory { initializer { SleepSoundsViewModel(FakeSettingsRepository(), player) } })[SleepSoundsViewModel::class]
        vm.play()
        store.clear()
        assertTrue(player.closed)
        assertEquals(SoundStatus.PLAYING, player.state.value.status)
    }

    // --- Stats -----------------------------------------------------------------------------------

    @Test
    fun `stats combine health connect, sleep logs and the event log per period`() = runTest {
        val now = at(29, 12, 0)
        val events = FakeEventLogRepository(
            events = listOf(
                AlarmEvent(id = 1, kind = RingKind.ALARM, sourceId = 1, occurrenceAt = at(28, 6, 30), startedAt = at(28, 6, 30), endedAt = at(28, 6, 40), outcome = io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome.DISMISSED, snoozeCount = 1),
            ),
            logs = listOf(SleepLog(id = 1, bedtimeAt = at(27, 22, 30), wakeAt = at(28, 6, 30))),
        )
        val health = FakeHealthSleepSource(sessions = listOf(SleepSessionInfo(at(28, 23, 0), at(29, 7, 0), null, emptyList(), null)))
        val vm = SleepStatsViewModel(FakeSettingsRepository(), events, health, clock = { now }, zone = { zone }, io = UnconfinedTestDispatcher(testScheduler))
        vm.state.test {
            var state = awaitItem()
            while (!state.loaded) state = awaitItem()
            val stats = assertNotNullAndGet(state.stats)
            assertEquals(StatsPeriod.WEEK, state.period)
            assertEquals(HealthLink.CONNECTED, state.health)
            assertEquals(NightSource.ESTIMATED, stats.days[5].source)
            assertEquals(8 * 60 + 10, stats.days[5].sleepMinutes)
            assertEquals(NightSource.HEALTH_CONNECT, stats.days[6].source)
            assertEquals(1, stats.totalSnoozes)

            vm.selectPeriod(StatsPeriod.MONTH)
            var month = awaitItem()
            while (month.period != StatsPeriod.MONTH) month = awaitItem()
            assertEquals(30, month.stats!!.days.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `stats without health connect permission still show the estimates`() = runTest {
        val vm = SleepStatsViewModel(
            FakeSettingsRepository(), FakeEventLogRepository(), FakeHealthSleepSource(permitted = false),
            clock = { at(29, 12, 0) }, zone = { zone }, io = UnconfinedTestDispatcher(testScheduler),
        )
        vm.state.test {
            var state = awaitItem()
            while (!state.loaded) state = awaitItem()
            assertEquals(HealthLink.NOT_CONNECTED, state.health)
            assertFalse(state.stats!!.hasAnyData)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun <T : Any> assertNotNullAndGet(value: T?): T {
        assertNotNull(value)
        return value!!
    }
}
