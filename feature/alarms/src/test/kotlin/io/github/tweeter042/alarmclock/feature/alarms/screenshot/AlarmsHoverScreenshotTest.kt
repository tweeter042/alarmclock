package io.github.tweeter042.alarmclock.feature.alarms.screenshot

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.HoverCardDefaults
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AwakeCheckConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationConfig
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherAdjustConfig
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.alarms.details.AlarmListContext
import io.github.tweeter042.alarmclock.feature.alarms.details.AlarmRowHoverCard
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmListActions
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmListScreen
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsTestTags
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmListLogic
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmSnooze
import io.github.tweeter042.alarmclock.feature.alarms.testing.SampleData
import io.github.tweeter042.alarmclock.feature.alarms.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.alarms.testing.TestTime
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.TimeZone

/** An alarm with much switched on: the card's longest form, with "+N more" for missions and extras. */
internal val richAlarm: Alarm = SampleData.wakeUp.copy(
    sound = SoundConfig(source = SoundSource.BuiltIn("gentle_bells"), volumePercent = 70, fadeInSeconds = 60),
    vibration = VibrationConfig(pattern = VibrationPattern.HEARTBEAT),
    missions = SampleData.wakeUp.missions + listOf(
        MissionConfig(MissionType.HANDWRITING, MissionDifficulty.HARD, count = 2, stylusOnly = true),
        MissionConfig(MissionType.STEPS, count = 40),
    ),
    smartWake = SmartWakeConfig(enabled = true),
    weatherAdjust = WeatherAdjustConfig(enabled = true),
    awakeCheck = AwakeCheckConfig(enabled = true),
    watch = WatchConfig(WatchRingMode.WATCH_ONLY),
)

/** [richAlarm]'s card on its own, as the popup shows it. */
@Composable
internal fun RichCard() {
    val next = AlarmListLogic.nextRing(richAlarm, SampleData.groups, emptySet(), TestTime.NOW)
    ThemedBackground(Modifier.fillMaxWidth()) {
        // Room around the card for the theme's shadow or glow.
        Box(Modifier.padding(start = 20.dp, top = 20.dp, end = 32.dp, bottom = 32.dp)) {
            AlarmRowHoverCard(richAlarm, next, snoozedUntil = null, AlarmListContext(SampleData.alarms, SampleData.groups), TestTime.NOW_MILLIS)
        }
    }
}

/** A daily 23:30 alarm that rang and was snoozed until 23:45 (now is 23:36). */
@Composable
internal fun SnoozedCard() {
    val late = Alarm(id = 20, time = AlarmTime(23, 30), label = "Late shift", repeat = RepeatRule.Weekly(IsoDays.ALL))
    val snooze = AlarmSnooze(until = TestTime.NOW_MILLIS + 9 * 60_000L, occurrenceAt = TestTime.NOW_MILLIS - 6 * 60_000L)
    val next = AlarmListLogic.nextRing(late, SampleData.groups, emptySet(), TestTime.NOW, snooze)
    ThemedBackground(Modifier.fillMaxWidth()) {
        Box(Modifier.padding(start = 20.dp, top = 20.dp, end = 32.dp, bottom = 32.dp)) {
            AlarmRowHoverCard(late, next, snooze.until, AlarmListContext(SampleData.alarms + late, SampleData.groups), TestTime.NOW_MILLIS)
        }
    }
}

