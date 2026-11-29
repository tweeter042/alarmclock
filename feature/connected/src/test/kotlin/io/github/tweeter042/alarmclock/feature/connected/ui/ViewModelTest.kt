package io.github.tweeter042.alarmclock.feature.connected.ui

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsAuthMode
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsAccount
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsStatus
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.connected.testing.MainDispatcherRule
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Load
import io.github.tweeter042.alarmclock.feature.connected.ui.health.HealthConnectViewModel
import io.github.tweeter042.alarmclock.feature.connected.ui.music.MusicAppsViewModel
import io.github.tweeter042.alarmclock.feature.connected.ui.music.SpotifyTest
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsEvent
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsViewModel
import io.github.tweeter042.alarmclock.feature.connected.ui.watch.WatchNotice
import io.github.tweeter042.alarmclock.feature.connected.ui.watch.WatchViewModel
import io.github.tweeter042.alarmclock.feature.connected.wear.NoWatchException
import io.github.tweeter042.alarmclock.feature.connected.wear.WatchAccount
import io.github.tweeter042.alarmclock.feature.connected.wear.WatchStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    // --- SmartThings -------------------------------------------------------------------------------

    private class FakeAccount : SmartThingsAccount, SmartHomeController {
        val statusFlow = MutableStateFlow(SmartThingsStatus())
        var tokenResult: Result<List<String>> = Result.success(listOf("Home"))
        var devicesResult: Result<List<SmartDevice>> = Result.success(listOf(SmartDevice("d1", "Lamp", "Bedroom", setOf("switch"))))
        val switched = mutableListOf<Pair<String, Boolean>>()
        var deviceLoads = 0

        override val status = statusFlow
        override val tokensPageUrl = "https://account.smartthings.com/tokens"
        override val isConfigured = statusFlow.map { it.connected }

        override suspend fun savePersonalToken(input: String): Result<List<String>> {
            if (tokenResult.isSuccess) statusFlow.update { it.copy(enabled = true, hasToken = true) }
            return tokenResult
        }
        override suspend fun saveOAuthClient(clientId: String, clientSecret: String?, redirectUri: String): Result<Unit> =
            if (clientId.isBlank()) Result.failure(SmartThingsException(SmartThingsException.Kind.MISSING_CLIENT)) else Result.success(Unit)
        override suspend fun beginAuthorization(): Result<String> = Result.success("https://api.smartthings.com/oauth/authorize?state=s")
        override suspend fun completeAuthorization(input: String, fromRedirect: Boolean): Result<List<String>> {
            statusFlow.update { it.copy(enabled = true, hasToken = true, mode = SmartThingsAuthMode.OAUTH) }
            return Result.success(listOf("Home"))
        }
        override suspend fun setMode(mode: SmartThingsAuthMode) = statusFlow.update { it.copy(mode = mode) }
        override suspend fun setEnabled(enabled: Boolean) = statusFlow.update { it.copy(enabled = enabled) }
        override suspend fun check(): Result<List<String>> = Result.success(listOf("Home", "Condo"))
        override suspend fun disconnect() = statusFlow.update { SmartThingsStatus() }
        override suspend fun devices(forceRefresh: Boolean): Result<List<SmartDevice>> {
            deviceLoads++
            return devicesResult
        }
        override suspend fun scenes(forceRefresh: Boolean): Result<List<SmartScene>> = Result.success(listOf(SmartScene("s1", "Good morning")))
        override fun cachedDevices(): List<SmartDevice>? = null
        override fun cachedScenes(): List<SmartScene>? = null
        override suspend fun testConnection(): Result<Unit> = Result.success(Unit)
        override suspend fun devices(): Result<List<SmartDevice>> = devices(false)
        override suspend fun scenes(): Result<List<SmartScene>> = scenes(false)
        override suspend fun runScene(sceneId: String): Result<Unit> = Result.success(Unit)
        override suspend fun setSwitch(deviceIds: List<String>, on: Boolean): Result<Unit> {
            deviceIds.forEach { switched += it to on }
            return Result.success(Unit)
        }
        override suspend fun setLevel(deviceIds: List<String>, percent: Int): Result<Unit> = Result.success(Unit)
        override suspend fun setColorTemperature(deviceIds: List<String>, kelvin: Int): Result<Unit> = Result.success(Unit)
    }

    @Test
    fun `SmartThings - saving a token connects and loads devices and scenes`() = runTest {
        val account = FakeAccount()
        val vm = SmartThingsViewModel(account, account)
        assertTrue(vm.state.value.loaded)
        assertEquals(Load.Idle, vm.state.value.devices)

        vm.saveToken("a1b2c3d4-e5f6-4711-8899-aabbccddeeff")

        val state = vm.state.value
        assertNull(state.busy)
        assertEquals(Load.Ready(listOf("Home")), state.check)
        assertEquals("Lamp", (state.devices as Load.Ready).value.single().name)
        assertEquals("Good morning", (state.scenes as Load.Ready).value.single().name)
        assertEquals(SmartThingsEvent.Notice.Kind.TOKEN_SAVED, (vm.events.first() as SmartThingsEvent.Notice).kind)
    }

    @Test
    fun `SmartThings - a rejected token is a failure, an unreachable one is saved unchecked`() = runTest {
        val account = FakeAccount().apply { tokenResult = Result.failure(SmartThingsException(SmartThingsException.Kind.UNAUTHORIZED, 401)) }
        val vm = SmartThingsViewModel(account, account)
        vm.saveToken("bad-token-123")
        assertEquals(SmartThingsEvent.Notice.Kind.FAILED, (vm.events.first() as SmartThingsEvent.Notice).kind)
        assertTrue(vm.state.value.check is Load.Failed)

        account.tokenResult = Result.failure(SmartThingsException(SmartThingsException.Kind.NETWORK))
        vm.saveToken("offline-token-123")
        assertEquals(SmartThingsEvent.Notice.Kind.TOKEN_SAVED_UNCHECKED, (vm.events.first() as SmartThingsEvent.Notice).kind)
    }

    @Test
    fun `SmartThings - sign in opens the browser, the pasted code connects`() = runTest {
        val account = FakeAccount()
        val vm = SmartThingsViewModel(account, account)
        vm.showMode(SmartThingsAuthMode.OAUTH)
        assertEquals(SmartThingsAuthMode.OAUTH, vm.state.value.mode)
        vm.signIn("client-1", "secret", "x://y")
        assertTrue((vm.events.first() as SmartThingsEvent.OpenUrl).url.startsWith("https://api.smartthings.com/oauth/authorize"))
        vm.completeSignIn("code-1")
        assertEquals(SmartThingsEvent.Notice.Kind.CONNECTED, (vm.events.first() as SmartThingsEvent.Notice).kind)
        assertTrue(vm.state.value.status.connected)
        // A missing client is reported, nothing is opened.
        vm.signIn("", null, "x://y")
        assertEquals(SmartThingsEvent.Notice.Kind.FAILED, (vm.events.first() as SmartThingsEvent.Notice).kind)
    }

    @Test
    fun `SmartThings - device test, check, pause and disconnect`() = runTest {
        val account = FakeAccount().apply { statusFlow.value = SmartThingsStatus(enabled = true, hasToken = true) }
        val vm = SmartThingsViewModel(account, account)
        val lamp = SmartDevice("d1", "Lamp")
        vm.testDevice(lamp, on = true)
        assertEquals(listOf("d1" to true), account.switched)
        assertEquals("Lamp", (vm.events.first() as SmartThingsEvent.Notice).name)
        assertTrue(vm.state.value.running.isEmpty())

        vm.check()
        assertEquals(Load.Ready(listOf("Home", "Condo")), vm.state.value.check)

        vm.setEnabled(false)
        assertFalse(vm.state.value.status.enabled)

        vm.disconnect()
        assertEquals(SmartThingsEvent.Notice.Kind.DISCONNECTED, (vm.events.first() as SmartThingsEvent.Notice).kind)
        assertFalse(vm.state.value.status.connected)
        assertEquals(Load.Idle, vm.state.value.devices)
    }

    @Test
    fun `SmartThings - a failed device list can be retried`() = runTest {
        val account = FakeAccount().apply {
            statusFlow.value = SmartThingsStatus(enabled = true, hasToken = true)
            devicesResult = Result.failure(SmartThingsException(SmartThingsException.Kind.NETWORK))
        }
        val vm = SmartThingsViewModel(account, account)
        assertTrue(vm.state.value.devices is Load.Failed)
        account.devicesResult = Result.success(emptyList())
        vm.refreshLists()
        assertEquals(Load.Ready(emptyList<SmartDevice>()), vm.state.value.devices)
        assertEquals(2, account.deviceLoads)
    }

    // --- Galaxy Watch ------------------------------------------------------------------------------

    private class FakeWatch : WatchAccount {
        val statusFlow = MutableStateFlow(WatchStatus())
        var syncResult: Result<Int> = Result.success(1)
        var testResult: Result<Int> = Result.success(1)
        var refreshes = 0
        override val status: StateFlow<WatchStatus> = statusFlow
        override suspend fun refreshStatus(): WatchStatus {
            refreshes++
            statusFlow.update { it.copy(checked = true) }
            return statusFlow.value
        }
        override suspend fun syncNow(): Result<Int> = syncResult
        override suspend fun testVibration(label: String): Result<Int> = testResult
    }

    @Test
    fun `Watch - the default ring mode also becomes the new-alarm template, optionally for every alarm`() = runTest {
        val settings = FakeSettingsRepository()
        val alarms = FakeAlarmRepository(listOf(Alarm(id = 1), Alarm(id = 2, watch = WatchConfig(WatchRingMode.WATCH_ONLY))))
        val vm = WatchViewModel(FakeWatch(), settings, alarms)

        vm.setDefaultMode(WatchRingMode.WATCH_ONLY, applyToExisting = false)
        assertEquals(WatchRingMode.WATCH_ONLY, settings.current().watch.defaultMode)
        assertEquals(WatchRingMode.WATCH_ONLY, settings.current().alarmDefaults.watch.mode)
        assertEquals(WatchNotice(WatchNotice.Kind.MODE_SAVED), vm.notices.first())
        assertEquals(WatchRingMode.PHONE_AND_WATCH, alarms.getAlarm(1)!!.watch.mode)

        vm.setDefaultMode(WatchRingMode.WATCH_ONLY, applyToExisting = true)
        assertEquals(WatchNotice(WatchNotice.Kind.MODE_APPLIED, 1), vm.notices.first())
        assertTrue(alarms.getAlarms().all { it.watch.mode == WatchRingMode.WATCH_ONLY })
    }

    @Test
    fun `Watch - settings switches, sync and test notices`() = runTest {
        val settings = FakeSettingsRepository()
        val watch = FakeWatch()
        val vm = WatchViewModel(watch, settings, FakeAlarmRepository())
        assertTrue(vm.state.value.status.checked)

        vm.setSyncEnabled(false)
        vm.setThemeFollowsPhone(false)
        assertFalse(settings.current().watch.syncEnabled)
        assertFalse(vm.state.value.settings.themeFollowsPhone)

        vm.syncNow()
        assertEquals(WatchNotice(WatchNotice.Kind.SYNCED, 1), vm.notices.first())
        watch.syncResult = Result.success(0)
        vm.syncNow()
        assertEquals(WatchNotice(WatchNotice.Kind.SYNCED_NO_WATCH), vm.notices.first())
        watch.syncResult = Result.failure(IllegalStateException())
        vm.syncNow()
        assertEquals(WatchNotice(WatchNotice.Kind.SYNC_FAILED), vm.notices.first())

        watch.testResult = Result.failure(NoWatchException())
        vm.testVibration("Test")
        assertEquals(WatchNotice(WatchNotice.Kind.NO_WATCH), vm.notices.first())
        assertFalse(vm.state.value.testing)
    }

    // --- Health Connect ----------------------------------------------------------------------------

    private class FakeHealth(
        var availability: HealthAvailability = HealthAvailability.AVAILABLE,
        var permitted: Boolean = true,
        var sessions: List<SleepSessionInfo> = emptyList(),
    ) : HealthSleepSource {
        override fun availability(): HealthAvailability = availability
        override suspend fun hasPermissions(): Boolean = permitted
        override suspend fun sleepSessions(fromMillis: Long, toMillis: Long): Result<List<SleepSessionInfo>> = Result.success(sessions)
    }

    @Test
    fun `Health - the latest session is the one that ended last`() = runTest {
        val older = SleepSessionInfo(1_000, 2_000, null, emptyList(), null)
        val latest = SleepSessionInfo(5_000, 9_000, null, emptyList(), null)
        val vm = HealthConnectViewModel(FakeHealth(sessions = listOf(latest, older)), samsungHealthInstalled = { true }, clock = { 10_000 }, io = main.dispatcher)
        val state = vm.state.value
        assertEquals(HealthAvailability.AVAILABLE, state.availability)
        assertTrue(state.permitted)
        assertTrue(state.samsungHealthInstalled)
        assertEquals(Load.Ready(latest), state.latest)
    }

    @Test
    fun `Health - without permission or Health Connect nothing is read`() = runTest {
        val source = FakeHealth(permitted = false)
        val vm = HealthConnectViewModel(source, samsungHealthInstalled = { false }, io = main.dispatcher)
        assertFalse(vm.state.value.permitted)
        assertEquals(Load.Idle, vm.state.value.latest)

        source.availability = HealthAvailability.NOT_SUPPORTED
        source.permitted = true
        vm.refresh()
        assertEquals(HealthAvailability.NOT_SUPPORTED, vm.state.value.availability)
        assertFalse(vm.state.value.permitted)

        source.availability = HealthAvailability.AVAILABLE
        vm.refresh()
        assertEquals(Load.Ready(null), vm.state.value.latest)
    }

    // --- Music apps --------------------------------------------------------------------------------

    private class FakeMusic(var playing: Boolean) : MusicLauncher {
        var stopped = 0
        override fun installedTargets(): List<OpenAppTarget> = listOf(OpenAppTarget("com.spotify.music", "Spotify"))
        override fun launch(context: android.content.Context, target: OpenAppTarget): Boolean = true
        override suspend fun startSpotifyPlayback(uri: String): Boolean = playing
        override fun stopSpotifyPlayback() {
            stopped++
        }
    }

    @Test
    fun `Music - installed apps and the Spotify test`() = runTest {
        val music = FakeMusic(playing = true)
        val vm = MusicAppsViewModel(music, setup = null, io = main.dispatcher)
        val state = vm.state.value
        assertTrue(state.loaded)
        assertTrue(state.spotifyInstalled)
        assertFalse(state.spotifyServiceFound)
        assertFalse(state.youTubeMusicInstalled)

        vm.testSpotify("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M")
        assertEquals(SpotifyTest.PLAYING, vm.state.value.spotifyTest)
        vm.stopSpotify()
        assertEquals(SpotifyTest.IDLE, vm.state.value.spotifyTest)
        assertEquals(1, music.stopped)

        music.playing = false
        vm.testSpotify("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M")
        assertEquals(SpotifyTest.FAILED, vm.state.value.spotifyTest)
    }
}
