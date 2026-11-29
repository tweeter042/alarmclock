package io.github.tweeter042.alarmclock.feature.sleep.sounds

import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.core.model.settings.SleepSoundSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SleepTimerMathTest {
    private val minute = 60_000L

    @Test
    fun `timer end, or none for until-stopped`() {
        assertEquals(1_000 + 30 * minute, SleepTimerMath.endAt(1_000, 30))
        assertNull(SleepTimerMath.endAt(1_000, 0))
        assertNull(SleepTimerMath.endAt(1_000, -5))
    }

    @Test
    fun `fade ends exactly at the timer end`() {
        val end = 100 * minute
        assertEquals(end - 60_000, SleepTimerMath.fadeStartAt(end, 60, now = 0))
        // Less time left than the fade: fade from now.
        assertEquals(end - 10_000, SleepTimerMath.fadeStartAt(end, 60, now = end - 10_000))
        assertEquals(end, SleepTimerMath.fadeStartAt(end, 0, now = 0))
    }

    @Test
    fun `extending adds to the end, or to now once it passed`() {
        assertEquals(50 * minute, SleepTimerMath.extended(35 * minute, now = 10 * minute))
        assertEquals(25 * minute, SleepTimerMath.extended(5 * minute, now = 10 * minute))
        assertEquals(25 * minute, SleepTimerMath.extended(null, now = 10 * minute))
    }

    @Test
    fun `stored values snap to the offered choices`() {
        assertEquals(0, SleepTimerMath.normalizeTimer(0))
        assertEquals(15, SleepTimerMath.normalizeTimer(10))
        assertEquals(30, SleepTimerMath.normalizeTimer(33))
        assertEquals(90, SleepTimerMath.normalizeTimer(240))
        assertEquals(60, SleepTimerMath.normalizeFade(75))
        assertEquals(0, SleepTimerMath.normalizeFade(-1))
        assertEquals(300, SleepTimerMath.normalizeFade(10_000))
    }

    @Test
    fun `remaining never goes negative`() {
        assertEquals(0, SleepTimerMath.remaining(10, 20))
        assertEquals(10, SleepTimerMath.remaining(20, 10))
    }

    @Test
    fun `play request from the remembered settings`() {
        val request = PlayRequest.from(SleepSoundSettings(lastSound = SleepSound.FAN, volumePercent = 35, timerMinutes = 45, fadeOutSeconds = 30))
        assertEquals(PlayRequest(SleepSound.FAN, 35, 45, 30), request)
    }
}
