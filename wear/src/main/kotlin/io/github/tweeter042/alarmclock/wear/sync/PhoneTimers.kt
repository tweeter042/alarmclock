package io.github.tweeter042.alarmclock.wear.sync

import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.shared.wear.WearTimer
import io.github.tweeter042.alarmclock.shared.wear.WearTimerState
import io.github.tweeter042.alarmclock.wear.data.WatchState

/**
 * The phone's own timers as the watch shows them under "On phone" (pure, unit tested). The phone
 * owns them: the watch only shows them, counting down from their wall-clock end, and sends the
 * phone requests (PhoneCommands.phoneTimer).
 */
object PhoneTimers {

    /**
     * The phone's active timers (running, paused or up), ringing ones first, then oldest first.
     * Idle ones — stopped, reset or never started — stay on the phone: a timer dismissed there
     * leaves the watch. Empty while the phone publishes none.
     */
    fun shown(state: WatchState): List<WearTimer> =
        state.phoneTimers?.timers.orEmpty()
            .filter { it.state != WearTimerState.IDLE }
            .sortedWith(compareBy({ if (it.state == WearTimerState.RINGING) 0 else 1 }, { it.createdAt }, { it.id }))

    /**
     * [timer] counts down and takes requests: the phone is in reach and the timer is not out of
     * touch (running long past its end without the phone saying it rang, [WearTimer.isStaleAt]).
     */
    fun live(state: WatchState, timer: WearTimer, now: Long): Boolean = state.phoneConnected && !timer.isStaleAt(now)

    /**
     * Phone timers that are up and shown as ringing on the watch: one notification each, with one
     * short vibration (Stop and +1 min go to the phone). Not while the phone is out of reach (its
     * timer may have stopped meanwhile), and not a timer the watch rings itself (a WATCH_ONLY
     * phone timer, rung from RING_STARTED): it never rings twice — nor once the watch's ring of it
     * is over (stopped or +1 min, here or on the phone) while the phone's item still says it is up
     * (it follows a moment later): that ring is handled, under the timer's id and end.
     */
    fun alerts(state: WatchState): List<WearTimer> {
        if (!state.phoneConnected) return emptyList()
        return state.phoneTimers?.timers.orEmpty().filter { timer ->
            timer.state == WearTimerState.RINGING &&
                state.rings.active.none { ring -> !ring.key.local && ring.key.kind == RingKind.TIMER && ring.key.sourceId == timer.id } &&
                state.rings.handled.none { handled ->
                    !handled.key.local && handled.key.kind == RingKind.TIMER && handled.key.sourceId == timer.id && handled.key.occurrenceAt == timer.endAt
                }
        }
    }
}
