package io.github.tweeter042.alarmclock.feature.connected.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsAuthMode
import io.github.tweeter042.alarmclock.core.model.settings.WatchSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsCommands
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Load
import io.github.tweeter042.alarmclock.feature.connected.ui.health.HealthConnectActions
import io.github.tweeter042.alarmclock.feature.connected.ui.health.HealthConnectScreen
import io.github.tweeter042.alarmclock.feature.connected.ui.health.HealthTags
import io.github.tweeter042.alarmclock.feature.connected.ui.music.MusicAppsActions
import io.github.tweeter042.alarmclock.feature.connected.ui.music.MusicAppsScreen
import io.github.tweeter042.alarmclock.feature.connected.ui.music.MusicTags
import io.github.tweeter042.alarmclock.feature.connected.ui.pickers.DevicePickerSheetContent
import io.github.tweeter042.alarmclock.feature.connected.ui.pickers.MusicPickerSheetContent
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsActions
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsScreen
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsTags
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

/** Thai: every screen in Minimal (light), to catch clipped or badly wrapped Thai text. */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi")
class ConnectedThaiScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
    }

    private val thai: AppSettings = Samples.settings(ThemeId.MINIMAL).let { s ->
        s.copy(region = s.region.copy(language = AppLanguage.THAI))
    }

    private fun capture(name: String, settings: AppSettings = thai, scroll: Pair<String, Any>? = null, content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(settings, dark = false, content = content) }
        compose.waitForIdle()
        scroll?.let { (tag, key) ->
            // A real swipe first: it goes through nested scrolling and collapses the large title
            // (a programmatic scroll alone would leave the expanded header over the content).
            compose.onNodeWithTag(tag).performTouchInput { swipeUp(startY = bottom * 0.9f, endY = bottom * 0.2f) }
            compose.waitForIdle()
            compose.onNodeWithTag(tag).performScrollToKey(key)
            compose.waitForIdle()
        }
        compose.onRoot().captureRoboImage("$OUT/conn_${name}_th.png")
    }

    @Test
    fun smartThingsConnected() = capture("smartthings_connected") {
        SmartThingsScreen(Samples.connected, SmartThingsActions(), onBack = {})
    }

    @Test
    fun smartThingsTokenForm() = capture("smartthings_token_form", scroll = SmartThingsTags.LIST to "connect") {
        SmartThingsScreen(Samples.notConnected, SmartThingsActions(), onBack = {})
    }

    @Test
    fun smartThingsOAuthForm() = capture("smartthings_oauth_form", scroll = SmartThingsTags.LIST to "connect") {
        SmartThingsScreen(Samples.rejected.copy(modeShown = SmartThingsAuthMode.OAUTH), SmartThingsActions(), onBack = {})
    }

    @Test
    fun smartThingsDevices() = capture("smartthings_devices", scroll = SmartThingsTags.LIST to "devices") {
        SmartThingsScreen(Samples.connected, SmartThingsActions(), onBack = {})
    }

    @Test
    fun watch() = capture("watch") { WatchScreen(Samples.watchConnected, WatchActions(), onBack = {}) }

    @Test
    fun watchSyncOff() = capture("watch_sync_off") {
        WatchScreen(Samples.watchConnected.copy(settings = WatchSettings(syncEnabled = false)), WatchActions(), onBack = {})
    }

    @Test
    fun watchInstall() = capture("watch_install", scroll = WatchTags.LIST to "install") {
        WatchScreen(Samples.watchNoApp, WatchActions(), onBack = {})
    }

    @Test
    fun health() = capture("health") { HealthConnectScreen(Samples.healthReady, HealthConnectActions(), onBack = {}) }

    @Test
    fun healthThaiNumerals() = capture(
        "health_numerals",
        settings = thai.copy(region = thai.region.copy(numerals = NumeralStyle.THAI)),
        scroll = HealthTags.LIST to "latest",
    ) { HealthConnectScreen(Samples.healthReady, HealthConnectActions(), onBack = {}) }

    @Test
    fun music() = capture("music") { MusicAppsScreen(Samples.music, MusicAppsActions(), onBack = {}) }

    @Test
    fun musicSpotify() = capture("music_spotify", scroll = MusicTags.LIST to "spotify") {
        MusicAppsScreen(Samples.music, MusicAppsActions(), onBack = {})
    }

    @Test
    fun pickers() = capture("pickers") { PickerGallery() }

    @Test
    fun deviceSheet() = capture("picker_device_sheet") {
        SheetFrame(stringResource(R.string.conn_picker_device_title)) {
            DevicePickerSheetContent(Load.Ready(Samples.devices), listOf("dev-bedside"), SmartThingsCommands.SWITCH_LEVEL, onRetry = {}, onDone = {})
        }
    }

    @Test
    fun musicSheet() = capture("picker_music_sheet") {
        SheetFrame(stringResource(R.string.conn_picker_app_title)) {
            MusicPickerSheetContent(Samples.apps, OpenAppTarget("com.google.android.apps.youtube.music", "YouTube Music"), onDone = {})
        }
    }
}
