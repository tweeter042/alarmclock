package io.github.tweeter042.alarmclock.wear.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A clock time split for display: "06:30" or "6:30" + "AM". */
data class ClockTime(val time: String, val marker: String?) {
    /** One line: "06:30", "6:30 AM". */
    val full: String get() = if (marker == null) time else "$time $marker"
}

/** The 12-hour markers in the app language ("AM"/"PM", "ก่อนเที่ยง"/"หลังเที่ยง"; from resources). */
data class AmPm(val am: String, val pm: String)

/** Time until something, rounded up to the minute. */
data class TimeUntil(val days: Int, val hours: Int, val minutes: Int) {
    val underAMinute: Boolean get() = days == 0 && hours == 0 && minutes == 0
}

enum class DayRelation { TODAY, TOMORROW, LATER }

/**
 * Text formatting shared by the screens, the tile, the complication and the notifications (pure,
 * unit tested). 12/24 h follows the phone app's setting; digits are always Western Arabic (the
 * phone sends no numeral preference and the watch face uses them too).
 */
object WatchFormats {

    fun locale(language: String): Locale = if (language == "th") Locale.forLanguageTag("th-TH") else Locale.ENGLISH

    fun clock(at: Long, zone: ZoneId, use24h: Boolean, markers: AmPm): ClockTime {
        val time = Instant.ofEpochMilli(at).atZone(zone).toLocalTime()
        return clock(time.hour, time.minute, use24h, markers)
    }

    /** "06:30" (24 h) or "6:30" + marker (12 h; noon and midnight are 12). */
    fun clock(hour: Int, minute: Int, use24h: Boolean, markers: AmPm): ClockTime {
        if (use24h) return ClockTime("%02d:%02d".format(Locale.ROOT, hour, minute), null)
        val h12 = (hour % 12).let { if (it == 0) 12 else it }
        return ClockTime("%d:%02d".format(Locale.ROOT, h12, minute), if (hour < 12) markers.am else markers.pm)
    }

    fun until(from: Long, to: Long): TimeUntil {
        val millis = (to - from).coerceAtLeast(0L)
        val totalMinutes = ((millis + 59_999L) / 60_000L).toInt()
        return TimeUntil(totalMinutes / (24 * 60), (totalMinutes / 60) % 24, totalMinutes % 60)
    }

    fun dayRelation(at: Long, now: Long, zone: ZoneId): DayRelation {
        val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (day) {
            today -> DayRelation.TODAY
            today.plusDays(1) -> DayRelation.TOMORROW
            else -> DayRelation.LATER
        }
    }

    /** Short weekday and day, "Mon 30" / "จ. 30". */
    fun shortDate(at: Long, zone: ZoneId, language: String): String {
        val date: LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        return DateTimeFormatter.ofPattern("EEE d", locale(language)).format(date)
    }

    /** Countdown / stopwatch: "1:05:09", "05:09"; [centis] adds ".42". */
    fun duration(millis: Long, centis: Boolean = false): String {
        val safe = millis.coerceAtLeast(0L)
        val totalSeconds = safe / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds / 60L) % 60L
        val seconds = totalSeconds % 60L
        val main = if (hours > 0) "%d:%02d:%02d".format(Locale.ROOT, hours, minutes, seconds) else "%02d:%02d".format(Locale.ROOT, minutes, seconds)
        return if (centis) main + ".%02d".format(Locale.ROOT, (safe % 1_000L) / 10L) else main
    }

    /** Remaining time of a countdown shown while it runs: rounds up so it never shows 00:00 early. */
    fun countdown(remainingMillis: Long): String = duration(((remainingMillis + 999L) / 1_000L) * 1_000L)
}
