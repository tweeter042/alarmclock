package io.github.tweeter042.alarmclock.wear.ring

import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.shared.wear.WATCH_SUPPORTED_MISSIONS

/** How a ring can be ended on the watch. */
sealed interface DismissMode {
    /** No missions: Dismiss ends it. */
    data object Direct : DismissMode

    /** Run these missions on the watch first (math, shake). */
    data class WatchMissions(val missions: List<MissionType>) : DismissMode

    /** A mission the watch cannot run: "Finish the mission on your phone"; the phone stops the ring. */
    data object OnPhone : DismissMode
}

object RingRules {

    /**
     * Missions the watch runs itself are math and shake ([WATCH_SUPPORTED_MISSIONS]). For any other
     * mission the phone must be used — unless the phone cannot be reached (battery empty, out of
     * range): then the watch asks for its own missions instead (math when none of the alarm's
     * missions run on the watch), so nobody is left with a ring that cannot be stopped.
     */
    fun dismissMode(ring: WatchRing, phoneReachable: Boolean): DismissMode {
        val missions = ring.missions
        if (missions.isEmpty()) return DismissMode.Direct
        if (missions.all { it in WATCH_SUPPORTED_MISSIONS }) return DismissMode.WatchMissions(missions)
        if (phoneReachable && !ring.key.local) return DismissMode.OnPhone
        val own = missions.filter { it in WATCH_SUPPORTED_MISSIONS }.distinct()
        return DismissMode.WatchMissions(own.ifEmpty { listOf(MissionType.MATH) })
    }
}
