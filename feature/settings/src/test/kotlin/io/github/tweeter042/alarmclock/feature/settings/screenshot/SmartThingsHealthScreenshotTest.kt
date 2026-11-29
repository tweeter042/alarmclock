package io.github.tweeter042.alarmclock.feature.settings.screenshot

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.reliability.HealthScore
import io.github.tweeter042.alarmclock.feature.settings.reliability.ReliabilityActions
import io.github.tweeter042.alarmclock.feature.settings.reliability.ReliabilityScreen
import io.github.tweeter042.alarmclock.feature.settings.reliability.ReliabilityUiState
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleHealth
import io.github.tweeter042.alarmclock.feature.settings.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.settings.testing.TestTime
import io.github.tweeter042.alarmclock.feature.settings.testing.sampleSettings
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/**
 * The health check when SmartThings no longer accepts the token (an expired personal token): the
 * SmartThings item comes first, open, with its button to the SmartThings screen. Minimal (light),
 * Neon (dark) and Thai.
 */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SmartThingsHealthScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    private fun state(status: HealthStatus): ReliabilityUiState {
        val items = SampleHealth.allGood.map {
            if (it.id == HealthItemId.SMARTTHINGS) SampleHealth.item(it.id, status, fixable = false, detail = "SmartThings UNAUTHORIZED (HTTP 401)") else it
        }
        return ReliabilityUiState(
            loading = false,
            items = items,
            summary = HealthScore.of(items),
            checkedAt = TestTime.NOW_MILLIS - 60_000L,
            isSamsung = true,
        )
    }

    private fun show(settings: AppSettings, dark: Boolean, status: HealthStatus, name: String) {
        compose.setContent { ScreenshotHost(settings, dark) { ReliabilityScreen(state(status), ReliabilityActions()) } }
        compose.waitForIdle()
        // Collapse the large title, then show the checks: the SmartThings item leads them.
        compose.onNodeWithTag(SettingsTestTags.RELIABILITY).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.RELIABILITY).performScrollToIndex(2)
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.healthItem(HealthItemId.SMARTTHINGS)).assertIsDisplayed()
        compose.onRoot().captureRoboImage("$OUT/settings_reliability_smartthings_$name.png")
    }

    @Test
    fun rejectedTokenMinimalLight() {
        show(sampleSettings(ThemeId.MINIMAL), dark = false, HealthStatus.ERROR, "error_minimal_light")
        compose.onNodeWithText("SmartThings settings").assertIsDisplayed()
    }

    @Test
    fun rejectedTokenNeonDark() = show(sampleSettings(ThemeId.NEON), dark = true, HealthStatus.ERROR, "error_neon_dark")

    @Test
    fun unreachableMinimalLight() = show(sampleSettings(ThemeId.MINIMAL), dark = false, HealthStatus.WARNING, "warning_minimal_light")

    @Test
    @Config(qualifiers = "th-w411dp-h891dp-xxhdpi")
    fun rejectedTokenThai() {
        val settings = sampleSettings(ThemeId.MINIMAL).let { it.copy(region = it.region.copy(language = AppLanguage.THAI)) }
        show(settings, dark = false, HealthStatus.ERROR, "error_th")
        compose.onNodeWithText("การตั้งค่า SmartThings").assertIsDisplayed()
    }
}
