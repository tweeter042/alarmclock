package io.github.tweeter042.alarmclock.feature.sleep.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.BorderStyle
import io.github.tweeter042.alarmclock.core.designsystem.theme.CardFill
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.entity.AlarmEvent
import io.github.tweeter042.alarmclock.core.model.entity.SleepLog
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageType
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.core.model.settings.SleepSoundSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.core.ui.ProvideAppEnvironment
import io.github.tweeter042.alarmclock.core.ui.component.TopLevelActions
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.sleep.calculator.CalculatorUiState
import io.github.tweeter042.alarmclock.feature.sleep.home.LastNight
import io.github.tweeter042.alarmclock.feature.sleep.home.LastNightState
import io.github.tweeter042.alarmclock.feature.sleep.home.SleepUiState
import io.github.tweeter042.alarmclock.feature.sleep.settings.BedtimeUiState
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundPlaybackState
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundStatus
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundsUiState
import io.github.tweeter042.alarmclock.feature.sleep.stats.HealthLink
import io.github.tweeter042.alarmclock.feature.sleep.stats.SleepStatsCalculator
import io.github.tweeter042.alarmclock.feature.sleep.stats.StatsPeriod
import io.github.tweeter042.alarmclock.feature.sleep.stats.StatsUiState
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeSettingsRepository
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

internal const val OUT = "build/screenshots-out"

/** Sample data at a fixed moment: Sunday 29 November 2026, 21:40 in Bangkok. */
internal object Samples {
    val ZONE: ZoneId = ZoneId.of("Asia/Bangkok")
    val TODAY: LocalDate = LocalDate.of(2026, 11, 29)
    val NOW: Long = at(29, 21, 40)
    private const val MINUTE = 60_000L

