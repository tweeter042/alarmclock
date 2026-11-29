package io.github.tweeter042.alarmclock.feature.connected.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.connected.ui.music.MusicAppsActions
import io.github.tweeter042.alarmclock.feature.connected.ui.music.MusicAppsScreen
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsActions
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsScreen
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsTags
import io.github.tweeter042.alarmclock.feature.connected.ui.watch.WatchActions
import io.github.tweeter042.alarmclock.feature.connected.ui.watch.WatchScreen
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** Dynamic type at 200 %: nothing may be clipped or overlap. */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2.0f)
class ConnectedLargeFontScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
    }

    private fun capture(name: String, scroll: Pair<String, Any>? = null, content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(Samples.settings(ThemeId.MINIMAL), dark = false, content = content) }
        compose.waitForIdle()
        scroll?.let { (tag, key) ->
            compose.onNodeWithTag(tag).performTouchInput { swipeUp(startY = bottom * 0.9f, endY = bottom * 0.2f) }
            compose.waitForIdle()
            compose.onNodeWithTag(tag).performScrollToKey(key)
            compose.waitForIdle()
        }
        compose.onRoot().captureRoboImage("$OUT/conn_${name}_font200.png")
    }

    @Test
    fun smartThingsStatus() = capture("smartthings", scroll = SmartThingsTags.LIST to "status") {
        SmartThingsScreen(Samples.connected, SmartThingsActions(), onBack = {})
    }

    @Test
    fun smartThingsDevices() = capture("smartthings_devices", scroll = SmartThingsTags.LIST to "devices") {
        SmartThingsScreen(Samples.connected, SmartThingsActions(), onBack = {})
    }

    @Test
    fun watch() = capture("watch") { WatchScreen(Samples.watchConnected, WatchActions(), onBack = {}) }

    @Test
    fun music() = capture("music") { MusicAppsScreen(Samples.music, MusicAppsActions(), onBack = {}) }

    @Test
    fun pickers() = capture("pickers") { PickerGallery() }
}
