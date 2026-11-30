package io.github.tweeter042.alarmclock.feature.widgets.screenshot

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.ui.unit.dp
import androidx.glance.LocalContext
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.DarkModePref
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.theme.DYNAMIC_PALETTE_ID
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.widgets.glance.AlarmToggleContent
import io.github.tweeter042.alarmclock.feature.widgets.glance.ClockContent
import io.github.tweeter042.alarmclock.feature.widgets.glance.NapContent
import io.github.tweeter042.alarmclock.feature.widgets.glance.NextAlarmContent
import io.github.tweeter042.alarmclock.feature.widgets.glance.TimerPresetsContent
import io.github.tweeter042.alarmclock.feature.widgets.glance.WidgetSamples
import io.github.tweeter042.alarmclock.feature.widgets.model.AlarmToggleMapper
import io.github.tweeter042.alarmclock.feature.widgets.model.SkippedRing
import io.github.tweeter042.alarmclock.feature.widgets.model.TimerWidgetMapper
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestClock
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestWidgetsApplication
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.util.TimeZone

/** Sample data at Sunday 29 November 2026, 22:30 in Bangkok. */
internal object Board {
    val clock = TestClock()
    val now: Long get() = clock.now

    fun settings(themeId: ThemeId, dark: Boolean? = null, use24h: Boolean = false, numerals: NumeralStyle = NumeralStyle.ARABIC) = AppSettings(
        appearance = AppearanceSettings(
            themeId = themeId,
            darkMode = when (dark) {
                null -> DarkModePref.SYSTEM
                true -> DarkModePref.DARK
                false -> DarkModePref.LIGHT
            },
        ),
        region = RegionSettings(timeFormat = if (use24h) TimeFormatPref.H24 else TimeFormatPref.H12, numerals = numerals),
        accessibility = AccessibilitySettings(),
        onboardingCompleted = true,
    )

    fun alarmShots(settings: AppSettings): List<WidgetShot> = listOf(
        WidgetShot("Next alarm 2×1", WidgetShots.TwoByOne) {
            NextAlarmContent(WidgetSamples.nextAlarm(LocalContext.current, now, clock.zone), settings, now, clock.zone)
        },
        WidgetShot("Next alarm 4×1", WidgetShots.FourByOne) {
            NextAlarmContent(WidgetSamples.nextAlarm(LocalContext.current, now, clock.zone), settings, now, clock.zone)
        },
        WidgetShot("Next alarm 4×2, an earlier ring skipped", WidgetShots.FourByTwo) {
            val sample = WidgetSamples.nextAlarm(LocalContext.current, now, clock.zone)
            val skippedAt = clock.at(LocalDate.of(2026, 11, 30), 6, 30)
            NextAlarmContent(sample.copy(skippedEarlier = SkippedRing(2, skippedAt, AlarmTime(6, 30))), settings, now, clock.zone)
        },
        WidgetShot("Next alarm 2×2, one-time", WidgetShots.TwoByTwo) {
            val sample = WidgetSamples.nextAlarm(LocalContext.current, now, clock.zone)
            NextAlarmContent(sample.copy(skip = io.github.tweeter042.alarmclock.feature.widgets.model.SkipAction.TURN_OFF), settings, now, clock.zone)
        },
        WidgetShot("Clock 4×2", WidgetShots.FourByTwo) {
            ClockContent(settings, WidgetSamples.next(LocalContext.current, now), now, clock.zone)
        },
        WidgetShot("Clock 4×1", WidgetShots.FourByOne) {
            ClockContent(settings, WidgetSamples.next(LocalContext.current, now), now, clock.zone)
        },
    )

