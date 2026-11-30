package io.github.tweeter042.alarmclock.feature.ringing.logic

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.AfterDismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.DismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RingAppearance
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.service.Briefing
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.MorningSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.model.settings.WeatherSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.ringing.RingScreens
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples.MINUTE
import io.github.tweeter042.alarmclock.feature.ringing.support.Samples.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RingPresenterTest {

    private val requested = RingScreenSession(requestedRingId = "ring-1", seenRequested = true)

    /** The engine holds only [active] (or nothing). */
    private fun present(
        active: ActiveRing?,
        session: RingScreenSession = requested,
        settings: AppSettings = AppSettings(),
        weather: io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot? = null,
        morning: MorningData = MorningData(routineItems = Samples.routine.filter { it.enabled }),
    ): RingUiState = presentAll(listOfNotNull(active), session, settings, weather, morning)

    /** The engine holds [rings], current first. */
    private fun presentAll(
        rings: List<ActiveRing>,
        session: RingScreenSession = requested,
        settings: AppSettings = AppSettings(),
        weather: io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot? = null,
        morning: MorningData = MorningData(routineItems = Samples.routine.filter { it.enabled }),
    ): RingUiState = RingPresenter.present(RingPresenterInput(rings, session, settings, weather, morning))

    private inline fun <reified T : RingUiState> RingUiState.expect(): T {
        assertTrue("expected ${T::class.simpleName} but was $this", this is T)
        return this as T
    }

    // --- waiting for the ring -----------------------------------------------------------------

    @Test
    fun `waits for the requested ring until it appears or the wait expires`() {
        val waiting = RingScreenSession(requestedRingId = "ring-1")
        assertEquals(RingUiState.Waiting, present(null, waiting))
        assertEquals(RingUiState.Finished(), present(null, waiting.copy(waitExpired = true)))
        // Once seen, a vanished ring closes the screen at once.
        assertEquals(RingUiState.Finished(), present(null, waiting.copy(seenRequested = true)))
    }

    @Test
    fun `no request and nothing ringing closes the screen`() {
        assertEquals(RingUiState.Finished(), present(null, RingScreenSession()))
    }

    @Test
    fun `a different ring that sounds is shown at once`() {
        val other = Samples.ring(ringId = "ring-2")
        val state = present(other, RingScreenSession(requestedRingId = "ring-1")).expect<RingUiState.Ringing>()
        assertEquals("ring-2", state.header.ringId)
    }

    @Test
    fun `a parked ring that is not the requested one keeps waiting, then closes`() {
        val snoozed = Samples.ring(ringId = "ring-2", state = RingState.SNOOZED, snoozedUntil = NOW + 5 * MINUTE)
        val waiting = RingScreenSession(requestedRingId = "ring-1")
        assertEquals(RingUiState.Waiting, present(snoozed, waiting))
        assertEquals(RingUiState.Finished(), present(snoozed, waiting.copy(waitExpired = true)))
    }

    // --- the engine's other rings ---------------------------------------------------------------

    @Test
    fun `opened for a snoozed ring that is not the current one, it shows that ring`() {
        val earlier = Samples.ring(ringId = "ring-2", state = RingState.SNOOZED, snoozeCount = 1, snoozedUntil = NOW + 2 * MINUTE)
        val later = Samples.ring(alarm = Samples.withMissions(Samples.math), state = RingState.SNOOZED, snoozeCount = 2, snoozedUntil = NOW + 9 * MINUTE)
        val state = presentAll(listOf(earlier, later)).expect<RingUiState.Snoozed>()
        assertEquals("ring-1", state.header.ringId)
        assertEquals(NOW + 9 * MINUTE, state.until)
        assertEquals(2, state.snoozeCount)
        assertFalse(state.confirmation)
        assertTrue(state.dismissStartsMission)
    }

    @Test
    fun `a ring waiting for the speaker is not heard yet, so the current ring is shown`() {
        val sounding = Samples.ring(ringId = "ring-2")
        val waiting = Samples.ring()
        assertEquals("ring-2", presentAll(listOf(sounding, waiting)).expect<RingUiState.Ringing>().header.ringId)
    }

    @Test
    fun `the sounding ring wins over the snoozed ring the screen was opened for`() {
        val sounding = Samples.ring(ringId = "ring-2", kind = RingKind.NAP)
        val snoozed = Samples.ring(state = RingState.SNOOZED, snoozedUntil = NOW + 5 * MINUTE)
        assertEquals("ring-2", presentAll(listOf(sounding, snoozed)).expect<RingUiState.Ringing>().header.ringId)
    }

    @Test
    fun `the requested ring gone while others stay closes the screen`() {
        val other = Samples.ring(ringId = "ring-2", state = RingState.SNOOZED, snoozedUntil = NOW + 5 * MINUTE)
        assertEquals(RingUiState.Finished(), presentAll(listOf(other)))
        // Not seen yet: it may still arrive.
        assertEquals(RingUiState.Waiting, presentAll(listOf(other), RingScreenSession(requestedRingId = "ring-1")))
    }

    @Test
    fun `the awake check of a dismissed alarm is found when another ring is current`() {
        val snoozed = Samples.ring(ringId = "ring-2", state = RingState.SNOOZED, snoozedUntil = NOW + 2 * MINUTE)
        val checking = Samples.ring(alarm = Samples.morningAlarm, state = RingState.AWAKE_CHECK, awakeCheckDueAt = NOW + 5 * MINUTE)
        val session = requested.copy(afterDismiss = AfterDismissRequest(Samples.ring(alarm = Samples.morningAlarm), NOW, 6))
        val state = presentAll(listOf(snoozed, checking), session).expect<RingUiState.AfterDismiss>()
        assertEquals(NOW + 5 * MINUTE, state.awakeCheckAt)
    }

    // --- ringing --------------------------------------------------------------------------------

    @Test
    fun `a plain ringing alarm`() {
        val state = present(Samples.ring()).expect<RingUiState.Ringing>()
        assertEquals(RingHeader("ring-1", RingKind.ALARM, "Wake up", RingAppearance()), state.header)
        assertTrue(state.showDate)
        assertNull(state.weather)
        assertEquals(SnoozeUi(enabled = true, block = null, minutes = 5, left = 3, viaMissions = false), state.snooze)
        assertEquals(DismissUi(missions = emptyList(), slide = false), state.dismiss)
        assertFalse(state.dismiss.startsMission)
        assertTrue(state.sounding)
        assertEquals(RingAppearance(), state.appearance)
    }

    @Test
    fun `labels are trimmed and a blank label stays blank for the kind title`() {
        val spaced = present(Samples.ring(alarm = Samples.alarm.copy(label = "  Gym  "))).expect<RingUiState.Ringing>()
        assertEquals("Gym", spaced.header.label)
        val blank = present(Samples.ring(alarm = Samples.alarm.copy(label = "   "))).expect<RingUiState.Ringing>()
        assertEquals("", blank.header.label)
    }

    @Test
    fun `every alarm kind rings with its kind in the header`() {
        for (kind in listOf(RingKind.ALARM, RingKind.NAP, RingKind.TEST, RingKind.CALENDAR, RingKind.LOCATION)) {
            val state = present(Samples.ring(kind = kind)).expect<RingUiState.Ringing>()
            assertEquals(kind, state.header.kind)
        }
    }

    @Test
    fun `the alarm's own theme travels with the state`() {
        val appearance = RingAppearance(themeId = ThemeId.NEON, paletteId = "cyber", showWeather = false, showDate = false)
        val state = present(Samples.ring(alarm = Samples.alarm.copy(appearance = appearance))).expect<RingUiState.Ringing>()
        assertEquals(appearance, state.appearance)
        assertFalse(state.showDate)
    }

    @Test
    fun `cached weather shows when the alarm and the settings want it`() {
        val shown = present(Samples.ring(), weather = Samples.weather).expect<RingUiState.Ringing>()
        assertEquals(WeatherUi(Samples.weather, TemperatureUnit.CELSIUS), shown.weather)

        val fahrenheit = AppSettings(region = RegionSettings(temperatureUnit = TemperatureUnit.FAHRENHEIT))
        assertEquals(TemperatureUnit.FAHRENHEIT, present(Samples.ring(), settings = fahrenheit, weather = Samples.weather).expect<RingUiState.Ringing>().weather?.unit)

        val off = AppSettings(weather = WeatherSettings(enabled = false))
        assertNull(present(Samples.ring(), settings = off, weather = Samples.weather).expect<RingUiState.Ringing>().weather)

        val hidden = Samples.alarm.copy(appearance = RingAppearance(showWeather = false))
        assertNull(present(Samples.ring(alarm = hidden), weather = Samples.weather).expect<RingUiState.Ringing>().weather)
    }

    @Test
    fun `snooze off, used up, unlimited and decreasing`() {
        val off = Samples.alarm.copy(snooze = SnoozeConfig(enabled = false))
        assertEquals(
            SnoozeUi(enabled = false, block = SnoozeBlock.OFF, minutes = 5, left = null, viaMissions = false),
            present(Samples.ring(alarm = off)).expect<RingUiState.Ringing>().snooze,
        )

        val usedUp = present(Samples.ring(snoozeCount = 3)).expect<RingUiState.Ringing>().snooze
        assertEquals(SnoozeUi(enabled = false, block = SnoozeBlock.LIMIT_REACHED, minutes = 5, left = 0, viaMissions = false), usedUp)

        val lastOne = present(Samples.ring(snoozeCount = 2)).expect<RingUiState.Ringing>().snooze
        assertEquals(1, lastOne.left)
        assertTrue(lastOne.enabled)

        val unlimited = Samples.alarm.copy(snooze = SnoozeConfig(maxCount = 0, durationMinutes = 9))
        assertEquals(
            SnoozeUi(enabled = true, block = null, minutes = 9, left = null, viaMissions = false),
            present(Samples.ring(alarm = unlimited, snoozeCount = 12)).expect<RingUiState.Ringing>().snooze,
        )

        val decreasing = Samples.alarm.copy(snooze = SnoozeConfig(durationMinutes = 10, maxCount = 5, mode = SnoozeMode.DECREASING, decreaseStepMinutes = 3, minDurationMinutes = 2))
        assertEquals(10, present(Samples.ring(alarm = decreasing)).expect<RingUiState.Ringing>().snooze.minutes)
        assertEquals(4, present(Samples.ring(alarm = decreasing, snoozeCount = 2)).expect<RingUiState.Ringing>().snooze.minutes)
        assertEquals(2, present(Samples.ring(alarm = decreasing, snoozeCount = 4)).expect<RingUiState.Ringing>().snooze.minutes)
    }

    @Test
    fun `missions turn dismiss into start mission and may be needed to snooze`() {
        val withMissions = Samples.withMissions(Samples.math, Samples.shake)
        val state = present(Samples.ring(alarm = withMissions)).expect<RingUiState.Ringing>()
        assertEquals(listOf(MissionType.MATH, MissionType.SHAKE), state.dismiss.missions)
        assertTrue(state.dismiss.startsMission)
        assertFalse(state.snooze.viaMissions)

        val toSnooze = withMissions.copy(snooze = withMissions.snooze.copy(mode = SnoozeMode.MISSION_TO_SNOOZE))
        assertTrue(present(Samples.ring(alarm = toSnooze)).expect<RingUiState.Ringing>().snooze.viaMissions)

        // Without missions, MISSION_TO_SNOOZE is a plain snooze.
        val noMissions = Samples.alarm.copy(snooze = Samples.alarm.snooze.copy(mode = SnoozeMode.MISSION_TO_SNOOZE))
        assertFalse(present(Samples.ring(alarm = noMissions)).expect<RingUiState.Ringing>().snooze.viaMissions)
    }

    @Test
    fun `slide to dismiss is passed through, with and without missions`() {
        val slide = Samples.alarm.copy(dismiss = DismissConfig(slideToDismiss = true))
        assertEquals(DismissUi(emptyList(), slide = true), present(Samples.ring(alarm = slide)).expect<RingUiState.Ringing>().dismiss)
        val slideMissions = Samples.withMissions(Samples.math, alarm = slide)
        assertEquals(DismissUi(listOf(MissionType.MATH), slide = true), present(Samples.ring(alarm = slideMissions)).expect<RingUiState.Ringing>().dismiss)
    }

    // --- missions -------------------------------------------------------------------------------

    @Test
    fun `a running mission shows its position, difficulty and purpose`() {
        val alarm = Samples.withMissions(Samples.math, Samples.shake)
        val first = present(Samples.ring(alarm = alarm, state = RingState.MISSION)).expect<RingUiState.Mission>()
        assertEquals(0, first.index)
        assertEquals(2, first.count)
        assertEquals(Samples.math, first.mission)
        assertEquals(MissionDifficulty.MEDIUM, first.difficulty)
        assertFalse(first.forSnooze)
        assertTrue(first.sounding)

        val second = present(Samples.ring(alarm = alarm, state = RingState.MISSION, missionIndex = 1)).expect<RingUiState.Mission>()
        assertEquals(1, second.index)
        assertEquals(Samples.shake, second.mission)

        val beyond = present(Samples.ring(alarm = alarm, state = RingState.MISSION, missionIndex = 5)).expect<RingUiState.Mission>()
        assertEquals(1, beyond.index)

        val forSnooze = present(
            Samples.ring(alarm = alarm, state = RingState.MISSION),
            session = requested.copy(missionsForSnooze = setOf("ring-1")),
        ).expect<RingUiState.Mission>()
        assertTrue(forSnooze.forSnooze)
        assertEquals(5, forSnooze.snoozeMinutes)
    }

    @Test
    fun `harder each time raises the mission difficulty with every snooze`() {
        val alarm = Samples.withMissions(Samples.math).let { it.copy(snooze = it.snooze.copy(mode = SnoozeMode.HARDER_EACH_TIME, maxCount = 0)) }
        val ring = Samples.ring(alarm = alarm, state = RingState.MISSION)
        assertEquals(MissionDifficulty.MEDIUM, present(ring).expect<RingUiState.Mission>().difficulty)
        assertEquals(MissionDifficulty.HARD, present(ring.copy(snoozeCount = 1)).expect<RingUiState.Mission>().difficulty)
        assertEquals(MissionDifficulty.EXPERT, present(ring.copy(snoozeCount = 4)).expect<RingUiState.Mission>().difficulty)
    }

    @Test
    fun `a mission state without missions falls back to the ring view`() {
        present(Samples.ring(state = RingState.MISSION)).expect<RingUiState.Ringing>()
    }

    // --- awake check, timers --------------------------------------------------------------------

    @Test
    fun `the awake prompt counts down from when it appeared`() {
        val prompt = Samples.ring(alarm = Samples.awakeAlarm, state = RingState.AWAKE_CHECK, awakePromptShowing = true, startedAt = NOW + 5 * MINUTE)
        val state = present(prompt).expect<RingUiState.AwakeCheck>()
        assertEquals(NOW + 5 * MINUTE + 90_000L, state.deadlineAt)
        assertEquals(90, state.responseSeconds)
        assertTrue(state.sounding)
    }

    @Test
    fun `a pending awake check without the morning screen closes the screen`() {
        val waiting = Samples.ring(alarm = Samples.awakeAlarm, state = RingState.AWAKE_CHECK, awakeCheckDueAt = NOW + 5 * MINUTE)
        assertEquals(RingUiState.Finished(), present(waiting))
    }

    @Test
    fun `a timer that ended`() {
        val timer = Samples.ring(kind = RingKind.TIMER, alarm = Samples.alarm.copy(label = "Pasta"), occurrenceAt = NOW - 42_000L)
        val state = present(timer).expect<RingUiState.Timer>()
        assertEquals(NOW - 42_000L, state.endedAt)
        assertEquals("Pasta", state.header.label)
        assertTrue(state.sounding)
    }

    // --- priorities -----------------------------------------------------------------------------

    @Test
    fun `a sounding ring wins over closed, confirmations and the morning screen`() {
        val session = requested.copy(
            closed = true,
            snoozeConfirmation = SnoozeConfirmation(Samples.ring(ringId = "old", state = RingState.SNOOZED), NOW),
            afterDismiss = AfterDismissRequest(Samples.ring(ringId = "earlier"), NOW, 6),
        )
        present(Samples.ring(), session).expect<RingUiState.Ringing>()
    }

    @Test
    fun `closing ends everything but a sounding ring`() {
        val session = requested.copy(closed = true, afterDismiss = AfterDismissRequest(Samples.ring(), NOW, 6))
        assertEquals(RingUiState.Finished(), present(null, session))
    }

    // --- snoozed --------------------------------------------------------------------------------

    @Test
    fun `just snoozed here confirms when it rings again`() {
        val snoozed = Samples.ring(state = RingState.SNOOZED, snoozeCount = 1, snoozedUntil = NOW + 5 * MINUTE)
        val state = present(snoozed, requested.copy(snoozeConfirmation = SnoozeConfirmation(snoozed, NOW + 5 * MINUTE))).expect<RingUiState.Snoozed>()
        assertTrue(state.confirmation)
        assertEquals(NOW + 5 * MINUTE, state.until)
        assertEquals(1, state.snoozeCount)
        assertFalse(state.sounding)
    }

    @Test
    fun `opened for a snoozed alarm it offers to dismiss now`() {
        val snoozed = Samples.ring(state = RingState.SNOOZED, snoozeCount = 2, snoozedUntil = NOW + 3 * MINUTE)
        val state = present(snoozed).expect<RingUiState.Snoozed>()
        assertFalse(state.confirmation)
        assertFalse(state.dismissStartsMission)
        assertEquals(NOW + 3 * MINUTE, state.until)

        val withMissions = snoozed.copy(alarm = Samples.withMissions(Samples.math))
        assertTrue(present(withMissions).expect<RingUiState.Snoozed>().dismissStartsMission)
    }

    // --- the morning screen ---------------------------------------------------------------------

    private fun dismissed(alarm: io.github.tweeter042.alarmclock.core.model.alarm.Alarm = Samples.morningAlarm, hour: Int = 6) =
        requested.copy(afterDismiss = AfterDismissRequest(Samples.ring(alarm = alarm), NOW, hour))

    @Test
    fun `the morning screen shows the briefing, the checklist and the app`() {
        val morning = MorningData(
            routineItems = listOf(Samples.routine[1], Samples.routine[2]),
            ticked = setOf(1L),
            briefing = Samples.briefing,
            quote = Quote("Fallback", null),
        )
        val state = present(null, dismissed(), morning = morning).expect<RingUiState.AfterDismiss>()
        assertEquals(Greeting.MORNING, state.greeting)
        assertEquals(NOW, state.dismissedAt)
        assertNull(state.awakeCheckAt)
        assertEquals(Samples.spotify, state.openApp)
        assertEquals(
            BriefingUi(
                loading = false,
                weather = WeatherUi(Samples.weather, TemperatureUnit.CELSIUS),
                events = Samples.events,
                quote = Samples.quote,
                headlines = Samples.headlines,
            ),
            state.briefing,
        )
        assertEquals(
            RoutineUi(listOf(RoutineItemUi(1, "Drink a glass of water", done = true), RoutineItemUi(2, "Open the curtains", done = false))),
            state.routine,
        )
        assertFalse(state.routine!!.allDone)
        assertEquals(1, state.routine!!.doneCount)
        assertFalse(state.sounding)
    }

    @Test
    fun `cached data first while the briefing loads`() {
        val morning = MorningData(routineItems = emptyList(), briefingLoading = true, quote = Samples.quote)
        val briefing = present(null, dismissed(), weather = Samples.weather, morning = morning).expect<RingUiState.AfterDismiss>().briefing!!
        assertTrue(briefing.loading)
        assertEquals(Samples.weather, briefing.weather?.snapshot)
        assertNull(briefing.events)
        assertEquals(Samples.quote, briefing.quote)
        assertTrue(briefing.headlines.isEmpty())
        assertFalse(briefing.isEmpty)
    }

    @Test
    fun `quotes and weather follow the settings`() {
        val settings = AppSettings(weather = WeatherSettings(enabled = false), morning = MorningSettings(quotesEnabled = false))
        val morning = MorningData(routineItems = emptyList(), quote = Samples.quote)
        val briefing = present(null, dismissed(), settings = settings, weather = Samples.weather, morning = morning).expect<RingUiState.AfterDismiss>().briefing!!
        assertNull(briefing.weather)
        assertNull(briefing.quote)
        assertTrue(briefing.isEmpty)
    }

    @Test
    fun `the composed briefing replaces the cached weather and the offline quote`() {
        val other = Samples.weather.copy(temperatureC = 31.0)
        val composed = Briefing("", weather = other, events = emptyList(), quote = Quote("Composed", "Someone"), headlines = emptyList())
        val morning = MorningData(routineItems = emptyList(), briefing = composed, quote = Samples.quote)
        val briefing = present(null, dismissed(), weather = Samples.weather, morning = morning).expect<RingUiState.AfterDismiss>().briefing!!
        assertEquals(other, briefing.weather?.snapshot)
        assertEquals("Composed", briefing.quote?.text)
        assertEquals(emptyList<Any>(), briefing.events)
    }

    @Test
    fun `a calendar that could not be read is not an empty day`() {
        val unreadable = Briefing("", weather = null, events = emptyList(), quote = null, headlines = emptyList(), eventsAvailable = false)
        val briefing = present(null, dismissed(), morning = MorningData(routineItems = emptyList(), briefing = unreadable))
            .expect<RingUiState.AfterDismiss>().briefing!!
        assertEquals(emptyList<Any>(), briefing.events)
        assertFalse(briefing.calendarReadable)
        assertFalse("the card still shows the events section", briefing.isEmpty)

        val readable = present(null, dismissed(), morning = MorningData(routineItems = emptyList(), briefing = Samples.briefing))
            .expect<RingUiState.AfterDismiss>().briefing!!
        assertTrue(readable.calendarReadable)
        // Before the briefing arrives nothing is known either way.
        val loading = present(null, dismissed(), morning = MorningData(routineItems = emptyList(), briefingLoading = true))
            .expect<RingUiState.AfterDismiss>().briefing!!
        assertNull(loading.events)
        assertTrue(loading.calendarReadable)
    }

    @Test
    fun `the checklist decides whether there is anything to show`() {
        val routineOnly = Samples.alarm.copy(afterDismiss = AfterDismissConfig(showMorningRoutine = true, showBriefingCard = false))
        assertEquals(RingUiState.Waiting, present(null, dismissed(routineOnly), morning = MorningData(routineItems = null)))
        assertEquals(RingUiState.Finished(), present(null, dismissed(routineOnly), morning = MorningData(routineItems = emptyList())))
        val shown = present(null, dismissed(routineOnly), morning = MorningData(routineItems = listOf(Samples.routine[1]))).expect<RingUiState.AfterDismiss>()
        assertNull(shown.briefing)
        assertEquals(1, shown.routine?.items?.size)

        val routineOff = AppSettings(morning = MorningSettings(routineEnabled = false))
        assertEquals(RingUiState.Finished(), present(null, dismissed(routineOnly), settings = routineOff, morning = MorningData(routineItems = null)))
    }

    @Test
    fun `nothing to show closes the screen and opens the alarm's app`() {
        val appOnly = Samples.alarm.copy(afterDismiss = AfterDismissConfig(openApp = Samples.spotify, showBriefingCard = false))
        assertEquals(RingUiState.Finished(openApp = Samples.spotify), present(null, dismissed(appOnly)))
        val nothing = Samples.alarm.copy(afterDismiss = AfterDismissConfig(showBriefingCard = false))
        assertEquals(RingUiState.Finished(), present(null, dismissed(nothing)))
    }

    @Test
    fun `a pending awake check is announced on the morning screen`() {
        val waiting = Samples.ring(alarm = Samples.morningAlarm, state = RingState.AWAKE_CHECK, awakeCheckDueAt = NOW + 5 * MINUTE)
        val state = present(waiting, dismissed()).expect<RingUiState.AfterDismiss>()
        assertEquals(NOW + 5 * MINUTE, state.awakeCheckAt)
    }

    @Test
    fun `the greeting follows the hour of the dismissal`() {
        assertEquals(Greeting.AFTERNOON, present(null, dismissed(hour = 14)).expect<RingUiState.AfterDismiss>().greeting)
        assertEquals(Greeting.NIGHT, present(null, dismissed(hour = 23)).expect<RingUiState.AfterDismiss>().greeting)
    }

    @Test
    fun `all ticked means all done`() {
        val morning = MorningData(routineItems = listOf(Samples.routine[1], Samples.routine[2]), ticked = setOf(1L, 2L))
        assertTrue(present(null, dismissed(), morning = morning).expect<RingUiState.AfterDismiss>().routine!!.allDone)
    }

    @Test
    fun `only alarms and calendar alarms end in the morning screen`() {
        assertTrue(AfterDismissPolicy.qualifies(Samples.ring(kind = RingKind.ALARM)))
        assertTrue(AfterDismissPolicy.qualifies(Samples.ring(kind = RingKind.CALENDAR)))
        for (kind in listOf(RingKind.NAP, RingKind.TEST, RingKind.TIMER, RingKind.LOCATION)) {
            assertFalse(kind.name, AfterDismissPolicy.qualifies(Samples.ring(kind = kind)))
        }
    }

    @Test
    fun `sounding means ringing, in a mission or an awake prompt that is due`() {
        assertTrue(Samples.ring(state = RingState.RINGING).isSounding)
        assertTrue(Samples.ring(state = RingState.MISSION).isSounding)
        assertTrue(Samples.ring(state = RingState.AWAKE_CHECK, awakePromptShowing = true).isSounding)
        assertFalse(Samples.ring(state = RingState.AWAKE_CHECK).isSounding)
        assertFalse(Samples.ring(state = RingState.SNOOZED).isSounding)
        assertFalse(Samples.ring(state = RingState.FINISHED).isSounding)
    }

    @Test
    fun `the public rule for the app's Ringing banner is the screen's own`() {
        RingState.entries.forEach { state ->
            listOf(false, true).forEach { prompt ->
                val ring = Samples.ring(state = state, awakePromptShowing = prompt)
                assertEquals("$state prompt=$prompt", ring.isSounding, RingScreens.wantsScreen(ring))
            }
        }
    }
}
