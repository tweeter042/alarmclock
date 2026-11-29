package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.alarm.isRepeating
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup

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
     * A copy of [alarm] to insert as a new alarm ("Duplicate"): same settings, new id, no pending
     * skip, placed in the same group.
     */
    fun duplicate(alarm: Alarm): Alarm = alarm.copy(id = 0L, skippedOccurrenceAt = null, createdAt = 0L, updatedAt = 0L)
}
