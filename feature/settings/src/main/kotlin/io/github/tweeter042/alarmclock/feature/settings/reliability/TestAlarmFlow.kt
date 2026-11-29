package io.github.tweeter042.alarmclock.feature.settings.reliability

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode

/**
 * The self-test: "Test alarm" rings in [TestAlarmFlow.DELAY_SECONDS] seconds, then the app asks
 * "Did it ring?" and stores the answer (settings.reliability.lastTestOk / lastTestAt).
 */
sealed interface TestAlarmState {
    data object Idle : TestAlarmState

    /** Scheduled; the ring is expected at [ringsAt] (epoch millis). */
    data class Scheduled(val ringsAt: Long) : TestAlarmState

    /** The test ring is on screen. */
    data class Ringing(val ringId: String) : TestAlarmState

    /** Waiting for the user's answer. [observedRing] = the app saw the ring start. */
    data class AskResult(val observedRing: Boolean) : TestAlarmState
}

/** Pure transitions of [TestAlarmState]. */
object TestAlarmFlow {
    const val DELAY_SECONDS = 10

    /** If no ring was seen this long after the expected time, ask anyway (it probably did not ring). */
    const val GRACE_MILLIS = 60_000L

    fun start(nowMillis: Long): TestAlarmState = TestAlarmState.Scheduled(nowMillis + DELAY_SECONDS * 1_000L)

    /** The engine's active ring changed. */
    fun onActiveRing(state: TestAlarmState, ring: ActiveRing?): TestAlarmState = when (state) {
        is TestAlarmState.Scheduled -> if (ring != null && ring.kind == RingKind.TEST) TestAlarmState.Ringing(ring.ringId) else state
        is TestAlarmState.Ringing -> if (ring == null || ring.ringId != state.ringId) TestAlarmState.AskResult(observedRing = true) else state
        else -> state
    }

    /** Time passed (the screen resumed, or the grace timer fired). */
    fun onTick(state: TestAlarmState, nowMillis: Long): TestAlarmState = when (state) {
        is TestAlarmState.Scheduled -> if (nowMillis >= state.ringsAt + GRACE_MILLIS) TestAlarmState.AskResult(observedRing = false) else state
        else -> state
    }

    fun cancel(): TestAlarmState = TestAlarmState.Idle

    /**
     * The test ring: the alarm defaults' sound and vibration on the phone, without missions,
     * snooze or extras, stopping by itself after a minute.
     */
    fun testAlarm(defaults: Alarm, label: String): Alarm = Alarm(
        label = label,
        sound = defaults.sound,
        vibration = defaults.vibration,
        snooze = SnoozeConfig(enabled = false),
        dismiss = defaults.dismiss.copy(ringDurationMinutes = 1, autoAction = AutoAction.DISMISS, antiCheat = false),
        watch = WatchConfig(mode = WatchRingMode.PHONE_AND_WATCH, watchSound = defaults.watch.watchSound),
    )
}
