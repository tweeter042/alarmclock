package io.github.tweeter042.alarmclock.feature.alarms.details

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.BriefingTiming
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherAdjustConfig
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.core.ui.format.FormatStrings
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmListLogic
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmRules
import io.github.tweeter042.alarmclock.feature.alarms.ui.SoundNames
import io.github.tweeter042.alarmclock.feature.alarms.ui.countRes
import io.github.tweeter042.alarmclock.feature.alarms.ui.hasDifficulty
import io.github.tweeter042.alarmclock.feature.alarms.ui.labelRes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import io.github.tweeter042.alarmclock.core.ui.R as UiR

/** What a line of an alarm's hover card is about; the card shows a matching icon. */
internal enum class DetailKind {
    NEXT_RING, SNOOZED, SKIPPED, NOT_RINGING, REPEAT, CALENDAR, NAP,
    SOUND, VIBRATION, SNOOZE, MISSION,
    DELETES_ITSELF, SMART_WAKE, SUNRISE, WATCH, WEATHER, BEDTIME, AWAKE_CHECK, BRIEFING, SCENE, AFTER_DISMISS, ANTI_CHEAT,
    MORE,
}

/** One line of the card. [emphasized]: the next ring, drawn in the accent colour. [mission]: its type's icon. */
internal data class DetailLine(
    val kind: DetailKind,
    val text: String,
    val emphasized: Boolean = false,
    val mission: MissionType? = null,
)

/** The hover card of one alarm: [title] (its time), [subtitle] (its label) and [lines]. */
internal data class AlarmDetails(val title: String, val subtitle: String?, val lines: List<DetailLine>)

/**
 * What an alarm's card needs from the rest of the list: the groups (is its group off?), the
 * holidays and the other alarms (does another one end the night before it, for the bedtime
 * reminder?).
 */
internal data class AlarmListContext(
    val alarms: List<Alarm> = emptyList(),
    val groups: List<AlarmGroup> = emptyList(),
    val holidays: Set<LocalDate> = emptySet(),
)

/**
 * Everything the S Pen / mouse hover card says about an alarm, from the alarm, its next ring and
 * the settings, as text in the language, clock, numerals and era of [formatters]. Pure (the
 * strings come from [FormatStrings]); no scheduling happens here: the next ring is given.
 *
 * Lines, in order: when it rings next (date and countdown) or why it doesn't (off, its group
 * is off), that this is the end of a snooze, a skipped ring, the repeat rule in words (with the
 * holiday rule, or the calendar rule),
 * sound, vibration, snooze, missions (at most [MAX_MISSIONS] lines), then only the extras that
 * are on (at most [MAX_EXTRAS] lines). Longer lists end with "+N more".
 */
internal class AlarmDetailsFormatter(private val formatters: UiFormatters) {
    private val strings: FormatStrings get() = formatters.strings
    private val sounds = SoundNames(formatters)

    /**
     * An alarm of the list.
     *
     * @param nextRingAt its next ring (skips, holidays, its group and a snooze honoured), null
     *   when it won't ring: [AlarmListLogic.nextRing].
     * @param settings the app settings (the bedtime reminder of the night before the ring).
     * @param list its group and the other alarms.
     * @param snoozedUntil the end of its snooze when that is [nextRingAt] ("Snoozed until 06:40").
     */
    fun alarm(
        alarm: Alarm,
        nextRingAt: Long?,
        settings: AppSettings,
        nowMillis: Long,
        zone: ZoneId,
        list: AlarmListContext = AlarmListContext(),
        snoozedUntil: Long? = null,
    ): AlarmDetails {
        val groupOffName = AlarmListLogic.groupOffName(alarm, list.groups)
        val ringAt = nextRingAt?.takeIf { alarm.enabled && groupOffName == null }
        val bedtimeReminder = ringAt?.let {
            AlarmListLogic.bedtimeReminderFor(settings.bedtime, alarm, it, list.alarms, list.groups, list.holidays, zone)
        }
        return AlarmDetails(
            title = formatters.time.time(alarm.time),
            subtitle = alarm.label.trim().ifEmpty { null },
            lines = status(alarm, nextRingAt, snoozedUntil, groupOffName, nowMillis, zone) +
                DetailLine(DetailKind.REPEAT, repeat(alarm, nowMillis, zone)) +
                setup(alarm, bedtimeReminder, nowMillis, zone),
        )
    }

