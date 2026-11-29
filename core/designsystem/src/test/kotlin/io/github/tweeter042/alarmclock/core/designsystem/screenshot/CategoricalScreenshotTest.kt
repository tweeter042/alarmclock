package io.github.tweeter042.alarmclock.core.designsystem.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** AppColors.categorical: eight category dots on a card, every theme in light and dark. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1700dp-xxhdpi")
class CategoricalScreenshotTest {

    @Test
    fun categoricalColoursInEveryTheme() {
        captureRoboImage("$OUT/categorical_colours.png") {
            Column {
                ThemeId.entries.forEach { themeId ->
                    val info = ThemeCatalog.theme(themeId)
                    Row {
                        (if (info.supportsLight) listOf(false, true) else listOf(true)).forEach { dark ->
                            AlarmClockTheme(
                                appearance = AppearanceSettings(themeId = themeId),
                                accessibility = AccessibilitySettings(reduceMotion = true),
                                forceDark = dark,
                            ) {
                                ThemedBackground(Modifier.weight(1f)) {
                                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "${info.nameEn} ${if (dark) "dark" else "light"}",
                                            style = AppTheme.typography.labelSmall,
                                            color = AppTheme.colors.onSurfaceVariant,
                                        )
                                        AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(8.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                AppTheme.colors.categorical(8).forEach { colour ->
                                                    Box(Modifier.size(16.dp).themedContainer(CircleShape, colour, null, ShadowSpec.None))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
