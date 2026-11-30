package io.github.tweeter042.alarmclock.core.designsystem.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppNavigationBar
import io.github.tweeter042.alarmclock.core.designsystem.component.AppNavigationItem
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.ParameterizedRobolectricTestRunner

/** The icons of the Pixel theme as pixel art (SPEC §12), next to Brutal's smooth sharp symbols. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PixelIconsScreenshotTest(private val themeId: ThemeId, private val dark: Boolean) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} dark={1}")
        fun themes(): List<Array<Any>> = listOf(arrayOf(ThemeId.PIXEL, false), arrayOf(ThemeId.PIXEL, true), arrayOf(ThemeId.BRUTAL, false))
    }

    @Test
    fun icons() {
        captureThemed("icons_${themeId.slug()}_${if (dark) "dark" else "light"}", themeId, dark) { IconSheet() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconSheet() {
    val icons = listOf(
        AppIcons.Alarm, AppIcons.AlarmAdd, AppIcons.AlarmOff, AppIcons.Snooze, AppIcons.Timer, AppIcons.Stopwatch,
        AppIcons.WorldClock, AppIcons.Bedtime, AppIcons.Sunrise, AppIcons.Sun, AppIcons.Cloud, AppIcons.Rain,
        AppIcons.Settings, AppIcons.Add, AppIcons.Delete, AppIcons.Edit, AppIcons.Close, AppIcons.Check,
        AppIcons.Back, AppIcons.ChevronRight, AppIcons.More, AppIcons.Search, AppIcons.Info, AppIcons.Warning,
        AppIcons.Notifications, AppIcons.VolumeUp, AppIcons.Vibration, AppIcons.Music, AppIcons.Palette, AppIcons.Font,
        AppIcons.Play, AppIcons.Pause, AppIcons.Stop, AppIcons.Repeat, AppIcons.Calendar, AppIcons.Location,
        AppIcons.Watch, AppIcons.Phone, AppIcons.Battery, AppIcons.Lock, AppIcons.Mission, AppIcons.Math,
        AppIcons.QrCode, AppIcons.Camera, AppIcons.Steps, AppIcons.Handwriting, AppIcons.Health, AppIcons.Backspace,
    )
    ThemedBackground(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Icons", style = AppTheme.typography.titleLarge, color = AppTheme.colors.onBackground)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                icons.forEach { Icon(it, contentDescription = null, tint = AppTheme.colors.onBackground, modifier = Modifier.size(40.dp)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                icons.take(12).forEach { Icon(it, contentDescription = null, tint = AppTheme.colors.primary, modifier = Modifier.size(24.dp)) }
            }
            AppNavigationBar {
                AppNavigationItem(selected = true, onClick = {}, icon = AppIcons.Alarm, label = "Alarm")
                AppNavigationItem(selected = false, onClick = {}, icon = AppIcons.WorldClock, label = "World")
                AppNavigationItem(selected = false, onClick = {}, icon = AppIcons.Timer, label = "Timer")
                AppNavigationItem(selected = false, onClick = {}, icon = AppIcons.Stopwatch, label = "Watch")
                AppNavigationItem(selected = false, onClick = {}, icon = AppIcons.Bedtime, label = "Sleep")
            }
        }
    }
}
