package io.github.tweeter042.alarmclock.feature.connected.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.BorderStyle
import io.github.tweeter042.alarmclock.core.designsystem.theme.CardFill
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageType
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsAuthMode
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.ProvideAppEnvironment
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsStatus
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Load
import io.github.tweeter042.alarmclock.feature.connected.ui.health.HealthConnectUiState
import io.github.tweeter042.alarmclock.feature.connected.ui.music.MusicAppsUiState
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsUiState
import io.github.tweeter042.alarmclock.feature.connected.ui.watch.WatchUiState
import io.github.tweeter042.alarmclock.feature.connected.wear.WatchStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import java.lang.reflect.Proxy
import java.time.ZoneId

internal const val OUT = "build/screenshots-out"

/** Sample data at a fixed moment: Sunday 29 November 2026, 22:30 in Bangkok. */
internal object Samples {
    val ZONE: ZoneId = ZoneId.of("Asia/Bangkok")
    const val NOW: Long = 1_795_966_200_000L
    private const val HOUR = 3_600_000L

    fun settings(themeId: ThemeId) = AppSettings(
        appearance = AppearanceSettings(themeId = themeId),
        region = RegionSettings(timeFormat = TimeFormatPref.H24),
        // Static frames: reduce motion stops infinite animations.
        accessibility = AccessibilitySettings(reduceMotion = true),
        onboardingCompleted = true,
    )

    val devices = listOf(
        SmartDevice("dev-bedside", "Bedside lamp", "Bedroom", setOf("switch", "switchLevel", "colorTemperature")),
        SmartDevice("dev-strip", "Desk strip", "Bedroom", setOf("switch", "switchLevel", "colorControl")),
        SmartDevice("dev-ceiling", "Ceiling light", "Living room", setOf("switch", "switchLevel")),
        SmartDevice("dev-coffee", "Coffee machine", null, setOf("switch", "powerMeter")),
    )

    val scenes = listOf(SmartScene("scene-morning", "Good morning"), SmartScene("scene-off", "All off"), SmartScene("scene-coffee", "Start coffee"))

    val notConnected = SmartThingsUiState(loaded = true, status = SmartThingsStatus())

    val connected = SmartThingsUiState(
        loaded = true,
        status = SmartThingsStatus(
            enabled = true,
            mode = SmartThingsAuthMode.PERSONAL_TOKEN,
            hasToken = true,
            tokenSavedAt = NOW - 3 * HOUR,
            lastSuccessAt = NOW - 5 * 60_000L,
        ),
        check = Load.Ready(listOf("Home")),
        devices = Load.Ready(devices),
        scenes = Load.Ready(scenes),
    )

    val rejected = connected.copy(
        status = connected.status.copy(
            mode = SmartThingsAuthMode.OAUTH,
            hasRefreshToken = true,
            hasClientSecret = true,
            clientId = "a1b2c3d4-client",
            redirectUri = "io.github.tweeter042.alarmclock://smartthings-oauth",
            accessTokenExpiresAt = NOW + 20 * HOUR,
            lastSuccessAt = NOW - 26 * HOUR,
            lastFailureKind = SmartThingsException.Kind.AUTH_EXPIRED,
            lastFailureAt = NOW - 30 * 60_000L,
        ),
        check = Load.Failed(SmartThingsException(SmartThingsException.Kind.AUTH_EXPIRED)),
    )

    val watch = WearNode("node-1", "Galaxy Watch5 (A1B2)", nearby = true)

    val watchConnected = WatchUiState(
        status = WatchStatus(checked = true, connected = listOf(watch), withApp = listOf(watch), lastSyncAt = NOW - 2 * 60_000L),
    )

    val watchNoApp = WatchUiState(status = WatchStatus(checked = true, connected = listOf(watch), withApp = emptyList()))

    val sleep = SleepSessionInfo(
        start = NOW - 22 * HOUR - 50 * 60_000L,
        end = NOW - 15 * HOUR - 35 * 60_000L,
        title = null,
        stages = listOf(
            SleepStageInfo(NOW - 22 * HOUR - 50 * 60_000L, NOW - 21 * HOUR, SleepStageType.LIGHT),
            SleepStageInfo(NOW - 21 * HOUR, NOW - 19 * HOUR - 40 * 60_000L, SleepStageType.DEEP),
            SleepStageInfo(NOW - 19 * HOUR - 40 * 60_000L, NOW - 18 * HOUR, SleepStageType.LIGHT),
            SleepStageInfo(NOW - 18 * HOUR, NOW - 16 * HOUR - 25 * 60_000L, SleepStageType.REM),
            SleepStageInfo(NOW - 16 * HOUR - 25 * 60_000L, NOW - 16 * HOUR - 10 * 60_000L, SleepStageType.AWAKE),
            SleepStageInfo(NOW - 16 * HOUR - 10 * 60_000L, NOW - 15 * HOUR - 35 * 60_000L, SleepStageType.LIGHT),
        ),
        source = "com.sec.android.app.shealth",
    )

