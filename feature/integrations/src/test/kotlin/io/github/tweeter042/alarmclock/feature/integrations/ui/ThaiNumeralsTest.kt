package io.github.tweeter042.alarmclock.feature.integrations.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.integrations.screenshot.OUT
import io.github.tweeter042.alarmclock.feature.integrations.screenshot.ScreenshotStates
import io.github.tweeter042.alarmclock.feature.integrations.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import io.github.tweeter042.alarmclock.feature.integrations.testing.sampleSettings
import io.github.tweeter042.alarmclock.feature.integrations.ui.holidays.HolidaysEvent
import io.github.tweeter042.alarmclock.feature.integrations.ui.holidays.holidaysEventMessage
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationAlarmsActions
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationAlarmsScreen
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationPermissionState
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** Counts follow Settings › Numerals = Thai like the rest of the screens (location status, templates, holiday import). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi")
class ThaiNumeralsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val settings: AppSettings = sampleSettings(ThemeId.MINIMAL).let {
        it.copy(region = it.region.copy(language = AppLanguage.THAI, numerals = NumeralStyle.THAI))
    }

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    @Test
    fun `the location alarms status counts the watched places in Thai numerals`() {
        compose.setContent {
            ScreenshotHost(settings, dark = false) {
                LocationAlarmsScreen(
                    ScreenshotStates(settings).locationAlarms(),
                    LocationPermissionState(precise = true, background = true, locationOn = true),
                    LocationAlarmsActions(),
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("กำลังเฝ้าดู ๑ สถานที่").assertExists()
        compose.onRoot().captureRoboImage("$OUT/integ_location_alarms_thai_numerals.png")
    }

    @Test
    fun `a template's mission count is in Thai numerals, its sound name stays as it is`() {
        val alarm = Alarm(
            sound = SoundConfig(source = SoundSource.LocalFile("content://media/5", "Track 05")),
            missions = listOf(MissionConfig(type = MissionType.MATH), MissionConfig(type = MissionType.SHAKE)),
        )
        var summary = ""
        compose.setContent { ScreenshotHost(settings, dark = false) { summary = templateSummary(alarm) } }
        compose.waitForIdle()
        assertEquals("Track 05 · ภารกิจ ๒ อย่าง", summary)
    }

    @Test
    fun `the imported holidays message counts in Thai numerals`() {
        var formatters: UiFormatters? = null
        compose.setContent { ScreenshotHost(settings, dark = false) { formatters = rememberUiFormatters() } }
        compose.waitForIdle()
        assertEquals("นำเข้าวันหยุดแล้ว ๑๒ วัน", holidaysEventMessage(HolidaysEvent.Imported(12), context.resources, formatters!!))
    }
}
