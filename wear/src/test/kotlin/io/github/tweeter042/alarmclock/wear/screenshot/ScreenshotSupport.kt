package io.github.tweeter042.alarmclock.wear.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeSource
import androidx.wear.compose.material3.TimeText
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.wear.ui.theme.WearTheme

internal const val OUT = "build/screenshots-out"
private const val SETTLE_MILLIS = 1_000L

/** Galaxy Watch5 44 mm class round screen (Roborazzi's WearOSLargeRound). */
internal const val ROUND = "w227dp-h227dp-small-long-round-watch-xhdpi-keyshidden-nonav"
internal const val ROUND_THAI = "th-$ROUND"

/** The synced appearance of a theme (the phone always sends the dark palette). */
internal fun appearance(themeId: ThemeId, paletteId: String? = null): WearAppearancePayload {
    val palette = ThemeCatalog.palette(themeId, paletteId)
    return WearAppearancePayload(themeId, palette.id, dark = true, colors = palette.dark)
}

private object FixedTime : TimeSource {
    @Composable
    override fun currentTime(): String = "22:30"
}

/**
 * Renders [content] as the watch shows it: the synced theme, the round screen (masked so the
 * corners show what is cut off) and a fixed time at the top.
 */
internal fun ComposeContentTestRule.shoot(
    name: String,
    themeId: ThemeId,
    paletteId: String? = null,
    language: String = "en",
    timeText: Boolean = true,
    content: @Composable () -> Unit,
) {
    // Manual clock: screens with ticking clocks or running stopwatches never go idle otherwise.
    mainClock.autoAdvance = false
    setContent {
        WearTheme(appearance = appearance(themeId, paletteId), language = language) {
            Box(Modifier.fillMaxSize().background(Color(0xFF2B2B2B))) {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(Color.Black)) {
                    AppScaffold(timeText = { if (timeText) TimeText(timeSource = FixedTime) }) {
                        content()
                    }
                }
            }
        }
    }
    mainClock.advanceTimeBy(SETTLE_MILLIS)
    onRoot().captureRoboImage("$OUT/$name.png")
}