    fun at(day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(LocalDateTime.of(2026, 11, day, hour, minute), ZONE).toInstant().toEpochMilli()

    private fun atDate(date: LocalDate, hour: Int, minute: Int): Long =
        ZonedDateTime.of(date.atTime(hour, minute), ZONE).toInstant().toEpochMilli()

    val bedtime = BedtimeSettings(
        enabled = true,
        time = AlarmTime(23, 0),
        days = IsoDays.ALL,
        sleepGoalMinutes = 480,
        reminderMinutesBefore = 30,
        enableDnd = true,
        disableDndAtAlarm = true,
        batteryCheck = true,
        dimLights = true,
        dimDeviceIds = listOf("lamp"),
    )

    fun settings(themeId: ThemeId, use24h: Boolean = true, numerals: NumeralStyle = NumeralStyle.ARABIC) = AppSettings(
        appearance = AppearanceSettings(themeId = themeId),
        region = RegionSettings(timeFormat = if (use24h) TimeFormatPref.H24 else TimeFormatPref.H12, numerals = numerals),
        // Static frames: reduce motion stops infinite animations.
        accessibility = AccessibilitySettings(reduceMotion = true),
        bedtime = bedtime,
        sleepSounds = SleepSoundSettings(lastSound = SleepSound.RAIN, volumePercent = 45, timerMinutes = 30, fadeOutSeconds = 60),
        onboardingCompleted = true,
    )

    val nextAlarm = NextAlarm(RingKind.ALARM, 1, at(30, 6, 30), "Work")
    private val alarm = Alarm(id = 1, time = AlarmTime(6, 30), label = "Work", smartWake = SmartWakeConfig(enabled = true, windowMinutes = 30))
    private val watch = WearNode("node-1", "Galaxy Watch5", nearby = true)

    /** A typical night recorded by a Galaxy Watch: four cycles with deep sleep early and REM late. */
    private fun night(date: LocalDate, startHour: Int, startMinute: Int, pattern: List<Pair<SleepStageType, Int>>, source: String = SAMSUNG_HEALTH): SleepSessionInfo {
        val start = atDate(date.minusDays(1), startHour, startMinute)
        var t = start
        val stages = pattern.map { (type, minutes) -> SleepStageInfo(t, t + minutes * MINUTE, type).also { t += minutes * MINUTE } }
        return SleepSessionInfo(start, t, null, stages, source)
    }

    private val typicalNight = listOf(
        SleepStageType.LIGHT to 14, SleepStageType.DEEP to 50, SleepStageType.LIGHT to 20, SleepStageType.REM to 20,
        SleepStageType.AWAKE to 10, SleepStageType.LIGHT to 35, SleepStageType.DEEP to 35, SleepStageType.LIGHT to 40,
        SleepStageType.REM to 30, SleepStageType.LIGHT to 45, SleepStageType.DEEP to 20, SleepStageType.LIGHT to 35,
        SleepStageType.REM to 40, SleepStageType.AWAKE to 10, SleepStageType.LIGHT to 28,
    )

    private val lastNightSession = night(TODAY, 23, 41, typicalNight)

    fun sleepState(
        lastNight: LastNightState = LastNightState.Ready(LastNight.pick(listOf(lastNightSession), NOW)!!),
        playback: SoundPlaybackState = SoundPlaybackState(),
        themeId: ThemeId = ThemeId.MINIMAL,
    ) = SleepUiState(
        loaded = true,
        settings = settings(themeId),
        nextAlarm = nextAlarm,
        nextAlarmConfig = alarm,
        watches = listOf(watch),
        lastNight = lastNight,
        playback = playback,
    )

    val playingRain = SoundPlaybackState(
        status = SoundStatus.PLAYING,
        sound = SleepSound.RAIN,
        volumePercent = 45,
        timerMinutes = 30,
        fadeOutSeconds = 60,
        endsAt = NOW + 23 * MINUTE,
    )

    val calculator = CalculatorUiState(loaded = true, fallAsleepMinutes = 15, goalMinutes = 480, suggestedWake = AlarmTime(6, 30), bedtime = bedtime)

    fun bedtimeState(dndAccess: Boolean = false) = BedtimeUiState(loaded = true, bedtime = bedtime, lowBatteryPercent = 20, dndAccess = dndAccess, nextAlarm = nextAlarm)

    val soundsIdle = SoundsUiState(loaded = true, selection = SleepSoundSettings(lastSound = SleepSound.RAIN, volumePercent = 45, timerMinutes = 30, fadeOutSeconds = 60))
    val soundsPlaying = soundsIdle.copy(
        selection = soundsIdle.selection.copy(lastSound = SleepSound.OCEAN),
        playback = playingRain.copy(sound = SleepSound.OCEAN, timerMinutes = 45, endsAt = NOW + 44 * MINUTE),
    )

    /** Stats: Health Connect nights with a couple of estimated ones, alarms with snoozes and missions. */
    fun stats(period: StatsPeriod): StatsUiState {
        val dates = SleepStatsCalculator.dates(period, TODAY)
        val sessions = mutableListOf<SleepSessionInfo>()
        val logs = mutableListOf<SleepLog>()
        val events = mutableListOf<AlarmEvent>()
        dates.forEachIndexed { index, date ->
            val variant = (index * 37 + 11) % 9
            val wakeHour = 6
            val wakeMinute = 20 + (variant * 7) % 40
            val dismissedAt = atDate(date, wakeHour, wakeMinute)
            val snoozes = listOf(0, 1, 0, 2, 0, 0, 3, 1, 0)[variant]
            events += AlarmEvent(
                id = index + 1L,
                kind = RingKind.ALARM,
                sourceId = 1,
                occurrenceAt = dismissedAt - snoozes * 9 * MINUTE - 2 * MINUTE,
                startedAt = dismissedAt - snoozes * 9 * MINUTE - 2 * MINUTE,
                endedAt = dismissedAt,
                outcome = RingOutcome.DISMISSED,
                snoozeCount = snoozes,
                missionMillis = if (index % 3 == 0) 0 else (35_000L + variant * 9_000L),
            )
            when {
                index % 6 == 2 -> logs += SleepLog(id = index + 1L, bedtimeAt = atDate(date.minusDays(1), 23, 0), wakeAt = atDate(date, 6, 30))
                index % 11 == 7 -> Unit // a night without any data
                else -> {
                    val startMinute = 5 + (variant * 13) % 55
                    val length = 380 + variant * 16
                    val start = atDate(date.minusDays(1), 23, startMinute)
                    val end = start + length * MINUTE
                    sessions += SleepSessionInfo(start, end, null, emptyList(), SAMSUNG_HEALTH)
                }
            }
        }
        return StatsUiState(
            loaded = true,
            period = period,
            stats = SleepStatsCalculator.compute(period, TODAY, ZONE, 480, sessions, logs, events),
            health = HealthLink.CONNECTED,
            bedtimeEnabled = true,
        )
    }

    val statsEmpty = StatsUiState(
        loaded = true,
        period = StatsPeriod.WEEK,
        stats = SleepStatsCalculator.compute(StatsPeriod.WEEK, TODAY, ZONE, 480, emptyList(), emptyList(), emptyList()),
        health = HealthLink.NOT_CONNECTED,
        bedtimeEnabled = false,
    )

    private const val SAMSUNG_HEALTH = "com.sec.android.app.shealth"
}

/** Light where the theme has a light mode (Terminal, Neon and AMOLED are dark-only). */
internal fun defaultDark(themeId: ThemeId): Boolean = !ThemeCatalog.theme(themeId).supportsLight

/** The app environment of a screenshot: fake graph, settings, the frozen clock and the theme. */
@Composable
internal fun ScreenshotHost(settings: AppSettings, dark: Boolean, content: @Composable () -> Unit) {
    val graph = FakeAppGraph(settings = FakeSettingsRepository(settings))
    ProvideAppEnvironment(graph, settings) {
        CompositionLocalProvider(LocalUiClock provides FixedUiClock(Samples.NOW, Samples.ZONE)) {
            AlarmClockTheme(settings.appearance, settings.accessibility, forceDark = dark, content = content)
        }
    }
}

@Composable
internal fun SampleTopActions() {
    TopLevelActions(onOpenSettings = {})
}

/**
 * A still picture of an `AppBottomSheet` over the dimmed screen (a real ModalBottomSheet lives in
 * its own window, which Robolectric composites at the wrong size).
 */
@Composable
internal fun SheetFrame(title: String?, content: @Composable ColumnScope.() -> Unit) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val container = when (tokens.traits.cardFill) {
        CardFill.Frosted -> c.surface.copy(alpha = 0.96f)
        CardFill.Outline -> c.background
        CardFill.Solid -> c.surface
    }
    val b = AppTheme.border
    val border = if (b.isVisible) ContainerBorder(b.width, b.color, b.style == BorderStyle.Dashed) else null
    ThemedBackground(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(c.scrim)) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .themedContainer(tokens.shapes.sheet, SolidColor(container), border, ShadowSpec.None)
                    .navigationBarsPadding(),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 12.dp, bottom = 8.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .themedContainer(tokens.shapes.track, SolidColor(c.onSurfaceVariant.copy(alpha = 0.5f)), null, ShadowSpec.None),
                )
                CompositionLocalProvider(LocalContentColor provides c.onSurface) {
                    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                        if (title != null) {
                            Text(
                                text = if (tokens.traits.bracketedLabels) "> $title" else title,
                                style = tokens.typography.titleLarge,
                                color = c.onSurface,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                            )
                        }
                        content()
                    }
                }
            }
        }
    }
}
