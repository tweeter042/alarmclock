package io.github.tweeter042.alarmclock.wear.ui.format

import android.content.Context
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.data.NextUp
import io.github.tweeter042.alarmclock.wear.data.SmartWakeReason
import io.github.tweeter042.alarmclock.wear.ring.RingOrigin
import io.github.tweeter042.alarmclock.wear.ring.WatchRing
import java.time.ZoneId

/**
 * Localized texts built from [WatchFormats] and the wear_ string resources, for code outside
 * Compose (notifications, tile, complication) and inside it. [context] must already be in the app
 * language (see WatchLocale.localized).
 */
class WatchText(private val context: Context, private val zone: ZoneId = ZoneId.systemDefault()) {

    private val res get() = context.resources

    val amPm: AmPm get() = AmPm(res.getString(R.string.wear_am), res.getString(R.string.wear_pm))

    fun clock(at: Long, use24h: Boolean): ClockTime = WatchFormats.clock(at, zone, use24h, amPm)

    fun clock(hour: Int, minute: Int, use24h: Boolean): ClockTime = WatchFormats.clock(hour, minute, use24h, amPm)

    /** "in 7 h 12 min" / "อีก 7 ชม. 12 นาที". */
    fun until(from: Long, to: Long): String {
        val left = WatchFormats.until(from, to)
        return when {
            left.days > 0 -> res.getString(R.string.wear_in_days_hours, left.days, left.hours)
            left.hours > 0 && left.minutes > 0 -> res.getString(R.string.wear_in_hours_minutes, left.hours, left.minutes)
            left.hours > 0 -> res.getString(R.string.wear_in_hours, left.hours)
            left.underAMinute -> res.getString(R.string.wear_in_moment)
            else -> res.getString(R.string.wear_in_minutes, left.minutes)
        }
    }

    /** "Today", "Tomorrow" or "Mon 30". */
    fun day(at: Long, now: Long, language: String): String = when (WatchFormats.dayRelation(at, now, zone)) {
        DayRelation.TODAY -> res.getString(R.string.wear_today)
        DayRelation.TOMORROW -> res.getString(R.string.wear_tomorrow)
        DayRelation.LATER -> WatchFormats.shortDate(at, zone, language)
    }

    /** What a ring is called when it has no label. */
    fun ringTitle(ring: WatchRing): String = ring.label.ifBlank {
        if (ring.origin == RingOrigin.SMART_WAKE) res.getString(R.string.wear_ring_title_smart_wake) else kindTitle(ring.key.kind)
    }

    /** Title of the test vibration: the phone's label ("Test alarm"), else "Test vibration". */
    fun testTitle(label: String): String = label.ifBlank { res.getString(R.string.wear_ring_title_test) }

    fun kindTitle(kind: RingKind): String = res.getString(
        when (kind) {
            RingKind.NAP -> R.string.wear_ring_title_nap
            RingKind.TIMER -> R.string.wear_ring_title_timer
            RingKind.TEST -> R.string.wear_ring_title_test_alarm
            RingKind.ALARM, RingKind.CALENDAR, RingKind.LOCATION -> R.string.wear_ring_title_alarm
        },
    )

    /** Label of the next ring for one line ("Work", "Nap"). */
    fun nextLabel(next: NextUp): String = next.label.ifBlank { kindTitle(next.kind) }

    /** "5 min", "1 h 30 min", "45 s" (timer presets). */
    fun durationWords(millis: Long): String {
        val totalSeconds = (millis / 1_000L).toInt()
        val hours = totalSeconds / 3_600
        val minutes = (totalSeconds / 60) % 60
        val seconds = totalSeconds % 60
        val parts = buildList {
            if (hours > 0) add(res.getString(R.string.wear_duration_hours, hours))
            if (minutes > 0) add(res.getString(R.string.wear_duration_minutes, minutes))
            if (seconds > 0 || isEmpty()) add(res.getString(R.string.wear_duration_seconds, seconds))
        }
        return parts.joinToString(" ")
    }

    fun minutes(minutes: Int): String = res.getString(R.string.wear_duration_minutes, minutes)

    fun smartWakeReason(reason: SmartWakeReason): String = res.getString(
        when (reason) {
            SmartWakeReason.MOVEMENT -> R.string.wear_smart_wake_reason_movement
            SmartWakeReason.HEART_RATE -> R.string.wear_smart_wake_reason_heart_rate
        },
    )
}
