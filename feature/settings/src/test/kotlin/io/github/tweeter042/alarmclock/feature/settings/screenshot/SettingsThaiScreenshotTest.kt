package io.github.tweeter042.alarmclock.feature.settings.screenshot

import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.YearStyle
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.about.AboutActions
import io.github.tweeter042.alarmclock.feature.settings.about.AboutScreen
import io.github.tweeter042.alarmclock.feature.settings.appearance.AppearanceActions
import io.github.tweeter042.alarmclock.feature.settings.appearance.AppearanceScreen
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
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleBuild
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
 * Thai (Minimal, light): the same screens as [SettingsScreenshotTest], to catch clipped or badly
 * wrapped Thai. About also uses the Buddhist year.
 */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi")
class SettingsThaiScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val settings: AppSettings = sampleSettings(ThemeId.MINIMAL).let {
        it.copy(region = it.region.copy(language = AppLanguage.THAI, yearStyle = YearStyle.BUDDHIST))
    }

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    private fun show(appSettings: AppSettings = settings, content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(appSettings, dark = false) { content() } }
        compose.waitForIdle()
    }

    /** Collapses the large title with a real swipe, then shows list item [index]. */
    private fun scrollTo(tag: String, index: Int) {
        compose.onNodeWithTag(tag).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithTag(tag).performScrollToIndex(index)
    }

    private fun capture(name: String) = compose.onRoot().captureRoboImage("$OUT/settings_th_$name.png")

    @Test
    fun hub() {
        show { SettingsHubScreen(ScreenshotStates.hub(settings), versionName = "1.0.0", onBack = {}, onOpen = {}) }
        capture("hub")
    }

    @Test
    fun appearance() {
        show { AppearanceScreen(ScreenshotStates.appearance(settings), AppearanceActions()) }
        capture("appearance")
        scrollTo(SettingsTestTags.APPEARANCE, 6)
        compose.waitForIdle()
        capture("appearance_icon")
    }

    @Test
    fun reliability() {
        show { ReliabilityScreen(ScreenshotStates.reliability(settings), ReliabilityActions()) }
        capture("reliability")
        scrollTo(SettingsTestTags.RELIABILITY, 4)
        compose.waitForIdle()
        capture("reliability_items")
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
    fun about() {
        show { AboutScreen(ScreenshotStates.about(), SampleBuild.info, AboutActions()) }
        capture("about")
    }

    @Test
    fun aboutThaiNumerals() {
        val numerals = settings.copy(region = settings.region.copy(numerals = NumeralStyle.THAI))
        show(numerals) { AboutScreen(ScreenshotStates.about(), SampleBuild.info, AboutActions()) }
        capture("about_thai_numerals")
    }

    @Test
    fun onboardingPermissions() {
        val state = ScreenshotStates.onboarding(settings)
        show {
            val pager = rememberPagerState(initialPage = state.steps.indexOf(OnboardingStep.PERMISSIONS)) { state.steps.size }
            OnboardingScreen(state, AppLanguage.THAI, pager, OnboardingActions())
        }
        capture("onboarding_permissions")
    }

    @Test
    fun onboardingLanguage() {
        val state = ScreenshotStates.onboarding(settings)
        show {
            val pager = rememberPagerState(initialPage = 0) { state.steps.size }
            OnboardingScreen(state, AppLanguage.THAI, pager, OnboardingActions())
        }
        capture("onboarding_language")
    }
}
