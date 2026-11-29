package io.github.tweeter042.alarmclock.feature.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.ui.navigation.OnboardingRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SettingsRoute
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeReliabilityChecker
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleHealth
import io.github.tweeter042.alarmclock.feature.settings.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.settings.testing.TestTime
import io.github.tweeter042.alarmclock.feature.settings.testing.sampleSettings
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.TimeZone

/** The real destinations of :feature:settings in a NavHost, driven through the UI with a fake graph. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsFlowTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    private fun launch(start: Any, graph: FakeAppGraph, settings: AppSettings = graph.settings.state.value) {
        compose.setContent {
            ScreenshotHost(settings, dark = false, graph = graph) {
                val nav = rememberNavController()
                NavHost(nav, startDestination = start) { settingsGraph(nav) }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun hubOpensTheHealthCheckAndShowsTheScore() {
        val graph = FakeAppGraph(settings = FakeSettingsRepository(sampleSettings()), reliability = FakeReliabilityChecker(items = SampleHealth.allGood))
        launch(SettingsRoute, graph)
        compose.onNodeWithTag(SettingsTestTags.HUB).assertIsDisplayed()
        compose.onNodeWithText("100 %").assertIsDisplayed()
        compose.onNodeWithText("Reliability").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.RELIABILITY).assertIsDisplayed()
        compose.onNodeWithTag(SettingsTestTags.HEALTH_SCORE).assertIsDisplayed()
    }

    @Test
    fun hubOpensAppearanceAndAbout() {
        val graph = FakeAppGraph(settings = FakeSettingsRepository(sampleSettings()))
        launch(SettingsRoute, graph)
        compose.onNodeWithText("Appearance").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).assertIsDisplayed()
    }

    @Test
    fun theAboutScreenShowsTheDisclaimer() {
        val graph = FakeAppGraph(settings = FakeSettingsRepository(sampleSettings()))
        launch(SettingsRoute, graph)
        compose.onNodeWithTag(SettingsTestTags.HUB).performScrollToNode(hasText("About"))
        compose.onNodeWithText("About").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.ABOUT).assertIsDisplayed()
        compose.onNodeWithText("This app was developed with the assistance of AI (model: not specified). Version 1.0.0 (1), built 28 Nov 2026.", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun onboardingFinishesBySettingTheFlag() {
        val settings = FakeSettingsRepository(sampleSettings().copy(onboardingCompleted = false))
        val graph = FakeAppGraph(settings = settings, reliability = FakeReliabilityChecker(items = SampleHealth.allGood, samsung = false))
        launch(OnboardingRoute, graph)
        compose.onNodeWithTag(SettingsTestTags.ONBOARDING).assertIsDisplayed()
        compose.onNodeWithText("English").assertIsDisplayed()
        compose.onNodeWithText("ไทย").assertIsDisplayed()
        // Language, theme, permissions, watch, done.
        repeat(4) {
            compose.onNodeWithTag(SettingsTestTags.ONBOARDING_NEXT).performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithText("Get started").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(settings.state.value.onboardingCompleted)
    }
}
