package io.github.tweeter042.alarmclock.stub

import android.content.Context
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/*
 * Inert feature:connected services for the app shell tests (TestAppGraph). The app itself uses
 * the real ones (AppGraphFactory). They never touch the network or other apps; calls that would
 * need them fail with [NotAvailableYet].
 */

/** The failure every call of an inert stand-in returns (also used by IntegrationStubs). */
internal class NotAvailableYet(feature: String) : UnsupportedOperationException("$feature is not available in this build yet")

// --- feature:connected ---------------------------------------------------------------------------

internal class NoOpSmartHomeController : SmartHomeController {
    override val isConfigured: Flow<Boolean> = flowOf(false)
    override suspend fun testConnection(): Result<Unit> = Result.failure(NotAvailableYet("SmartThings"))
    override suspend fun devices(): Result<List<SmartDevice>> = Result.failure(NotAvailableYet("SmartThings"))
    override suspend fun scenes(): Result<List<SmartScene>> = Result.failure(NotAvailableYet("SmartThings"))
    override suspend fun runScene(sceneId: String): Result<Unit> = Result.failure(NotAvailableYet("SmartThings"))
    override suspend fun setSwitch(deviceIds: List<String>, on: Boolean): Result<Unit> = Result.failure(NotAvailableYet("SmartThings"))
    override suspend fun setLevel(deviceIds: List<String>, percent: Int): Result<Unit> = Result.failure(NotAvailableYet("SmartThings"))
    override suspend fun setColorTemperature(deviceIds: List<String>, kelvin: Int): Result<Unit> = Result.failure(NotAvailableYet("SmartThings"))
}

internal class NoOpWearBridge : WearBridge {
    override val nodes: Flow<List<WearNode>> = flowOf(emptyList())
    override suspend fun refreshNodes(): List<WearNode> = emptyList()
    override suspend fun syncAlarms(alarms: List<Alarm>, next: NextAlarm?) = Unit
    override suspend fun syncAppearance(themeId: ThemeId, paletteId: String, dark: Boolean) = Unit
    override suspend fun ringStarted(ring: ActiveRing) = Unit
    override suspend fun ringSnoozed(ringId: String, until: Long) = Unit
    override suspend fun ringStopped(ringId: String, outcome: RingOutcome) = Unit
    override suspend fun startSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long) = Unit
}

internal class NoOpHealthSleepSource : HealthSleepSource {
    override fun availability(): HealthAvailability = HealthAvailability.NOT_SUPPORTED
    override suspend fun hasPermissions(): Boolean = false
    override suspend fun sleepSessions(fromMillis: Long, toMillis: Long): Result<List<SleepSessionInfo>> = Result.success(emptyList())
}

internal class NoOpMusicLauncher : MusicLauncher {
    override fun installedTargets(): List<OpenAppTarget> = emptyList()
    override fun launch(context: Context, target: OpenAppTarget): Boolean = false
    override suspend fun startSpotifyPlayback(uri: String): Boolean = false
    override fun stopSpotifyPlayback() = Unit
}
