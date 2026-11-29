package io.github.tweeter042.alarmclock.feature.integrations.location

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.entity.GeofenceTrigger
import io.github.tweeter042.alarmclock.core.model.entity.LocationAlarm
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class LocationAlarmRulesTest {
    private val zone = TestTime.ZONE
    private val station = LocationAlarm(
        id = 4,
        label = "Wake up!",
        placeName = "Siam",
        latitude = 13.7456,
        longitude = 100.5341,
        trigger = GeofenceTrigger.ENTER,
        oneShot = true,
        template = Alarm(id = 99, label = "template", repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS), skipHolidays = true),
    )

    private fun decide(alarm: LocationAlarm?, transition: GeofenceTrigger = GeofenceTrigger.ENTER, at: Long = TestTime.NOW_MILLIS, last: Long? = null) =
        LocationAlarmRules.decide(alarm, transition, at, zone, last)

    @Test
    fun `entering rings the template labelled with the alarm`() {
        val decision = decide(station) as GeofenceDecision.Ring
        assertEquals("Wake up!", decision.alarm.label)
        assertEquals(0L, decision.alarm.id)
        assertEquals(RepeatRule.Once(), decision.alarm.repeat)
        assertFalse(decision.alarm.skipHolidays)
        assertTrue(decision.disableAfter)
    }

    @Test
    fun `the place name labels an unnamed alarm`() {
        val decision = decide(station.copy(label = " ")) as GeofenceDecision.Ring
        assertEquals("Siam", decision.alarm.label)
        val bare = decide(station.copy(label = "", placeName = "")) as GeofenceDecision.Ring
        assertEquals("template", bare.alarm.label)
    }

    @Test
    fun `wrong transition, disabled and deleted alarms do not ring`() {
        assertEquals(GeofenceDecision.Ignore(IgnoreReason.OTHER_TRANSITION), decide(station, GeofenceTrigger.EXIT))
        assertEquals(GeofenceDecision.Ignore(IgnoreReason.DISABLED), decide(station.copy(enabled = false)))
        assertEquals(GeofenceDecision.Ignore(IgnoreReason.DELETED), decide(null))
        val leaving = station.copy(trigger = GeofenceTrigger.EXIT)
        assertTrue(decide(leaving, GeofenceTrigger.EXIT) is GeofenceDecision.Ring)
    }

    @Test
    fun `active window`() {
        val commute = station.copy(activeFrom = AlarmTime(6, 30), activeTo = AlarmTime(9, 0))
        assertTrue(decide(commute, at = TestTime.at(2026, 11, 29, 6, 30)) is GeofenceDecision.Ring)
        assertTrue(decide(commute, at = TestTime.at(2026, 11, 29, 9, 0)) is GeofenceDecision.Ring)
        assertEquals(GeofenceDecision.Ignore(IgnoreReason.OUTSIDE_WINDOW), decide(commute, at = TestTime.at(2026, 11, 29, 9, 1)))
        assertEquals(GeofenceDecision.Ignore(IgnoreReason.OUTSIDE_WINDOW), decide(commute, at = TestTime.at(2026, 11, 29, 6, 29)))
    }

    @Test
    fun `windows over midnight and open-ended windows`() {
        val night = AlarmTime(22, 0) to AlarmTime(6, 0)
        assertTrue(LocationAlarmRules.isInWindow(night.first, night.second, LocalTime.of(23, 30)))
        assertTrue(LocationAlarmRules.isInWindow(night.first, night.second, LocalTime.of(5, 59)))
        assertFalse(LocationAlarmRules.isInWindow(night.first, night.second, LocalTime.of(12, 0)))
        assertTrue(LocationAlarmRules.isInWindow(AlarmTime(18, 0), null, LocalTime.of(23, 0)))
        assertFalse(LocationAlarmRules.isInWindow(AlarmTime(18, 0), null, LocalTime.of(8, 0)))
        assertTrue(LocationAlarmRules.isInWindow(null, AlarmTime(9, 0), LocalTime.of(0, 5)))
        assertFalse(LocationAlarmRules.isInWindow(null, AlarmTime(9, 0), LocalTime.of(9, 1)))
        assertTrue("equal ends = all day", LocationAlarmRules.isInWindow(AlarmTime(7, 0), AlarmTime(7, 0), LocalTime.of(15, 0)))
        assertTrue(LocationAlarmRules.isInWindow(null, null, LocalTime.MIDNIGHT))
    }

    @Test
    fun `repeating alarms wait out GPS jitter, one-shot ones are switched off instead`() {
        val daily = station.copy(oneShot = false)
        val now = TestTime.NOW_MILLIS
        assertEquals(GeofenceDecision.Ignore(IgnoreReason.COOLDOWN), decide(daily, at = now, last = now - 60_000))
        assertTrue(decide(daily, at = now, last = now - LocationAlarmRules.COOLDOWN_MILLIS) is GeofenceDecision.Ring)
        assertTrue("clock moved back", decide(daily, at = now, last = now + 60_000) is GeofenceDecision.Ring)
        val ring = decide(daily) as GeofenceDecision.Ring
        assertFalse(ring.disableAfter)
        assertTrue("one-shot ignores the cooldown", decide(station, at = now, last = now - 1_000) is GeofenceDecision.Ring)
    }

    @Test
    fun `geofences for enabled alarms with clamped radii`() {
        val alarms = listOf(
            station.copy(id = 2, radiusMeters = 20),
            station.copy(id = 1, radiusMeters = 9_000, trigger = GeofenceTrigger.EXIT),
            station.copy(id = 3, enabled = false),
        )
        val specs = LocationAlarmRules.specs(alarms)
        assertEquals(listOf("location-alarm-1", "location-alarm-2"), specs.map { it.requestId })
        assertEquals(5_000f, specs[0].radiusMeters)
        assertEquals(GeofenceTrigger.EXIT, specs[0].trigger)
        assertEquals(100f, specs[1].radiusMeters)
        assertEquals(1L, LocationAlarmRules.idOf("location-alarm-1"))
        assertNull(LocationAlarmRules.idOf("something-else-1"))
        assertNull(LocationAlarmRules.idOf("location-alarm-x"))
    }
}
