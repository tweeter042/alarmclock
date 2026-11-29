package io.github.tweeter042.alarmclock.feature.settings.screenshot

import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.hub.SettingsHubScreen
import io.github.tweeter042.alarmclock.feature.settings.onboarding.OnboardingActions
import io.github.tweeter042.alarmclock.feature.settings.onboarding.OnboardingScreen
import io.github.tweeter042.alarmclock.feature.settings.onboarding.OnboardingStep
import io.github.tweeter042.alarmclock.feature.settings.reliability.ReliabilityActions
import io.github.tweeter042.alarmclock.feature.settings.reliability.ReliabilityScreen
import io.github.tweeter042.alarmclock.feature.settings.samsung.SamsungSetup
import io.github.tweeter042.alarmclock.feature.settings.samsung.SamsungSetupActions
import io.github.tweeter042.alarmclock.feature.settings.samsung.SamsungSetupScreen
import io.github.tweeter042.alarmclock.feature.settings.samsung.SamsungStep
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

/** The system font at 200 % (the largest Android offers): nothing may be clipped or overlap. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2.0f)
class SettingsLargeFontScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val settings = sampleSettings(ThemeId.MINIMAL)

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(settings, dark = false) { content() } }
        compose.waitForIdle()
    }

    private fun capture(name: String) = compose.onRoot().captureRoboImage("$OUT/settings_font200_$name.png")

    @Test
    fun hub() {
        show { SettingsHubScreen(ScreenshotStates.hub(settings), versionName = "1.0.0", onBack = {}, onOpen = {}) }
        compose.onNodeWithTag(SettingsTestTags.HUB).performTouchInput { swipeUp() }
        compose.waitForIdle()
        capture("hub")
    }

    @Test
    fun reliability() {
        show { ReliabilityScreen(ScreenshotStates.reliability(settings), ReliabilityActions()) }
        compose.onNodeWithTag(SettingsTestTags.RELIABILITY).performTouchInput { swipeUp() }
        compose.waitForIdle()
        capture("reliability")
    }

    @Test
    fun samsungWizardStep() {
        show {
            val pager = rememberPagerState(initialPage = SamsungSetup.steps.indexOf(SamsungStep.NEVER_SLEEPING)) { SamsungSetup.steps.size }
            SamsungSetupScreen(ScreenshotStates.samsung(), pager, SamsungSetupActions())
        }
        capture("samsung_never_sleeping")
    }

    @Test
    @Config(qualifiers = "th-w411dp-h891dp-xxhdpi")
    fun onboardingPermissionsThai() {
        val state = ScreenshotStates.onboarding(settings)
        show {
            val pager = rememberPagerState(initialPage = state.steps.indexOf(OnboardingStep.PERMISSIONS)) { state.steps.size }
            OnboardingScreen(state, AppLanguage.THAI, pager, OnboardingActions())
        }
        capture("th_onboarding_permissions")
    }
}
