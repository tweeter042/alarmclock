package io.github.tweeter042.alarmclock.wear.surfaces

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.wear.FakeSurfaceTexts
import io.github.tweeter042.alarmclock.wear.Fixtures
import io.github.tweeter042.alarmclock.wear.data.WatchState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class TileLayoutTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val device = DeviceParametersBuilders.DeviceParameters.Builder()
        .setScreenWidthDp(227)
        .setScreenHeightDp(227)
        .setScreenDensity(2f)
        .setScreenShape(DeviceParametersBuilders.SCREEN_SHAPE_ROUND)
        .setDevicePlatform(DeviceParametersBuilders.DEVICE_PLATFORM_WEAR_OS)
        .build()

    private fun render(state: WatchState): String {
        val content = TileContent.build(state, Fixtures.NOW, Fixtures.ZONE, FakeSurfaceTexts())
        val element = NextAlarmTileService.tileLayout(context, device, state, content, Fixtures.NOW)
        // The serialized proto carries every text and clickable id as UTF-8.
        return LayoutElementBuilders.Layout.fromLayoutElement(element).toByteArray().toString(Charsets.UTF_8)
    }

    @Test
    fun `the tile shows the next alarm with its switch and the nap button`() {
        val neon = ThemeCatalog.palette(ThemeId.NEON, null).dark
        val state = WatchState(
            alarms = Fixtures.payload(Fixtures.alarm(1L, 6, 30, label = "Work")),
            appearance = WearAppearancePayload(ThemeId.NEON, "cyberpunk", true, neon),
        )
        val proto = render(state)
        assertTrue(proto.contains("06:30"))
        assertTrue(proto.contains("Work"))
        assertTrue(proto.contains("Turn off"))
        assertTrue(proto.contains("Nap 20 min"))
        assertTrue(proto.contains("toggle/1/0/${Fixtures.NOW}"))
        assertTrue(proto.contains("nap/${Fixtures.NOW}"))
    }

    @Test
    fun `the tile without alarms has no switch`() {
        val proto = render(WatchState(alarms = Fixtures.payload()))
        assertTrue(proto.contains("No alarms on"))
        assertFalse(proto.contains("toggle/"))
    }
}
