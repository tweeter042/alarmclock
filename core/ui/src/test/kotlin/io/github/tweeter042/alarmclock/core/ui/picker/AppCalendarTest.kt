package io.github.tweeter042.alarmclock.core.ui.picker

import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.YearStyle
import io.github.tweeter042.alarmclock.core.ui.ProvideAppEnvironment
import io.github.tweeter042.alarmclock.core.ui.TestAppGraph
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId

/**
 * The date picker's calendar writes every date the user's way. With the Buddhist year the year
 * list says 2569, not 2026 (Material's own calendar has no way to label its years).
 */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AppCalendarTest {

    @get:Rule
    val compose = createComposeRule()

    private val zone = ZoneId.of("Asia/Bangkok")
    private val now = LocalDate.of(2026, 11, 30).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()

    private fun show(region: RegionSettings, content: @Composable () -> Unit) {
        val settings = AppSettings(appearance = AppearanceSettings(), region = region, accessibility = AccessibilitySettings(reduceMotion = true))
        compose.setContent {
            ProvideAppEnvironment(TestAppGraph(), settings) {
                CompositionLocalProvider(LocalUiClock provides FixedUiClock(now, zone)) {
                    AlarmClockTheme(settings.appearance, settings.accessibility, content = content)
                }
            }
        }
        compose.waitForIdle()
    }

    private lateinit var state: DatePickerState

    @Composable
    private fun Sheet(initial: LocalDate?, min: LocalDate? = null, max: LocalDate? = null) {
        state = rememberAppDatePickerState(initial, minDate = min, maxDate = max)
        DatePickerSheetContent(state = state, title = "Choose a date", confirmLabel = "Done", onConfirm = {}, onCancel = {})
    }

    private val today = LocalDate.of(2026, 11, 30)

    private fun shownMonth(): LocalDate = utcMillisToDate(state.displayedMonthMillis)

    @Test
    fun aPassedDateOpensOnTheFirstMonthWithADayToChoose() {
        // A one-time alarm of 15 October that has rung, opened on 30 November (min = today).
        show(RegionSettings()) { Sheet(initial = LocalDate.of(2026, 10, 15), min = today) }
        compose.onNodeWithText("November 2026").assertExists()
        assertEquals(LocalDate.of(2026, 11, 1), shownMonth())
        compose.onNodeWithContentDescription("Monday, 30 November 2026").assertIsEnabled()
        compose.onNodeWithContentDescription("Previous month").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Next month").assertIsEnabled()
        // The passed date is not chosen, so Done cannot confirm it again.
        assertNull(state.selectedDate())
        compose.onNodeWithText("No date chosen").assertExists()
        compose.onNodeWithText("Done").assertIsNotEnabled()
        compose.onRoot().captureRoboImage("build/screenshots-out/picker_date_passed_once_date.png")

        compose.onNodeWithContentDescription("Next month").performClick()
        compose.onNodeWithText("December 2026").assertExists()
        compose.onNodeWithContentDescription("Previous month").assertIsEnabled()
    }

    @Test
    fun aDateOfLastYearOpensOnThisMonthToo() {
        show(RegionSettings()) { Sheet(initial = LocalDate.of(2025, 5, 15), min = today) }
        compose.onNodeWithText("November 2026").assertExists()
        compose.onNodeWithContentDescription("Next month").assertIsEnabled()
        compose.onNodeWithContentDescription("Previous month").assertIsNotEnabled()
        assertNull(state.selectedDate())
        // The year list offers only years with a day to choose.
        compose.onNodeWithText("November 2026").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("2025").assertDoesNotExist()
        compose.onNodeWithText("2026").assertIsSelected()
    }

    @Test
    fun aYearBeforeTheFirstAllowedMonthLandsOnThatMonth() {
        // Adding a date (min = today) while February 2027 is shown, then choosing 2026.
        show(RegionSettings()) { Sheet(initial = LocalDate.of(2027, 2, 10), min = today) }
        compose.onNodeWithText("February 2027").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("2026").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("November 2026").assertExists()
        assertEquals(LocalDate.of(2026, 11, 1), shownMonth())
        compose.onNodeWithContentDescription("Next month").assertIsEnabled()
        compose.onNodeWithContentDescription("Previous month").assertIsNotEnabled()
        assertEquals("the selection stays", LocalDate.of(2027, 2, 10), state.selectedDate())
    }

    @Test
    fun aYearAfterTheLastAllowedMonthLandsOnThatMonth() {
        val max = LocalDate.of(2027, 3, 15)
        show(RegionSettings()) { Sheet(initial = today, max = max) }
        compose.onNodeWithText("November 2026").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("2027").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("March 2027").assertExists()
        compose.onNodeWithContentDescription("Monday, 15 March 2027").assertIsEnabled()
        compose.onNodeWithContentDescription("Tuesday, 16 March 2027").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Next month").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Previous month").assertIsEnabled()
    }

    @Test
    fun theYearListUsesTheBuddhistYear() {
        show(RegionSettings(yearStyle = YearStyle.BUDDHIST)) { Sheet(LocalDate.of(2026, 12, 2)) }
        compose.onNodeWithText("December 2569").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("2569").assertIsSelected()
        compose.onNodeWithText("2026").assertDoesNotExist()
        compose.onNodeWithText("2571").performClick()
        compose.waitForIdle()

        // Back to the month grid, in the chosen year.
        compose.onNodeWithText("December 2571").assertExists()
        assertEquals(LocalDate.of(2028, 12, 1), utcMillisToDate(state.displayedMonthMillis))
        assertEquals("the selection stays", LocalDate.of(2026, 12, 2), state.selectedDate())
    }

    @Test
    @Config(qualifiers = "+th")
    fun thaiNumeralsAndBuddhistYearsInThai() {
        show(RegionSettings(language = io.github.tweeter042.alarmclock.core.model.settings.AppLanguage.THAI, yearStyle = YearStyle.BUDDHIST, numerals = NumeralStyle.THAI)) {
            Sheet(LocalDate.of(2026, 12, 2))
        }
        // Day numbers are drawn in Thai digits (the cells read the full date to TalkBack).
        compose.onNodeWithText("๒", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("๓๑", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("ธันวาคม ๒๕๖๙").assertExists()
    }

    @Test
    fun daysOutsideTheBoundsCannotBeChosenAndADayCanBe() {
        show(RegionSettings()) { Sheet(initial = null, min = LocalDate.of(2026, 11, 28)) }
        compose.onNodeWithText("November 2026").assertExists()
        compose.onNodeWithContentDescription("Friday, 27 November 2026").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Monday, 30 November 2026").performClick()
        compose.waitForIdle()
        assertEquals(LocalDate.of(2026, 11, 30), state.selectedDate())
        compose.onNodeWithContentDescription("Monday, 30 November 2026").assertIsSelected()
        // Before the first allowed month there is nothing to go back to.
        compose.onNodeWithContentDescription("Previous month").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Next month").performClick()
        compose.onNodeWithText("December 2026").assertExists()
    }

    @Test
    @Config(qualifiers = "+th")
    fun screenshotsOfTheThaiBuddhistYearStep() {
        val thai = RegionSettings(language = io.github.tweeter042.alarmclock.core.model.settings.AppLanguage.THAI, yearStyle = YearStyle.BUDDHIST, numerals = NumeralStyle.THAI)
        show(thai) { Sheet(LocalDate.of(2026, 12, 2)) }
        compose.onRoot().captureRoboImage("build/screenshots-out/picker_date_month_th_buddhist.png")
        compose.onNodeWithText("ธันวาคม ๒๕๖๙").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("๒๕๖๙").assertIsSelected()
        compose.onRoot().captureRoboImage("build/screenshots-out/picker_date_year_th_buddhist.png")
    }

    @Test
    fun theWeekStartsOnTheUsersFirstDay() {
        show(RegionSettings(firstDayOfWeek = 7)) { Sheet(LocalDate.of(2026, 11, 1)) }
        // 1 November 2026 is a Sunday: first cell of the first row when weeks start on Sunday.
        compose.onNodeWithContentDescription("Sunday, 1 November 2026").assertExists()
    }
}