    val healthReady = HealthConnectUiState(availability = HealthAvailability.AVAILABLE, permitted = true, latest = Load.Ready(sleep), samsungHealthInstalled = true)
    val healthPermission = HealthConnectUiState(availability = HealthAvailability.AVAILABLE, permitted = false, samsungHealthInstalled = true)

    val apps = listOf(
        OpenAppTarget("com.spotify.music", "Spotify"),
        OpenAppTarget("com.google.android.apps.youtube.music", "YouTube Music"),
        OpenAppTarget("com.sec.android.app.music", "Samsung Music"),
        OpenAppTarget("com.tencent.ibg.joox", "JOOX"),
    )

    val music = MusicAppsUiState(loaded = true, apps = apps, spotifyInstalled = true, spotifyServiceFound = true, youTubeMusicInstalled = true)
}

/** Light where the theme has a light mode (Terminal, Neon and AMOLED are dark-only). */
internal fun defaultDark(themeId: ThemeId): Boolean = !ThemeCatalog.theme(themeId).supportsLight

/** SmartThings for the pickers: configured or not, with the sample lists. */
internal class PreviewSmartHome(configured: Boolean) : SmartHomeController {
    override val isConfigured: Flow<Boolean> = MutableStateFlow(configured)
    override suspend fun testConnection(): Result<Unit> = Result.success(Unit)
    override suspend fun devices(): Result<List<SmartDevice>> = Result.success(Samples.devices)
    override suspend fun scenes(): Result<List<SmartScene>> = Result.success(Samples.scenes)
    override suspend fun runScene(sceneId: String): Result<Unit> = Result.success(Unit)
    override suspend fun setSwitch(deviceIds: List<String>, on: Boolean): Result<Unit> = Result.success(Unit)
    override suspend fun setLevel(deviceIds: List<String>, percent: Int): Result<Unit> = Result.success(Unit)
    override suspend fun setColorTemperature(deviceIds: List<String>, kelvin: Int): Result<Unit> = Result.success(Unit)
}

internal class PreviewMusic : MusicLauncher {
    override fun installedTargets(): List<OpenAppTarget> = Samples.apps
    override fun launch(context: android.content.Context, target: OpenAppTarget): Boolean = true
    override suspend fun startSpotifyPlayback(uri: String): Boolean = false
    override fun stopSpotifyPlayback() = Unit
}

/** An AppGraph with only what the pickers read (anything else fails loudly). */
internal fun previewGraph(settings: AppSettings, smartHome: SmartHomeController = PreviewSmartHome(true), music: MusicLauncher = PreviewMusic()): AppGraph {
    val settingsRepo = object : SettingsRepository {
        override val settings: Flow<AppSettings> = flowOf(settings)
        override suspend fun current(): AppSettings = settings
        override suspend fun update(transform: (AppSettings) -> AppSettings) = Unit
    }
    return Proxy.newProxyInstance(AppGraph::class.java.classLoader, arrayOf(AppGraph::class.java)) { _, method, _ ->
        when (method.name) {
            "getSmartHome" -> smartHome
            "getMusic" -> music
            "getSettings" -> settingsRepo
            "toString" -> "PreviewGraph"
            "hashCode" -> 0
            else -> throw UnsupportedOperationException(method.name)
        }
    } as AppGraph
}

/** The app environment of a screenshot: settings, the frozen clock and the theme. */
@Composable
internal fun ScreenshotHost(settings: AppSettings, dark: Boolean, graph: AppGraph = previewGraph(settings), content: @Composable () -> Unit) {
    ProvideAppEnvironment(graph, settings) {
        CompositionLocalProvider(LocalUiClock provides FixedUiClock(Samples.NOW, Samples.ZONE)) {
            AlarmClockTheme(settings.appearance, settings.accessibility, forceDark = dark, content = content)
        }
    }
}

/**
 * A still picture of an `AppBottomSheet` over the dimmed screen (a real modal sheet lives in its
 * own window, which Robolectric composites at the wrong size), as the other modules do.
 */
@Composable
internal fun SheetFrame(title: String?, content: @Composable ColumnScope.() -> Unit) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val container = when (tokens.traits.cardFill) {
        CardFill.Frosted -> c.surface.copy(alpha = 0.96f)
        CardFill.Outline -> c.background
        CardFill.Solid -> c.surface
    }
    val b = AppTheme.border
    val border = if (b.isVisible) ContainerBorder(b.width, b.color, b.style == BorderStyle.Dashed) else null
    ThemedBackground(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(c.scrim)) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .themedContainer(tokens.shapes.sheet, SolidColor(container), border, ShadowSpec.None)
                    .navigationBarsPadding(),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 12.dp, bottom = 8.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .themedContainer(tokens.shapes.track, SolidColor(c.onSurfaceVariant.copy(alpha = 0.5f)), null, ShadowSpec.None),
                )
                CompositionLocalProvider(LocalContentColor provides c.onSurface) {
                    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                        if (title != null) {
                            Text(
                                text = if (tokens.traits.bracketedLabels) "> $title" else title,
                                style = tokens.typography.titleLarge,
                                color = c.onSurface,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                            )
                        }
                        content()
                    }
                }
            }
        }
    }
}