    fun quickShots(settings: AppSettings): List<WidgetShot> = listOf(
        WidgetShot("Alarm switches 4×3", WidgetShots.FourByThree) {
            val context = LocalContext.current
            val alarms = WidgetSamples.alarms(context) + listOf(
                io.github.tweeter042.alarmclock.core.model.alarm.Alarm(id = 4, time = AlarmTime(5, 45), label = "Night shift", groupId = 9),
            )
            AlarmToggleContent(AlarmToggleMapper.map(alarms, listOf(AlarmGroup(id = 9, name = "Shift", enabled = false)), now), settings, now, clock.zone)
        },
        WidgetShot("Nap 4×1", WidgetShots.FourByOne) { NapContent(null, settings, now, clock.zone) },
        WidgetShot("Nap 2×2, nap set", WidgetShots.TwoByTwo) {
            NapContent(NextAlarm(RingKind.NAP, 1, now + 20 * 60_000L, ""), settings, now, clock.zone)
        },
        WidgetShot("Nap 2×1", WidgetShots.TwoByOne) { NapContent(null, settings, now, clock.zone) },
        WidgetShot("Timer presets 4×2, one running", WidgetShots.FourByTwo.copy(height = WidgetShots.FourByTwo.height + 40.dp)) {
            val context = LocalContext.current
            val running = TimerModel(id = 1, label = "Pasta", durationMs = 10 * 60_000L, state = TimerState.RUNNING, endAt = now + 6 * 60_000L + 42_000L)
            TimerPresetsContent(TimerWidgetMapper.map(listOf(running), WidgetSamples.presets(context)), settings, now, SystemClock.elapsedRealtime())
        },
    )
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = TestWidgetsApplication::class)
class WidgetScreenshotTest {

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Board.clock.zone))
    }

    private fun board(name: String, settings: AppSettings, dark: Boolean, shots: (AppSettings) -> List<WidgetShot>) {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> WidgetShots.board(activity, settings, name, shots(settings), dark) }
        }
    }

    @Test
    fun minimalLight() {
        val settings = Board.settings(ThemeId.MINIMAL, dark = false)
        board("widget_alarms_minimal", settings, dark = false, Board::alarmShots)
        board("widget_quick_minimal", settings, dark = false, Board::quickShots)
    }

    @Test
    fun neonDark() {
        val settings = Board.settings(ThemeId.NEON, use24h = true)
        board("widget_alarms_neon", settings, dark = true, Board::alarmShots)
        board("widget_quick_neon", settings, dark = true, Board::quickShots)
    }

    /**
     * Brutal Pink / Black: its accent (yellow) is a fill colour that all but vanishes on the pink
     * background, so accent text and icons (nap time, icons, "N more") use the readable accent.
     */
    @Test
    fun brutalPinkLight() {
        val plain = Board.settings(ThemeId.BRUTAL, dark = false)
        val settings = plain.copy(appearance = plain.appearance.copy(paletteByTheme = mapOf(ThemeId.BRUTAL to "pink_black")))
        board("widget_alarms_brutal_pink", settings, dark = false, Board::alarmShots)
        board("widget_quick_brutal_pink", settings, dark = false, Board::quickShots)
    }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi", application = TestWidgetsApplication::class)
class WidgetThaiScreenshotTest {

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Board.clock.zone))
    }

    private fun board(name: String, settings: AppSettings, shots: (AppSettings) -> List<WidgetShot>) {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> WidgetShots.board(activity, settings, name, shots(settings), dark = false) }
        }
    }

    @Test
    fun minimalThai() {
        val settings = Board.settings(ThemeId.MINIMAL, dark = false, use24h = true)
        board("widget_alarms_minimal_th", settings, Board::alarmShots)
        board("widget_quick_minimal_th", settings, Board::quickShots)
    }

    @Test
    fun thaiNumerals() {
        val settings = Board.settings(ThemeId.PAPER, dark = false, use24h = true, numerals = NumeralStyle.THAI)
        board("widget_alarms_paper_th_numerals", settings, Board::alarmShots)
        board("widget_quick_paper_th_numerals", settings, Board::quickShots)
    }
}

