package io.github.tweeter042.alarmclock.feature.clock.timer

import io.github.tweeter042.alarmclock.core.ui.picker.DurationDigits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerFormatAndKeypadTest {

    private fun typed(keys: String): DurationDigits = keys.fold(DurationDigits()) { digits, key -> digits.append(key) }

    @Test
    fun keypadDigitsFillFromTheRight() {
        assertEquals(1_000L, TimerComposerRules.durationOf(typed("1")))
        assertEquals(13_000L, TimerComposerRules.durationOf(typed("13")))
        // "130" = 1 min 30 s.
        assertEquals(90_000L, TimerComposerRules.durationOf(typed("130")))
        // "500" = 5 min.
        assertEquals(300_000L, TimerComposerRules.durationOf(typed("500")))
        // "13000" = 1 h 30 min.
        assertEquals(5_400_000L, TimerComposerRules.durationOf(typed("13000")))
    }

    @Test
    fun minutesAndSecondsAbove59CarryOver() {
        // "90" seconds = 1 min 30 s, "9900" = 99 min = 1 h 39 min.
        assertEquals(90_000L, TimerComposerRules.durationOf(typed("90")))
        assertEquals(99 * 60_000L, TimerComposerRules.durationOf(typed("9900")))
    }

    @Test
    fun nothingTypedOrZeroCannotStart() {
        assertFalse(TimerComposerRules.canStart(DurationDigits()))
        // Leading zeros are ignored, so "0" and "00" type nothing.
        assertFalse(TimerComposerRules.canStart(typed("0")))
        assertFalse(TimerComposerRules.canStart(DurationDigits().appendDoubleZero()))
        assertNull(TimerComposerRules.durationOf(DurationDigits()))
        assertTrue(TimerComposerRules.canStart(typed("5")))
    }

    @Test
    fun theLongestTimerIsSixNines() {
        val max = typed("99999999")
        assertEquals(6, max.typedCount)
        // 99 h 99 min 99 s would carry to 100:40:39: capped at 99:59:59.
        assertEquals(TimerTransitions.MAX_DURATION_MS, TimerComposerRules.durationOf(max))
        assertEquals(TimerTransitions.MAX_DURATION_MS, TimerComposerRules.durationOf(typed("995959")))
    }

    @Test
    fun presetLengthsRoundTripThroughTheKeypad() {
        assertEquals(180_000L, TimerComposerRules.durationOf(DurationDigits.fromMillis(180_000L)))
        assertEquals(3_723_000L, TimerComposerRules.durationOf(DurationDigits.fromMillis(3_723_000L)))
    }

    @Test
    fun countdownRoundsUpToTheSecond() {
        assertEquals("05:00", TimerFormat.countdown(300_000))
        assertEquals("04:59", TimerFormat.countdown(299_000))
        assertEquals("05:00", TimerFormat.countdown(299_001))
        assertEquals("00:01", TimerFormat.countdown(1))
        assertEquals("00:00", TimerFormat.countdown(0))
        assertEquals("00:00", TimerFormat.countdown(-50))
        assertEquals("1:00:00", TimerFormat.countdown(3_600_000))
        assertEquals("10:05:09", TimerFormat.countdown(36_309_000))
        assertEquals(300L, TimerFormat.shownSeconds(299_001))
    }

    @Test
    fun overtimeCountsDown() {
        assertEquals("-00:00", TimerFormat.overtime(999))
        assertEquals("-00:12", TimerFormat.overtime(12_999))
        assertEquals("-1:01:01", TimerFormat.overtime(3_661_000))
    }
}
