package io.github.tweeter042.alarmclock.feature.settings

import androidx.compose.material3.Text
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingAppearance
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.CustomPalettes
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.navigation.AppearanceRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.HandwritingModelsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.OnboardingRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.ReliabilityRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SettingsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SmartThingsRoute
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeReliabilityChecker
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleHealth
import io.github.tweeter042.alarmclock.feature.settings.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.settings.testing.TestTime
import io.github.tweeter042.alarmclock.feature.settings.testing.sampleSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private fun launch(
        start: Any,
        graph: FakeAppGraph,
        settings: AppSettings = graph.settings.state.value,
        otherDestinations: NavGraphBuilder.() -> Unit = {},
    ) {
        compose.setContent {
            ScreenshotHost(settings, dark = false, graph = graph) {
                val nav = rememberNavController()
                NavHost(nav, startDestination = start) {
                    settingsGraph(nav)
                    otherDestinations()
                }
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
    fun aSmartThingsProblemOpensTheSmartThingsScreen() {
        val items = SampleHealth.allGood.map {
            if (it.id == HealthItemId.SMARTTHINGS) it.copy(status = HealthStatus.ERROR, fixable = false) else it
        }
        val checker = FakeReliabilityChecker(items = items)
        val graph = FakeAppGraph(settings = FakeSettingsRepository(sampleSettings()), reliability = checker)
        // feature:connected's screen (this module only knows its route).
        launch(ReliabilityRoute, graph) { composable<SmartThingsRoute> { Text("SmartThings screen") } }

        compose.onNodeWithTag(SettingsTestTags.RELIABILITY).performScrollToNode(hasText("SmartThings settings"))
        compose.onNodeWithText("SmartThings settings").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("SmartThings screen").assertIsDisplayed()
        // Fixed in the app, not in an Android settings screen.
        assertFalse(HealthItemId.SMARTTHINGS in checker.fixRequests)
    }

    @Test
    fun hubOpensTheHandwritingModels() {
        val graph = FakeAppGraph(settings = FakeSettingsRepository(sampleSettings()))
        // feature:missions' screen (this module only knows its route).
        launch(SettingsRoute, graph) { composable<HandwritingModelsRoute> { Text("Handwriting models screen") } }

        compose.onNodeWithTag(SettingsTestTags.HUB).performScrollToNode(hasText("Handwriting recognition"))
        compose.onNodeWithText("For the S Pen mission: download or delete English and Thai").assertIsDisplayed()
        compose.onNodeWithText("Handwriting recognition").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Handwriting models screen").assertIsDisplayed()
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
    fun appearanceCreatesAPaletteThatIsSelectedOnceSaved() {
        val settings = FakeSettingsRepository(sampleSettings(ThemeId.BRUTAL))
        val graph = FakeAppGraph(settings = settings)
        launch(AppearanceRoute, graph)
        // Brutal writes button labels in capitals.
        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).performScrollToNode(hasText("Create palette", ignoreCase = true))
        compose.onNodeWithText("Create palette", ignoreCase = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.PALETTE_EDITOR).assertIsDisplayed()
        compose.onAllNodesWithText("For the Brutal theme", ignoreCase = true).onFirst().assertExists()

        compose.onNodeWithTag(SettingsTestTags.PALETTE_EDITOR).performScrollToNode(hasText("Save palette", ignoreCase = true))
        compose.onNodeWithText("Save palette", ignoreCase = true).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).assertIsDisplayed()
        val appearance = settings.state.value.appearance
        val mine = appearance.customPalettes.single()
        assertEquals("My palette", mine.name)
        assertEquals(mine.id, appearance.paletteIdFor(ThemeId.BRUTAL))
        // Selected, it can be edited.
        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).performScrollToNode(hasText("Edit palette", ignoreCase = true))
        compose.onNodeWithText("Edit palette", ignoreCase = true).assertIsDisplayed()
    }

    @Test
    fun aDoubleTapOnSaveClosesOnlyThePaletteEditor() {
        val settings = FakeSettingsRepository(sampleSettings(ThemeId.BRUTAL))
        val graph = FakeAppGraph(settings = settings)
        launch(SettingsRoute, graph)
        compose.onNodeWithText("Appearance").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).performScrollToNode(hasText("Create palette", ignoreCase = true))
        compose.onNodeWithText("Create palette", ignoreCase = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.PALETTE_EDITOR).performScrollToNode(hasText("Save palette", ignoreCase = true))

        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Save palette", ignoreCase = true).performClick()
        compose.mainClock.advanceTimeBy(150)
        // The editor is still there while it slides away; a second tap must not close Appearance too.
        compose.onNodeWithText("Save palette", ignoreCase = true).assertIsNotEnabled().performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).assertIsDisplayed()
        compose.onNodeWithTag(SettingsTestTags.HUB).assertDoesNotExist()
        assertEquals(1, settings.state.value.appearance.customPalettes.size)
    }

    @Test
    fun aDoubleTapOnBackLeavesOneScreen() {
        val graph = FakeAppGraph(settings = FakeSettingsRepository(sampleSettings()))
        launch(SettingsRoute, graph)
        compose.onNodeWithText("Appearance").performClick()
        compose.waitForIdle()

        // Appearance's back arrow (the hub below is not composed now).
        val appearanceBack = compose.onNodeWithContentDescription("Navigate up").fetchSemanticsNode().id
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Navigate up").performClick()
        compose.mainClock.advanceTimeBy(150)
        // Appearance is still there while it slides away: a second tap on its arrow must not close the hub too.
        compose.onNode(SemanticsMatcher("Appearance's back arrow") { it.id == appearanceBack }).performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        compose.onNodeWithTag(SettingsTestTags.HUB).assertIsDisplayed()
        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).assertDoesNotExist()
    }

    @Test
    fun editingAPaletteMovesTheAlarmsThatUseIt() {
        val nightRed = CustomPalettes.startFrom(ThemeId.BRUTAL, null, "Night red")
        val settings = FakeSettingsRepository(
            sampleSettings(ThemeId.BRUTAL).let {
                it.copy(appearance = it.appearance.copy(customPalettes = listOf(nightRed), paletteByTheme = mapOf(ThemeId.BRUTAL to nightRed.id)))
            },
        )
        val alarms = FakeAlarmRepository(listOf(Alarm(id = 1, label = "Work", appearance = RingAppearance(ThemeId.BRUTAL, nightRed.id))))
        val graph = FakeAppGraph(settings = settings, alarms = alarms)
        launch(AppearanceRoute, graph)
        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).performScrollToNode(hasText("Edit palette", ignoreCase = true))
        compose.onNodeWithText("Edit palette", ignoreCase = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Night red").performTextReplacement("Night crimson")
        compose.onNodeWithTag(SettingsTestTags.PALETTE_EDITOR).performScrollToNode(hasText("Save palette", ignoreCase = true))
        compose.onNodeWithText("Save palette", ignoreCase = true).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).assertIsDisplayed()
        val crimson = settings.state.value.appearance.customPalettes.single()
        assertEquals("Night crimson", crimson.name)
        assertEquals("the alarm's own ring look follows", crimson.id, alarms.state.value.single().appearance.paletteId)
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
