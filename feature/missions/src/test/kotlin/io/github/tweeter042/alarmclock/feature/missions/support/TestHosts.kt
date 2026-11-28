package io.github.tweeter042.alarmclock.feature.missions.support

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.ProvideAppEnvironment
import io.github.tweeter042.alarmclock.feature.missions.platform.LocalMissionPlatform
import io.github.tweeter042.alarmclock.feature.missions.platform.MissionPlatform

/**
 * The environment a mission screen runs in: graph, settings, formatters, the theme and the fake
 * platform. Reduce motion is on so infinite animations cannot keep the test clock busy.
 */
@Composable
fun MissionTestHost(
    platform: MissionPlatform,
    graph: AppGraph = TestAppGraph(),
    themeId: ThemeId = ThemeId.MINIMAL,
    dark: Boolean = false,
    region: RegionSettings = RegionSettings(),
    background: Boolean = true,
    content: @Composable () -> Unit,
) {
    val settings = AppSettings(
        appearance = AppearanceSettings(themeId = themeId),
        region = region,
        accessibility = AccessibilitySettings(reduceMotion = true),
    )
    ProvideAppEnvironment(graph, settings) {
        CompositionLocalProvider(LocalMissionPlatform provides platform) {
            AlarmClockTheme(settings.appearance, settings.accessibility, forceDark = dark) {
                if (background) ThemedBackground(Modifier.fillMaxSize()) { content() } else content()
            }
        }
    }
}
