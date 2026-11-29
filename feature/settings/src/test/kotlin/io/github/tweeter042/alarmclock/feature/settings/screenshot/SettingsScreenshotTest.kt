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
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.TimeZone

/**
 * The main settings screens in Minimal (light) and Neon (dark): hub, appearance, health check,
 * a Samsung wizard step, About and onboarding. PNGs go to build/screenshots-out/.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsScreenshotTest(private val themeId: ThemeId, private val dark: Boolean) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} dark={1}")
        fun variants(): List<Array<Any>> = listOf(
            arrayOf(ThemeId.MINIMAL, false),
            arrayOf(ThemeId.NEON, true),
        )
    }

    @get:Rule
    val compose = createComposeRule()

    private val slug = themeId.name.lowercase(Locale.ROOT) + if (dark) "_dark" else "_light"
    private val settings: AppSettings = sampleSettings(themeId)

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(settings, dark) { content() } }
        compose.waitForIdle()
    }

    /** Collapses the large title with a real swipe, then shows list item [index]. */
    private fun scrollTo(tag: String, index: Int) {
        compose.onNodeWithTag(tag).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithTag(tag).performScrollToIndex(index)
    }

    private fun capture(name: String) = compose.onRoot().captureRoboImage("$OUT/settings_${name}_$slug.png")

    @Test
    fun hub() {
        show { SettingsHubScreen(ScreenshotStates.hub(settings), versionName = "1.0.0", onBack = {}, onOpen = {}) }
        capture("hub")
        compose.onNodeWithTag(SettingsTestTags.HUB).performTouchInput { swipeUp() }
        compose.waitForIdle()
        capture("hub_scrolled")
    }

    @Test
    fun appearance() {
        show { AppearanceScreen(ScreenshotStates.appearance(settings), AppearanceActions()) }
        capture("appearance")
        scrollTo(SettingsTestTags.APPEARANCE, 3)
        compose.waitForIdle()
        capture("appearance_fonts")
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

    private fun onboarding(step: OnboardingStep) {
        val state = ScreenshotStates.onboarding(settings)
        show {
            val pager = rememberPagerState(initialPage = state.steps.indexOf(step)) { state.steps.size }
            OnboardingScreen(state, AppLanguage.ENGLISH, pager, OnboardingActions())
        }
        capture("onboarding_${step.name.lowercase(Locale.ROOT)}")
    }

    @Test
    fun onboardingLanguage() = onboarding(OnboardingStep.LANGUAGE)

    @Test
    fun onboardingTheme() = onboarding(OnboardingStep.THEME)

    @Test
    fun onboardingPermissions() = onboarding(OnboardingStep.PERMISSIONS)
}
