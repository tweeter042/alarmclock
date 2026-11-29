package io.github.tweeter042.alarmclock.feature.ringing.screenshot

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.service.Briefing
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.entity.MorningRoutineItem
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.ringing.logic.SunriseMath
import io.github.tweeter042.alarmclock.feature.ringing.sunrise.SunriseScreen
import io.github.tweeter042.alarmclock.feature.ringing.sunrise.SunriseUiState
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples.MINUTE
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples.NOW
import io.github.tweeter042.alarmclock.feature.ringing.ui.RingActions
import io.github.tweeter042.alarmclock.feature.ringing.ui.RingScreen
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.TimeZone

/** The ringing alarm in every design language (light where the theme has a light mode). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class RingAllThemesScreenshotTest(private val themeId: ThemeId) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes(): List<Array<Any>> = ThemeId.entries.map { arrayOf(it) }
    }

    @Before
    fun zone() = TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))

    @Test
    fun ringing() {
        captureRing("ring_theme_${themeId.name.lowercase(Locale.ROOT)}", States.ringing(), themeId)
    }
}

/** Every ring state in Minimal (light) and Neon (dark). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class RingStatesScreenshotTest(private val themeId: ThemeId, private val dark: Boolean) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} dark={1}")
        fun variants(): List<Array<Any>> = listOf(arrayOf(ThemeId.MINIMAL, false), arrayOf(ThemeId.NEON, true))
    }

    @get:Rule
    val compose = createComposeRule()

    private val slug = themeId.name.lowercase(Locale.ROOT) + if (dark) "_dark" else "_light"
    private val h12 = RegionSettings(timeFormat = TimeFormatPref.H12)

    @Before
    fun zone() = TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))

    @Test
    fun ringingVariants() {
        captureRing("ring_missions_slide_$slug", States.ringingWithMissions(), themeId, dark, region = h12)
        captureRing("ring_snooze_used_up_$slug", States.snoozeUsedUp(), themeId, dark)
        captureRing("ring_nap_$slug", States.ringing(alarm = Samples.alarm.copy(label = ""), kind = RingKind.NAP, snoozeCount = 0), themeId, dark)
    }

    @Test
    fun mission() {
        captureRing("mission_$slug", States.mission(), themeId, dark)
        captureRing("mission_for_snooze_$slug", States.mission(forSnooze = true), themeId, dark)
    }

    @Test
    fun awakeCheck() = captureRing("awake_$slug", States.awake(), themeId, dark)

    @Test
    fun timer() = captureRing("timer_$slug", States.timer(), themeId, dark)

    @Test
    fun snoozed() {
        captureRing("snoozed_confirmation_$slug", States.snoozed(confirmation = true), themeId, dark)
        captureRing("snoozed_dismiss_now_$slug", States.snoozed(confirmation = false), themeId, dark)
    }

    @Test
    fun morning() {
        compose.setContent {
            RingScreenshotHost(themeId, dark) { RingScreen(States.morning(awake = true), RingActions(), deviceLocked = false) }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/morning_top_$slug.png")
        compose.onRoot().performTouchInput { swipeUp(durationMillis = 400) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/morning_scrolled_$slug.png")
    }

    @Test
    fun morningLockedAndLoading() {
        captureRing("morning_locked_$slug", States.morning(), themeId, dark, deviceLocked = true)
        val loading = Briefing("", weather = null, events = emptyList(), quote = null, headlines = emptyList())
        captureRing("morning_no_events_$slug", States.morning(briefing = loading, routine = emptyList()), themeId, dark)
        val unreadable = loading.copy(quote = Samples.quote, eventsAvailable = false)
        captureRing("morning_calendar_unavailable_$slug", States.morning(briefing = unreadable, routine = emptyList()), themeId, dark)
    }
}

/** Thai: every state, with Thai numerals and the 24-hour clock. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi")
class RingThaiScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val thai = RegionSettings(language = AppLanguage.THAI, numerals = NumeralStyle.THAI)
    private val thaiArabic = RegionSettings(language = AppLanguage.THAI, timeFormat = TimeFormatPref.H12)

    @Before
    fun zone() = TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))

    @Test
    fun ringStates() {
        captureRing("ring_th", States.ringing(alarm = Samples.alarm.copy(label = "ตื่นไปทำงาน")), region = thai)
        captureRing("ring_missions_slide_th", States.ringingWithMissions(label = "ตื่นนอน"), ThemeId.NEON, region = thaiArabic)
        captureRing("ring_snooze_used_up_th", States.snoozeUsedUp(label = "ตื่นไปทำงาน"), ThemeId.PAPER, region = thai)
        captureRing("mission_th", States.mission(forSnooze = true, label = "ตื่นนอน"), region = thai)
        captureRing("awake_th", States.awake(label = "ตื่นนอน"), ThemeId.GLASS, region = thai)
        captureRing("timer_th", States.timer(label = "ต้มบะหมี่"), ThemeId.BRUTAL, region = thai)
        captureRing("snoozed_th", States.snoozed(confirmation = false, label = "ตื่นไปทำงาน"), region = thaiArabic)
    }

    @Test
    fun morning() {
        val briefing = Briefing(
            spokenText = "",
            weather = Samples.weather.copy(placeName = "กรุงเทพมหานคร"),
            events = listOf(
                CalendarEvent(1, 1, "ประชุมทีมออกแบบ", NOW + 150 * MINUTE, NOW + 165 * MINUTE, allDay = false, location = "ห้องประชุม 3"),
                CalendarEvent(2, 1, "นัดหมอฟัน", NOW + 420 * MINUTE, NOW + 480 * MINUTE, allDay = false),
                CalendarEvent(3, 1, "วันเกิดแม่", NOW - 390 * MINUTE, NOW + 1050 * MINUTE, allDay = true),
            ),
            quote = Quote("การเริ่มต้นคือครึ่งหนึ่งของความสำเร็จ", "สุภาษิต"),
            headlines = listOf(NewsHeadline("รถไฟฟ้าขยายเวลาให้บริการช่วงเทศกาลปีใหม่", source = "ไทยพีบีเอส")),
        )
        val routine = listOf(
            MorningRoutineItem(1, "ดื่มน้ำหนึ่งแก้ว", 0),
            MorningRoutineItem(2, "เปิดผ้าม่าน", 1),
            MorningRoutineItem(3, "ยืดเส้นห้านาที", 2),
        )
        compose.setContent {
            RingScreenshotHost(ThemeId.MINIMAL, dark = false, region = thai) {
                RingScreen(States.morning(briefing = briefing, routine = routine, awake = true, label = "ตื่นนอน"), RingActions(), deviceLocked = false)
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/morning_top_th.png")
        compose.onRoot().performTouchInput { swipeUp(durationMillis = 400) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/morning_scrolled_th.png")
    }

    @Test
    fun calendarUnavailable() {
        val unreadable = Briefing("", weather = Samples.weather.copy(placeName = "กรุงเทพมหานคร"), events = emptyList(), quote = null, headlines = emptyList(), eventsAvailable = false)
        captureRing("morning_calendar_unavailable_th", States.morning(briefing = unreadable, routine = emptyList(), label = "ตื่นนอน"), region = thai)
    }

    @Test
    fun sunrise() {
        val state = SunriseUiState(alarmId = 7, endAt = NOW + 15 * MINUTE, startAt = SunriseMath.startAt(NOW + 15 * MINUTE, 30), loading = false, label = "ตื่นนอน")
        captureRoboImage("$OUT/sunrise_th_50.png") {
            RingScreenshotHost(ThemeId.MINIMAL, dark = false, region = thai) { SunriseScreen(state, progress = 0.5f, now = NOW, onStop = {}) }
        }
    }
}

/** 200 % text and large buttons: the actions stay on screen, the information scrolls. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2.0f)
class RingLargeTextScreenshotTest {

    private val large = AccessibilitySettings(largeButtons = true, reduceMotion = true)

    @Before
    fun zone() = TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))

    @Test
    fun largeText() {
        captureRing("ring_large_text", States.ringing(), accessibility = large)
        captureRing("ring_missions_slide_large_text", States.ringingWithMissions(), ThemeId.BRUTAL, accessibility = large)
        captureRing("awake_large_text", States.awake(), accessibility = large)
        captureRing("timer_large_text", States.timer(), accessibility = large)
        captureRing("morning_large_text", States.morning(), accessibility = large)
    }
}

/**
 * 200 % text in 12-hour mode: the hero clock keeps its dp size, and its AM/PM label stays whole in
 * the faces that draw it differently (Brutal's plain digits, the split flaps, the dial, the LCD).
 * No font-scale workaround: core:designsystem sizes the label from pixels.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2.0f)
class RingClockLargeTextScreenshotTest(private val themeId: ThemeId) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes(): List<Array<Any>> = listOf(ThemeId.BRUTAL, ThemeId.FLIP_CLOCK, ThemeId.ANALOG, ThemeId.RETRO_LCD).map { arrayOf(it) }
    }

    private val slug = themeId.name.lowercase(Locale.ROOT)
    private val h12 = RegionSettings(timeFormat = TimeFormatPref.H12)
    private val large = AccessibilitySettings(largeButtons = true, reduceMotion = true)

    @Before
    fun zone() = TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))

    @Test
    fun ringing() = captureRing("ring_large_text_12h_$slug", States.ringing(), themeId, region = h12, accessibility = large)

    @Test
    fun sunrise() {
        val end = NOW + 15 * MINUTE
        val state = SunriseUiState(alarmId = 7, endAt = end, startAt = SunriseMath.startAt(end, 30), loading = false, label = "Wake up")
        captureRoboImage("$OUT/sunrise_large_text_12h_$slug.png") {
            RingScreenshotHost(themeId, defaultDark(themeId), region = h12, accessibility = large) {
                SunriseScreen(state, progress = 0.5f, now = NOW, onStop = {})
            }
        }
    }
}

/**
 * The sunrise at its start, half way and at the alarm time; the faces that shade their own dial,
 * panel or glow (analog, LCD, dot matrix, neon) on the night and the daylight sky.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SunriseScreenshotTest(private val percent: Int, private val themeId: ThemeId) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}% {1}")
        fun frames(): List<Array<Any>> =
            listOf(0, 50, 100).map { arrayOf<Any>(it, ThemeId.MINIMAL) } +
                listOf(ThemeId.ANALOG, ThemeId.RETRO_LCD, ThemeId.PIXEL, ThemeId.NEON).flatMap { theme ->
                    listOf(0, 100).map { arrayOf<Any>(it, theme) }
                }
    }

    @Before
    fun zone() = TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))

    @Test
    fun frame() {
        val end = NOW + 15 * MINUTE
        val state = SunriseUiState(alarmId = 7, endAt = end, startAt = SunriseMath.startAt(end, 30), loading = false, label = "Wake up")
        val now = state.startAt + (end - state.startAt) * percent / 100
        val name = if (themeId == ThemeId.MINIMAL) "sunrise_$percent" else "sunrise_${themeId.name.lowercase(Locale.ROOT)}_$percent"
        captureRoboImage("$OUT/$name.png") {
            RingScreenshotHost(themeId, dark = defaultDark(themeId), region = RegionSettings(timeFormat = TimeFormatPref.H12), nowMillis = now) {
                SunriseScreen(state, progress = percent / 100f, now = now, onStop = {})
            }
        }
    }
}
