package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AlarmScheduleCalculator
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.alarm.isRepeating
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** One block of the alarm list: a group (with a header and an on/off switch) or the ungrouped alarms. */
sealed interface AlarmSection {
    val alarms: List<Alarm>

    /** Stable key for lazy lists. */
    val key: String

    data class Group(val group: AlarmGroup, override val alarms: List<Alarm>, val collapsed: Boolean) : AlarmSection {
        override val key: String get() = "group-${group.id}"
        val enabledCount: Int get() = alarms.count { it.enabled }
    }

    /** Alarms without a group (or whose group no longer exists). [showHeader] when groups are shown above. */
    data class Ungrouped(override val alarms: List<Alarm>, val showHeader: Boolean) : AlarmSection {
        override val key: String get() = "ungrouped"
    }
}

/**
 * An alarm's snoozed ring, from the engine's rings: it rings again at [until]; [occurrenceAt] is
 * the occurrence it belongs to (the engine does not ring that occurrence a second time).
 */
data class AlarmSnooze(val until: Long, val occurrenceAt: Long)

/** Small indicators on an alarm card. */
enum class AlarmFeature { MISSIONS, SMART_WAKE, SUNRISE, WATCH_ONLY, PHONE_ONLY, HOLIDAYS, BRIEFING, WEATHER, AWAKE_CHECK }

/** Grouping, ordering and summaries of the alarm list (pure; unit tested). */
object AlarmListLogic {

    /** Alarms by time of day, then label, then age (id) — the order of a clock app. */
    val alarmOrder: Comparator<Alarm> = compareBy<Alarm>({ it.time.minuteOfDay }, { it.label.lowercase() }, { it.id })

    /** Groups in the user's order (sortOrder), then by creation (id). */
    val groupOrder: Comparator<AlarmGroup> = compareBy<AlarmGroup>({ it.sortOrder }, { it.id })

    /**
     * Groups that hold alarms come first (in the user's order; empty groups are left out — they
     * are managed on the Groups screen), then the ungrouped alarms. Alarms pointing at a missing
     * group count as ungrouped.
     */
    fun sections(alarms: List<Alarm>, groups: List<AlarmGroup>, collapsed: Set<Long>): List<AlarmSection> {
        val known = groups.associateBy { it.id }
        val byGroup = alarms.groupBy { alarm -> alarm.groupId?.takeIf { it in known } }
        val groupSections = groups.sortedWith(groupOrder).mapNotNull { group ->
            val inGroup = byGroup[group.id].orEmpty()
            if (inGroup.isEmpty()) null else AlarmSection.Group(group, inGroup.sortedWith(alarmOrder), group.id in collapsed)
        }
        val ungrouped = byGroup[null].orEmpty().sortedWith(alarmOrder)
        return if (ungrouped.isEmpty()) {
            groupSections
        } else {
            groupSections + AlarmSection.Ungrouped(ungrouped, showHeader = groupSections.isNotEmpty())
        }
    }

    /** True if [alarm] will not ring because its group is switched off. */
    fun silencedByGroup(alarm: Alarm, groups: List<AlarmGroup>): Boolean {
        val id = alarm.groupId ?: return false
        return groups.firstOrNull { it.id == id }?.enabled == false
    }

    /** The name of [alarm]'s group while that group is switched off, else null. */
    fun groupOffName(alarm: Alarm, groups: List<AlarmGroup>): String? {
        val id = alarm.groupId ?: return null
        return groups.firstOrNull { it.id == id && !it.enabled }?.name
    }

    /** The indicators shown on [alarm]'s card, in a fixed order. */
    fun features(alarm: Alarm): List<AlarmFeature> = buildList {
        if (alarm.missions.isNotEmpty()) add(AlarmFeature.MISSIONS)
        if (alarm.smartWake.enabled) add(AlarmFeature.SMART_WAKE)
        if (alarm.sunrise.enabled) add(AlarmFeature.SUNRISE)
        when (alarm.watch.mode) {
            WatchRingMode.WATCH_ONLY -> add(AlarmFeature.WATCH_ONLY)
            WatchRingMode.PHONE_ONLY -> add(AlarmFeature.PHONE_ONLY)
            WatchRingMode.PHONE_AND_WATCH -> Unit
        }
        if (alarm.skipHolidays && holidaySkipApplies(alarm.repeat)) add(AlarmFeature.HOLIDAYS)
        if (alarm.briefing.enabled) add(AlarmFeature.BRIEFING)
        if (alarm.weatherAdjust.enabled) add(AlarmFeature.WEATHER)
        if (alarm.awakeCheck.enabled) add(AlarmFeature.AWAKE_CHECK)
    }

    /** "Skip holidays" only affects rules with recurring days (not a chosen date or date list). */
    fun holidaySkipApplies(rule: RepeatRule): Boolean = when (rule) {
        is RepeatRule.Once -> rule.date == null
        is RepeatRule.Weekly, is RepeatRule.Rotation -> true
        is RepeatRule.SpecificDates -> false
    }

