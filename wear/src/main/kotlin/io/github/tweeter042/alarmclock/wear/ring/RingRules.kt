package io.github.tweeter042.alarmclock.wear.ring

import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.shared.wear.WATCH_SUPPORTED_MISSIONS
import io.github.tweeter042.alarmclock.shared.wear.WearMission

/** How a ring can be ended on the watch. */
sealed interface DismissMode {
    /** No missions: Dismiss ends it. */
    data object Direct : DismissMode

    /** Run these missions on the watch first (math, shake), with their difficulty and count. */
    data class WatchMissions(val missions: List<WearMission>) : DismissMode

    /** A mission the watch cannot run: "Finish the mission on your phone"; the phone stops the ring. */
    data object OnPhone : DismissMode
}

object RingRules {

    /**
     * The ring's missions as the watch runs them, in order: the synced settings (difficulty and
     * count; MissionDefaults only when the phone sent none) with the difficulty raised for every
     * snooze since they were set, when the alarm makes its missions harder each time.
     */
    fun missions(ring: WatchRing): List<WearMission> {
        val base = ring.missionSettings.ifEmpty { ring.missions.map { WearMission(it) } }
        val raise = ring.snoozeCount - ring.missionSnoozes
        if (raise <= 0 || ring.policy?.snooze?.mode != SnoozeMode.HARDER_EACH_TIME) return base
        return base.map { it.copy(difficulty = it.difficulty.raisedBy(raise)) }
    }

    /**
     * Missions the watch runs itself are math and shake ([WATCH_SUPPORTED_MISSIONS]). For any other
     * mission the phone must be used — unless the phone cannot be reached (battery empty, out of
     * range): then the watch asks for its own missions instead (math when none of the alarm's
     * missions run on the watch), so nobody is left with a ring that cannot be stopped.
     */
    fun dismissMode(ring: WatchRing, phoneReachable: Boolean): DismissMode {
        val missions = missions(ring)
        if (missions.isEmpty()) return DismissMode.Direct
        if (missions.all { it.type in WATCH_SUPPORTED_MISSIONS }) return DismissMode.WatchMissions(missions)
        if (phoneReachable && !ring.key.local) return DismissMode.OnPhone
        val own = missions.filter { it.type in WATCH_SUPPORTED_MISSIONS }
        return DismissMode.WatchMissions(own.ifEmpty { listOf(WearMission(MissionType.MATH)) })
    }

    /**
     * Snooze is offered: the ring allows it (snoozing on, no missions needed first) and the alarm's
     * snooze limit is not reached — counted over every snooze of the ring, like on the phone.
     */
    fun canSnooze(ring: WatchRing): Boolean = ring.snoozeAllowed && ring.policy?.canSnooze(ring.snoozeCount) != false

    /** Length of the next snooze (DECREASING makes each one shorter, like on the phone). */
    fun snoozeMinutes(ring: WatchRing): Int = (ring.policy?.snoozeMinutes(ring.snoozeCount) ?: ring.snoozeMinutes).coerceAtLeast(1)

    /**
     * A removed ring notification of ring [seq] is posted again only while that ring is the one
     * the watch shows and feels (the [RingBook.sounding] ring): swiped away by the user while it
     * rings. After the ring ended, snoozed or gave way to another, the ring service removed it
     * itself, which must never bring it back.
     */
    fun repostsRemovedNotification(book: RingBook, seq: Long): Boolean = book.sounding?.seq == seq
}
