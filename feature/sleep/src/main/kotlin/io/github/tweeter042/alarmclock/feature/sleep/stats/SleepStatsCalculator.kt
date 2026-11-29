package io.github.tweeter042.alarmclock.feature.sleep.stats

import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.entity.AlarmEvent
import io.github.tweeter042.alarmclock.core.model.entity.SleepLog
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeSchedule.HOUR_MILLIS
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeSchedule.MINUTE_MILLIS
import io.github.tweeter042.alarmclock.feature.sleep.home.LastNight
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class StatsPeriod(val days: Int) { WEEK(7), MONTH(30) }

/** Where a night's duration comes from. */
enum class NightSource { HEALTH_CONNECT, ESTIMATED }

/** One day of the period (the night that ended on [date]). */
data class DayStat(
    val date: LocalDate,
    /** Minutes asleep, null when nothing is known. */
    val sleepMinutes: Int?,
    val source: NightSource?,
    /** Wake-up time as minute of day (0..1439), null when unknown. */
    val wakeMinute: Int?,
    /** Snoozes of the alarms that rang on [date]. */
    val snoozes: Int,
    /** Alarms that rang on [date] (0 = no alarm, so 0 snoozes means nothing). */
    val rings: Int,
    /** Average time spent in missions on [date], null without missions. */
    val missionMillis: Long?,
)

data class SleepStats(
    val period: StatsPeriod,
    val days: List<DayStat>,
    val goalMinutes: Int,
) {
    private val nights get() = days.mapNotNull { it.sleepMinutes }

    val hasSleepData: Boolean get() = nights.isNotEmpty()
    val hasAlarmData: Boolean get() = days.any { it.rings > 0 }
    val hasAnyData: Boolean get() = hasSleepData || hasAlarmData || days.any { it.wakeMinute != null }

    val averageSleepMinutes: Int? get() = nights.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
    val nightsWithData: Int get() = nights.size
    val nightsMeetingGoal: Int get() = nights.count { it >= goalMinutes }
    val hasEstimates: Boolean get() = days.any { it.source == NightSource.ESTIMATED }
    val hasHealthData: Boolean get() = days.any { it.source == NightSource.HEALTH_CONNECT }

    /** Circular mean wake-up time (minute of day), null without wake times. */
    val averageWakeMinute: Int? get() = WakeMath.circularMean(days.mapNotNull { it.wakeMinute })

    /** Circular standard deviation of the wake-up time in minutes (needs two days). */
    val wakeSpreadMinutes: Int? get() = WakeMath.circularSpread(days.mapNotNull { it.wakeMinute })

    val totalSnoozes: Int get() = days.sumOf { it.snoozes }

    /** Snoozes per day on days an alarm rang. */
    val averageSnoozes: Float? get() = days.filter { it.rings > 0 }.takeIf { it.isNotEmpty() }?.let { d -> d.sumOf { it.snoozes }.toFloat() / d.size }

    val averageMissionMillis: Long? get() = days.mapNotNull { it.missionMillis }.takeIf { it.isNotEmpty() }?.average()?.toLong()
}

/** How regular the wake-up time is. */
enum class WakeRegularity { REGULAR, FAIR, IRREGULAR }

/**
 * Aggregates the last 7 or 30 days (pure; JVM tested):
 *
 * - Sleep per night: Health Connect sessions grouped by the day they ended (asleep stages only).
 *   Without them, an estimate from a [SleepLog] bedtime to the dismissal of the first alarm that
 *   ended the night (at most 16 h later).
 * - Wake-up time: the end of the longest Health Connect session, else the first dismissed
 *   morning alarm of the day.
 * - Snoozes and mission time from the alarm event log (timers and test rings excluded).
 */
object SleepStatsCalculator {
    private const val MAX_ESTIMATE_MILLIS = 16 * HOUR_MILLIS
    private const val MIN_ESTIMATE_MILLIS = 1 * HOUR_MILLIS

    /** Ring kinds that count for snoozes and missions. */
    private val COUNTED_KINDS = setOf(RingKind.ALARM, RingKind.CALENDAR, RingKind.NAP, RingKind.LOCATION)

    /** Ring kinds that end a night. */
    private val WAKE_KINDS = setOf(RingKind.ALARM, RingKind.CALENDAR)

    private val DISMISSALS = setOf(RingOutcome.DISMISSED, RingOutcome.DISMISSED_ON_WATCH, RingOutcome.AUTO_DISMISSED)

    /** The days of the period, oldest first, ending [today]. */
    fun dates(period: StatsPeriod, today: LocalDate): List<LocalDate> = (period.days - 1 downTo 0).map { today.minusDays(it.toLong()) }

