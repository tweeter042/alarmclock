package io.github.tweeter042.alarmclock.feature.alarms.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.BriefingConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherAdjustConfig
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.core.ui.ProvideAppEnvironment
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.alarms.edit.EditorUiState
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmListUiState
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmListLogic
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorState
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorValidation
import io.github.tweeter042.alarmclock.feature.alarms.model.RotationPreset
import java.time.LocalDate

/** Alarms, groups and states shown in screenshots and Compose tests (labels are sample data). */
object SampleData {
    val work = AlarmGroup(id = 1, name = "Work", colorIndex = 0, sortOrder = 0)
    val hospital = AlarmGroup(id = 2, name = "Hospital shifts", colorIndex = 1, sortOrder = 1, enabled = false)
    val groups = listOf(work, hospital)

    private val mondayMorning = TestTime.NOW.withDayOfMonth(30).withHour(6).withMinute(30).toInstant().toEpochMilli()

    val wakeUp = Alarm(
        id = 1,
        time = AlarmTime(6, 30),
        label = "Wake up",
        repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS),
        groupId = 1,
        skipHolidays = true,
        skippedOccurrenceAt = mondayMorning,
        missions = listOf(MissionConfig(MissionType.MATH, MissionDifficulty.MEDIUM), MissionConfig(MissionType.SHAKE)),
        sunrise = SunriseConfig(enabled = true, durationMinutes = 20),
        briefing = BriefingConfig(enabled = true),
        snooze = SnoozeConfig(durationMinutes = 5, maxCount = 3, mode = SnoozeMode.DECREASING),
    )
    val gym = Alarm(id = 2, time = AlarmTime(18, 0), label = "Gym", repeat = RepeatRule.Weekly(setOf(2, 4)), groupId = 1, enabled = false)
    val nightShift = Alarm(
        id = 3,
        time = AlarmTime(21, 45),
        label = "Night shift",
        repeat = RepeatRule.Rotation(LocalDate.of(2026, 11, 26), RotationPreset.FOUR_ON_TWO_OFF.pattern),
        groupId = 2,
        watch = WatchConfig(mode = WatchRingMode.WATCH_ONLY),
    )
    val nap = Alarm(id = 4, time = AlarmTime(7, 15), smartWake = SmartWakeConfig(enabled = true))
    val medicine = Alarm(id = 5, time = AlarmTime(13, 0), label = "Medicine", repeat = RepeatRule.Weekly(IsoDays.ALL), weatherAdjust = WeatherAdjustConfig(enabled = false))
    val flight = Alarm(id = 6, time = AlarmTime(4, 20), label = "Flight to Chiang Mai", repeat = RepeatRule.SpecificDates(listOf(LocalDate.of(2026, 12, 12))))

    val alarms = listOf(wakeUp, gym, nightShift, nap, medicine, flight)

    /** Set by the assistant ("set an alarm for noon"): rings once, then deletes itself. */
    val pasta = Alarm(id = 7, time = AlarmTime(12, 0), label = "Pasta", deleteAfterDismiss = true)

    /** Sunday 29 November 07:15. */
    val next = NextAlarm(RingKind.ALARM, 4, TestTime.NOW.withDayOfMonth(29).withHour(7).withMinute(15).toInstant().toEpochMilli(), "")

    fun listState(
        alarms: List<Alarm> = SampleData.alarms,
        selection: Set<Long>? = null,
        collapsed: Set<Long> = emptySet(),
    ) = AlarmListUiState(
        loaded = true,
        alarms = alarms,
        groups = groups,
        sections = AlarmListLogic.sections(alarms, groups, collapsed),
        nextAlarm = if (alarms.isEmpty()) null else next,
        selectionMode = selection != null,
        selection = selection.orEmpty(),
    )

    /** The editor of [wakeUp] (or [alarm]), with [expanded] sections open. */
    fun editorState(
        alarm: Alarm = wakeUp.copy(
            sound = SoundConfig(source = SoundSource.BuiltIn("gentle_bells"), volumePercent = 70, fadeInSeconds = 60),
            weatherAdjust = WeatherAdjustConfig(enabled = true),
        ),
        expanded: Set<EditorSection> = EditorSection.DEFAULT_EXPANDED,
        isNew: Boolean = false,
        transform: (EditorState) -> EditorState = { it },
    ): EditorUiState.Ready {
        val editor = transform(EditorState.start(alarm, isNew).copy(expanded = expanded))
        return EditorUiState.Ready(
            editor = editor,
            groups = groups,
            holidays = emptySet(),
            issues = EditorValidation.validate(editor.alarm, editor.repeatMode, TestTime.NOW.toLocalDateTime()),
            busy = false,
        )
    }

    fun settings(themeId: ThemeId, use24h: Boolean, numerals: NumeralStyle = NumeralStyle.ARABIC) = AppSettings(
        appearance = AppearanceSettings(themeId = themeId),
        region = RegionSettings(timeFormat = if (use24h) TimeFormatPref.H24 else TimeFormatPref.H12, numerals = numerals),
        // Static frames: reduce motion stops infinite animations (cursors, blinking colons).
        accessibility = AccessibilitySettings(reduceMotion = true),
        onboardingCompleted = true,
    )
}

/** The app environment of a screenshot: fake graph, settings, fixed clock and the theme. */
@Composable
fun ScreenshotHost(settings: AppSettings, dark: Boolean, graph: FakeAppGraph? = null, content: @Composable () -> Unit) {
    val appGraph = graph ?: remember { FakeAppGraph(settings = FakeSettingsRepository(settings)) }
    ProvideAppEnvironment(appGraph, settings) {
        CompositionLocalProvider(LocalUiClock provides FixedUiClock(TestTime.NOW_MILLIS, TestTime.ZONE)) {
            AlarmClockTheme(settings.appearance, settings.accessibility, forceDark = dark, content = content)
        }
    }
}
