package io.github.tweeter042.alarmclock.feature.integrations.screenshot

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.YearStyle
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.integrations.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import io.github.tweeter042.alarmclock.feature.integrations.testing.sampleSettings
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.CalendarRuleEditScreen
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.CalendarRulesActions
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.CalendarRulesScreen
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.CalendarTestTags
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.RuleEditActions
import io.github.tweeter042.alarmclock.feature.integrations.ui.holidays.HolidaysActions
import io.github.tweeter042.alarmclock.feature.integrations.ui.holidays.HolidaysScreen
import io.github.tweeter042.alarmclock.feature.integrations.ui.holidays.HolidaysTestTags
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationAlarmEditScreen
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationAlarmsActions
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationAlarmsScreen
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationEditActions
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationPermissionState
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationTestTags
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.MapPlaceholder
import io.github.tweeter042.alarmclock.feature.integrations.ui.weather.WeatherActions
import io.github.tweeter042.alarmclock.feature.integrations.ui.weather.WeatherSettingsScreen
import io.github.tweeter042.alarmclock.feature.integrations.ui.weather.WeatherTestTags
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.TimeZone

/** Shared screen captures; subclasses choose the theme and language. */
abstract class IntegrationsScreens {
    @get:Rule
    val compose = createComposeRule()

    protected abstract val settings: AppSettings
    protected abstract val dark: Boolean
    protected abstract val slug: String

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val states by lazy { ScreenshotStates(settings) }

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(settings, dark) { content() } }
        compose.waitForIdle()
    }

    /** Collapses the large title with a real swipe, then shows list item [index]. */
    private fun scrollTo(tag: String, index: Int) {
        compose.onNodeWithTag(tag).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithTag(tag).performScrollToIndex(index)
        compose.waitForIdle()
    }

    private fun capture(name: String) = compose.onRoot().captureRoboImage("$OUT/integ_${name}_$slug.png")

    @Test
    fun weather() {
        show { WeatherSettingsScreen(states.weather(), locationGranted = true, actions = WeatherActions()) }
        capture("weather")
        scrollTo(WeatherTestTags.LIST, 3)
        capture("weather_settings")
    }

    @Test
    fun weatherManualPlace() {
        show { WeatherSettingsScreen(states.weatherManual(), locationGranted = false, actions = WeatherActions()) }
        scrollTo(WeatherTestTags.LIST, 3)
        capture("weather_search")
    }

    @Test
    fun holidays() {
        show { HolidaysScreen(states.holidays(context), HolidaysActions()) }
        capture("holidays")
        scrollTo(HolidaysTestTags.LIST, 3)
        capture("holidays_list")
    }

    @Test
    fun calendarRules() {
        show { CalendarRulesScreen(states.calendarRules(), CalendarRulesActions()) }
        capture("calendar_rules")
    }

    @Test
    fun calendarRuleEdit() {
        show { CalendarRuleEditScreen(states.ruleEdit(), io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock(TestTime.NOW_MILLIS, TestTime.ZONE), RuleEditActions()) }
        capture("calendar_rule_edit")
        scrollTo(CalendarTestTags.EDIT, 2)
        capture("calendar_rule_edit_when")
        compose.onNodeWithTag(CalendarTestTags.EDIT).performScrollToIndex(4)
        compose.waitForIdle()
        capture("calendar_rule_edit_more")
    }

    @Test
    fun calendarRulesChooseAgain() {
        show { CalendarRulesScreen(states.calendarRulesChooseAgain(), CalendarRulesActions()) }
        capture("calendar_rules_choose_again")
    }

    @Test
    fun calendarRuleEditChooseAgain() {
        show { CalendarRuleEditScreen(states.ruleEditChooseAgain(), io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock(TestTime.NOW_MILLIS, TestTime.ZONE), RuleEditActions()) }
        scrollTo(CalendarTestTags.EDIT, 3)
        capture("calendar_rule_edit_choose_again")
    }

    @Test
    fun holidaysChooseAgain() {
        show { HolidaysScreen(states.holidaysChooseAgain(context), HolidaysActions()) }
        capture("holidays_choose_again")
    }

    @Test
    fun locationAlarms() {
        show {
            LocationAlarmsScreen(
                states.locationAlarms(),
                LocationPermissionState(precise = true, background = false, locationOn = true),
                LocationAlarmsActions(),
            )
        }
        capture("location_alarms")
    }

    @Test
    fun locationAlarmsReady() {
        show {
            LocationAlarmsScreen(
                states.locationAlarms(),
                LocationPermissionState(precise = true, background = true, locationOn = true),
                LocationAlarmsActions(),
            )
        }
        capture("location_alarms_ready")
    }

    @Test
    fun locationAlarmEdit() {
        show {
            LocationAlarmEditScreen(
                states.locationEdit(),
                permissionsComplete = true,
                actions = LocationEditActions(),
                map = { target, onTap, modifier -> MapPlaceholder(target, onTap, modifier) },
            )
        }
        capture("location_edit")
        scrollTo(LocationTestTags.EDIT, 3)
        capture("location_edit_more")
    }
}

/** Minimal (light) and Neon (dark). PNGs go to build/screenshots-out/. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class IntegrationsScreenshotTest(private val themeId: ThemeId, override val dark: Boolean) : IntegrationsScreens() {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} dark={1}")
        fun variants(): List<Array<Any>> = listOf(
            arrayOf(ThemeId.MINIMAL, false),
            arrayOf(ThemeId.NEON, true),
        )
    }

    override val settings: AppSettings = sampleSettings(themeId)
    override val slug: String = themeId.name.lowercase(Locale.ROOT) + if (dark) "_dark" else "_light"
}

/** Thai (Minimal, light, Buddhist year): catches clipped or badly wrapped Thai. */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi")
class IntegrationsThaiScreenshotTest : IntegrationsScreens() {
    override val settings: AppSettings = sampleSettings(ThemeId.MINIMAL).let {
        it.copy(region = it.region.copy(language = AppLanguage.THAI, yearStyle = YearStyle.BUDDHIST))
    }
    override val dark: Boolean = false
    override val slug: String = "th"
}

/** Minimal (light) with the system font at 200 %: nothing may be clipped or overlap. */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2.0f)
class IntegrationsLargeFontScreenshotTest : IntegrationsScreens() {
    override val settings: AppSettings = sampleSettings(ThemeId.MINIMAL)
    override val dark: Boolean = false
    override val slug: String = "font200"
}