    /**
     * The next ring the list's header names, of any kind: an alarm of [list] ([snoozedUntil]: the
     * end of its snooze when that is the ring), an alarm one of [calendarRules] set (with its
     * template's settings), or a nap. Without the alarm or rule the card tells what it knows:
     * time, label and when it rings.
     */
    fun next(
        next: NextAlarm,
        settings: AppSettings,
        nowMillis: Long,
        zone: ZoneId,
        list: AlarmListContext = AlarmListContext(),
        calendarRules: List<CalendarAlarmRule> = emptyList(),
        snoozedUntil: Long? = null,
    ): AlarmDetails {
        val alarm = list.alarms.firstOrNull { it.id == next.sourceId }?.takeIf { next.kind == RingKind.ALARM }
        val rule = calendarRules.firstOrNull { it.id == next.sourceId }?.takeIf { next.kind == RingKind.CALENDAR }
        // Nothing rings before the next ring: no other alarm ends its night first, and its group is on.
        val alone = AlarmListContext(holidays = list.holidays)
        return when {
            // The engine rings it next (also a snoozed ring): it is on, whatever the list showed a moment ago.
            alarm != null -> alarm(alarm.copy(enabled = true), next.triggerAt, settings, nowMillis, zone, alone, snoozedUntil)
            rule != null -> calendar(next, rule, settings, nowMillis, zone, alone)
            else -> basic(next, nowMillis, zone)
        }
    }

    /** A nap, or an alarm / rule the list does not know (yet): what [next] itself tells. */
    private fun basic(next: NextAlarm, now: Long, zone: ZoneId): AlarmDetails = AlarmDetails(
        title = formatters.time.time(next.triggerAt, zone),
        subtitle = next.label.trim().ifEmpty { null },
        lines = listOfNotNull(
            nextRing(next.triggerAt, now, zone),
            when (next.kind) {
                RingKind.NAP -> DetailLine(DetailKind.NAP, strings.string(R.string.alarms_hover_nap))
                RingKind.CALENDAR -> DetailLine(DetailKind.CALENDAR, strings.string(R.string.alarms_hover_calendar_rule))
                else -> null
            },
        ),
    )

    private fun calendar(next: NextAlarm, rule: CalendarAlarmRule, settings: AppSettings, now: Long, zone: ZoneId, list: AlarmListContext): AlarmDetails {
        val lead = rule.minutesBefore.coerceAtLeast(0)
        val source = if (lead == 0) {
            strings.string(R.string.alarms_hover_calendar_at_start)
        } else {
            strings.string(R.string.alarms_hover_calendar, minutes(lead))
        }
        val days = rule.days.filter { it in 1..7 }.toSet()
        val calendarLine = if (days.isEmpty() || days == IsoDays.ALL) source else source + SEPARATOR + formatters.repeat.weekly(days)
        return AlarmDetails(
            title = formatters.time.time(next.triggerAt, zone),
            subtitle = next.label.trim().ifEmpty { rule.name.trim() }.ifEmpty { null },
            lines = listOfNotNull(nextRing(next.triggerAt, now, zone), DetailLine(DetailKind.CALENDAR, calendarLine)) +
                // The rule's template rings: its sound, missions and extras. It never deletes itself.
                setup(
                    alarm = rule.template.copy(deleteAfterDismiss = false),
                    bedtimeReminder = AlarmListLogic.bedtimeReminderFor(
                        settings.bedtime, rule.template, next.triggerAt, list.alarms, list.groups, list.holidays, zone,
                    ),
                    now = now,
                    zone = zone,
                ),
        )
    }

