package io.github.tweeter042.alarmclock.feature.missions.logic

import android.Manifest
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDefaults
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType

/** Small, pure rules shared by the editor and the runner. */
object MissionRules {

    /** Runtime permissions [type] needs: CAMERA for BARCODE/PHOTO, ACTIVITY_RECOGNITION for STEPS. */
    fun permissionsFor(type: MissionType): List<String> = when (type) {
        MissionType.BARCODE, MissionType.PHOTO -> listOf(Manifest.permission.CAMERA)
        MissionType.STEPS -> listOf(Manifest.permission.ACTIVITY_RECOGNITION)
        else -> emptyList()
    }

    /**
     * True when the mission cannot work at all without its permission (camera missions). STEPS
     * still works without it, through the accelerometer.
     */
    fun permissionIsEssential(type: MissionType): Boolean = type == MissionType.BARCODE || type == MissionType.PHOTO

    /** [MissionConfig.count] clamped to the valid range of its type. */
    fun count(mission: MissionConfig): Int {
        val range = MissionDefaults.countRange(mission.type)
        return mission.count.coerceIn(range.first, range.last)
    }

    /** How many levels [effective] is above the mission's configured difficulty (snooze penalty). */
    fun levelsRaised(mission: MissionConfig, effective: MissionDifficulty): Int =
        (effective.ordinal - mission.difficulty.ordinal).coerceAtLeast(0)

    /**
     * Steps to walk. Difficulty does not change how a step is detected, so each level the
     * difficulty has been raised (e.g. "harder after each snooze") adds half of the steps again.
     */
    fun requiredSteps(mission: MissionConfig, effective: MissionDifficulty): Int {
        val base = count(mission)
        val raised = levelsRaised(mission, effective)
        return base + (base * raised + 1) / 2
    }
}

/**
 * The safety escape: an alarm can always be stopped. When the user has been stuck on a mission
 * for [STUCK_AFTER_MILLIS], or the mission cannot work on this device right now (no camera,
 * permission denied, sensor missing, phone not unlocked since a restart), the runner offers to
 * switch to [fallbackMission] — an EXPERT math mission, so it is not an easy way out.
 */
object SafetyEscape {
    const val STUCK_AFTER_MILLIS: Long = 5 * 60_000L

    /** The mission offered instead: three EXPERT math problems. */
    val fallbackMission: MissionConfig = MissionConfig(
        type = MissionType.MATH,
        difficulty = MissionDifficulty.EXPERT,
        count = MissionDefaults.defaultCount(MissionType.MATH),
    )

    /** Math needs nothing but the screen, so it never offers the escape (it would be the same). */
    fun isOffered(type: MissionType, elapsedMillis: Long, capabilityMissing: Boolean): Boolean =
        type != MissionType.MATH && (capabilityMissing || elapsedMillis >= STUCK_AFTER_MILLIS)

    /** Milliseconds until the "stuck" offer appears (0 once it is due). */
    fun remainingUntilStuck(elapsedMillis: Long): Long = (STUCK_AFTER_MILLIS - elapsedMillis).coerceAtLeast(0L)
}
