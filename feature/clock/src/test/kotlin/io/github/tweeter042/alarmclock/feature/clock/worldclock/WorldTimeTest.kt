package io.github.tweeter042.alarmclock.feature.clock.worldclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class WorldTimeTest {
    private val bangkok = ZoneId.of("Asia/Bangkok")
    private val tokyo = ZoneId.of("Asia/Tokyo")
    private val newYork = ZoneId.of("America/New_York")
    private val london = ZoneId.of("Europe/London")
    private val kolkata = ZoneId.of("Asia/Kolkata")
    private val kathmandu = ZoneId.of("Asia/Kathmandu")
    private val kiritimati = ZoneId.of("Pacific/Kiritimati")
    private val pagoPago = ZoneId.of("Pacific/Pago_Pago")

    /** 29 Nov 2026, 22:30 in Bangkok. */
    private val lateEvening = Instant.parse("2026-11-29T15:30:00Z")

    @Test
    fun differenceIsCityMinusLocal() {
        assertEquals(120, WorldTime.differenceMinutes(tokyo, bangkok, lateEvening))
        assertEquals(-12 * 60, WorldTime.differenceMinutes(newYork, bangkok, lateEvening))
        assertEquals(-90, WorldTime.differenceMinutes(kolkata, bangkok, lateEvening))
        assertEquals(15, WorldTime.differenceMinutes(kathmandu, kolkata, lateEvening))
        assertEquals(0, WorldTime.differenceMinutes(bangkok, bangkok, lateEvening))
    }

    @Test
    fun differenceFollowsDaylightSavingTime() {
        val winter = Instant.parse("2026-01-15T12:00:00Z")
        val summer = Instant.parse("2026-07-15T12:00:00Z")
        assertEquals(-7 * 60, WorldTime.differenceMinutes(london, bangkok, winter))
        assertEquals(-6 * 60, WorldTime.differenceMinutes(london, bangkok, summer))
        assertEquals(5 * 60, WorldTime.differenceMinutes(london, newYork, winter))
        // Between the US (8 Mar) and EU (29 Mar) changes the gap is one hour shorter.
        assertEquals(4 * 60, WorldTime.differenceMinutes(london, newYork, Instant.parse("2026-03-15T12:00:00Z")))
    }

    @Test
    fun dayDifferenceAcrossMidnight() {
        // 22:30 in Bangkok is 00:30 tomorrow in Tokyo and 10:30 today in New York.
        assertEquals(1, WorldTime.dayDifference(tokyo, bangkok, lateEvening))
        assertEquals(0, WorldTime.dayDifference(newYork, bangkok, lateEvening))
        // 06:00 in Bangkok is still yesterday evening in New York.
        val morning = Instant.parse("2026-11-29T23:00:00Z") // 06:00 on the 30th in Bangkok
        assertEquals(-1, WorldTime.dayDifference(newYork, bangkok, morning))
        assertEquals(0, WorldTime.dayDifference(tokyo, bangkok, morning))
    }

    @Test
    fun theDateLineCanBeTwoDaysApart() {
        // 00:30 on Tuesday in Kiritimati (UTC+14) is 23:30 on Sunday in Pago Pago (UTC−11).
        val instant = Instant.parse("2026-12-01T10:30:00Z")
        assertEquals(-2, WorldTime.dayDifference(pagoPago, kiritimati, instant))
        assertEquals(-25 * 60, WorldTime.differenceMinutes(pagoPago, kiritimati, instant))
    }

    @Test
    fun dayAndNight() {
        assertFalse(WorldTime.isDaytime(LocalTime.of(5, 59)))
        assertTrue(WorldTime.isDaytime(LocalTime.of(6, 0)))
        assertTrue(WorldTime.isDaytime(LocalTime.of(17, 59)))
        assertFalse(WorldTime.isDaytime(LocalTime.of(18, 0)))
        assertFalse(WorldTime.isDaytime(LocalTime.MIDNIGHT))
    }

    @Test
    fun offsetSuffix() {
        assertEquals("+7", WorldTime.offsetSuffix(420))
        assertEquals("+5:30", WorldTime.offsetSuffix(330))
        assertEquals("+5:45", WorldTime.offsetSuffix(345))
        assertEquals("−3:30", WorldTime.offsetSuffix(-210))
        assertEquals("", WorldTime.offsetSuffix(0))
    }

    @Test
    fun unknownZonesFallBackToUtc() {
        assertEquals(null, WorldTime.zoneOrNull("Mars/Olympus_Mons"))
        assertEquals(ZoneOffset.UTC, WorldTime.zone("Mars/Olympus_Mons"))
        assertEquals(tokyo, WorldTime.zone("Asia/Tokyo"))
    }
}
