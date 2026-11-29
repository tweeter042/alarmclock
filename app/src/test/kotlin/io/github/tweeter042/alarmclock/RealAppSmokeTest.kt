package io.github.tweeter042.alarmclock

import android.app.LocaleManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.alarm.DefaultAlarmEngine
import io.github.tweeter042.alarmclock.core.alarm.reliability.DefaultReliabilityChecker
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.engine.AppRingUiLauncher
import io.github.tweeter042.alarmclock.engine.CompositeEngineHooks
import io.github.tweeter042.alarmclock.engine.LazyBriefingComposer
import io.github.tweeter042.alarmclock.engine.LazyCalendarSource
import io.github.tweeter042.alarmclock.engine.LazyEngineHooks
import io.github.tweeter042.alarmclock.engine.LazyHolidayProvider
import io.github.tweeter042.alarmclock.engine.LazyMusicLauncher
import io.github.tweeter042.alarmclock.engine.LazySpeaker
import io.github.tweeter042.alarmclock.engine.LazyWeatherProvider
import io.github.tweeter042.alarmclock.engine.LazyWearBridge
import io.github.tweeter042.alarmclock.engine.WidgetRefreshHooks
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsTestTags
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.icon.AppIconSwitcher
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/**
 * End to end with the real Application, the real AppGraph and core:data storage: a fresh install
 * opens onboarding, finishing it lands on the alarm list, and the graph is wired as promised.
 *
 * One test only: core:data keeps one DataStore per process, so a second test in this JVM would
 * see this test's settings.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class RealAppSmokeTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun freshInstallRunsEndToEnd() {
        val app = ApplicationProvider.getApplicationContext<AlarmClockApplication>()
        val graph = app.appGraph

        // Wiring: build info from BuildConfig, every core:data repository, the real engine, the
        // integrations and the connected devices.
        assertEquals(BuildConfig.APPLICATION_ID, graph.buildInfo.applicationId)
        assertEquals(BuildConfig.VERSION_CODE, graph.buildInfo.versionCode)
        assertEquals(BuildConfig.VERSION_NAME, graph.buildInfo.versionName)
        assertEquals(BuildConfig.BUILD_DATE, graph.buildInfo.buildDate)
        assertEquals(BuildConfig.AI_MODEL_NAME, graph.buildInfo.aiModelName)
        assertTrue(graph.appScope.isActive)
        listOf(
            graph.settings, graph.secrets, graph.alarms, graph.holidays, graph.timers, graph.stopwatch, graph.worldClocks,
            graph.events, graph.routine, graph.missionAssets, graph.calendarRules, graph.locationAlarms, graph.backup,
            graph.changelog,
        ).forEach {
            assertTrue(it.javaClass.name, it.javaClass.name.startsWith("io.github.tweeter042.alarmclock.core.data."))
        }
        assertTrue(graph.appIcons is AppIconSwitcher)
        assertTrue(graph.engine is DefaultAlarmEngine)
        assertTrue("one engine per process", graph.engine === app.alarmEngine)
        assertTrue(graph.reliability is DefaultReliabilityChecker)
        listOf(graph.weather, graph.holidayProvider, graph.calendar, graph.speaker, graph.briefing, graph.quotes, graph.news).forEach {
            assertTrue(it.javaClass.name, it.javaClass.name.startsWith("io.github.tweeter042.alarmclock.feature.integrations."))
        }
        listOf(graph.smartHome, graph.wear, graph.health, graph.music).forEach {
            assertTrue(it.javaClass.name, it.javaClass.name.startsWith("io.github.tweeter042.alarmclock.feature.connected."))
        }
        val defaultGraph = graph as DefaultAppGraph
        assertTrue("one set of connected services", app.connectedServices === defaultGraph.connected)

        // The engine gets stand-ins that create the real members on first use: the same objects.
        val deps = defaultGraph.engineDependencies
        assertSame(AppRingUiLauncher, deps.ringUi)
        assertEquals(graph.buildInfo, deps.buildInfo)
        assertSame(graph.speaker, (deps.speaker as LazySpeaker).delegate)
        assertSame(graph.briefing, (deps.briefing as LazyBriefingComposer).delegate)
        assertSame(graph.weather, (deps.weather as LazyWeatherProvider).delegate)
        assertSame(graph.holidayProvider, (deps.holidays as LazyHolidayProvider).delegate)
        // The engine's calendar reports an unreadable calendar instead of "no events".
        assertSame(defaultGraph.integrations.engineCalendar, (deps.calendar as LazyCalendarSource).delegate)
        assertSame(graph.wear, (deps.wear as LazyWearBridge).delegate)
        assertSame(graph.music, (deps.music as LazyMusicLauncher).delegate)
        val hooks = (deps.hooks as CompositeEngineHooks).delegates
        assertEquals(4, hooks.size)
        assertTrue(hooks.any { it is WidgetRefreshHooks })
        assertTrue(hooks.any { it === defaultGraph.sleep.hooks })
        val lazyHooks = hooks.filterIsInstance<LazyEngineHooks>().map { it.delegate }
        assertTrue(lazyHooks.any { it === defaultGraph.integrations.hooks })
        assertTrue(lazyHooks.any { it === defaultGraph.connected.hooks })

        // Started unlocked: the unlocked start-up ran in onCreate and waits for nothing.
        assertTrue(app.unlockedStartup.hasRun)
        assertFalse(app.unlockedStartup.isWaiting)
        assertNull(graph.engine.activeRing.value)
        runBlocking {
            val before = System.currentTimeMillis()
            val triggerAt = graph.engine.startNap(20)
            assertTrue(triggerAt >= before + 20 * 60_000L)
            val alarmManager = app.getSystemService(android.app.AlarmManager::class.java)
            assertEquals("the nap is registered with AlarmManager", triggerAt, alarmManager.nextAlarmClock?.triggerTime)
            assertTrue("the bundled changelog is readable", graph.changelog.entryFor(BuildConfig.VERSION_CODE) != null)
        }

        // First run: English is set explicitly before any activity exists.
        assertEquals("en", app.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags())

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            compose.waitUntilAtLeastOneExists(hasTestTag(SettingsTestTags.ONBOARDING), timeoutMillis = 10_000)
            compose.onNodeWithTag(SettingsTestTags.ONBOARDING).assertIsDisplayed()

            runBlocking { graph.settings.update { it.copy(onboardingCompleted = true) } }
            compose.waitUntilAtLeastOneExists(hasTestTag(AlarmsTestTags.LIST), timeoutMillis = 10_000)
            compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
            compose.onNodeWithText("World clock").assertIsDisplayed()

            // First install: the version is recorded without showing What's New.
            compose.waitUntil(timeoutMillis = 10_000) {
                runBlocking { graph.settings.current().lastSeenVersionCode } == BuildConfig.VERSION_CODE
            }
            assertEquals(AppLanguage.ENGLISH, runBlocking { graph.settings.current().region.language })
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
