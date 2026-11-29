package io.github.tweeter042.alarmclock.feature.connected.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsAuthMode
import io.github.tweeter042.alarmclock.core.model.settings.WatchSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.ProvideAppGraph
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsCommands
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Load
import io.github.tweeter042.alarmclock.feature.connected.ui.health.HealthConnectActions
import io.github.tweeter042.alarmclock.feature.connected.ui.health.HealthConnectScreen
import io.github.tweeter042.alarmclock.feature.connected.ui.health.HealthPrivacyScreen
import io.github.tweeter042.alarmclock.feature.connected.ui.health.HealthTags
import io.github.tweeter042.alarmclock.feature.connected.ui.music.MusicAppsActions
import io.github.tweeter042.alarmclock.feature.connected.ui.music.MusicAppsScreen
import io.github.tweeter042.alarmclock.feature.connected.ui.music.MusicTags
import io.github.tweeter042.alarmclock.feature.connected.ui.pickers.DevicePickerImpl
import io.github.tweeter042.alarmclock.feature.connected.ui.pickers.DevicePickerSheetContent
import io.github.tweeter042.alarmclock.feature.connected.ui.pickers.MusicPickerImpl
import io.github.tweeter042.alarmclock.feature.connected.ui.pickers.MusicPickerSheetContent
import io.github.tweeter042.alarmclock.feature.connected.ui.pickers.ScenePickerImpl
import io.github.tweeter042.alarmclock.feature.connected.ui.pickers.ScenePickerSheetContent
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.OAuthRedirectScreen
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsActions
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsScreen
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsTags
import io.github.tweeter042.alarmclock.feature.connected.ui.watch.RingModeSheetContent
import io.github.tweeter042.alarmclock.feature.connected.ui.watch.WatchActions
import io.github.tweeter042.alarmclock.feature.connected.ui.watch.WatchScreen
import io.github.tweeter042.alarmclock.feature.connected.ui.watch.WatchTags
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** The four screens, the pickers and their sheets in Minimal (light) and Neon (dark). */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ConnectedScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
    }

    private fun capture(
        name: String,
        theme: ThemeId = ThemeId.MINIMAL,
        scroll: Pair<String, Any>? = null,
        settings: AppSettings = Samples.settings(theme),
        swipesAfterScroll: Int = 0,
        content: @Composable () -> Unit,
    ) {
        compose.setContent { ScreenshotHost(settings, dark = defaultDark(theme), content = content) }
        compose.waitForIdle()
        scroll?.let { (tag, key) ->
            // A real swipe first: it goes through nested scrolling and collapses the large title
            // (a programmatic scroll alone would leave the expanded header over the content).
            compose.onNodeWithTag(tag).performTouchInput { swipeUp(startY = bottom * 0.9f, endY = bottom * 0.2f) }
            compose.waitForIdle()
            compose.onNodeWithTag(tag).performScrollToKey(key)
            compose.waitForIdle()
            repeat(swipesAfterScroll) {
                // Slow, so it scrolls by the distance without a fling.
                compose.onNodeWithTag(tag).performTouchInput { swipeUp(startY = bottom * 0.75f, endY = bottom * 0.4f, durationMillis = 1_500L) }
                compose.waitForIdle()
            }
        }
        compose.onRoot().captureRoboImage("$OUT/conn_$name.png")
    }

    // --- SmartThings -------------------------------------------------------------------------------

    @Test
    fun smartThingsNotConnected() = capture("smartthings_not_connected") {
        SmartThingsScreen(Samples.notConnected, SmartThingsActions(), onBack = {})
    }

    @Test
    fun smartThingsConnectForm() = capture("smartthings_token_form", scroll = SmartThingsTags.LIST to "connect") {
        SmartThingsScreen(Samples.notConnected, SmartThingsActions(), onBack = {})
    }

    @Test
    fun smartThingsConnectedNeon() = capture("smartthings_connected_neon", ThemeId.NEON) {
        SmartThingsScreen(Samples.connected, SmartThingsActions(), onBack = {})
    }

    @Test
    fun smartThingsDevicesNeon() = capture("smartthings_devices_neon", ThemeId.NEON, scroll = SmartThingsTags.LIST to "devices") {
        SmartThingsScreen(Samples.connected, SmartThingsActions(), onBack = {})
    }

    @Test
    fun smartThingsDevices() = capture("smartthings_devices", scroll = SmartThingsTags.LIST to "scenes") {
        SmartThingsScreen(Samples.connected, SmartThingsActions(), onBack = {})
    }

    @Test
    fun smartThingsOAuthRejected() = capture("smartthings_oauth_rejected", ThemeId.BRUTAL) {
        SmartThingsScreen(Samples.rejected.copy(modeShown = SmartThingsAuthMode.OAUTH), SmartThingsActions(), onBack = {})
    }

    @Test
    fun smartThingsOAuthForm() = capture("smartthings_oauth_form", scroll = SmartThingsTags.LIST to "connect") {
        SmartThingsScreen(Samples.rejected.copy(modeShown = SmartThingsAuthMode.OAUTH), SmartThingsActions(), onBack = {})
    }

    @Test
    fun smartThingsOAuthSignIn() = capture("smartthings_oauth_sign_in", scroll = SmartThingsTags.LIST to "connect", swipesAfterScroll = 1) {
        SmartThingsScreen(Samples.rejected.copy(modeShown = SmartThingsAuthMode.OAUTH), SmartThingsActions(), onBack = {})
    }

    @Test
    fun oauthRedirectDone() = capture("smartthings_oauth_done") {
        OAuthRedirectScreen(Load.Ready(listOf("Home")), onContinue = {})
    }

    // --- Galaxy Watch ------------------------------------------------------------------------------

    @Test
    fun watchConnected() = capture("watch_connected") {
        WatchScreen(Samples.watchConnected, WatchActions(), onBack = {})
    }

    @Test
    fun watchSyncOffBrutal() = capture("watch_sync_off_brutal", ThemeId.BRUTAL) {
        // Sync off: alarms, timers and the stopwatch all stay off the watch, and the screen says so.
        WatchScreen(Samples.watchConnected.copy(settings = WatchSettings(syncEnabled = false)), WatchActions(), onBack = {})
    }

    @Test
    fun watchNoAppNeon() = capture("watch_no_app_neon", ThemeId.NEON) {
        WatchScreen(Samples.watchNoApp, WatchActions(), onBack = {})
    }

    @Test
    fun watchInstall() = capture("watch_install", scroll = WatchTags.LIST to "install") {
        WatchScreen(Samples.watchNoApp, WatchActions(), onBack = {})
    }

    @Test
    fun watchModeSheet() = capture("watch_mode_sheet") {
        SheetFrame(stringResource(R.string.conn_watch_default_mode)) { RingModeSheetContent(WatchRingMode.WATCH_ONLY, onSave = { _, _ -> }) }
    }

    // --- Health Connect ----------------------------------------------------------------------------

    @Test
    fun healthReady() = capture("health_ready") {
        HealthConnectScreen(Samples.healthReady, HealthConnectActions(), onBack = {})
    }

    @Test
    fun healthPermissionNeon() = capture("health_permission_neon", ThemeId.NEON) {
        HealthConnectScreen(Samples.healthPermission, HealthConnectActions(), onBack = {})
    }

    @Test
    fun healthSamsungSteps() = capture("health_samsung", scroll = HealthTags.LIST to "samsung") {
        HealthConnectScreen(Samples.healthReady, HealthConnectActions(), onBack = {})
    }

    @Test
    fun healthPrivacy() = capture("health_privacy") { HealthPrivacyScreen(onClose = {}) }

    // --- Music apps --------------------------------------------------------------------------------

    @Test
    fun music() = capture("music") { MusicAppsScreen(Samples.music, MusicAppsActions(), onBack = {}) }

    @Test
    fun musicSpotifyNeon() = capture("music_spotify_neon", ThemeId.NEON, scroll = MusicTags.LIST to "spotify") {
        MusicAppsScreen(Samples.music, MusicAppsActions(), onBack = {})
    }

    // --- pickers -----------------------------------------------------------------------------------

    @Test
    fun pickers() = capture("pickers") { PickerGallery() }

    @Test
    fun pickersNeon() = capture("pickers_neon", ThemeId.NEON) { PickerGallery() }

    @Test
    fun pickersBrutal() = capture("pickers_brutal", ThemeId.BRUTAL) { PickerGallery() }

    @Test
    fun sceneSheet() = capture("picker_scene_sheet") {
        SheetFrame(stringResource(R.string.conn_picker_scene_title)) {
            ScenePickerSheetContent(Load.Ready(Samples.scenes), "scene-morning", running = null, onSelect = {}, onRun = {}, onRetry = {})
        }
    }

    @Test
    fun deviceSheetNeon() = capture("picker_device_sheet_neon", ThemeId.NEON) {
        SheetFrame(stringResource(R.string.conn_picker_device_title)) {
            DevicePickerSheetContent(Load.Ready(Samples.devices), listOf("dev-bedside", "dev-gone"), SmartThingsCommands.SWITCH_LEVEL, onRetry = {}, onDone = {})
        }
    }

    @Test
    fun musicSheet() = capture("picker_music_sheet") {
        SheetFrame(stringResource(R.string.conn_picker_app_title)) {
            MusicPickerSheetContent(
                Samples.apps,
                OpenAppTarget("com.spotify.music", "Spotify", uri = "spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"),
                onDone = {},
            )
        }
    }
}

