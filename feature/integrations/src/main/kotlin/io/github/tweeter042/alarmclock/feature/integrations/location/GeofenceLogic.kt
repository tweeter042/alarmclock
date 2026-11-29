package io.github.tweeter042.alarmclock.feature.integrations.location

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.entity.GeofenceTrigger
import io.github.tweeter042.alarmclock.core.model.entity.LocationAlarm
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** What to do with a geofence transition for one location alarm. */
sealed interface GeofenceDecision {
    /** Ring now with [alarm] (the template with the label filled in). */
    data class Ring(val alarm: Alarm, val disableAfter: Boolean) : GeofenceDecision

    data class Ignore(val reason: IgnoreReason) : GeofenceDecision
}

enum class IgnoreReason { DELETED, DISABLED, OTHER_TRANSITION, OUTSIDE_WINDOW, COOLDOWN }

/** The circle registered with the geofencing API for one location alarm. */
data class GeofenceSpec(
    val requestId: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float,
    val trigger: GeofenceTrigger,
)

/**
 * Pure rules of location alarms (unit tested):
 * - only enabled alarms whose [LocationAlarm.trigger] matches the transition ring;
 * - the optional active window ([LocationAlarm.activeFrom]..[LocationAlarm.activeTo], minute
 *   resolution, both ends included) is honoured; a window whose start is after its end runs over
 *   midnight (22:00–06:00); only a start = from then until midnight; only an end = from midnight;
 *   equal ends = all day;
 * - a non-one-shot alarm that rang less than [COOLDOWN_MILLIS] ago is not rung again (GPS jitter
 *   at the edge of a circle can report enter/exit/enter within a minute);
 * - one-shot alarms are switched off once they ring.
 */
object LocationAlarmRules {
    const val MIN_RADIUS_METERS = 100
    const val MAX_RADIUS_METERS = 5_000
    const val COOLDOWN_MILLIS: Long = 10L * 60 * 1000

    fun decide(
        alarm: LocationAlarm?,
        transition: GeofenceTrigger,
        nowMillis: Long,
        zone: ZoneId,
        lastRungAt: Long?,
    ): GeofenceDecision {
        if (alarm == null) return GeofenceDecision.Ignore(IgnoreReason.DELETED)
        if (!alarm.enabled) return GeofenceDecision.Ignore(IgnoreReason.DISABLED)
        if (alarm.trigger != transition) return GeofenceDecision.Ignore(IgnoreReason.OTHER_TRANSITION)
        val time = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalTime()
        if (!isInWindow(alarm.activeFrom, alarm.activeTo, time)) return GeofenceDecision.Ignore(IgnoreReason.OUTSIDE_WINDOW)
        if (!alarm.oneShot && lastRungAt != null && nowMillis - lastRungAt in 0 until COOLDOWN_MILLIS) {
            return GeofenceDecision.Ignore(IgnoreReason.COOLDOWN)
        }
        return GeofenceDecision.Ring(ringAlarm(alarm), disableAfter = alarm.oneShot)
    }

    fun isInWindow(from: AlarmTime?, to: AlarmTime?, time: LocalTime): Boolean {
        val minute = time.hour * 60 + time.minute
        if (to == null) return from == null || minute >= from.minuteOfDay
        if (from == null) return minute <= to.minuteOfDay
        val start = from.minuteOfDay
        val end = to.minuteOfDay
        return when {
            start == end -> true
            start < end -> minute in start..end
            else -> minute >= start || minute <= end
        }
    }

    /** The configuration that rings: the template, labelled with the alarm's label or place. */
    fun ringAlarm(alarm: LocationAlarm): Alarm = alarm.template.copy(
        id = 0L,
        enabled = true,
        label = alarm.label.trim().ifEmpty { alarm.placeName.trim() }.ifEmpty { alarm.template.label },
        repeat = RepeatRule.Once(),
        skippedOccurrenceAt = null,
        groupId = null,
        skipHolidays = false,
    )

    fun spec(alarm: LocationAlarm): GeofenceSpec = GeofenceSpec(
        requestId = requestId(alarm.id),
        latitude = alarm.latitude.coerceIn(-90.0, 90.0),
        longitude = alarm.longitude.coerceIn(-180.0, 180.0),
        radiusMeters = clampRadius(alarm.radiusMeters).toFloat(),
        trigger = alarm.trigger,
    )

    /** Geofences for every enabled alarm (the API allows 100 per app). */
    fun specs(alarms: List<LocationAlarm>): List<GeofenceSpec> =
        alarms.filter { it.enabled }.sortedBy { it.id }.take(MAX_GEOFENCES).map(::spec)

    fun clampRadius(meters: Int): Int = meters.coerceIn(MIN_RADIUS_METERS, MAX_RADIUS_METERS)

    fun requestId(id: Long): String = "$REQUEST_PREFIX$id"

    fun idOf(requestId: String): Long? = requestId.removePrefix(REQUEST_PREFIX).takeIf { requestId.startsWith(REQUEST_PREFIX) }?.toLongOrNull()

    private const val REQUEST_PREFIX = "location-alarm-"
    const val MAX_GEOFENCES = 100
}