    // --- When -----------------------------------------------------------------------------------

    private fun nextRing(at: Long, now: Long, zone: ZoneId): DetailLine? {
        if (at <= now) return null
        val text = strings.string(R.string.alarms_hover_next, formatters.time.dayAndTime(at, zone, now), formatters.duration.until(at - now))
        return DetailLine(DetailKind.NEXT_RING, text, emphasized = true)
    }

    private fun status(alarm: Alarm, nextRingAt: Long?, snoozedUntil: Long?, groupOffName: String?, now: Long, zone: ZoneId): List<DetailLine> = when {
        !alarm.enabled -> listOf(DetailLine(DetailKind.NOT_RINGING, strings.string(R.string.alarms_hover_off)))
        groupOffName != null -> listOf(DetailLine(DetailKind.NOT_RINGING, strings.string(R.string.alarms_card_group_off, groupOffName)))
        // The next ring first: it is what the card is for, and it survives when the card is short of room.
        else -> listOfNotNull(
            nextRingAt?.let { nextRing(it, now, zone) }
                ?: DetailLine(DetailKind.NOT_RINGING, strings.string(R.string.alarms_hover_no_ring)),
            // Why it is not the alarm's own time. A snooze ends within the hour: its time is enough.
            snoozedUntil?.takeIf { it == nextRingAt && it > now }?.let {
                DetailLine(DetailKind.SNOOZED, strings.string(R.string.alarms_hover_snoozed, formatters.time.time(it, zone)))
            },
            AlarmListLogic.pendingSkip(alarm, now)?.let {
                DetailLine(DetailKind.SKIPPED, strings.string(R.string.alarms_card_skips_next, formatters.time.dayAndTime(it, zone, now)))
            },
        )
    }

    private fun repeat(alarm: Alarm, now: Long, zone: ZoneId): String {
        val at = Instant.ofEpochMilli(now).atZone(zone)
        val today = at.toLocalDate()
        val once = strings.string(R.string.alarms_repeat_once)
        val words = when (val rule = alarm.repeat) {
            is RepeatRule.Once -> rule.date?.let { strings.string(R.string.alarms_hover_once_on, formatters.time.dateShort(it, today)) } ?: once
            is RepeatRule.Weekly -> if (rule.days.none { it in 1..7 }) once else formatters.repeat.weekly(rule.days)
            is RepeatRule.Rotation -> formatters.repeat.summary(rule, alarm.time, at)
            is RepeatRule.SpecificDates -> rule.dates.distinct().singleOrNull()
                ?.let { strings.string(R.string.alarms_hover_once_on, formatters.time.dateShort(it, today)) }
                ?: formatters.repeat.summary(rule, alarm.time, at)
        }
        return if (alarm.skipHolidays && AlarmListLogic.holidaySkipApplies(alarm.repeat)) {
            strings.string(R.string.alarms_hover_repeat_holidays, words)
        } else {
            words
        }
    }

    // --- How ------------------------------------------------------------------------------------

    /** Sound, vibration, snooze, missions and the extras that are on; [bedtimeReminder]: the reminder of its night. */
    private fun setup(alarm: Alarm, bedtimeReminder: Long?, now: Long, zone: ZoneId): List<DetailLine> = buildList {
        add(DetailLine(DetailKind.SOUND, sound(alarm.sound)))
        add(DetailLine(DetailKind.VIBRATION, vibration(alarm.vibration)))
        add(DetailLine(DetailKind.SNOOZE, snooze(alarm.snooze)))
        val missions = alarm.missions.map { DetailLine(DetailKind.MISSION, mission(it), mission = it.type) }
        addAll(capped(missions, MAX_MISSIONS) { strings.plural(R.plurals.alarms_hover_more_missions, it, formatters.time.number(it)) })
        addAll(capped(extras(alarm, bedtimeReminder, now, zone), MAX_EXTRAS) { more(it) })
    }