/**
 * The S Pen hover card on the alarm list in Minimal and Brutal (light) and Neon (dark): below the
 * first row (no room above it under the large title), above a row further down, for the "Next
 * alarm" subtitle, and on its own in its longest form. The popup is a separate window, so the
 * list shots use `captureScreenRoboImage` (every window). PNGs go to build/screenshots-out/.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AlarmsHoverScreenshotTest(private val themeId: ThemeId, private val dark: Boolean) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} dark={1}")
        fun variants(): List<Array<Any>> = listOf(
            arrayOf(ThemeId.MINIMAL, false),
            arrayOf(ThemeId.BRUTAL, false),
            arrayOf(ThemeId.NEON, true),
        )
    }

    @get:Rule
    val compose = createComposeRule()

    private val slug = themeId.name.lowercase(Locale.ROOT) + if (dark) "_dark" else "_light"
    private val settings: AppSettings get() = SampleData.settings(themeId, use24h = true)

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    private fun listWithHover(target: () -> SemanticsNodeInteraction) {
        compose.setContent {
            ScreenshotHost(settings, dark) {
                AlarmListScreen(SampleData.listState(), AlarmListActions(), remember { SnackbarHostState() }, topActions = { SampleTopActions() })
            }
        }
        compose.waitForIdle()
        target().performMouseInput {
            enter(center)
            moveBy(Offset(12f, 0f))
        }
        compose.mainClock.advanceTimeBy(HoverCardDefaults.DelayMillis + 200)
        compose.waitForIdle()
        compose.onNodeWithTag(AlarmsTestTags.HOVER_CARD).assertExists()
    }

    @Test
    fun belowTheFirstRow() {
        listWithHover { compose.onNodeWithTag(AlarmsTestTags.alarm(SampleData.wakeUp.id)) }
        captureScreenRoboImage("$OUT/alarms_hover_below_$slug.png")
    }

    @Test
    fun aboveARowFurtherDown() {
        listWithHover { compose.onNodeWithTag(AlarmsTestTags.alarm(SampleData.nightShift.id)) }
        captureScreenRoboImage("$OUT/alarms_hover_above_$slug.png")
    }

    @Test
    fun nextAlarmSubtitle() {
        listWithHover { compose.onNodeWithText("Next alarm in 7 h 39 min · Sun 07:15", substring = true, ignoreCase = true) }
        captureScreenRoboImage("$OUT/alarms_hover_header_$slug.png")
    }

    @Test
    @Config(qualifiers = "w411dp-h1000dp-xxhdpi")
    fun cardAlone() {
        captureRoboImage("$OUT/alarms_hover_card_$slug.png") { ScreenshotHost(settings, dark) { RichCard() } }
    }

    @Test
    fun snoozedCard() {
        captureRoboImage("$OUT/alarms_hover_card_snoozed_$slug.png") { ScreenshotHost(settings, dark) { SnoozedCard() } }
    }
}

/** Thai with Thai numerals at 200 % text: the popup over the list (folded to fit) and the whole card. */
@RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlarmsHoverThaiLargeTextScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val settings = SampleData.settings(ThemeId.MINIMAL, use24h = true, numerals = NumeralStyle.THAI)

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    @Test
    @Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi", fontScale = 2.0f)
    fun popupOverTheList() {
        compose.setContent {
            ScreenshotHost(settings, dark = false) {
                AlarmListScreen(SampleData.listState(), AlarmListActions(), remember { SnackbarHostState() }, topActions = { SampleTopActions() })
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(AlarmsTestTags.alarm(SampleData.wakeUp.id)).performMouseInput {
            enter(center)
            moveBy(Offset(12f, 0f))
        }
        compose.mainClock.advanceTimeBy(HoverCardDefaults.DelayMillis + 200)
        compose.waitForIdle()
        compose.onNodeWithTag(AlarmsTestTags.HOVER_CARD).assertExists()
        captureScreenRoboImage("$OUT/alarms_hover_th_200.png")
    }

    @Test
    @Config(sdk = [35], qualifiers = "th-w411dp-h2600dp-xxhdpi", fontScale = 2.0f)
    fun wholeCard() {
        captureRoboImage("$OUT/alarms_hover_card_th_200.png") { ScreenshotHost(settings, dark = false) { RichCard() } }
    }

    @Test
    @Config(sdk = [35], qualifiers = "th-w411dp-h2600dp-xxhdpi", fontScale = 2.0f)
    fun wholeCardNeon() {
        val neon = SampleData.settings(ThemeId.NEON, use24h = true, numerals = NumeralStyle.THAI)
        captureRoboImage("$OUT/alarms_hover_card_th_200_neon.png") { ScreenshotHost(neon, dark = true) { RichCard() } }
    }
}
