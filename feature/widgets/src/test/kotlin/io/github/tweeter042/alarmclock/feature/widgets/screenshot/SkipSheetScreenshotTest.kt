package io.github.tweeter042.alarmclock.feature.widgets.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSheetSurface
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.ProvideAppEnvironment
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.widgets.glance.WidgetSamples
import io.github.tweeter042.alarmclock.feature.widgets.model.SkipAction
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestWidgetsApplication
import io.github.tweeter042.alarmclock.feature.widgets.tile.SkipNextSheetContent
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/**
 * A still picture of the skip sheet over the dimmed home screen. A real `ModalBottomSheet` lives
 * in its own dialog window, which Robolectric draws blank, so the sheet's body is drawn by
 * [AppSheetSurface], exactly as `AppBottomSheet` draws it in its window (no title, as in
 * `SkipNextConfirmActivity`).
 */
@Composable
private fun SheetOverHomeScreen(content: @Composable ColumnScope.() -> Unit) {
    ThemedBackground(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(AppTheme.colors.scrim), contentAlignment = Alignment.BottomCenter) {
            AppSheetSurface(title = null, content = content)
        }
    }
}

private fun sheetSettings(themeId: ThemeId, use24h: Boolean) = Board.settings(themeId, dark = null, use24h = use24h)
    .copy(accessibility = AccessibilitySettings(reduceMotion = true))

@Composable
private fun SheetHost(settings: AppSettings, dark: Boolean, turnOff: Boolean = false) {
    val graph = FakeAppGraph(settings = FakeSettingsRepository(settings))
    ProvideAppEnvironment(graph, settings) {
        CompositionLocalProvider(LocalUiClock provides FixedUiClock(Board.now, Board.clock.zone)) {
            AlarmClockTheme(settings.appearance, settings.accessibility, forceDark = dark) {
                SheetOverHomeScreen {
                    val sample = WidgetSamples.nextAlarm(LocalContext.current, Board.now, Board.clock.zone)
                    SkipNextSheetContent(
                        display = if (turnOff) sample.copy(skip = SkipAction.TURN_OFF) else sample,
                        onConfirm = {},
                        onOpenApp = {},
                        onCancel = {},
                    )
                }
            }
        }
    }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = TestWidgetsApplication::class)
class SkipSheetScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Board.clock.zone))
    }

    @Test
    fun minimalLight() {
        compose.setContent { SheetHost(sheetSettings(ThemeId.MINIMAL, use24h = false), dark = false) }
        compose.onRoot().captureRoboImage("$OUT/widget_skip_sheet_minimal.png")
    }

    @Test
    fun neonDark() {
        compose.setContent { SheetHost(sheetSettings(ThemeId.NEON, use24h = true), dark = true, turnOff = true) }
        compose.onRoot().captureRoboImage("$OUT/widget_skip_sheet_neon.png")
    }

    @Test
    @Config(fontScale = 2.0f)
    fun minimalAt200Percent() {
        compose.setContent { SheetHost(sheetSettings(ThemeId.MINIMAL, use24h = false), dark = false) }
        compose.onRoot().captureRoboImage("$OUT/widget_skip_sheet_minimal_font200.png")
    }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi", application = TestWidgetsApplication::class)
class SkipSheetThaiScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Board.clock.zone))
    }

    @Test
    fun minimalThai() {
        compose.setContent { SheetHost(sheetSettings(ThemeId.MINIMAL, use24h = true), dark = false) }
        compose.onRoot().captureRoboImage("$OUT/widget_skip_sheet_minimal_th.png")
    }
}
