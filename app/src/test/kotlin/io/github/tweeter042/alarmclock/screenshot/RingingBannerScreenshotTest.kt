package io.github.tweeter042.alarmclock.screenshot

import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.FakeSettingsRepository
import io.github.tweeter042.alarmclock.TestAppGraph
import io.github.tweeter042.alarmclock.TestApplication
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.AlarmClockAppRoot
import io.github.tweeter042.alarmclock.core.ui.navigation.SettingsRoute
import io.github.tweeter042.alarmclock.shell.AppShell
import io.github.tweeter042.alarmclock.stub.NoOpAlarmEngine
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone

private const val OUT = "build/screenshots-out"

/**
 * The shell's "Ringing · … — Open" banner above the bottom bar, and at the bottom of a pushed screen.
 * Paper (0.12 em) and Analog (0.1 em) track their labels widely: in Thai the banner's texts must
 * still come out without letter spacing, at 100 % and 200 % text.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = TestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
class RingingBannerScreenshotTest(private val themeId: ThemeId) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes(): List<Array<Any>> =
            listOf(ThemeId.MINIMAL, ThemeId.BRUTAL, ThemeId.NEON, ThemeId.PAPER, ThemeId.ANALOG).map { arrayOf(it) }
    }

    private val slug = themeId.name.lowercase(Locale.ROOT)
    private val zone = ZoneId.of("Asia/Bangkok")

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
    }

    private fun graph(label: String, language: AppLanguage = AppLanguage.ENGLISH) = TestAppGraph(
        FakeSettingsRepository(
            AppSettings(
                appearance = AppearanceSettings(themeId = themeId),
                region = RegionSettings(language = language, timeFormat = TimeFormatPref.H24),
                accessibility = AccessibilitySettings(reduceMotion = true),
                onboardingCompleted = true,
                lastSeenVersionCode = 1,
            ),
        ),
        engine = NoOpAlarmEngine(
            ring = MutableStateFlow(
                ActiveRing(
                    ringId = "ring-1",
                    kind = RingKind.ALARM,
                    sourceId = 1L,
                    alarm = Alarm(id = 1L, label = label),
                    occurrenceAt = LocalDate.of(2026, 11, 30).atTime(6, 30).atZone(zone).toInstant().toEpochMilli(),
                    startedAt = 0L,
                ),
            ),
        ),
    )

    @Test
    fun banner() {
        captureRoboImage("$OUT/shell_ringing_$slug.png") {
            AlarmClockAppRoot(graph("Work")) { AppShell(pendingDestination = null, onPendingHandled = {}) }
        }
        // A screen without the bottom bar: the banner is the bottom edge.
        captureRoboImage("$OUT/shell_ringing_pushed_$slug.png") {
            AlarmClockAppRoot(graph("")) { AppShell(pendingDestination = SettingsRoute, onPendingHandled = {}) }
        }
    }

    @Test
    @Config(qualifiers = "+th")
    fun bannerThai() {
        captureRoboImage("$OUT/shell_ringing_th_$slug.png") {
            AlarmClockAppRoot(graph("ประชุมทีมตอนเช้า", AppLanguage.THAI)) { AppShell(pendingDestination = null, onPendingHandled = {}) }
        }
    }

    @Test
    @Config(qualifiers = "+th", fontScale = 2.0f)
    fun bannerThaiLargeText() {
        captureRoboImage("$OUT/shell_ringing_th_font200_$slug.png") {
            AlarmClockAppRoot(graph("ประชุมทีมตอนเช้า", AppLanguage.THAI)) { AppShell(pendingDestination = null, onPendingHandled = {}) }
        }
    }
}