    private fun sound(sound: SoundConfig): String {
        val name = sounds.of(sound)
        if (sound.vibrateOnly) return name
        val volume = strings.string(R.string.alarms_percent, formatters.time.number(sound.volumePercent))
        return if (sound.fadeInSeconds > 0) {
            strings.string(R.string.alarms_sound_summary_fade, name, volume, formatters.duration.durationWithSeconds(sound.fadeInSeconds * SECOND))
        } else {
            strings.string(R.string.alarms_sound_summary, name, volume)
        }
    }

    private fun vibration(vibration: VibrationConfig): String = if (vibration.enabled) {
        strings.string(R.string.alarms_hover_vibration, strings.string(vibration.pattern.labelRes()))
    } else {
        strings.string(R.string.alarms_hover_no_vibration)
    }

    private fun snooze(snooze: SnoozeConfig): String {
        if (!snooze.enabled) return strings.string(R.string.alarms_hover_no_snooze)
        val length = minutes(snooze.durationMinutes)
        val rule = if (snooze.maxCount <= 0) {
            strings.string(R.string.alarms_hover_snooze_unlimited, length)
        } else {
            val times = formatters.time.localize(strings.plural(R.plurals.alarms_snooze_up_to, snooze.maxCount, snooze.maxCount))
            strings.string(R.string.alarms_hover_snooze, length, times)
        }
        return if (snooze.mode == SnoozeMode.FIXED) rule else rule + SEPARATOR + strings.string(snooze.mode.labelRes())
    }

    private fun mission(mission: MissionConfig): String = buildList {
        add(strings.string(mission.type.labelRes()))
        if (mission.type.hasDifficulty) add(strings.string(mission.difficulty.labelRes()))
        mission.type.countRes()?.let { add(strings.plural(it, mission.count, formatters.time.number(mission.count))) }
        if (mission.type == MissionType.HANDWRITING && mission.stylusOnly) add(strings.string(R.string.alarms_hover_spen_only))
    }.joinToString(SEPARATOR)

    private fun extras(alarm: Alarm, bedtimeReminder: Long?, now: Long, zone: ZoneId): List<DetailLine> = buildList {
        fun line(kind: DetailKind, text: String) = add(DetailLine(kind, text))
        if (AlarmRules.deletesAfterUse(alarm)) line(DetailKind.DELETES_ITSELF, strings.string(R.string.alarms_time_deletes_itself))
        alarm.smartWake.takeIf { it.enabled }?.let {
            val sensor = strings.string(if (it.source == SmartWakeSource.WATCH) R.string.alarms_smart_wake_watch else R.string.alarms_smart_wake_phone)
            line(DetailKind.SMART_WAKE, strings.string(R.string.alarms_hover_smart_wake, minutes(it.windowMinutes), sensor))
        }
        alarm.sunrise.takeIf { it.enabled }?.let { line(DetailKind.SUNRISE, sunrise(it)) }
        watch(alarm.watch)?.let { line(DetailKind.WATCH, it) }
        alarm.weatherAdjust.takeIf { it.enabled }?.let { line(DetailKind.WEATHER, weather(it)) }
        bedtimeReminder?.takeIf { it > now }?.let {
            line(DetailKind.BEDTIME, strings.string(R.string.alarms_hover_bedtime, formatters.time.dayAndTime(it, zone, now)))
        }
        alarm.awakeCheck.takeIf { it.enabled }?.let { line(DetailKind.AWAKE_CHECK, strings.string(R.string.alarms_hover_awake, minutes(it.delayMinutes))) }
        alarm.briefing.takeIf { it.enabled }?.let {
            line(
                DetailKind.BRIEFING,
                strings.string(if (it.timing == BriefingTiming.DURING_RING) R.string.alarms_hover_briefing_during else R.string.alarms_hover_briefing_after),
            )
        }
        val home = alarm.smartHome
        if (home.onRingSceneId != null) line(DetailKind.SCENE, strings.string(R.string.alarms_hover_scene_ring, sceneName(home.onRingSceneName)))
        if (home.onDismissSceneId != null) line(DetailKind.SCENE, strings.string(R.string.alarms_hover_scene_dismiss, sceneName(home.onDismissSceneName)))
        alarm.afterDismiss.openApp?.let { line(DetailKind.AFTER_DISMISS, strings.string(R.string.alarms_hover_opens, it.label)) }
        if (alarm.afterDismiss.showMorningRoutine) line(DetailKind.AFTER_DISMISS, strings.string(R.string.alarms_hover_routine))
        if (alarm.dismiss.antiCheat) line(DetailKind.ANTI_CHEAT, strings.string(R.string.alarms_dismiss_anticheat))
    }

