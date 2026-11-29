package io.github.tweeter042.alarmclock.feature.ringing.support

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.AfterDismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AwakeCheckConfig
import io.github.tweeter042.alarmclock.core.model.alarm.DismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.entity.MorningRoutineItem
import io.github.tweeter042.alarmclock.core.model.service.Briefing
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import java.time.ZoneId
import java.time.ZonedDateTime

/** Shared test data: Monday 30 November 2026, 06:30 in Bangkok. */
object Samples {
    val ZONE: ZoneId = ZoneId.of("Asia/Bangkok")
    val NOW: Long = ZonedDateTime.of(2026, 11, 30, 6, 30, 0, 0, ZONE).toInstant().toEpochMilli()
    const val MINUTE = 60_000L

    val alarm = Alarm(
        id = 7,
        time = AlarmTime(6, 30),
        label = "Wake up",
        repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS),
        snooze = SnoozeConfig(enabled = true, durationMinutes = 5, maxCount = 3),
    )

    val math = MissionConfig(MissionType.MATH, MissionDifficulty.MEDIUM, count = 3)
    val shake = MissionConfig(MissionType.SHAKE, MissionDifficulty.EASY, count = 30)

    fun ring(
        alarm: Alarm = Samples.alarm,
        ringId: String = "ring-1",
        kind: RingKind = RingKind.ALARM,
        state: RingState = RingState.RINGING,
        snoozeCount: Int = 0,
        missionIndex: Int = 0,
        startedAt: Long = NOW,
        occurrenceAt: Long = NOW,
        snoozedUntil: Long? = null,
        awakeCheckDueAt: Long? = null,
        awakePromptShowing: Boolean = false,
    ) = ActiveRing(
        ringId = ringId,
        kind = kind,
        sourceId = alarm.id,
        alarm = alarm,
        occurrenceAt = occurrenceAt,
        startedAt = startedAt,
        state = state,
        snoozeCount = snoozeCount,
        snoozedUntil = snoozedUntil,
        currentMissionIndex = missionIndex,
        awakeCheckDueAt = awakeCheckDueAt,
        awakePromptShowing = awakePromptShowing,
    )

    fun withMissions(vararg missions: MissionConfig, alarm: Alarm = Samples.alarm) = alarm.copy(missions = missions.toList())

    val spotify = OpenAppTarget("com.spotify.music", "Spotify", "spotify:playlist:37i9dQZF1DX0UrRvztWcAU")

    /** An alarm with everything the morning screen can show. */
    val morningAlarm = alarm.copy(
        afterDismiss = AfterDismissConfig(openApp = spotify, showMorningRoutine = true, showBriefingCard = true),
    )

    val awakeAlarm = alarm.copy(awakeCheck = AwakeCheckConfig(enabled = true, delayMinutes = 5, responseSeconds = 90))

    val antiCheatAlarm = withMissions(math).copy(dismiss = DismissConfig(antiCheat = true))

    val weather = WeatherSnapshot(
        temperatureC = 27.6,
        apparentTemperatureC = 30.0,
        condition = WeatherCondition.PARTLY_CLOUDY,
        weatherCode = 2,
        highC = 33.2,
        lowC = 24.4,
        precipitationChance = 20,
        placeName = "Bangkok",
        isDay = true,
        fetchedAt = NOW - 20 * MINUTE,
    )

    val events = listOf(
        CalendarEvent(1, 1, "Stand-up with the design team", NOW + 150 * MINUTE, NOW + 165 * MINUTE, allDay = false, location = "Meet"),
        CalendarEvent(2, 1, "Dentist", NOW + 420 * MINUTE, NOW + 480 * MINUTE, allDay = false, location = "Sukhumvit 24"),
        CalendarEvent(3, 1, "Mum's birthday", NOW - 390 * MINUTE, NOW + 1050 * MINUTE, allDay = true),
    )

    val quote = Quote("The secret of getting ahead is getting started.", "Mark Twain")

    val headlines = listOf(
        NewsHeadline("Skytrain extends late-night service through the holidays", source = "Bangkok Post"),
        NewsHeadline("Cool season brings the clearest skies of the year", source = "Thai PBS"),
    )

    val briefing = Briefing(spokenText = "Good morning", weather = weather, events = events, quote = quote, headlines = headlines)

    val routine = listOf(
        MorningRoutineItem(id = 3, text = "Stretch for five minutes", sortOrder = 2),
        MorningRoutineItem(id = 1, text = "Drink a glass of water", sortOrder = 0),
        MorningRoutineItem(id = 2, text = "Open the curtains", sortOrder = 1),
        MorningRoutineItem(id = 4, text = "Old habit", sortOrder = 3, enabled = false),
    )
}
