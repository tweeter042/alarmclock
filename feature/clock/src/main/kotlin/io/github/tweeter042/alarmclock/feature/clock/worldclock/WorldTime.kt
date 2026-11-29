package io.github.tweeter042.alarmclock.feature.clock.worldclock

import androidx.compose.runtime.Immutable
import io.github.tweeter042.alarmclock.core.model.entity.WorldClock
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Time-zone arithmetic of the world clock (pure, unit tested). */
object WorldTime {

    /** [id] as a zone, or null when this device's time-zone data does not know it. */
    fun zoneOrNull(id: String): ZoneId? = try {
        ZoneId.of(id)
    } catch (_: DateTimeException) {
        null
    }

    /** [id] as a zone; unknown ids fall back to UTC so a stale backup never crashes the list. */
    fun zone(id: String): ZoneId = zoneOrNull(id) ?: ZoneOffset.UTC

    /** UTC offset of [zone] at [instant], in minutes (daylight saving included). */
    fun offsetMinutes(zone: ZoneId, instant: Instant): Int = zone.rules.getOffset(instant).totalSeconds / 60

    /** How far [city] is ahead of [local] at [instant], in minutes (negative = behind). */
    fun differenceMinutes(city: ZoneId, local: ZoneId, instant: Instant): Int =
        offsetMinutes(city, instant) - offsetMinutes(local, instant)

    /** City date minus local date at [instant], in days: 1 = tomorrow there, -1 = yesterday. */
    fun dayDifference(city: ZoneId, local: ZoneId, instant: Instant): Long =
        ChronoUnit.DAYS.between(instant.atZone(local).toLocalDate(), instant.atZone(city).toLocalDate())

    /** Daytime is 06:00–17:59 local time (the sun or moon icon of a row). */
    fun isDaytime(time: LocalTime): Boolean = time.hour in DAY_START_HOUR until NIGHT_START_HOUR

    /** "Asia/Ho_Chi_Minh" → "Ho Chi Minh", "America/Argentina/Buenos_Aires" → "Buenos Aires". */
    fun fallbackName(zoneId: String): String = zoneId.substringAfterLast('/').replace('_', ' ').ifBlank { zoneId }

    /** The part after "GMT": "+7", "−3:30", or "" for GMT itself (ASCII digits). */
    fun offsetSuffix(offsetMinutes: Int): String {
        if (offsetMinutes == 0) return ""
        val sign = if (offsetMinutes > 0) "+" else MINUS
        val h = abs(offsetMinutes) / 60
        val m = abs(offsetMinutes) % 60
        return if (m == 0) "$sign$h" else "$sign$h:${m.toString().padStart(2, '0')}"
    }

    /** Typographic minus sign (U+2212), so "−3 h" does not read as a hyphen. */
    const val MINUS = "−"

    private const val DAY_START_HOUR = 6
    private const val NIGHT_START_HOUR = 18
}

/**
 * What a saved [WorldClock] shows: the built-in [city] it was added from (localized name and
 * country), or a custom [label], or, without either, the name derived from the zone id.
 */
@Immutable
data class ResolvedCity(val clock: WorldClock, val city: City?) {
    val zoneId: String get() = clock.zoneId

    fun name(thai: Boolean): String = when {
        city != null -> city.name(thai)
        clock.label.isNotBlank() -> clock.label.trim()
        else -> WorldTime.fallbackName(clock.zoneId)
    }

    fun country(thai: Boolean): String? = city?.country?.name(thai)

    companion object {
        fun of(clock: WorldClock): ResolvedCity = ResolvedCity(clock, CityCatalog.find(clock.zoneId, clock.label))
    }
}

/** Something the add-city search can add: a built-in [city], or a bare zone ([city] = null). */
@Immutable
data class CityChoice(val zoneId: String, val city: City?) {
    fun name(thai: Boolean): String = city?.name(thai) ?: WorldTime.fallbackName(zoneId)

    /** The [WorldClock] to save: cities keep their English name as the label (zones derive theirs). */
    fun toWorldClock(): WorldClock = WorldClock(zoneId = zoneId, label = city?.nameEn.orEmpty())

    /** True if [clock] already shows this choice. */
    fun isShownBy(clock: ResolvedCity): Boolean =
        if (city != null) clock.city?.id == city.id else clock.city == null && clock.zoneId == zoneId && clock.clock.label.isBlank()

    companion object {
        fun of(city: City) = CityChoice(city.zoneId, city)
    }
}