    private fun sunrise(sunrise: SunriseConfig): String {
        val output = when {
            sunrise.useScreen && sunrise.useLights -> R.string.alarms_hover_sunrise_both
            sunrise.useLights -> R.string.alarms_hover_sunrise_lights
            else -> R.string.alarms_hover_sunrise_screen
        }
        return strings.string(R.string.alarms_hover_sunrise, minutes(sunrise.durationMinutes), strings.string(output))
    }

    /** The watch line, only when it differs from the default (phone and watch, the watch vibrating). */
    private fun watch(watch: WatchConfig): String? {
        val sound = strings.string(R.string.alarms_watch_sound).takeIf { watch.watchSound }
        return when (watch.mode) {
            WatchRingMode.WATCH_ONLY -> listOfNotNull(strings.string(R.string.alarms_watch_watch_only), sound).joinToString(SEPARATOR)
            WatchRingMode.PHONE_ONLY -> strings.string(R.string.alarms_watch_phone_only)
            WatchRingMode.PHONE_AND_WATCH -> sound?.let { strings.string(R.string.alarms_watch_phone_and_watch) + SEPARATOR + it }
        }
    }

    private fun weather(weather: WeatherAdjustConfig): String {
        val names = AlarmRules.WEATHER_CHOICES.filter { it in weather.conditions }.map { strings.string(it.labelRes()) }
        if (names.isEmpty()) return strings.string(R.string.alarms_weather)
        val separator = strings.string(UiR.string.ui_list_separator)
        val list = if (names.size <= MAX_CONDITIONS) {
            names.joinToString(separator)
        } else {
            names.take(MAX_CONDITIONS - 1).joinToString(separator) + " " + more(names.size - (MAX_CONDITIONS - 1))
        }
        return strings.string(R.string.alarms_hover_weather, minutes(weather.minutesEarlier), list)
    }

    private fun sceneName(name: String?): String = name?.trim()?.ifEmpty { null } ?: strings.string(R.string.alarms_hover_scene_unnamed)

    // --- Helpers --------------------------------------------------------------------------------

    private fun minutes(minutes: Int): String = formatters.duration.duration(minutes * MINUTE)

    private fun more(count: Int): String = strings.plural(R.plurals.alarms_hover_more, count, formatters.time.number(count))

    /** At most [max] lines: a longer list keeps [max] - 1 and ends with "+N more". */
    private fun capped(lines: List<DetailLine>, max: Int, more: (Int) -> String): List<DetailLine> =
        if (lines.size <= max) lines else lines.take(max - 1) + DetailLine(DetailKind.MORE, more(lines.size - (max - 1)))

    companion object {
        const val MAX_MISSIONS = 3
        const val MAX_EXTRAS = 4
        const val MAX_CONDITIONS = 3
        private const val SEPARATOR = " · "
        private const val SECOND = 1_000L
        private const val MINUTE = 60_000L
    }
}