    /** What to read: from the evening before the first day up to the end of [today]. */
    fun queryRange(period: StatsPeriod, today: LocalDate, zone: ZoneId): LongRange {
        val first = dates(period, today).first()
        val from = first.atStartOfDay(zone).toInstant().toEpochMilli() - 18 * HOUR_MILLIS
        val to = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return from..to
    }

    fun compute(
        period: StatsPeriod,
        today: LocalDate,
        zone: ZoneId,
        goalMinutes: Int,
        sessions: List<SleepSessionInfo>,
        logs: List<SleepLog>,
        events: List<AlarmEvent>,
    ): SleepStats {
        val dates = dates(period, today)
        val dateSet = dates.toSet()
        fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

        val healthByDate = sessions.filter { it.end > it.start }.groupBy { dateOf(it.end) }.filterKeys { it in dateSet }
        val dismissals = events.filter { it.kind in WAKE_KINDS && it.outcome in DISMISSALS }
            .mapNotNull { e -> (e.endedAt ?: e.startedAt)?.let { at -> at to e } }
            .sortedBy { it.first }

        val estimates = mutableMapOf<LocalDate, Int>()
        for (log in logs.sortedBy { it.bedtimeAt ?: Long.MAX_VALUE }) {
            val bedtime = log.bedtimeAt ?: continue
            val wake = dismissals.firstOrNull { (at, _) -> at > bedtime && at - bedtime <= MAX_ESTIMATE_MILLIS }?.first ?: continue
            if (wake - bedtime < MIN_ESTIMATE_MILLIS) continue
            val date = dateOf(wake)
            if (date in dateSet) estimates[date] = ((wake - bedtime) / MINUTE_MILLIS).toInt()
        }

        val ringsByDate = events.filter { it.kind in COUNTED_KINDS }.groupBy { dateOf(it.occurrenceAt) }
        val firstDismissalByDate = dismissals.groupBy { dateOf(it.first) }.mapValues { (_, list) -> list.first().first }

        val days = dates.map { date ->
            val health = healthByDate[date]
            val sleep = health?.sumOf { LastNight.asleepMinutes(it) }?.takeIf { it > 0 }
            val estimate = if (sleep == null) estimates[date] else null
            val wakeAt = health?.maxByOrNull { it.end - it.start }?.end ?: firstDismissalByDate[date]
            val rings = ringsByDate[date].orEmpty()
            val missions = rings.filter { it.missionMillis > 0 }
            DayStat(
                date = date,
                sleepMinutes = sleep ?: estimate,
                source = when {
                    sleep != null -> NightSource.HEALTH_CONNECT
                    estimate != null -> NightSource.ESTIMATED
                    else -> null
                },
                wakeMinute = wakeAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime().let { t -> t.hour * 60 + t.minute } },
                snoozes = rings.sumOf { it.snoozeCount.coerceAtLeast(0) },
                rings = rings.size,
                missionMillis = missions.takeIf { it.isNotEmpty() }?.map { it.missionMillis }?.average()?.toLong(),
            )
        }
        return SleepStats(period, days, goalMinutes)
    }

    fun regularity(spreadMinutes: Int): WakeRegularity = when {
        spreadMinutes <= 20 -> WakeRegularity.REGULAR
        spreadMinutes <= 45 -> WakeRegularity.FAIR
        else -> WakeRegularity.IRREGULAR
    }
}

/** Time-of-day averages on the 24-hour circle (so 23:50 and 00:10 average to midnight). */
internal object WakeMath {
    private const val DAY = 1_440.0

    fun circularMean(minutes: List<Int>): Int? {
        if (minutes.isEmpty()) return null
        val (s, c) = sums(minutes)
        val angle = atan2(s, c)
        return Math.floorMod((angle / (2 * PI) * DAY).roundToInt(), DAY.toInt())
    }

    /** Root-mean-square distance (minutes) from the circular mean; null with fewer than two values. */
    fun circularSpread(minutes: List<Int>): Int? {
        if (minutes.size < 2) return null
        val mean = circularMean(minutes) ?: return null
        val squares = minutes.map { m ->
            val d = Math.floorMod(m - mean, DAY.toInt()).let { if (it > DAY / 2) it - DAY.toInt() else it }
            d.toDouble() * d
        }
        return sqrt(squares.sum() / minutes.size).roundToInt()
    }

    private fun sums(minutes: List<Int>): Pair<Double, Double> {
        var s = 0.0
        var c = 0.0
        for (m in minutes) {
            val a = m / DAY * 2 * PI
            s += sin(a)
            c += cos(a)
        }
        return s to c
    }
}
