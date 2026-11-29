package io.github.tweeter042.alarmclock.shared.wear

import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDefaults
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozePolicy
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import kotlinx.serialization.KSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Codec round trips and compatibility between phone and watch builds of different ages. */
class WearCodecTest {

    private val t0 = 1_795_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun alarm(
        snoozeAllowed: Boolean = true,
        snoozeMinutes: Int = 9,
        upcoming: List<Long> = listOf(t0, t0 + day, t0 + 2 * day),
        missionConfigs: List<WearMission> = listOf(WearMission(MissionType.MATH, MissionDifficulty.HARD, 5), WearMission(MissionType.SHAKE, count = 40)),
    ) = WearAlarm(
        id = 3,
        enabled = true,
        hour = 6,
        minute = 30,
        label = "Work",
        repeatSummaryEn = "Weekdays",
        repeatSummaryTh = "วันธรรมดา",
        nextOccurrenceAt = upcoming.firstOrNull(),
        watchMode = WatchRingMode.WATCH_ONLY,
        watchSound = true,
        vibration = VibrationPattern.HEARTBEAT,
        snoozeAllowed = snoozeAllowed,
        snoozeMinutes = snoozeMinutes,
        ringDurationMinutes = 10,
        missions = missionConfigs.map { it.type },
        smartWake = true,
        smartWakeWindowMinutes = 30,
        upcomingOccurrences = upcoming,
        missionConfigs = missionConfigs,
        autoAction = AutoAction.DISMISS,
        snoozeEnabled = true,
        snoozeMaxCount = 5,
        snoozeMode = SnoozeMode.DECREASING,
        snoozeDecreaseStepMinutes = 2,
        snoozeMinDurationMinutes = 3,
    )

    private fun <T> roundTrip(value: T, serializer: KSerializer<T>): T = WearCodec.decode(serializer, WearCodec.encode(serializer, value))

    // --- round trips ------------------------------------------------------------------------------

    @Test fun everyPayloadSurvivesARoundTrip() {
        val alarms = WearAlarmsPayload(
            alarms = listOf(alarm()),
            next = NextAlarm(RingKind.ALARM, 3, t0, "Work"),
            use24h = true,
            language = "th",
            generatedAt = t0 - 1,
        )
        assertEquals(alarms, roundTrip(alarms, WearAlarmsPayload.serializer()))

        val ring = WearRingPayload(
            ringId = "r1", alarmId = 3, occurrenceAt = t0, kind = RingKind.ALARM, label = "Work", startedAt = t0,
            snoozeAllowed = true, snoozeMinutes = 5, missions = listOf(MissionType.MATH), vibration = VibrationPattern.SOS,
            watchSound = false, missionConfigs = listOf(WearMission(MissionType.MATH, MissionDifficulty.EXPERT, 4)), snoozeCount = 2,
        )
        assertEquals(ring, roundTrip(ring, WearRingPayload.serializer()))

        val test = WearTestVibration(label = "ทดสอบ", vibration = VibrationPattern.RAPID, durationMillis = 4_000, sentAt = t0)
        assertEquals(test, roundTrip(test, WearTestVibration.serializer()))

        assertEquals(WearRingSnoozed("r1", 3, t0, t0 + 5), roundTrip(WearRingSnoozed("r1", 3, t0, t0 + 5), WearRingSnoozed.serializer()))
        assertEquals(WearRingStopped("r1", 3, t0, RingOutcome.DISMISSED_ON_WATCH), roundTrip(WearRingStopped("r1", 3, t0, RingOutcome.DISMISSED_ON_WATCH), WearRingStopped.serializer()))
        assertEquals(WearRingAction(null, 3, t0, t0 + 1), roundTrip(WearRingAction(null, 3, t0, t0 + 1), WearRingAction.serializer()))
    }

    // --- payloads of older builds -------------------------------------------------------------------

    @Test fun anAlarmListFromAnOlderPhoneDecodesWithTheFormerBehaviour() {
        val legacy = """
            {"alarms":[{"id":3,"enabled":true,"hour":6,"minute":30,"label":"Work","repeatSummaryEn":"Weekdays",
            "repeatSummaryTh":"วันธรรมดา","nextOccurrenceAt":1795000000000,"watchMode":"WATCH_ONLY","watchSound":false,
            "vibration":"HEARTBEAT","snoozeAllowed":true,"snoozeMinutes":9,"ringDurationMinutes":10,
            "missions":["MATH","SHAKE"],"smartWake":true,"smartWakeWindowMinutes":30}],
            "next":{"kind":"ALARM","sourceId":3,"triggerAt":1795000000000,"label":"Work"},
            "use24h":true,"language":"th","generatedAt":1794990000000}
        """.trimIndent()
        val payload = WearCodec.decode(WearAlarmsPayload.serializer(), legacy.encodeToByteArray())
        val alarm = payload.alarms.single()
        assertEquals(1_795_000_000_000L, alarm.nextOccurrenceAt)
        assertTrue("only nextOccurrenceAt is known", alarm.upcomingOccurrences.isEmpty())
        assertTrue(alarm.missionConfigs.isEmpty())
        assertEquals(AutoAction.SNOOZE, alarm.autoAction)
        assertNull(alarm.snoozeEnabled)
        assertEquals(WearAlarm.LEGACY_SNOOZE_MAX_COUNT, alarm.snoozeMaxCount)

        // The former watch behaviour: snooze if allowed, for snoozeMinutes, at most 3 times.
        assertEquals(SnoozeConfig(enabled = true, durationMinutes = 9, maxCount = 3), alarm.snoozeConfig())
        assertEquals(listOf(9, 9, 9, null), (0..3).map { alarm.autoSnoozeMinutes(it) })
        assertNull(alarm.copy(snoozeAllowed = false).autoSnoozeMinutes(0))
        // The mission types with their default settings.
        assertEquals(
            listOf(WearMission(MissionType.MATH, MissionDifficulty.MEDIUM, 3), WearMission(MissionType.SHAKE, MissionDifficulty.MEDIUM, 30)),
            alarm.missionsFor(snoozeCount = 0),
        )
    }

