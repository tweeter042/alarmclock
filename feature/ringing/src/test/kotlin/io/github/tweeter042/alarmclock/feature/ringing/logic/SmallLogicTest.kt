package io.github.tweeter042.alarmclock.feature.ringing.logic

import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GreetingTest {

    @Test
    fun `greetings by the hour, at every boundary`() {
        val expected = mapOf(
            0 to Greeting.NIGHT, 3 to Greeting.NIGHT,
            4 to Greeting.MORNING, 6 to Greeting.MORNING, 11 to Greeting.MORNING,
            12 to Greeting.AFTERNOON, 16 to Greeting.AFTERNOON,
            17 to Greeting.EVENING, 21 to Greeting.EVENING,
            22 to Greeting.NIGHT, 23 to Greeting.NIGHT,
        )
        expected.forEach { (hour, greeting) -> assertEquals("hour $hour", greeting, Greeting.forHour(hour)) }
    }

    @Test
    fun `hours outside 0 to 23 wrap around`() {
        assertEquals(Greeting.MORNING, Greeting.forHour(30))
        assertEquals(Greeting.NIGHT, Greeting.forHour(-1))
    }
}

class WeatherMathTest {

    @Test
    fun `celsius rounds, fahrenheit converts`() {
        assertEquals(28, WeatherMath.degrees(27.6, TemperatureUnit.CELSIUS))
        assertEquals(-3, WeatherMath.degrees(-2.6, TemperatureUnit.CELSIUS))
        assertEquals(32, WeatherMath.degrees(0.0, TemperatureUnit.FAHRENHEIT))
        assertEquals(82, WeatherMath.degrees(27.6, TemperatureUnit.FAHRENHEIT))
        assertEquals(212, WeatherMath.degrees(100.0, TemperatureUnit.FAHRENHEIT))
    }
}

class SunriseMathTest {

    private val minute = 60_000L

    @Test
    fun `the light starts the configured minutes before the alarm`() {
        assertEquals(1_000_000L - 15 * minute, SunriseMath.startAt(1_000_000L, 15))
        assertEquals(1_000_000L - minute, SunriseMath.startAt(1_000_000L, 0))
        assertEquals(1_000_000L - 120 * minute, SunriseMath.startAt(1_000_000L, 600))
    }

    @Test
    fun `progress runs from 0 to 1 and is clamped`() {
        assertEquals(0f, SunriseMath.progress(now = 0, startAt = 100, endAt = 200), 0f)
        assertEquals(0f, SunriseMath.progress(now = 100, startAt = 100, endAt = 200), 0f)
        assertEquals(0.5f, SunriseMath.progress(now = 150, startAt = 100, endAt = 200), 1e-6f)
        assertEquals(1f, SunriseMath.progress(now = 200, startAt = 100, endAt = 200), 0f)
        assertEquals(1f, SunriseMath.progress(now = 900, startAt = 100, endAt = 200), 0f)
        assertEquals(1f, SunriseMath.progress(now = 0, startAt = 200, endAt = 200), 0f)
    }

    @Test
    fun `brightness rises from 1 percent to the maximum, slowly at first`() {
        assertEquals(0.01f, SunriseMath.brightness(0f, 100), 1e-6f)
        assertEquals(1f, SunriseMath.brightness(1f, 100), 1e-6f)
        assertEquals(0.6f, SunriseMath.brightness(1f, 60), 1e-6f)
        val half = SunriseMath.brightness(0.5f, 100)
        assertTrue("quadratic: a quarter of the way at half time", half in 0.25f..0.27f)
        var previous = 0f
        for (step in 0..100) {
            val value = SunriseMath.brightness(step / 100f, 80)
            assertTrue(value >= previous)
            previous = value
        }
        // Out-of-range input stays within 1 %..100 %.
        assertEquals(0.01f, SunriseMath.brightness(-1f, 100), 1e-6f)
        assertEquals(1f, SunriseMath.brightness(2f, 500), 1e-6f)
        assertEquals(0.01f, SunriseMath.brightness(1f, 0), 1e-6f)
    }

    @Test
    fun `the sky passes night blue, deep red, orange, warm yellow and daylight`() {
        val night = SunriseMath.sky(0f)
        val red = SunriseMath.sky(0.25f)
        val orange = SunriseMath.sky(0.5f)
        val yellow = SunriseMath.sky(0.75f)
        val day = SunriseMath.sky(1f)
        assertTrue("night is blue", blue(night.horizon) > red(night.horizon))
        assertTrue("then deep red at the horizon", red(red.horizon) > blue(red.horizon) && red(red.horizon) > green(red.horizon))
        assertTrue("orange", red(orange.horizon) > green(orange.horizon) && green(orange.horizon) > blue(orange.horizon))
        assertTrue("warm yellow", red(yellow.horizon) > blue(yellow.horizon) && green(yellow.horizon) > 0xB0)
        assertTrue("daylight is almost white", SunriseMath.luminance(day.horizon) > 0.85)
        // The sky gets brighter all the way.
        var previous = -1.0
        for (step in 0..20) {
            val l = SunriseMath.luminance(SunriseMath.skyAt(SunriseMath.sky(step / 20f), 0.4f))
            assertTrue("step $step", l >= previous)
            previous = l
        }
    }

    @Test
    fun `warm or cool daylight at the end`() {
        val cool = SunriseMath.sky(1f, warmToCool = true)
        val warm = SunriseMath.sky(1f, warmToCool = false)
        assertTrue(blue(cool.zenith) > red(cool.zenith))
        assertTrue(red(warm.zenith) > blue(warm.zenith))
        assertEquals(SunriseMath.sky(0.3f, true), SunriseMath.sky(0.3f, false))
    }

    @Test
    fun `text is light on the night sky and dark in daylight`() {
        assertFalse(SunriseMath.prefersDarkContent(SunriseMath.skyAt(SunriseMath.sky(0f), 0.4f)))
        assertFalse(SunriseMath.prefersDarkContent(SunriseMath.skyAt(SunriseMath.sky(0.3f), 0.4f)))
        assertTrue(SunriseMath.prefersDarkContent(SunriseMath.skyAt(SunriseMath.sky(1f), 0.4f)))
        assertTrue(SunriseMath.prefersDarkContent(0xFFFFFFFF.toInt()))
        assertFalse(SunriseMath.prefersDarkContent(0xFF000000.toInt()))
    }

    @Test
    fun `the sun rises from below the screen`() {
        assertTrue(SunriseMath.sunCenterY(0f) > 1f)
        // Up in the sky at the end, but below the clock and above the button.
        assertTrue(SunriseMath.sunCenterY(1f) in 0.7f..0.9f)
        var previous = Float.MAX_VALUE
        for (step in 0..10) {
            val y = SunriseMath.sunCenterY(step / 10f)
            assertTrue(y <= previous)
            previous = y
        }
    }

    @Test
    fun `colours mix in linear light`() {
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        assertEquals(black, SunriseMath.mixLinear(black, white, 0f))
        assertEquals(white, SunriseMath.mixLinear(black, white, 1f))
        // Linear-light midpoint of black and white is #BCBCBC (not the muddy #808080).
        assertEquals(0xFFBCBCBC.toInt(), SunriseMath.mixLinear(black, white, 0.5f))
        assertEquals(white, SunriseMath.mixLinear(black, white, 3f))
    }

    private fun red(argb: Int) = (argb shr 16) and 0xFF
    private fun green(argb: Int) = (argb shr 8) and 0xFF
    private fun blue(argb: Int) = argb and 0xFF
}
