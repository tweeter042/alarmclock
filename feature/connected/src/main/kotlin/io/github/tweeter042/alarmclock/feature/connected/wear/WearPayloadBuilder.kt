package io.github.tweeter042.alarmclock.feature.connected.wear

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.text.format.DateFormat
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.EventLogRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.FormatOptions
import io.github.tweeter042.alarmclock.core.ui.format.ResourceFormatStrings
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.uses24Hour
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.guarded
import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * "Weekdays" / "วันธรรมดา" for the watch: the app's own repeat formatter (core:ui) in English and
 * in Thai, whatever language the phone shows. English always uses Arabic digits.
 */
internal class RepeatSummaries(private val context: Context) {

    fun forRegion(region: RegionSettings, now: ZonedDateTime): (Alarm) -> RepeatSummary {
        val en = formatters(region.copy(numerals = NumeralStyle.ARABIC), "en")
        val th = formatters(region, "th")
        return { alarm -> RepeatSummary(en.repeat.summary(alarm.repeat, alarm.time, now), th.repeat.summary(alarm.repeat, alarm.time, now)) }
    }

    // Both languages are always in the APK (sideloaded, no app bundle language splits).
    @SuppressLint("AppBundleLocaleChanges")
    private fun formatters(region: RegionSettings, tag: String): UiFormatters {
        val locale = Locale.forLanguageTag(tag)
        val configuration = Configuration(context.resources.configuration).apply { setLocale(locale) }
        val localized = context.createConfigurationContext(configuration)
        return UiFormatters(
            strings = ResourceFormatStrings(localized.resources),
            options = FormatOptions.resolve(region, locale, DateFormat.is24HourFormat(context)),
        )
    }
}

/**
 * Builds the ALARMS data item: every alarm with its next occurrences computed like the engine does
 * (groups, holidays, skips, handled occurrences), repeat summaries in both languages, the next ring
 * across all sources and the user's 12/24 h and language.
 */
internal class WearPayloadBuilder(
    private val context: Context,
    private val settings: SettingsRepository,
    private val alarms: AlarmRepository,
    private val events: EventLogRepository,
    private val holidayDates: suspend (LocalDate, LocalDate) -> Set<LocalDate>,
    private val engine: () -> AlarmEngine?,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val summaries = RepeatSummaries(context)

    suspend fun alarmsPayload(list: List<Alarm>?, next: NextAlarm?): WearAlarmsPayload {
        val now = clock()
        val z = zone()
        val current = settings.current()
        val alarmList = list ?: alarms.getAlarms()
        val groups = guarded(ConnLog.WEAR, "Reading groups", READ_TIMEOUT_MILLIS) { alarms.getGroups() }.orEmpty()
        val today = Instant.ofEpochMilli(now).atZone(z).toLocalDate()
        val holidays = guarded(ConnLog.WEAR, "Reading holidays", READ_TIMEOUT_MILLIS) {
            holidayDates(today.minusDays(1), today.plusDays(HOLIDAY_DAYS_AHEAD))
        }.orEmpty()
        val history = guarded(ConnLog.WEAR, "Reading events", READ_TIMEOUT_MILLIS) {
            events.between(now - HANDLED_WINDOW_MILLIS, now + HANDLED_WINDOW_MILLIS)
        }.orEmpty()
        val engineNow = runCatching { engine() }.getOrNull()
        val rings = engineNow?.let { e ->
            guarded(ConnLog.WEAR, "Reading rings", READ_TIMEOUT_MILLIS) { e.observeRings().first() }
                ?: listOfNotNull(e.activeRing.value)
        }.orEmpty()
        val handled = WearOccurrences.handled(history, rings)
        val occurrences = WearOccurrences.all(alarmList, now, z, groups, holidays, handled)
        return WearPayloads.alarms(
            alarms = alarmList,
            occurrences = occurrences,
            summaries = summaries.forRegion(current.region, ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), z)),
            next = next ?: engineNow?.nextAlarm?.value,
            use24h = current.region.timeFormat.uses24Hour(DateFormat.is24HourFormat(context)),
            language = current.region.language.tag,
            now = now,
        )
    }

    private companion object {
        const val READ_TIMEOUT_MILLIS = 3_000L
        const val HOLIDAY_DAYS_AHEAD = 400L
        const val HANDLED_WINDOW_MILLIS = 3L * 24 * 60 * 60 * 1000
    }
}
