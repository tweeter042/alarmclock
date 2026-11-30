package io.github.tweeter042.alarmclock.wear.screenshot

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.shared.wear.WearTimer
import io.github.tweeter042.alarmclock.shared.wear.WearTimerState
import io.github.tweeter042.alarmclock.wear.Fixtures
import io.github.tweeter042.alarmclock.wear.Fixtures.MINUTE
import io.github.tweeter042.alarmclock.wear.clock.StopwatchNow
import io.github.tweeter042.alarmclock.wear.clock.StopwatchState
import io.github.tweeter042.alarmclock.wear.clock.TimerLogic
import io.github.tweeter042.alarmclock.wear.data.LocalNap
import io.github.tweeter042.alarmclock.wear.data.NextUp
import io.github.tweeter042.alarmclock.wear.data.PhoneContact
import io.github.tweeter042.alarmclock.wear.data.SmartWakeReason
import io.github.tweeter042.alarmclock.wear.data.SmartWakeResult
import io.github.tweeter042.alarmclock.wear.mission.MathOp
import io.github.tweeter042.alarmclock.wear.mission.MathProblem
import io.github.tweeter042.alarmclock.wear.mission.MathMissionContent
import io.github.tweeter042.alarmclock.wear.mission.ShakeMissionContent
import io.github.tweeter042.alarmclock.wear.ring.DismissMode
import io.github.tweeter042.alarmclock.wear.ring.RingKey
import io.github.tweeter042.alarmclock.wear.ring.RingOrigin
import io.github.tweeter042.alarmclock.wear.ring.RingPolicy
import io.github.tweeter042.alarmclock.wear.ring.RingScreen
import io.github.tweeter042.alarmclock.wear.ring.TestVibrationScreen
import io.github.tweeter042.alarmclock.wear.ring.WatchRing
import io.github.tweeter042.alarmclock.wear.sync.ShownAlarm
import io.github.tweeter042.alarmclock.wear.ui.HomeUiState
import io.github.tweeter042.alarmclock.wear.ui.InfoUiState
import io.github.tweeter042.alarmclock.wear.ui.NapUiState
import io.github.tweeter042.alarmclock.wear.ui.TimersUiState
import io.github.tweeter042.alarmclock.wear.ui.common.WatchPermissions
import io.github.tweeter042.alarmclock.wear.ui.home.HomeActions
import io.github.tweeter042.alarmclock.wear.ui.home.HomeScreen
import io.github.tweeter042.alarmclock.wear.ui.info.InfoActions
import io.github.tweeter042.alarmclock.wear.ui.info.InfoScreen
import io.github.tweeter042.alarmclock.wear.ui.nap.NapScreen
import io.github.tweeter042.alarmclock.wear.ui.stopwatch.StopwatchScreen
import io.github.tweeter042.alarmclock.wear.ui.timers.PhoneTimerScreen
import io.github.tweeter042.alarmclock.wear.ui.timers.TimerActions
import io.github.tweeter042.alarmclock.wear.ui.timers.TimerPickerScreen
import io.github.tweeter042.alarmclock.wear.ui.timers.TimersScreen
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** The watch screens on a round Galaxy Watch-sized screen in Minimal, Neon, Retro LCD and Thai. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = ROUND, application = Application::class)
class WearScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val now = Fixtures.NOW

    @Before
    fun bangkok() {
        // The fixtures are Bangkok times; the screens format in the device zone.
        TimeZone.setDefault(TimeZone.getTimeZone(Fixtures.ZONE))
    }
    private val allowed = WatchPermissions(notifications = true, motion = true, heartRate = true, heartRateInBackground = true)

    private fun alarms(thai: Boolean = false) = listOf(
        ShownAlarm(Fixtures.alarm(1L, 6, 30, label = if (thai) "ไปทำงาน" else "Work"), enabled = true, pending = false),
        ShownAlarm(Fixtures.alarm(2L, 7, 15, label = if (thai) "วิ่งตอนเช้า" else "Morning run", mode = WatchRingMode.WATCH_ONLY, smartWake = true), enabled = true, pending = false),
        ShownAlarm(Fixtures.alarm(3L, 9, 0, label = "", enabled = false, mode = WatchRingMode.PHONE_ONLY), enabled = false, pending = false),
    )

    private fun home(thai: Boolean = false) = HomeUiState(
        loaded = true,
        synced = true,
        alarms = alarms(thai),
        next = NextUp(Fixtures.tomorrowAt(6, 30), RingKind.ALARM, if (thai) "ไปทำงาน" else "Work", alarms(thai).first().alarm),
        use24h = true,
        language = if (thai) "th" else "en",
        now = now,
        smartWakeUsed = true,
    )

    private fun ring(missions: List<MissionType> = emptyList(), origin: RingOrigin = RingOrigin.SCHEDULE, label: String = "Work") = WatchRing(
        seq = 1L,
        key = RingKey.alarm(1L, Fixtures.tomorrowAt(6, 30)),
        origin = origin,
        label = label,
        missions = missions,
        startedAt = Fixtures.tomorrowAt(6, 30),
    )

    @Test
    fun homeMinimal() = compose.shoot("wear_home_minimal", ThemeId.MINIMAL) {
        HomeScreen(home(), allowed, HomeActions())
    }

    @Test
    fun homeNeon() = compose.shoot("wear_home_neon", ThemeId.NEON) {
        HomeScreen(home(), allowed, HomeActions())
    }

    @Test
    fun homeRetroLcd() = compose.shoot("wear_home_retro_lcd", ThemeId.RETRO_LCD) {
        HomeScreen(home(), allowed, HomeActions())
    }

    @Test
    @Config(qualifiers = ROUND_THAI)
    fun homeThai() = compose.shoot("wear_home_thai", ThemeId.MINIMAL, language = "th") {
        HomeScreen(home(thai = true), allowed, HomeActions())
    }

    @Test
    @Config(fontScale = 2.0f)
    fun homeLargeText() = compose.shoot("wear_home_large_text", ThemeId.MINIMAL) {
        HomeScreen(home(), allowed, HomeActions())
    }

    @Test
    @Config(fontScale = 2.0f)
    fun ringLargeText() = compose.shoot("wear_ring_large_text", ThemeId.MINIMAL) {
        RingScreen(ring(), DismissMode.Direct, use24h = true, now = { Fixtures.tomorrowAt(6, 30) }, onSnooze = {}, onDismiss = {})
    }

    @Test
    fun homeRinging() = compose.shoot("wear_home_ringing", ThemeId.MINIMAL) {
        HomeScreen(home().copy(ringing = ring()), allowed, HomeActions())
    }

    @Test
    fun homeRingingNeon() = compose.shoot("wear_home_ringing_neon", ThemeId.NEON) {
        HomeScreen(home().copy(ringing = ring(origin = RingOrigin.LOCAL_NAP, label = "").copy(key = RingKey.localNap(Fixtures.tomorrowAt(6, 30)))), allowed, HomeActions())
    }

    @Test
    @Config(qualifiers = ROUND_THAI)
    fun homeRingingThai() = compose.shoot("wear_home_ringing_thai", ThemeId.MINIMAL, language = "th") {
        HomeScreen(home(thai = true).copy(ringing = ring(label = "ไปทำงาน")), allowed, HomeActions())
    }

    @Test
    @Config(fontScale = 2.0f)
    fun homeRingingLargeText() = compose.shoot("wear_home_ringing_large_text", ThemeId.MINIMAL) {
        HomeScreen(home().copy(ringing = ring()), allowed, HomeActions())
    }

    @Test
    fun homeNotSynced() = compose.shoot("wear_home_not_synced", ThemeId.MINIMAL) {
        HomeScreen(HomeUiState(loaded = true, synced = false, now = now), allowed.copy(notifications = false), HomeActions())
    }

    @Test
    fun ringMinimal() = compose.shoot("wear_ring_minimal", ThemeId.MINIMAL) {
        RingScreen(ring(), DismissMode.Direct, use24h = true, now = { Fixtures.tomorrowAt(6, 30) }, onSnooze = {}, onDismiss = {})
    }

    @Test
    fun ringNeon() = compose.shoot("wear_ring_neon", ThemeId.NEON) {
        RingScreen(ring(), DismissMode.Direct, use24h = true, now = { Fixtures.tomorrowAt(6, 30) }, onSnooze = {}, onDismiss = {})
    }

    @Test
    @Config(qualifiers = ROUND_THAI)
    fun ringThai() = compose.shoot("wear_ring_thai", ThemeId.MINIMAL, language = "th") {
        RingScreen(ring(label = "ไปทำงาน"), DismissMode.Direct, use24h = true, now = { Fixtures.tomorrowAt(6, 30) }, onSnooze = {}, onDismiss = {})
    }

    @Test
    fun ringOnPhone() = compose.shoot("wear_ring_on_phone", ThemeId.MINIMAL) {
        RingScreen(ring(missions = listOf(MissionType.BARCODE)), DismissMode.OnPhone, use24h = false, now = { Fixtures.tomorrowAt(6, 30) }, onSnooze = {}, onDismiss = {})
    }

    @Test
    fun ringSmartWakeBrutal() = compose.shoot("wear_ring_smart_wake_brutal", ThemeId.BRUTAL) {
        RingScreen(ring(origin = RingOrigin.SMART_WAKE, label = ""), DismissMode.Direct, use24h = true, now = { Fixtures.tomorrowAt(6, 12) }, onSnooze = {}, onDismiss = {})
    }

    @Test
    fun ringTimer() = compose.shoot("wear_ring_timer", ThemeId.MINIMAL) {
        val timer = ring(origin = RingOrigin.LOCAL_TIMER, label = "").copy(key = RingKey.localTimer(1L, now), snoozeMinutes = 1)
        RingScreen(timer, DismissMode.Direct, use24h = true, now = { now }, onSnooze = {}, onDismiss = {})
    }

    @Test
    fun ringPhoneTimer() = compose.shoot("wear_ring_phone_timer", ThemeId.NEON) {
        // A phone timer the watch rings itself (WATCH_ONLY): +1 min and Stop, like its own timers.
        val timer = ring(origin = RingOrigin.PHONE, label = "Pasta").copy(key = RingKey(RingKind.TIMER, 7L, now), ringId = "t7", policy = RingPolicy.TIMER)
        RingScreen(timer, DismissMode.Direct, use24h = true, now = { now }, onSnooze = {}, onDismiss = {})
    }

    @Test
    fun mathMission() = compose.shoot("wear_mission_math", ThemeId.MINIMAL) {
        MathMissionContent(MathProblem(23, MathOp.PLUS, 48, 71, listOf(70, 71, 81, 17)), step = 2, count = 3, wrong = false, onAnswer = {})
    }

    @Test
    @Config(qualifiers = ROUND_THAI)
    fun mathMissionThai() = compose.shoot("wear_mission_math_thai", ThemeId.NEON, language = "th") {
        MathMissionContent(MathProblem(7, MathOp.TIMES, 13, 91, listOf(91, 81, 92, 19)), step = 1, count = 3, wrong = true, onAnswer = {})
    }

    @Test
    fun mathMissionHard() = compose.shoot("wear_mission_math_hard", ThemeId.BRUTAL) {
        MathMissionContent(MathProblem(23, MathOp.TIMES, 7, 206, listOf(206, 216, 205, 602), plus = 45), step = 1, count = 4, wrong = false, onAnswer = {})
    }

    @Test
    fun mathMissionExpertRetro() = compose.shoot("wear_mission_math_expert_retro", ThemeId.RETRO_LCD) {
        MathMissionContent(MathProblem(27, MathOp.TIMES, 18, 578, listOf(578, 588, 577, 875), plus = 92), step = 3, count = 5, wrong = false, onAnswer = {})
    }

    @Test
    @Config(fontScale = 2.0f)
    fun mathMissionHardLargeText() = compose.shoot("wear_mission_math_hard_large_text", ThemeId.MINIMAL) {
        MathMissionContent(MathProblem(23, MathOp.TIMES, 7, 206, listOf(206, 216, 205, 602), plus = 45), step = 1, count = 4, wrong = false, onAnswer = {})
    }

    @Test
    fun testVibration() = compose.shoot("wear_test_vibration", ThemeId.MINIMAL) {
        TestVibrationScreen(title = "Test alarm", onStop = {})
    }

    @Test
    fun testVibrationNeon() = compose.shoot("wear_test_vibration_neon", ThemeId.NEON) {
        TestVibrationScreen(title = "", onStop = {})
    }

    @Test
    @Config(qualifiers = ROUND_THAI)
    fun testVibrationThai() = compose.shoot("wear_test_vibration_thai", ThemeId.MINIMAL, language = "th") {
        TestVibrationScreen(title = "ทดสอบการปลุก", onStop = {})
    }

    @Test
    @Config(fontScale = 2.0f)
    fun testVibrationLargeText() = compose.shoot("wear_test_vibration_large_text", ThemeId.MINIMAL) {
        TestVibrationScreen(title = "Test alarm", onStop = {})
    }

    @Test
    fun shakeMission() = compose.shoot("wear_mission_shake", ThemeId.NEON, timeText = false) {
        ShakeMissionContent(count = 12, target = 30)
    }

    @Test
    fun nap() = compose.shoot("wear_nap", ThemeId.MINIMAL) {
        NapScreen(NapUiState(), onNap = {}, onCancelLocalNap = {}, onResultSeen = {})
    }

    @Test
    @Config(qualifiers = ROUND_THAI)
    fun napThai() = compose.shoot("wear_nap_thai", ThemeId.MINIMAL, language = "th") {
        NapScreen(NapUiState(), onNap = {}, onCancelLocalNap = {}, onResultSeen = {})
    }

    @Test
    fun napOnWatch() = compose.shoot("wear_nap_on_watch", ThemeId.NEON) {
        // The watch's own nap (the phone was away): it can be cancelled here.
        NapScreen(NapUiState(localNap = LocalNap(20, now, now + 20 * MINUTE)), onNap = {}, onCancelLocalNap = {}, onResultSeen = {})
    }

    @Test
    fun napOnPhone() = compose.shoot("wear_nap_on_phone", ThemeId.NEON) {
        // The phone's nap, backed up on the watch: shown, but it is the phone's to cancel.
        NapScreen(NapUiState(localNap = LocalNap(20, now, now + 20 * MINUTE, phoneNap = true)), onNap = {}, onCancelLocalNap = {}, onResultSeen = {})
    }

    @Test
    fun timersNeon() = compose.shoot("wear_timers_neon", ThemeId.NEON) {
        val running = TimerLogic.create(1L, 10 * MINUTE, now - 4 * MINUTE - 15_000L)
        val paused = TimerLogic.pause(TimerLogic.create(2L, 3 * MINUTE, now - MINUTE), now)
        TimersScreen(TimersUiState(timers = listOf(running, paused), recent = listOf(25 * MINUTE), now = now), TimerActions())
    }

    // --- the phone's timers ("On phone") ----------------------------------------------------------

    /** Phone timers: Pasta is up (it rings on the phone), Eggs is running; ringing first. */
    private fun phoneTimers(thai: Boolean = false) = listOf(
        WearTimer(id = 4, label = if (thai) "ต้มเส้น" else "Pasta", durationMillis = 10 * MINUTE, state = WearTimerState.RINGING, endAt = now - 8_000L, remainingMillis = 0, createdAt = 2),
        WearTimer(id = 3, label = "", durationMillis = 7 * MINUTE, state = WearTimerState.RUNNING, endAt = now + 4 * MINUTE + 32_000L, remainingMillis = 7 * MINUTE, createdAt = 1),
    )

    private fun onPhone(thai: Boolean = false, connected: Boolean = true) =
        TimersUiState(loaded = true, recent = listOf(25 * MINUTE), now = now, phoneTimers = phoneTimers(thai), phoneConnected = connected)

    @Test
    fun timersOnPhone() = compose.shoot("wear_timers_on_phone", ThemeId.MINIMAL) {
        TimersScreen(onPhone(), TimerActions())
    }

    @Test
    @Config(qualifiers = ROUND_THAI)
    fun timersOnPhoneThai() = compose.shoot("wear_timers_on_phone_thai", ThemeId.MINIMAL, language = "th") {
        TimersScreen(onPhone(thai = true), TimerActions())
    }

    @Test
    fun timersOnPhoneNotConnected() = compose.shoot("wear_timers_on_phone_offline", ThemeId.NEON) {
        TimersScreen(onPhone(connected = false), TimerActions())
    }

    @Test
    fun phoneTimerRinging() = compose.shoot("wear_phone_timer_ringing", ThemeId.MINIMAL) {
        val state = onPhone()
        PhoneTimerScreen(state.phoneTimers.first(), state, onAction = {}, onMessageShown = {})
    }

    @Test
    fun phoneTimerRunningRetro() = compose.shoot("wear_phone_timer_running_retro", ThemeId.RETRO_LCD) {
        val state = onPhone()
        PhoneTimerScreen(state.phoneTimers.last(), state, onAction = {}, onMessageShown = {})
    }

    @Test
    fun timerPicker() = compose.shoot("wear_timer_picker", ThemeId.MINIMAL) {
        TimerPickerScreen(onPicked = {})
    }

    @Test
    fun stopwatch() = compose.shoot("wear_stopwatch", ThemeId.MINIMAL) {
        val paused = StopwatchState(running = false, accumulatedMillis = 125_430L, laps = listOf(41_200L, 83_950L))
        StopwatchScreen(paused, now = { StopwatchNow(0L, now, 1) }, onStartPause = {}, onLapReset = {})
    }

    @Test
    fun info() = compose.shoot("wear_info", ThemeId.MINIMAL) {
        InfoScreen(
            InfoUiState(
                phone = PhoneContact(reachable = true, phoneName = "Galaxy S24 Ultra"),
                lastSyncAt = now - 12 * MINUTE,
                watchAlarms = 2,
                lastSmartWake = SmartWakeResult(1L, Fixtures.tomorrowAt(6, 30), Fixtures.tomorrowAt(6, 12), SmartWakeReason.MOVEMENT),
                now = now,
            ),
            allowed,
            version = "1.0.0",
            actions = InfoActions(),
        )
    }

    @Test
    @Config(qualifiers = ROUND_THAI)
    fun infoThai() = compose.shoot("wear_info_thai", ThemeId.MINIMAL, language = "th") {
        InfoScreen(
            InfoUiState(phone = PhoneContact(reachable = false), lastSyncAt = null, watchAlarms = 0, now = now, language = "th"),
            allowed.copy(heartRate = false, motion = false),
            version = "1.0.0",
            actions = InfoActions(),
        )
    }
}
