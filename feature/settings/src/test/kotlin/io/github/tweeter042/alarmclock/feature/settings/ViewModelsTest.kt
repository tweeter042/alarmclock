package io.github.tweeter042.alarmclock.feature.settings

import io.github.tweeter042.alarmclock.core.model.entity.MorningRoutineItem
import io.github.tweeter042.alarmclock.core.model.font.FontIds
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.AppIconVariant
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.settings.about.AboutViewModel
import io.github.tweeter042.alarmclock.feature.settings.about.ChangelogViewModel
import io.github.tweeter042.alarmclock.feature.settings.appearance.AppearanceAction
import io.github.tweeter042.alarmclock.feature.settings.appearance.AppearanceMessage
import io.github.tweeter042.alarmclock.feature.settings.appearance.AppearanceViewModel
import io.github.tweeter042.alarmclock.feature.settings.appearance.FontImportError
import io.github.tweeter042.alarmclock.feature.settings.appearance.FontStore
import io.github.tweeter042.alarmclock.feature.settings.appearance.ImportedFont
import io.github.tweeter042.alarmclock.feature.settings.defaults.AlarmDefaultsViewModel
import io.github.tweeter042.alarmclock.feature.settings.hub.SettingsHubViewModel
import io.github.tweeter042.alarmclock.feature.settings.morning.FeedTest
import io.github.tweeter042.alarmclock.feature.settings.morning.MorningRoutineViewModel
import io.github.tweeter042.alarmclock.feature.settings.onboarding.OnboardingStep
import io.github.tweeter042.alarmclock.feature.settings.onboarding.OnboardingViewModel
import io.github.tweeter042.alarmclock.feature.settings.reliability.HealthLevel
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeAppIcons
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeChangelog
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeNewsProvider
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeReliabilityChecker
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeRoutineRepository
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.settings.testing.MainDispatcherRule
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleBuild
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleChangelog
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleHealth
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class ViewModelsTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class FakeFonts(var fonts: MutableList<ImportedFont> = mutableListOf()) : FontStore {
        var nextImport: Result<ImportedFont> = Result.success(ImportedFont("custom:hand.ttf", "Hand", 1024))
        val deleted = mutableListOf<String>()
        override suspend fun list(): List<ImportedFont> = fonts.toList()
        override suspend fun import(uri: String): Result<ImportedFont> = nextImport.onSuccess { fonts += it }
        override suspend fun delete(id: String): Boolean {
            deleted += id
            return fonts.removeAll { it.id == id }
        }
    }

    @Test
    fun appearanceChangesGoThroughTheReducer() {
        val settings = FakeSettingsRepository()
        val vm = AppearanceViewModel(settings, FakeAppIcons(), FakeFonts(), io = Dispatchers.Unconfined)
        vm.dispatch(AppearanceAction.SelectTheme(ThemeId.BRUTAL))
        assertEquals(ThemeId.BRUTAL, settings.state.value.appearance.themeId)
        assertEquals(ThemeId.BRUTAL, vm.state.value.appearance.themeId)
        vm.dispatch(AppearanceAction.Reset)
        assertEquals(ThemeId.MINIMAL, settings.state.value.appearance.themeId)
        assertEquals(AppearanceMessage.Reset, vm.state.value.message)
    }

    @Test
    fun importingAFontListsItAndReportsFailuresWithTheirMessage() {
        val fonts = FakeFonts()
        val vm = AppearanceViewModel(FakeSettingsRepository(), FakeAppIcons(), fonts, io = Dispatchers.Unconfined)
        vm.importFont("content://font/1")
        assertEquals(AppearanceMessage.FontImported("Hand"), vm.state.value.message)
        assertEquals(listOf("Hand"), vm.state.value.imported.map { it.displayName })
        assertFalse(vm.state.value.importing)

        fonts.nextImport = Result.failure(FontImportError(1234, IOException()))
        vm.consumeMessage()
        vm.importFont("content://font/2")
        assertEquals(AppearanceMessage.FontImportFailed(1234), vm.state.value.message)
    }

    @Test
    fun deletingAFontInUseResetsThatSetting() {
        val font = ImportedFont("custom:hand.ttf", "Hand", 10)
        val settings = FakeSettingsRepository()
        val fonts = FakeFonts(mutableListOf(font))
        val vm = AppearanceViewModel(settings, FakeAppIcons(), fonts, io = Dispatchers.Unconfined)
        vm.dispatch(AppearanceAction.SetBodyFont(font.id))
        assertEquals(font.id, settings.state.value.appearance.bodyFontId)
        vm.deleteFont(font)
        assertEquals(FontIds.THEME_DEFAULT, settings.state.value.appearance.bodyFontId)
        assertEquals(listOf(font.id), fonts.deleted)
        assertTrue(vm.state.value.imported.isEmpty())
        assertEquals(AppearanceMessage.FontDeleted("Hand"), vm.state.value.message)
    }

    @Test
    fun theAppIconSwitchesAfterConfirmation() {
        val icons = FakeAppIcons(AppIconVariant.DEFAULT)
        val vm = AppearanceViewModel(FakeSettingsRepository(), icons, FakeFonts(), io = Dispatchers.Unconfined)
        assertEquals(AppIconVariant.DEFAULT, vm.state.value.currentIcon)
        assertEquals(AppIconVariant.entries, vm.state.value.icons)
        vm.setIcon(AppIconVariant.NEON)
        assertEquals(listOf(AppIconVariant.NEON), icons.changes)
        assertEquals(AppIconVariant.NEON, vm.state.value.currentIcon)
        assertEquals(AppearanceMessage.IconChanged, vm.state.value.message)
    }

    @Test
    fun morningRoutineCrudAndReorder() {
        val routine = FakeRoutineRepository()
        val settings = FakeSettingsRepository()
        val vm = MorningRoutineViewModel(routine, settings, FakeNewsProvider())
        vm.add("  Drink water ")
        vm.add("Open the curtains")
        vm.add("   ")
        assertEquals(listOf("Drink water", "Open the curtains"), vm.state.value.items.map { it.text })
        val second = vm.state.value.items[1]
        vm.move(second, -1)
        assertEquals(listOf("Open the curtains", "Drink water"), vm.state.value.items.map { it.text })
        vm.rename(second, "Open the blinds")
        vm.setEnabled(vm.state.value.items.first(), false)
        val first = vm.state.value.items.first()
        assertEquals("Open the blinds", first.text)
        assertFalse(first.enabled)
        vm.delete(first)
        assertEquals(listOf("Drink water"), vm.state.value.items.map { it.text })

        vm.setRoutineEnabled(false)
        vm.setQuotesEnabled(false)
        assertFalse(settings.state.value.morning.routineEnabled)
        assertFalse(settings.state.value.morning.quotesEnabled)
    }

    @Test
    fun feedTestSavesTheAddressFirst() {
        val news = FakeNewsProvider(Result.success(listOf(NewsHeadline("Rain expected"), NewsHeadline("Markets up"), NewsHeadline("A"), NewsHeadline("B"))))
        val settings = FakeSettingsRepository()
        val vm = MorningRoutineViewModel(FakeRoutineRepository(listOf(MorningRoutineItem(id = 1, text = "x"))), settings, news)
        vm.testFeed("not a url")
        assertEquals(FeedTest.InvalidUrl, vm.state.value.feedTest)
        assertEquals("", settings.state.value.morning.newsFeedUrl)

        vm.testFeed(" https://example.com/rss ")
        assertEquals("https://example.com/rss", settings.state.value.morning.newsFeedUrl)
        val result = vm.state.value.feedTest as FeedTest.Headlines
        assertEquals(3, result.items.size)

        news.result = Result.failure(IOException())
        vm.testFeed("https://example.com/rss")
        assertEquals(FeedTest.Failed, vm.state.value.feedTest)
        news.result = Result.success(emptyList())
        vm.testFeed("https://example.com/rss")
        assertEquals(FeedTest.Empty, vm.state.value.feedTest)
        vm.clearFeedTest()
        assertNull(vm.state.value.feedTest)

        assertFalse(vm.saveFeedUrl("ftp://nope"))
        assertTrue(vm.saveFeedUrl(""))
        assertEquals("", settings.state.value.morning.newsFeedUrl)
    }

    @Test
    fun onboardingPicksATheMeMirrorsTheLanguageAndFinishes() {
        val settings = FakeSettingsRepository(AppSettings())
        val vm = OnboardingViewModel(settings, FakeReliabilityChecker(items = SampleHealth.mixed, samsung = true))
        assertTrue(OnboardingStep.SAMSUNG in vm.state.value.steps)
        assertEquals(4, vm.state.value.permissions.size)
        vm.selectTheme(ThemeId.FLIP_CLOCK)
        vm.mirrorLanguage(AppLanguage.THAI)
        assertEquals(ThemeId.FLIP_CLOCK, settings.state.value.appearance.themeId)
        assertEquals(AppLanguage.THAI, settings.state.value.region.language)
        assertFalse(settings.state.value.onboardingCompleted)
        vm.finish()
        assertTrue(settings.state.value.onboardingCompleted)
    }

    @Test
    fun onboardingOnOtherPhonesSkipsTheSamsungPage() {
        val vm = OnboardingViewModel(FakeSettingsRepository(), FakeReliabilityChecker(samsung = false))
        assertFalse(OnboardingStep.SAMSUNG in vm.state.value.steps)
    }

    @Test
    fun hubShowsTheHealthScoreAndRoutineCount() {
        val routine = FakeRoutineRepository(listOf(MorningRoutineItem(id = 1, text = "a"), MorningRoutineItem(id = 2, text = "b", enabled = false)))
        val vm = SettingsHubViewModel(FakeSettingsRepository(), FakeReliabilityChecker(items = SampleHealth.allGood), routine)
        assertEquals(HealthLevel.GOOD, vm.state.value.health.level)
        assertEquals(100, vm.state.value.health.score)
        assertFalse(vm.state.value.healthLoading)
        assertEquals(1, vm.state.value.routineItems)
        assertTrue(vm.state.value.isSamsung)
    }

    @Test
    fun alarmDefaultsAreStoredAsATemplateAndCanBeTested() {
        val settings = FakeSettingsRepository()
        val engine = FakeAlarmEngine()
        val vm = AlarmDefaultsViewModel(settings, engine)
        vm.update { it.copy(label = "should vanish", snooze = it.snooze.copy(durationMinutes = 10)) }
        assertEquals(10, settings.state.value.alarmDefaults.snooze.durationMinutes)
        assertEquals("", settings.state.value.alarmDefaults.label)
        vm.test("Alarm defaults")
        assertEquals("Alarm defaults", engine.testRings.single().first.label)
        assertEquals(true, vm.testResult.value)
        vm.consumeTestResult()
        engine.failTestRing = true
        vm.test("Alarm defaults")
        assertEquals(false, vm.testResult.value)
    }

    @Test
    fun changelogIsLoadedNewestFirst() {
        val vm = ChangelogViewModel(FakeChangelog(SampleChangelog.entries.reversed()))
        assertTrue(vm.state.value.loaded)
        assertEquals(listOf("1.0.0", "0.9.0"), vm.state.value.entries.map { it.versionName })
    }

    @Test
    fun aboutShowsTheInstalledVersionsNotesAndStoresTheWhatsNewChoice() {
        val settings = FakeSettingsRepository()
        val vm = AboutViewModel(
            SampleBuild.info.copy(versionName = "0.9.0", versionCode = 0),
            FakeChangelog(SampleChangelog.entries),
            FakeAppIcons(AppIconVariant.NEON),
            settings,
            io = Dispatchers.Unconfined,
        )
        // The installed version's notes, not simply the newest entry.
        assertEquals("0.9.0", vm.state.value.current?.versionName)
        assertEquals(AppIconVariant.NEON, vm.state.value.icon)
        assertTrue(vm.state.value.showWhatsNewOnUpdate)
        vm.setShowWhatsNewOnUpdate(false)
        assertFalse(settings.state.value.showWhatsNewOnUpdate)
        assertFalse(vm.state.value.showWhatsNewOnUpdate)
    }
}
