package io.github.tweeter042.alarmclock.feature.missions.logic

import android.Manifest
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import io.github.tweeter042.alarmclock.feature.missions.missionPreviewRoute
import io.github.tweeter042.alarmclock.feature.missions.requiredPermissions
import io.github.tweeter042.alarmclock.feature.missions.ui.components.PasteGuard
import io.github.tweeter042.alarmclock.feature.missions.ui.preview.decodeMission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionRulesTest {

    @Test
    fun permissionsPerType() {
        assertEquals(listOf(Manifest.permission.CAMERA), requiredPermissions(MissionConfig(MissionType.BARCODE)))
        assertEquals(listOf(Manifest.permission.CAMERA), requiredPermissions(MissionConfig(MissionType.PHOTO)))
        assertEquals(listOf(Manifest.permission.ACTIVITY_RECOGNITION), requiredPermissions(MissionConfig(MissionType.STEPS)))
        listOf(MissionType.MATH, MissionType.SHAKE, MissionType.TYPING, MissionType.MEMORY, MissionType.HANDWRITING).forEach {
            assertEquals(emptyList<String>(), requiredPermissions(MissionConfig(it)))
        }
        assertTrue(MissionRules.permissionIsEssential(MissionType.PHOTO))
        assertFalse("steps fall back to the accelerometer", MissionRules.permissionIsEssential(MissionType.STEPS))
    }

    @Test
    fun countIsClampedToTheTypesRange() {
        assertEquals(1, MissionRules.count(MissionConfig(MissionType.MATH, count = 0)))
        assertEquals(10, MissionRules.count(MissionConfig(MissionType.MATH, count = 50)))
        assertEquals(1, MissionRules.count(MissionConfig(MissionType.BARCODE, count = 5)))
    }

    @Test
    fun stepsGrowByHalfForEveryRaisedLevel() {
        val walk = MissionConfig(MissionType.STEPS, difficulty = MissionDifficulty.EASY, count = 30)
        assertEquals(30, MissionRules.requiredSteps(walk, MissionDifficulty.EASY))
        assertEquals(45, MissionRules.requiredSteps(walk, MissionDifficulty.MEDIUM))
        assertEquals(60, MissionRules.requiredSteps(walk, MissionDifficulty.HARD))
        assertEquals(75, MissionRules.requiredSteps(walk, MissionDifficulty.EXPERT))
        // A lower effective difficulty never reduces the steps.
        assertEquals(30, MissionRules.requiredSteps(walk.copy(difficulty = MissionDifficulty.HARD), MissionDifficulty.EASY))
        assertEquals(17, MissionRules.requiredSteps(MissionConfig(MissionType.STEPS, MissionDifficulty.EASY, count = 11), MissionDifficulty.MEDIUM))
    }

    @Test
    fun safetyEscapeIsOfferedWhenStuckOrBlockedButNeverForMath() {
        val five = SafetyEscape.STUCK_AFTER_MILLIS
        assertEquals(5 * 60_000L, five)
        assertFalse(SafetyEscape.isOffered(MissionType.SHAKE, five - 1, capabilityMissing = false))
        assertTrue(SafetyEscape.isOffered(MissionType.SHAKE, five, capabilityMissing = false))
        assertTrue(SafetyEscape.isOffered(MissionType.BARCODE, 0, capabilityMissing = true))
        assertFalse(SafetyEscape.isOffered(MissionType.MATH, five * 2, capabilityMissing = true))
        assertEquals(60_000L, SafetyEscape.remainingUntilStuck(four()))
        assertEquals(0L, SafetyEscape.remainingUntilStuck(five + 10))
        val fallback = SafetyEscape.fallbackMission
        assertEquals(MissionType.MATH, fallback.type)
        assertEquals(MissionDifficulty.EXPERT, fallback.difficulty)
    }

    private fun four() = 4 * 60_000L

    @Test
    fun anyCodeWorksWithoutTargets() {
        val bathroom = RegisteredCode(id = 1, label = "Bathroom", value = "WAKE-UP-42")
        assertTrue(CodeMatcher.accepts("whatever", emptyList()))
        assertFalse(CodeMatcher.accepts("  ", emptyList()))
        assertTrue(CodeMatcher.accepts("WAKE-UP-42", listOf(bathroom)))
        assertTrue(CodeMatcher.accepts(" WAKE-UP-42\n", listOf(bathroom)))
        assertFalse("case matters for codes", CodeMatcher.accepts("wake-up-42", listOf(bathroom)))
        assertFalse(CodeMatcher.accepts("4006381333931", listOf(bathroom)))
        assertEquals(bathroom, CodeMatcher.find("WAKE-UP-42 ", listOf(bathroom)))
        assertNull(CodeMatcher.find("nope", listOf(bathroom)))
    }

    @Test
    fun previewRouteRoundTripsTheMission() {
        val mission = MissionConfig(MissionType.PHOTO, MissionDifficulty.HARD, targetIds = listOf(4, 7))
        val route = missionPreviewRoute(mission)
        assertEquals(mission, decodeMission(route.missionJson))
        assertEquals(mission, ModelJson.decodeFromString(MissionConfig.serializer(), route.missionJson))
        assertNull(decodeMission("{not json"))
        // Out-of-range values from old data are made valid.
        assertEquals(10, decodeMission("""{"type":"MATH","count":40}""")?.count)
    }

    @Test
    fun pasteGuardRefusesBigInserts() {
        assertFalse(PasteGuard.looksPasted("good ", "good morning"))
        assertTrue(PasteGuard.looksPasted("", "Good morning sunshine today"))
        assertFalse("deleting is fine", PasteGuard.looksPasted("Good morning sunshine today", ""))
    }
}