/** The pickers as the alarm editor shows them, in every state. */
@Composable
internal fun PickerGallery() {
    val spacing = AppTheme.spacing
    val settings = Samples.settings(ThemeId.MINIMAL)
    ThemedBackground(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(spacing.screen),
            verticalArrangement = Arrangement.spacedBy(spacing.gutter),
        ) {
            SectionHeader(stringResource(R.string.conn_st_section_scenes))
            AppCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    ScenePickerImpl(selectedSceneId = "scene-morning", onSelected = {}, onOpenSetup = {})
                    ScenePickerImpl(selectedSceneId = null, onSelected = {}, onOpenSetup = {})
                }
            }
            SectionHeader(stringResource(R.string.conn_st_section_devices))
            AppCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    DevicePickerImpl(listOf("dev-bedside", "dev-strip"), SmartThingsCommands.SWITCH_LEVEL, onChange = {}, onOpenSetup = {})
                    ProvideAppGraph(previewGraph(settings, smartHome = PreviewSmartHome(configured = false))) {
                        DevicePickerImpl(emptyList(), SmartThingsCommands.SWITCH_LEVEL, onChange = {}, onOpenSetup = {})
                    }
                }
            }
            SectionHeader(stringResource(R.string.conn_music_title))
            AppCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    MusicPickerImpl(OpenAppTarget("com.spotify.music", "Spotify", uri = "spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"), onSelected = {})
                    MusicPickerImpl(null, onSelected = {})
                }
            }
        }
    }
}