/**
 * Material You with the wallpaper palette: colours the launcher looks up (light and night
 * launcher) and pinned dark. Switch colours in particular must not be resource-backed.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = TestWidgetsApplication::class)
class WidgetMaterialYouScreenshotTest {

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Board.clock.zone))
    }

    private fun wallpaper(dark: Boolean?): AppSettings {
        val settings = Board.settings(ThemeId.MATERIAL_YOU, dark = dark)
        return settings.copy(appearance = settings.appearance.copy(paletteByTheme = mapOf(ThemeId.MATERIAL_YOU to DYNAMIC_PALETTE_ID)))
    }

    private fun board(name: String, settings: AppSettings, dark: Boolean, shots: (AppSettings) -> List<WidgetShot>) {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> WidgetShots.board(activity, settings, name, shots(settings), dark) }
        }
    }

    @Test
    fun followsTheLauncher() {
        val settings = wallpaper(dark = null)
        board("widget_alarms_material_you", settings, dark = false, Board::alarmShots)
        board("widget_quick_material_you", settings, dark = false, Board::quickShots)
    }

    @Test
    @Config(qualifiers = "+night")
    fun followsTheLauncherAtNight() {
        board("widget_quick_material_you_night", wallpaper(dark = null), dark = true, Board::quickShots)
    }

    @Test
    fun pinnedDark() {
        board("widget_quick_material_you_dark", wallpaper(dark = true), dark = true, Board::quickShots)
    }
}

/** The largest system font size (200 %): text grows, big times stay fitted to the widget. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1900dp-xxhdpi", fontScale = 2.0f, application = TestWidgetsApplication::class)
class WidgetLargeTextScreenshotTest {

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Board.clock.zone))
    }

    private fun board(name: String, settings: AppSettings, shots: (AppSettings) -> List<WidgetShot>) {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> WidgetShots.board(activity, settings, name, shots(settings), dark = false) }
        }
    }

    @Test
    fun minimalAt200Percent() {
        val settings = Board.settings(ThemeId.MINIMAL, dark = false)
        board("widget_alarms_minimal_font200", settings, Board::alarmShots)
        board("widget_quick_minimal_font200", settings, Board::quickShots)
    }

    @Test
    @Config(qualifiers = "+th")
    fun thaiAt200Percent() {
        val settings = Board.settings(ThemeId.BRUTAL, dark = false, use24h = true)
        board("widget_alarms_brutal_th_font200", settings, Board::alarmShots)
        board("widget_quick_brutal_th_font200", settings, Board::quickShots)
    }
}

/** Every theme at once, on a tall window so the board fits. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1900dp-xxhdpi", application = TestWidgetsApplication::class)
class WidgetThemeGalleryScreenshotTest {

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Board.clock.zone))
    }

    private fun board(name: String, settings: AppSettings, dark: Boolean, shots: (AppSettings) -> List<WidgetShot>) {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> WidgetShots.board(activity, settings, name, shots(settings), dark) }
        }
    }

    /** One next-alarm widget per theme (light where the theme has a light mode). */
    @Test
    fun allThemes() {
        board("widget_themes_next_alarm", Board.settings(ThemeId.MINIMAL), dark = false) { gallery(highContrast = false) }
    }

    /** High contrast: outlines at least 1.5 dp (also on themes without one), full-strength text. */
    @Test
    fun allThemesHighContrast() {
        board("widget_themes_next_alarm_high_contrast", Board.settings(ThemeId.MINIMAL), dark = false) { gallery(highContrast = true) }
    }

    private fun gallery(highContrast: Boolean): List<WidgetShot> =
        ThemeCatalog.themes.flatMap { info ->
            val plain = Board.settings(info.id, dark = !info.supportsLight)
            val settings = plain.copy(accessibility = plain.accessibility.copy(highContrast = highContrast))
            listOf(
                WidgetShot("${info.nameEn}", WidgetShots.FourByOne) {
                    io.github.tweeter042.alarmclock.feature.widgets.glance.ProvideWidgetTheme(
                        io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetTheme.from(settings.appearance, settings.accessibility),
                    ) {
                        NextAlarmContent(WidgetSamples.nextAlarm(LocalContext.current, Board.now, Board.clock.zone), settings, Board.now, Board.clock.zone)
                    }
                },
            )
        }
}
