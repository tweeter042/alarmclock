package io.github.tweeter042.alarmclock.feature.settings.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.entity.MorningRoutineItem
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BackupSettings
import io.github.tweeter042.alarmclock.core.model.settings.MorningSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.settings.about.ChangelogScreen
import io.github.tweeter042.alarmclock.feature.settings.about.LicenseCatalog
import io.github.tweeter042.alarmclock.feature.settings.about.LicensesActions
import io.github.tweeter042.alarmclock.feature.settings.about.LicensesScreen
import io.github.tweeter042.alarmclock.feature.settings.about.LicensesUiState
import io.github.tweeter042.alarmclock.feature.settings.accessibility.AccessibilityScreen
import io.github.tweeter042.alarmclock.feature.settings.backup.BackupActions
import io.github.tweeter042.alarmclock.feature.settings.backup.BackupScreen
import io.github.tweeter042.alarmclock.feature.settings.backup.BackupUiState
import io.github.tweeter042.alarmclock.feature.settings.defaults.AlarmDefaultsActions
import io.github.tweeter042.alarmclock.feature.settings.defaults.AlarmDefaultsScreen
import io.github.tweeter042.alarmclock.feature.settings.integrations.IntegrationsScreen
import io.github.tweeter042.alarmclock.feature.settings.integrations.IntegrationsUiState
import io.github.tweeter042.alarmclock.feature.settings.morning.FeedTest
import io.github.tweeter042.alarmclock.feature.settings.morning.MorningRoutineActions
import io.github.tweeter042.alarmclock.feature.settings.morning.MorningRoutineScreen
import io.github.tweeter042.alarmclock.feature.settings.morning.MorningRoutineUiState
import io.github.tweeter042.alarmclock.feature.settings.region.LanguageRegionScreen
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleChangelog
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

/** The remaining settings screens once, in Minimal (light), as a layout check. */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class OtherScreensScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val settings: AppSettings = sampleSettings(ThemeId.MINIMAL)

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(settings, dark = false) { content() } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/settings_${name}_minimal_light.png")
    }

    @Test
    fun languageRegion() = shot("language_region") {
        LanguageRegionScreen(settings.region, AppLanguage.ENGLISH, onBack = {}, onLanguage = {}, onRegion = {})
    }

    @Test
    fun alarmDefaults() = shot("alarm_defaults") { AlarmDefaultsScreen(Alarm(), AlarmDefaultsActions()) }

    @Test
    fun backup() = shot("backup") {
        BackupScreen(
            BackupUiState(
                loaded = true,
                backup = BackupSettings(autoBackupEnabled = true, treeUri = "content://tree/backups", intervalDays = 1, lastBackupAt = TestTime.NOW_MILLIS - 4 * 3_600_000L),
                folderName = "Alarm Clock backups",
            ),
            BackupActions(),
        )
    }

    @Test
    fun morningRoutine() = shot("morning_routine") {
        MorningRoutineScreen(
            MorningRoutineUiState(
                loaded = true,
                items = listOf(
                    MorningRoutineItem(id = 1, text = "Drink a glass of water", sortOrder = 0),
                    MorningRoutineItem(id = 2, text = "Open the curtains", sortOrder = 1),
                    MorningRoutineItem(id = 3, text = "Ten minutes of stretching", sortOrder = 2, enabled = false),
                ),
                morning = MorningSettings(newsFeedUrl = "https://example.com/rss"),
                feedTest = FeedTest.Headlines(listOf(NewsHeadline("Rain expected in Bangkok this afternoon"), NewsHeadline("Skytrain extends late-night service"))),
            ),
            MorningRoutineActions(),
        )
    }

    @Test
    fun integrations() = shot("integrations") {
        IntegrationsScreen(
            IntegrationsUiState(
                settings = settings,
                holidaysThisYear = 19,
                calendarPermission = true,
                calendarRules = 2,
                calendarRulesOn = 1,
                watches = listOf(WearNode("n1", "Galaxy Watch5", nearby = true)),
                musicApps = listOf("Spotify", "YouTube Music"),
            ),
            onBack = {},
            onNavigate = {},
        )
    }

    @Test
    fun accessibility() = shot("accessibility") {
        AccessibilityScreen(settings, onBack = {}, onChange = {}, onFontScale = {}, onSystemFontSize = {})
    }

    @Test
    fun changelog() = shot("changelog") { ChangelogScreen(SampleChangelog.entries, loaded = true, currentVersionCode = 1, onBack = {}) }

    @Test
    fun licences() = shot("licenses") {
        LicensesScreen(
            LicensesUiState(loaded = true, fonts = LicenseCatalog.fonts(listOf("kanit.txt", "sarabun.txt", "inter.txt")) { "Copyright 2020 The Authors" }),
            LicensesActions(),
        )
    }
}
