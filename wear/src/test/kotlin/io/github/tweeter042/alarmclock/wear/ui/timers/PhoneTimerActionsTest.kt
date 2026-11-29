package io.github.tweeter042.alarmclock.wear.ui.timers

import io.github.tweeter042.alarmclock.shared.wear.WearTimer
import io.github.tweeter042.alarmclock.shared.wear.WearTimerAction
import io.github.tweeter042.alarmclock.shared.wear.WearTimerState
import io.github.tweeter042.alarmclock.shared.wear.WearTimersPayload
import io.github.tweeter042.alarmclock.wear.Fixtures
import io.github.tweeter042.alarmclock.wear.Fixtures.MINUTE
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.sync.PhoneTimers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneTimerActionsTest {
    private val pasta = WearTimer(id = 7, label = "Pasta", durationMillis = 10 * MINUTE, state = WearTimerState.RUNNING, endAt = Fixtures.NOW + 6 * MINUTE, remainingMillis = 10 * MINUTE, createdAt = 1)

    @Test
    fun `the phone timer screen offers what the phone's timer screen does, minus Reset`() {
        assertEquals(listOf(WearTimerAction.STOP, WearTimerAction.ADD_MINUTE), phoneTimerActions(pasta.copy(state = WearTimerState.RINGING)))
        assertEquals(listOf(WearTimerAction.PAUSE, WearTimerAction.ADD_MINUTE, WearTimerAction.DELETE), phoneTimerActions(pasta))
        assertEquals(
            listOf(WearTimerAction.RESUME, WearTimerAction.ADD_MINUTE, WearTimerAction.DELETE),
            phoneTimerActions(pasta.copy(state = WearTimerState.PAUSED, endAt = null, remainingMillis = 4 * MINUTE)),
        )
    }

    @Test
    fun `no button makes a phone timer vanish from the watch, except Delete`() {
        // Reset on the phone leaves the timer idle, and idle phone timers are not listed on the
        // watch: from the watch, Reset would act like Delete (and the timer could not be started again).
        val reset = pasta.copy(state = WearTimerState.IDLE, endAt = null)
        assertTrue(PhoneTimers.shown(WatchState(phoneTimers = WearTimersPayload(listOf(reset), Fixtures.NOW))).isEmpty())
        WearTimerState.entries.forEach { state ->
            assertFalse("$state", WearTimerAction.RESET in phoneTimerActions(pasta.copy(state = state)))
        }
    }
}
