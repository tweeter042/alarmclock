package io.github.tweeter042.alarmclock.feature.integrations.briefing

import android.content.res.Resources
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.ui.format.TimeFormatter
import io.github.tweeter042.alarmclock.feature.integrations.R
import io.github.tweeter042.alarmclock.feature.integrations.weather.Temperatures
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Everything one spoken briefing is made from (already filtered and fetched). */
data class BriefingInput(
    val alarm: Alarm,
    val atMillis: Long,
    val zone: ZoneId,
    val temperatureUnit: TemperatureUnit,
    /** Null: no (fresh) weather. */
    val weather: WeatherSnapshot?,
    /** Today's remaining events; null when the calendar could not be read (nothing is said then). */
    val events: List<CalendarEvent>?,
    val quote: Quote?,
)

/**
 * Builds the spoken morning briefing from the `integ_briefing_*` strings of one language
 * ([resources] already localized to it) — natural sentences, not a list of facts:
 * greeting, time, date (with the Buddhist year when chosen), the alarm's label, weather
 * (temperature in the user's unit, condition, high / low, chance of rain), today's events
 * (count and the first three with their times) and the quote of the day.
 *
 * [time] formats with Arabic digits (speech engines read them correctly in Thai too); languages
 * whose voices read clock times badly say them in words (`integ_speech_time_in_words`).
 */
class BriefingText(private val resources: Resources, private val time: TimeFormatter) {

    fun build(input: BriefingInput): String {
        val config = input.alarm.briefing
        val at = Instant.ofEpochMilli(input.atMillis).atZone(input.zone)
        val parts = mutableListOf(greeting(at.hour))
        if (config.includeTime) parts += resources.getString(R.string.integ_briefing_time, spokenTime(at.hour, at.minute))
        if (config.includeDate) parts += resources.getString(R.string.integ_briefing_date, time.dateLong(at.toLocalDate(), withYear = true))
        val label = input.alarm.label.trim()
        if (config.includeLabel && label.isNotEmpty()) parts += resources.getString(R.string.integ_briefing_label, label)
        if (config.includeWeather) input.weather?.let { parts += weather(it, input.temperatureUnit) }
        if (config.includeCalendar) input.events?.let { parts += calendar(it, input.zone) }
        if (config.includeQuote) input.quote?.text?.trim()?.takeIf { it.isNotEmpty() }?.let {
            parts += resources.getString(R.string.integ_briefing_quote, it)
        }
        parts += resources.getString(R.string.integ_briefing_closing)
        return parts.joinToString(" ")
    }

    fun greeting(hour: Int): String = resources.getString(
        when (hour) {
            in 4..11 -> R.string.integ_briefing_greeting_morning
            in 12..17 -> R.string.integ_briefing_greeting_afternoon
            in 18..21 -> R.string.integ_briefing_greeting_evening
            else -> R.string.integ_briefing_greeting_night
        },
    )

    fun spokenTime(hour: Int, minute: Int): String = when {
        !resources.getBoolean(R.bool.integ_speech_time_in_words) -> time.time(hour, minute)
        minute == 0 -> resources.getString(R.string.integ_speech_time_on_the_hour, hour)
        else -> resources.getString(R.string.integ_speech_time_words, hour, minute)
    }

    private fun weather(snapshot: WeatherSnapshot, unit: TemperatureUnit): List<String> {
        val sentences = mutableListOf<String>()
        val now = Temperatures.rounded(snapshot.temperatureC, unit).toString()
        val condition = conditionPhrase(snapshot.condition)
        val place = snapshot.placeName?.trim()?.takeIf { it.isNotEmpty() }
        sentences += when {
            place != null && condition != null -> resources.getString(R.string.integ_briefing_weather_place, place, now, condition)
            place != null -> resources.getString(R.string.integ_briefing_weather_place_plain, place, now)
            condition != null -> resources.getString(R.string.integ_briefing_weather, now, condition)
            else -> resources.getString(R.string.integ_briefing_weather_plain, now)
        }
        val high = snapshot.highC
        val low = snapshot.lowC
        if (high != null && low != null) {
            sentences += resources.getString(
                R.string.integ_briefing_high_low,
                Temperatures.rounded(high, unit).toString(),
                Temperatures.rounded(low, unit).toString(),
            )
        }
        snapshot.precipitationChance?.let { chance ->
            sentences += if (chance >= RAIN_MENTION_PERCENT) {
                resources.getString(R.string.integ_briefing_rain_chance, chance.toString())
            } else {
                resources.getString(R.string.integ_briefing_rain_unlikely)
            }
        }
        return sentences
    }

    private fun conditionPhrase(condition: WeatherCondition): String? = when (condition) {
        WeatherCondition.CLEAR -> R.string.integ_speech_condition_clear
        WeatherCondition.PARTLY_CLOUDY -> R.string.integ_speech_condition_partly_cloudy
        WeatherCondition.CLOUDY -> R.string.integ_speech_condition_cloudy
        WeatherCondition.FOG -> R.string.integ_speech_condition_fog
        WeatherCondition.DRIZZLE -> R.string.integ_speech_condition_drizzle
        WeatherCondition.RAIN -> R.string.integ_speech_condition_rain
        WeatherCondition.HEAVY_RAIN -> R.string.integ_speech_condition_heavy_rain
        WeatherCondition.THUNDERSTORM -> R.string.integ_speech_condition_thunderstorm
        WeatherCondition.SNOW -> R.string.integ_speech_condition_snow
        WeatherCondition.UNKNOWN -> null
    }?.let(resources::getString)

    private fun calendar(events: List<CalendarEvent>, zone: ZoneId): List<String> {
        if (events.isEmpty()) return listOf(resources.getString(R.string.integ_briefing_events_none))
        val sorted = events.sortedWith(compareBy({ !it.allDay }, { it.begin }))
        val sentences = mutableListOf(resources.getQuantityString(R.plurals.integ_briefing_events_count, sorted.size, sorted.size))
        sorted.take(MAX_SPOKEN_EVENTS).forEach { event ->
            val title = event.title.trim().ifEmpty { resources.getString(R.string.integ_briefing_event_untitled) }
            sentences += if (event.allDay) {
                resources.getString(R.string.integ_briefing_event_all_day, title)
            } else {
                val start = Instant.ofEpochMilli(event.begin).atZone(zone)
                resources.getString(R.string.integ_briefing_event_at, spokenTime(start.hour, start.minute), title)
            }
        }
        val more = sorted.size - MAX_SPOKEN_EVENTS
        if (more > 0) sentences += resources.getQuantityString(R.plurals.integ_briefing_events_more, more, more)
        return sentences
    }

    companion object {
        const val MAX_SPOKEN_EVENTS = 3
        const val RAIN_MENTION_PERCENT = 20

        /** Events of the local day of [atMillis] that are not over yet, all-day events of that date included. */
        fun eventsOfDay(events: List<CalendarEvent>, atMillis: Long, zone: ZoneId): List<CalendarEvent> {
            val day = Instant.ofEpochMilli(atMillis).atZone(zone).toLocalDate()
            val endOfDay = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            return events.filter { event ->
                if (event.allDay) {
                    val first = Instant.ofEpochMilli(event.begin).atOffset(ZoneOffset.UTC).toLocalDate()
                    val last = Instant.ofEpochMilli(maxOf(event.end - 1, event.begin)).atOffset(ZoneOffset.UTC).toLocalDate()
                    !day.isBefore(first) && !day.isAfter(last)
                } else {
                    event.end > atMillis && event.begin < endOfDay
                }
            }.distinctBy { Triple(it.id, it.begin, it.calendarId) }
        }
    }
}
