package io.github.tweeter042.alarmclock.feature.settings.appearance

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository
import io.github.tweeter042.alarmclock.core.model.repository.LocationAlarmRepository

/**
 * The stored alarms that can use a user palette outside the appearance settings: an alarm's own
 * ring look (`Alarm.appearance`, chosen in the alarm editor) and the templates of calendar and
 * location alarms (copied from an alarm). A palette's id carries its colours, so such an alarm
 * keeps ringing with the version its id names, even one that was changed or deleted, until it is
 * moved along with [replace]. (The alarm defaults live in the settings and are moved with them.)
 */
class PaletteUsers(
    private val alarms: AlarmRepository,
    private val calendarRules: CalendarRuleRepository,
    private val locationAlarms: LocationAlarmRepository,
) {
    /**
     * Points every alarm and template whose ring look uses [previousId] at [newId]; null = the
     * theme's default palette (the alarm keeps its own theme).
     */
    suspend fun replace(previousId: String, newId: String?) {
        alarms.getAlarms().filter { it.usesPalette(previousId) }.forEach { alarm ->
            // Atomic per alarm: an edit saved meanwhile is kept, only the palette moves.
            alarms.update(alarm.id) { it.followPalette(previousId, newId) }
        }
        calendarRules.getAll().filter { it.template.usesPalette(previousId) }.forEach { rule ->
            calendarRules.upsert(rule.copy(template = rule.template.followPalette(previousId, newId)))
        }
        locationAlarms.getAll().filter { it.template.usesPalette(previousId) }.forEach { alarm ->
            locationAlarms.upsert(alarm.copy(template = alarm.template.followPalette(previousId, newId)))
        }
    }
}

/** True if this alarm's own ring look uses the palette [paletteId]. */
internal fun Alarm.usesPalette(paletteId: String): Boolean = appearance.paletteId == paletteId

/**
 * This alarm with its ring look moved from [previousId] to [newId] (null: the theme's default
 * palette); unchanged if it does not use [previousId].
 */
internal fun Alarm.followPalette(previousId: String, newId: String?): Alarm =
    if (usesPalette(previousId)) copy(appearance = appearance.copy(paletteId = newId)) else this