    /** "Skip next" makes sense for alarms that ring more than once. */
    fun canSkip(alarm: Alarm): Boolean = alarm.enabled && alarm.repeat.isRepeating

    /** The skipped occurrence, if it is still ahead of [now]. */
    fun pendingSkip(alarm: Alarm, now: Long): Long? = alarm.skippedOccurrenceAt?.takeIf { it > now }

    /**
     * When [alarm] rings next after [now] (epoch millis), as the engine schedules it: a skipped
     * occurrence is passed over, [holidays] count when the alarm skips them, and an alarm whose
     * group is off does not ring. A [snooze] of the alarm (see [snoozes]) rings at its end when
     * that comes first; the occurrence the snoozed ring belongs to does not ring again (it may
     * still be ahead when the ring came early: smart wake, weather). Null when it will not ring.
     */
    fun nextRing(
        alarm: Alarm,
        groups: List<AlarmGroup>,
        holidays: Set<LocalDate>,
        now: ZonedDateTime,
        snooze: AlarmSnooze? = null,
    ): Long? {
        val groupEnabled = !silencedByGroup(alarm, groups)
        val nowMillis = now.toInstant().toEpochMilli()
        // The engine cancels the snooze of an alarm that is switched off or whose group is off.
        val snoozeEnd = snooze?.until?.takeIf { alarm.enabled && groupEnabled && it > nowMillis }
        val after = snooze?.occurrenceAt?.takeIf { snoozeEnd != null && it > nowMillis }
            ?.let { Instant.ofEpochMilli(it).atZone(now.zone) }
            ?: now
        val occurrence = AlarmScheduleCalculator.nextOccurrence(
            alarm = alarm,
            after = after,
            isHoliday = { it in holidays },
            groupEnabled = groupEnabled,
        )?.toInstant()?.toEpochMilli()
        return listOfNotNull(occurrence, snoozeEnd).minOrNull()
    }

    /**
     * The snoozed rings of the alarms (alarm id → [AlarmSnooze]) among the engine's [rings]. Like
     * the engine's next alarm, only snoozes count: an awake check rings only if left unanswered.
     */
    fun snoozes(rings: List<ActiveRing>): Map<Long, AlarmSnooze> = rings
        .filter { it.kind == RingKind.ALARM && it.state == RingState.SNOOZED && it.sourceId > 0L }
        .mapNotNull { ring -> ring.snoozedUntil?.let { ring.sourceId to AlarmSnooze(it, ring.occurrenceAt) } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, snoozes) -> snoozes.minBy { it.until } }

    /**
     * The longest night: a ring later than this after a bedtime does not end that bedtime's
     * night (the same limit as feature:sleep's bedtime → morning alarm pairing).
     */
    val MAX_NIGHT: Duration = Duration.ofHours(18)

    /**
     * When the bedtime reminder goes off for the night that ends with [alarm]'s ring at
     * [ringAt] (epoch millis): the last bedtime before the ring (a bedtime belongs to the day it
     * falls on, on the reminder's days), at most [MAX_NIGHT] earlier, with no other alarm of
     * [alarms] ringing in between (that one would end the night), minus the reminder's lead.
     * Null when the reminder is off or no night fits — e.g. for an alarm at noon.
     */
    fun bedtimeReminderFor(
        bedtime: BedtimeSettings,
        alarm: Alarm,
        ringAt: Long,
        alarms: List<Alarm>,
        groups: List<AlarmGroup>,
        holidays: Set<LocalDate>,
        zone: ZoneId,
    ): Long? {
        if (!bedtime.enabled) return null
        val ring = Instant.ofEpochMilli(ringAt).atZone(zone)
        val bedtimeAt = listOf(ring.toLocalDate(), ring.toLocalDate().minusDays(1))
            .filter { it.dayOfWeek.value in bedtime.days }
            .map { ZonedDateTime.of(it, bedtime.time.toLocalTime(), zone) }
            .filter { it.isBefore(ring) && Duration.between(it, ring) <= MAX_NIGHT }
            .maxOrNull() ?: return null
        val endsEarlier = alarms.any { other ->
            other.id != alarm.id && nextRing(other, groups, holidays, bedtimeAt)?.let { it < ringAt } == true
        }
        if (endsEarlier) return null
        return bedtimeAt.toInstant().toEpochMilli() - bedtime.reminderMinutesBefore.coerceAtLeast(0) * MINUTE
    }

    private const val MINUTE = 60_000L

    /**
     * A copy of [alarm] to insert as a new alarm ("Duplicate"): same settings, new id, no pending
     * skip, placed in the same group.
     */
    fun duplicate(alarm: Alarm): Alarm = alarm.copy(id = 0L, skippedOccurrenceAt = null, createdAt = 0L, updatedAt = 0L)
}
