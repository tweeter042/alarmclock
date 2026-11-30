package io.github.tweeter042.alarmclock

import android.app.LocaleManager
import android.content.Intent
import android.os.LocaleList
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.ui.semantics.SemanticsActions
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsTestTags
import io.github.tweeter042.alarmclock.feature.clock.ClockTestTags
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.sleep.SleepTestTags
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/**
 * The app shell on Robolectric with an in-memory graph: onboarding gate, bottom bar, MainIntents
 * deep links, What's New, the language mirror, and screens reached from the shell (Settings and
 * its screens, the alarm editor's missions). The alarm list and editor are the real
 * :feature:alarms screens (found by [AlarmsTestTags]), the clock tabs the real :feature:clock
 * screens (found by [ClockTestTags]), the sleep screens the real :feature:sleep ones (found by
 * [SleepTestTags]) and the settings the real :feature:settings ones ([SettingsTestTags]).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
class MainActivityTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: TestApplication get() = ApplicationProvider.getApplicationContext()

    /** Robolectric drives the lifecycle synchronously (ActivityScenario.close() deadlocks inside the compose rule). */
    private var controller: ActivityController<MainActivity>? = null
    private val activity: MainActivity get() = controller!!.get()

    private val onboarded = AppSettings(onboardingCompleted = true, lastSeenVersionCode = 1)

    @Before
    fun followSystemLanguage() {
        app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.getEmptyLocaleList()
    }

    @After
    fun close() {
        controller?.let { if (!it.get().isDestroyed) it.pause().stop().destroy() }
    }

    private fun launch(graph: TestAppGraph, intent: Intent = Intent(app, MainActivity::class.java)): ActivityController<MainActivity> {
        app.graph = graph
        return Robolectric.buildActivity(MainActivity::class.java, intent).setup().also { controller = it }
    }

    private fun launch(settings: AppSettings, intent: Intent = Intent(app, MainActivity::class.java)) =
        launch(TestAppGraph(FakeSettingsRepository(settings)), intent)

    /** A bottom bar tab (the alarm list's title also reads "Alarms"). */
    private fun tab(label: String) = compose.onNode(hasText(label) and isSelectable())

    @Test
    fun freshInstallShowsOnboardingWithoutTheBottomBar() {
        launch(AppSettings())
        compose.onNodeWithTag(SettingsTestTags.ONBOARDING).assertIsDisplayed()
        compose.onNodeWithText("Alarms").assertDoesNotExist()
    }

    @Test
    fun onboardedUserLandsOnAlarmsWithTheBottomBar() {
        launch(onboarded)
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        listOf("Alarms", "World clock", "Timer", "Stopwatch", "Sleep").forEach { tab(it).assertIsDisplayed() }
        tab("Alarms").assertIsSelected()
    }

    @Test
    fun finishingOnboardingSwitchesToAlarmsAndDropsOnboarding() {
        val settings = FakeSettingsRepository(AppSettings())
        launch(TestAppGraph(settings))
        compose.onNodeWithTag(SettingsTestTags.ONBOARDING).assertIsDisplayed()

        settings.state.value = settings.state.value.copy(onboardingCompleted = true)
        compose.waitForIdle()
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        compose.onNodeWithTag(SettingsTestTags.ONBOARDING).assertDoesNotExist()

        // Onboarding is not on the back stack any more: back leaves the app.
        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun bottomBarSwitchesTabsAndBackReturnsToAlarms() {
        launch(onboarded)
        tab("Timer").performClick()
        compose.onNodeWithTag(ClockTestTags.TIMER).assertIsDisplayed()
        tab("Timer").assertIsSelected()
        tab("Sleep").performClick()
        compose.onNodeWithTag(SleepTestTags.HOME).assertIsDisplayed()
        tab("Sleep").assertIsSelected()
        activity.onBackPressedDispatcher.onBackPressed()
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
    }

    @Test
    fun deepLinkOpensATab() {
        launch(TestAppGraph(FakeSettingsRepository(onboarded)), MainIntents.openRoute(app, MainIntents.ROUTE_STOPWATCH))
        compose.onNodeWithTag(ClockTestTags.STOPWATCH).assertIsDisplayed()
        tab("Stopwatch").assertIsSelected()
    }

    @Test
    fun deepLinkToAScreenHidesTheBottomBar() {
        launch(TestAppGraph(FakeSettingsRepository(onboarded)), MainIntents.openRoute(app, MainIntents.ROUTE_RELIABILITY))
        compose.onNodeWithTag(SettingsTestTags.RELIABILITY).assertIsDisplayed()
        compose.onNodeWithText("World clock").assertDoesNotExist()
        // Back goes to the alarm list below it.
        activity.onBackPressedDispatcher.onBackPressed()
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
    }

    @Test
    fun alarmsRouteSwitchesBackToTheAlarmListTab() {
        launch(onboarded)
        tab("Timer").performClick()
        compose.onNodeWithTag(ClockTestTags.TIMER).assertIsDisplayed()

        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_ALARMS))

        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        tab("Alarms").assertIsSelected()
        // The list is the only screen left: no second copy below it, back leaves the app.
        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun alarmsRouteClosesTheScreensAboveTheList() {
        launch(TestAppGraph(FakeSettingsRepository(onboarded)), MainIntents.openRoute(app, MainIntents.ROUTE_RELIABILITY))
        compose.onNodeWithTag(SettingsTestTags.RELIABILITY).assertIsDisplayed()

        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_ALARMS))

        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        compose.onNodeWithTag(SettingsTestTags.RELIABILITY).assertDoesNotExist()
        tab("Alarms").assertIsSelected()
        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun alarmsRouteOnTheAlarmListStacksNothing() {
        launch(TestAppGraph(FakeSettingsRepository(onboarded)), MainIntents.openRoute(app, MainIntents.ROUTE_ALARMS))
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_ALARMS))
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        tab("Alarms").assertIsSelected()
        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun aScreenClosedByATabDeepLinkNeverComesBackWithTheAlarmsTab() {
        // Health check from a notification, then the timer from another: the health check is
        // closed for good, not kept as part of the Alarms tab.
        launch(TestAppGraph(FakeSettingsRepository(onboarded)), MainIntents.openRoute(app, MainIntents.ROUTE_RELIABILITY))
        compose.onNodeWithTag(SettingsTestTags.RELIABILITY).assertIsDisplayed()
        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_TIMER))
        compose.onNodeWithTag(ClockTestTags.TIMER).assertIsDisplayed()

        tab("Alarms").performClick()

        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        compose.onNodeWithTag(SettingsTestTags.RELIABILITY).assertDoesNotExist()
        tab("Timer").performClick()
        compose.onNodeWithTag(ClockTestTags.TIMER).assertIsDisplayed()
    }

    @Test
    fun aTabDeepLinkClosesEveryScreenAboveTheCurrentTab() {
        launch(onboarded)
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Appearance").performClick()
        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).assertIsDisplayed()

        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_TIMER))

        compose.onNodeWithTag(ClockTestTags.TIMER).assertIsDisplayed()
        tab("Timer").assertIsSelected()
        activity.onBackPressedDispatcher.onBackPressed()
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue("Settings and Appearance are gone", activity.isFinishing)
    }

    @Test
    fun aScreenThatIsOpenAlreadyIsBroughtBackNotOpenedTwice() {
        launch(TestAppGraph(FakeSettingsRepository(onboarded)), MainIntents.openRoute(app, MainIntents.ROUTE_SLEEP_SOUNDS))
        compose.onNodeWithTag(SleepTestTags.SOUNDS).assertIsDisplayed()
        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_SETTINGS))
        compose.onNodeWithTag(SettingsTestTags.HUB).assertIsDisplayed()

        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_SLEEP_SOUNDS))

        compose.onNodeWithTag(SleepTestTags.SOUNDS).assertIsDisplayed()
        compose.onNodeWithTag(SettingsTestTags.HUB).assertDoesNotExist()
        activity.onBackPressedDispatcher.onBackPressed()
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
    }

    @Test
    fun anotherAlarmsEditorOpensAboveTheOneThatIsOpen() {
        val graph = TestAppGraph(FakeSettingsRepository(onboarded))
        (graph.alarms as FakeAlarmRepository).alarmsState.value =
            listOf(Alarm(id = 7, time = AlarmTime(6, 15)), Alarm(id = 9, time = AlarmTime(8, 45)))
        // The editor's time card reads out the alarm's time.
        fun editorOf(time: String) = compose.onNodeWithContentDescription("Time $time")
        launch(graph, MainIntents.openAlarm(app, 7))
        editorOf("6:15 AM").assertIsDisplayed()

        controller!!.newIntent(MainIntents.openAlarm(app, 9))
        editorOf("8:45 AM").assertIsDisplayed()
        editorOf("6:15 AM").assertDoesNotExist()

        // The same alarm again: its editor stays, nothing is stacked.
        controller!!.newIntent(MainIntents.openAlarm(app, 9))
        editorOf("8:45 AM").assertIsDisplayed()
        activity.onBackPressedDispatcher.onBackPressed()
        editorOf("6:15 AM").assertIsDisplayed()
        editorOf("8:45 AM").assertDoesNotExist()
        activity.onBackPressedDispatcher.onBackPressed()
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
    }

    /** Opens alarm 7 ("Wake up") in the editor and changes its label without saving. */
    private fun editAlarmWithoutSaving(): FakeAlarmRepository {
        val graph = TestAppGraph(FakeSettingsRepository(onboarded))
        val alarms = graph.alarms as FakeAlarmRepository
        alarms.alarmsState.value = listOf(Alarm(id = 7, time = AlarmTime(6, 15), label = "Wake up"))
        launch(graph, MainIntents.openAlarm(app, 7))
        compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST).performScrollToIndex(2)
        compose.onNode(hasSetTextAction() and hasText("Wake up")).performTextReplacement("Run")
        compose.waitForIdle()
        return alarms
    }

    @Test
    fun aDeepLinkAsksBeforeClosingAnEditorWithUnsavedChanges() {
        editAlarmWithoutSaving()

        // The running timer's notification.
        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_TIMER))
        compose.waitForIdle()

        // The editor's own dialog (a dialog window: checked through semantics).
        compose.onNodeWithText("Discard changes?").assertExists()
        compose.onNodeWithTag(ClockTestTags.TIMER).assertDoesNotExist()
        compose.onNodeWithText("Keep editing").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()

        // The link is dropped; the editor keeps the change.
        compose.onNodeWithText("Discard changes?").assertDoesNotExist()
        compose.onNodeWithTag(AlarmsTestTags.EDITOR).assertIsDisplayed()
        compose.onNode(hasSetTextAction() and hasText("Run")).assertExists()
        compose.onNodeWithTag(ClockTestTags.TIMER).assertDoesNotExist()
        // Back still asks, as before.
        activity.onBackPressedDispatcher.onBackPressed()
        compose.waitForIdle()
        compose.onNodeWithText("Discard changes?").assertExists()
    }

    @Test
    fun discardingTheChangesOpensTheLinkedScreen() {
        val alarms = editAlarmWithoutSaving()

        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_TIMER))
        compose.waitForIdle()
        compose.onNodeWithText("Discard").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()

        compose.onNodeWithTag(ClockTestTags.TIMER).assertIsDisplayed()
        tab("Timer").assertIsSelected()
        compose.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertEquals("nothing saved", "Wake up", alarms.alarmsState.value.single().label)
        activity.onBackPressedDispatcher.onBackPressed()
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
    }

    @Test
    fun anEditorWithUnsavedChangesUnderAnotherScreenIsBroughtBackToAsk() {
        editAlarmWithoutSaving()
        // Settings opens above the editor (nothing is closed)...
        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_SETTINGS))
        compose.onNodeWithTag(SettingsTestTags.HUB).assertIsDisplayed()

        // ...then the alarm list from the widget would close both.
        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_ALARMS))
        compose.waitForIdle()

        compose.onNodeWithTag(SettingsTestTags.HUB).assertDoesNotExist()
        compose.onNodeWithTag(AlarmsTestTags.EDITOR).assertIsDisplayed()
        compose.onNodeWithText("Discard changes?").assertExists()
        compose.onNodeWithText("Discard").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue("only the list was left", activity.isFinishing)
    }

    @Test
    fun aDeepLinkClosesAnEditorWithoutChangesAtOnce() {
        val graph = TestAppGraph(FakeSettingsRepository(onboarded))
        (graph.alarms as FakeAlarmRepository).alarmsState.value = listOf(Alarm(id = 7, time = AlarmTime(6, 15), label = "Wake up"))
        launch(graph, MainIntents.openAlarm(app, 7))
        compose.onNodeWithTag(AlarmsTestTags.EDITOR).assertIsDisplayed()

        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_TIMER))

        compose.onNodeWithTag(ClockTestTags.TIMER).assertIsDisplayed()
        compose.onNodeWithText("Discard changes?").assertDoesNotExist()
    }

    @Test
    fun smartThingsRouteOpensAboveTheCurrentTab() {
        launch(onboarded)
        tab("Timer").performClick()
        compose.onNodeWithTag(ClockTestTags.TIMER).assertIsDisplayed()

        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_SMARTTHINGS))

        // The test graph has no SmartThings account: the screen says so under its title.
        compose.onAllNodesWithText("SmartThings").onFirst().assertIsDisplayed()
        compose.onNodeWithText("Not available in this build").assertIsDisplayed()
        compose.onNodeWithText("World clock").assertDoesNotExist()
        activity.onBackPressedDispatcher.onBackPressed()
        compose.onNodeWithTag(ClockTestTags.TIMER).assertIsDisplayed()
        tab("Timer").assertIsSelected()
    }

    @Test
    fun sleepSoundsRouteOpensAboveTheAlarmListOnAColdStart() {
        launch(TestAppGraph(FakeSettingsRepository(onboarded)), MainIntents.openRoute(app, MainIntents.ROUTE_SLEEP_SOUNDS))
        compose.onNodeWithTag(SleepTestTags.SOUNDS).assertIsDisplayed()
        compose.onNodeWithText("World clock").assertDoesNotExist()
        activity.onBackPressedDispatcher.onBackPressed()
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
    }

    @Test
    fun sleepSoundsRouteOpensOnceAboveTheSleepTab() {
        launch(onboarded)
        tab("Sleep").performClick()
        compose.onNodeWithTag(SleepTestTags.HOME).assertIsDisplayed()

        // The sleep-sound notification tapped twice: one sounds screen, above the Sleep tab.
        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_SLEEP_SOUNDS))
        compose.onNodeWithTag(SleepTestTags.SOUNDS).assertIsDisplayed()
        controller!!.newIntent(MainIntents.openRoute(app, MainIntents.ROUTE_SLEEP_SOUNDS))
        compose.onNodeWithTag(SleepTestTags.SOUNDS).assertIsDisplayed()

        activity.onBackPressedDispatcher.onBackPressed()
        compose.onNodeWithTag(SleepTestTags.HOME).assertIsDisplayed()
        tab("Sleep").assertIsSelected()
    }

    @Test
    fun newIntentOpensTheAlarmEditor() {
        launch(onboarded)
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        controller!!.newIntent(MainIntents.openAlarm(app, 7))
        compose.onNodeWithTag(AlarmsTestTags.EDITOR).assertIsDisplayed()
    }

    @Test
    fun theSettingsGearOpensTheHubAndItsScreens() {
        launch(onboarded)
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithTag(SettingsTestTags.HUB).assertIsDisplayed()
        compose.onNodeWithText("World clock").assertDoesNotExist()

        compose.onNodeWithTag(SettingsTestTags.HUB).performScrollToNode(hasText("Appearance"))
        compose.onNodeWithText("Appearance").performClick()
        compose.onNodeWithTag(SettingsTestTags.APPEARANCE).assertIsDisplayed()
        activity.onBackPressedDispatcher.onBackPressed()

        compose.onNodeWithTag(SettingsTestTags.HUB).performScrollToNode(hasText("About"))
        compose.onNodeWithText("About").performClick()
        compose.onNodeWithTag(SettingsTestTags.ABOUT).assertIsDisplayed()
        activity.onBackPressedDispatcher.onBackPressed()

        compose.onNodeWithTag(SettingsTestTags.HUB).assertIsDisplayed()
        activity.onBackPressedDispatcher.onBackPressed()
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        tab("Alarms").assertIsSelected()
    }

    @Test
    fun theAlarmEditorShowsItsMissions() {
        launch(TestAppGraph(FakeSettingsRepository(onboarded)), MainIntents.newAlarm(app, 6, 30))
        compose.onNodeWithTag(AlarmsTestTags.EDITOR).assertIsDisplayed()
        val sections = compose.onNodeWithTag(AlarmsTestTags.EDITOR_LIST)

        sections.performScrollToNode(hasText("Wake-up missions"))
        compose.onNodeWithText("Wake-up missions").performClick()
        sections.performScrollToNode(hasText("Add mission"))

        // MissionsEditor (feature:missions) reads the mission assets of the graph.
        compose.onNodeWithText("Add mission").assertIsDisplayed()
    }

    @Test
    fun deepLinkWaitsUntilOnboardingIsDone() {
        val settings = FakeSettingsRepository(AppSettings())
        launch(TestAppGraph(settings), MainIntents.openRoute(app, MainIntents.ROUTE_TIMER))
        compose.onNodeWithTag(SettingsTestTags.ONBOARDING).assertIsDisplayed()
        settings.state.value = settings.state.value.copy(onboardingCompleted = true)
        compose.waitForIdle()
        compose.onNodeWithTag(ClockTestTags.TIMER).assertIsDisplayed()
    }

    @Test
    fun whatsNewAppearsOnceAfterAnUpdate() {
        val settings = FakeSettingsRepository(onboarded)
        val graph = TestAppGraph(
            settings = settings,
            changelog = FakeChangelog(listOf(changelogEntry(2, "1.1.0", "A bigger snooze button" to "ปุ่มเลื่อนปลุกใหญ่ขึ้น"))),
            versionCode = 2,
            versionName = "1.1.0",
        )
        launch(graph)
        // The sheet is a dialog window, which Robolectric neither draws nor routes touches to
        // reliably: check it through semantics (its look is covered by ShellScreenshotTest).
        compose.onNodeWithText("What's new in 1.1.0").assertExists()
        compose.onNodeWithText("Released 15 Dec 2026").assertExists()
        compose.onNodeWithText("A bigger snooze button").assertExists()
        compose.onNodeWithText("This app was developed with the assistance of AI (model: not specified).").assertExists()
        assertEquals("not stored while the sheet is open", 1, settings.state.value.lastSeenVersionCode)

        compose.onNodeWithText("Got it").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("What's new in 1.1.0").assertDoesNotExist()
        assertEquals(2, settings.state.value.lastSeenVersionCode)
    }

    @Test
    fun whatsNewSeeAllOpensTheChangelog() {
        val settings = FakeSettingsRepository(onboarded)
        val graph = TestAppGraph(
            settings = settings,
            changelog = FakeChangelog(listOf(changelogEntry(2, "1.1.0", "Faster start" to "เปิดแอปเร็วขึ้น"))),
            versionCode = 2,
            versionName = "1.1.0",
            aiModelName = "Test Model",
        )
        launch(graph)
        compose.onNodeWithText("This app was developed with the assistance of AI (model: Test Model).").assertExists()
        compose.onNodeWithText("See all changes").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("What's new in 1.1.0").assertDoesNotExist()
        compose.onNodeWithTag(SettingsTestTags.CHANGELOG).assertIsDisplayed()
        assertEquals(2, settings.state.value.lastSeenVersionCode)
    }

    @Test
    fun firstInstallRecordsTheVersionSilently() {
        val settings = FakeSettingsRepository(AppSettings(onboardingCompleted = true, lastSeenVersionCode = 0))
        launch(TestAppGraph(settings, FakeChangelog(listOf(changelogEntry(1, "1.0.0", "Hello" to "สวัสดี")))))
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        compose.waitForIdle()
        compose.onNodeWithText("Hello").assertDoesNotExist()
        assertEquals(1, settings.state.value.lastSeenVersionCode)
    }

    @Test
    fun whatsNewTurnedOffIsNeverShown() {
        val settings = FakeSettingsRepository(onboarded.copy(showWhatsNewOnUpdate = false))
        launch(TestAppGraph(settings, FakeChangelog(listOf(changelogEntry(2, "1.1.0", "Hidden" to "ซ่อน"))), versionCode = 2))
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        compose.onNodeWithText("Hidden").assertDoesNotExist()
        assertEquals(2, settings.state.value.lastSeenVersionCode)
    }

    @Test
    fun firstRunSwitchesToEnglishAndMirrorsTheLanguage() {
        val settings = FakeSettingsRepository(AppSettings(region = RegionSettings(language = AppLanguage.THAI)))
        launch(TestAppGraph(settings))
        compose.waitForIdle()
        assertEquals("en", app.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags())
        assertEquals(AppLanguage.ENGLISH, settings.state.value.region.language)
    }

    @Test
    fun theUsersLanguageIsMirroredIntoSettings() {
        app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags("th")
        val settings = FakeSettingsRepository(onboarded)
        launch(TestAppGraph(settings))
        compose.waitForIdle()
        assertEquals(AppLanguage.THAI, settings.state.value.region.language)
    }
}
