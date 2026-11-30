package io.github.tweeter042.alarmclock.feature.settings.integrations

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeConnection
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeSmartHome
import io.github.tweeter042.alarmclock.feature.settings.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.settings.testing.TestTime
import io.github.tweeter042.alarmclock.feature.settings.testing.sampleSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.TimeZone

/**
 * Settings › Integrations says how SmartThings stands the way its own screen and the health check
 * do: a token SmartThings refused (expired, revoked) no longer reads "Connected".
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class IntegrationsSmartThingsTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theSummaryFollowsTheConnection() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            val graph = FakeAppGraph(settings = FakeSettingsRepository(sampleSettings()), smartHome = FakeSmartHome(SmartHomeConnection.CONNECTED))
            val vm = IntegrationsViewModel(
                graph.settings, graph.weather, graph.holidayProvider, graph.calendar, graph.calendarRules, graph.locationAlarms,
                graph.smartHome, graph.wear, graph.health, graph.music,
            )
            assertEquals(SmartHomeConnection.CONNECTED, vm.state.value.smartThings)
            // SmartThings refused the token at its last call (the setup itself is unchanged).
            graph.smartHome.connection.value = SmartHomeConnection.SIGN_IN_AGAIN
            assertEquals(SmartHomeConnection.SIGN_IN_AGAIN, vm.state.value.smartThings)
            graph.smartHome.connection.value = SmartHomeConnection.PAUSED
            assertEquals(SmartHomeConnection.PAUSED, vm.state.value.smartThings)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun summaryFor(connection: SmartHomeConnection, settings: AppSettings = sampleSettings()): IntegrationsSmartThingsTest {
        compose.setContent {
            ScreenshotHost(settings, dark = false) {
                IntegrationsScreen(IntegrationsUiState(settings = settings, smartThings = connection), onBack = {}, onNavigate = {})
            }
        }
        compose.waitForIdle()
        return this
    }

    private fun assertSummary(summary: String) {
        compose.onNodeWithTag(SettingsTestTags.INTEGRATIONS).performScrollToNode(hasText("SmartThings"))
        compose.onNodeWithText(summary, substring = true).assertExists()
    }

    @Test
    fun aRefusedSignInIsNotConnected() {
        summaryFor(SmartHomeConnection.SIGN_IN_AGAIN).assertSummary("New sign-in needed")
        compose.onNodeWithText("Connected").assertDoesNotExist()
    }

    @Test
    fun connected() {
        summaryFor(SmartHomeConnection.CONNECTED).assertSummary("Connected")
    }

    @Test
    fun paused() {
        summaryFor(SmartHomeConnection.PAUSED).assertSummary("Paused")
    }

    @Test
    fun notSetUp() {
        summaryFor(SmartHomeConnection.NOT_SET_UP).assertSummary("Not connected")
    }

    @Test
    fun thai() {
        RuntimeEnvironment.setQualifiers("+th")
        val thai = sampleSettings().let { it.copy(region = it.region.copy(language = AppLanguage.THAI)) }
        summaryFor(SmartHomeConnection.SIGN_IN_AGAIN, thai).assertSummary("ต้องลงชื่อเข้าใช้ใหม่")
    }
}