    @Test fun aRingFromAnOlderPhoneUsesTheMissionTypes() {
        val legacy = """
            {"ringId":"r1","alarmId":3,"occurrenceAt":1795000000000,"kind":"ALARM","label":"","startedAt":1795000000000,
            "snoozeAllowed":false,"snoozeMinutes":5,"missions":["SHAKE"],"vibration":"BASIC","watchSound":true}
        """.trimIndent()
        val ring = WearCodec.decode(WearRingPayload.serializer(), legacy.encodeToByteArray())
        assertEquals(0, ring.snoozeCount)
        assertTrue(ring.missionConfigs.isEmpty())
        assertEquals(listOf(WearMission(MissionType.SHAKE, count = MissionDefaults.defaultCount(MissionType.SHAKE))), ring.effectiveMissions())
    }

    @Test fun aNapRequestSaysWhetherTheWatchRingsItToo() {
        assertEquals(WearNapRequest(20, ringOnWatch = true), roundTrip(WearNapRequest(20, ringOnWatch = true), WearNapRequest.serializer()))
        // An older watch: the phone's nap keeps the alarm defaults' watch mode.
        assertEquals(WearNapRequest(20, ringOnWatch = false), WearCodec.decode(WearNapRequest.serializer(), """{"minutes":20}""".encodeToByteArray()))
    }

    @Test fun newerPayloadsDecodeOnOlderReaders() {
        // A future build adds fields: they are ignored, everything known still decodes.
        val newer = """
            {"label":"Test","vibration":"WAVE","durationMillis":3000,"sentAt":5,"intensity":0.5,"pattern":[1,2,3]}
        """.trimIndent()
        assertEquals(WearTestVibration("Test", VibrationPattern.WAVE, 3_000, 5), WearCodec.decode(WearTestVibration.serializer(), newer.encodeToByteArray()))
        // An unknown enum value falls back to the default instead of failing the whole payload.
        val unknownPattern = """{"label":"Test","vibration":"FUTURE_PATTERN"}"""
        assertEquals(VibrationPattern.BASIC, WearCodec.decode(WearTestVibration.serializer(), unknownPattern.encodeToByteArray()).vibration)
        assertEquals(WearTestVibration(), WearCodec.decode(WearTestVibration.serializer(), "{}".encodeToByteArray()))
    }

    // --- mirroring the phone ------------------------------------------------------------------------

    /** What the phone sends for [config] (feature:connected WearPayloads follows the same mapping). */
    private fun phoneAlarm(config: SnoozeConfig, autoAction: AutoAction, missionsToSnooze: Boolean = false) = alarm().copy(
        snoozeAllowed = SnoozePolicy.canSnooze(config, 0) && !missionsToSnooze,
        snoozeMinutes = SnoozePolicy.nextDurationMinutes(config, 0),
        autoAction = autoAction,
        snoozeEnabled = config.enabled,
        snoozeMaxCount = config.maxCount,
        snoozeMode = config.mode,
        snoozeDecreaseStepMinutes = config.decreaseStepMinutes,
        snoozeMinDurationMinutes = config.minDurationMinutes,
    )

    /** core:alarm RingReducer.ringTimeout: snooze if the auto action snoozes and SnoozePolicy allows it. */
    private fun phoneAutoSnooze(config: SnoozeConfig, autoAction: AutoAction, count: Int): Int? =
        if (autoAction == AutoAction.SNOOZE && SnoozePolicy.canSnooze(config, count)) {
            SnoozePolicy.nextDurationMinutes(config, count)
        } else {
            null
        }

    @Test fun theAutomaticActionMirrorsThePhone() {
        val configs = listOf(
            SnoozeConfig(),
            SnoozeConfig(enabled = false),
            SnoozeConfig(maxCount = 0),
            SnoozeConfig(durationMinutes = 10, maxCount = 6, mode = SnoozeMode.DECREASING, decreaseStepMinutes = 3, minDurationMinutes = 2),
            SnoozeConfig(durationMinutes = 2, mode = SnoozeMode.DECREASING, decreaseStepMinutes = 1, minDurationMinutes = 5),
            SnoozeConfig(mode = SnoozeMode.MISSION_TO_SNOOZE),
            SnoozeConfig(durationMinutes = 15, mode = SnoozeMode.HARDER_EACH_TIME, maxCount = 1),
        )
        for (config in configs) {
            for (autoAction in AutoAction.entries) {
                val watch = phoneAlarm(config, autoAction, missionsToSnooze = config.mode == SnoozeMode.MISSION_TO_SNOOZE)
                val decoded = roundTrip(watch, WearAlarm.serializer())
                for (count in 0..7) {
                    assertEquals("$config $autoAction after $count snoozes", phoneAutoSnooze(config, autoAction, count), decoded.autoSnoozeMinutes(count))
                }
            }
        }
    }

    @Test fun missionToSnoozeAlarmsStillSnoozeAutomatically() {
        val config = SnoozeConfig(mode = SnoozeMode.MISSION_TO_SNOOZE)
        val watch = phoneAlarm(config, AutoAction.SNOOZE, missionsToSnooze = true)
        assertEquals("the user cannot snooze on the watch", false, watch.snoozeAllowed)
        assertEquals("but the automatic action can", 5, watch.autoSnoozeMinutes(0))
    }

    @Test fun missionsGetHarderWithEachSnoozeWhenTheAlarmSaysSo() {
        val harder = alarm().copy(snoozeMode = SnoozeMode.HARDER_EACH_TIME)
        assertEquals(listOf(MissionDifficulty.HARD, MissionDifficulty.MEDIUM), harder.missionsFor(0).map { it.difficulty })
        assertEquals(listOf(MissionDifficulty.EXPERT, MissionDifficulty.HARD), harder.missionsFor(1).map { it.difficulty })
        assertEquals("capped", listOf(MissionDifficulty.EXPERT, MissionDifficulty.EXPERT), harder.missionsFor(5).map { it.difficulty })
        assertEquals(listOf(5, 40), harder.missionsFor(5).map { it.count })
        val fixed = alarm().copy(snoozeMode = SnoozeMode.FIXED)
        assertEquals(fixed.missionConfigs, fixed.missionsFor(3))
    }

    @Test fun missionsKeepTheUsersSettingsWithinTheEditorsRange() {
        val math = MissionConfig(MissionType.MATH, MissionDifficulty.EXPERT, count = 7, stylusOnly = true)
        val wear = WearMission.of(math)
        assertEquals(WearMission(MissionType.MATH, MissionDifficulty.EXPERT, 7), wear)
        assertEquals(MissionConfig(MissionType.MATH, MissionDifficulty.EXPERT, 7), wear.toMissionConfig())
        assertEquals(MissionDefaults.countRange(MissionType.SHAKE).last, WearMission.of(MissionConfig(MissionType.SHAKE, count = 10_000)).count)
        assertEquals(MissionDefaults.countRange(MissionType.MATH).first, WearMission.of(MissionConfig(MissionType.MATH, count = 0)).count)
    }

    // --- upcoming occurrences -----------------------------------------------------------------------

    @Test fun upcomingOccurrencesAreTheNextSevenWithinTwoWeeks() {
        val now = t0
        val daily = (0L..20L).map { now + it * day + 1_000 }
        assertEquals(daily.take(WearAlarm.MAX_UPCOMING_OCCURRENCES), WearAlarm.upcomingForWatch(daily.shuffled() + daily.take(2), now))

        val weekly = listOf(now - 1, now, now + 7 * day, now + 14 * day, now + 14 * day + 1, now + 21 * day)
        assertEquals("future only, within 14 days", listOf(now + 7 * day, now + 14 * day), WearAlarm.upcomingForWatch(weekly, now))
        assertTrue(WearAlarm.upcomingForWatch(emptyList(), now).isEmpty())
    }

    // --- messages -----------------------------------------------------------------------------------

    @Test fun testVibrationIsItsOwnMessageAndBounded() {
        assertEquals("/alarmclock/msg/test-vibration", WearPaths.MSG_TEST_VIBRATION)
        val paths = listOf(
            WearPaths.MSG_RING_STARTED, WearPaths.MSG_RING_SNOOZED, WearPaths.MSG_RING_STOPPED, WearPaths.MSG_SMART_WAKE_START,
            WearPaths.MSG_TEST_VIBRATION, WearPaths.MSG_WATCH_SNOOZE, WearPaths.MSG_WATCH_DISMISS, WearPaths.MSG_WATCH_RINGING,
            WearPaths.MSG_SMART_WAKE_TRIGGER, WearPaths.MSG_REQUEST_SYNC, WearPaths.MSG_TOGGLE_ALARM, WearPaths.MSG_NAP,
            WearPaths.MSG_TIMER_COMMAND,
        )
        assertEquals("every message path is unique", paths.size, paths.toSet().size)
        assertEquals(WearTestVibration.MAX_DURATION_MILLIS, WearTestVibration(durationMillis = 3_600_000).safeDurationMillis)
        assertEquals(1_000L, WearTestVibration(durationMillis = -5).safeDurationMillis)
        assertEquals(WearTestVibration.DEFAULT_DURATION_MILLIS, WearTestVibration().safeDurationMillis)
    }
}
