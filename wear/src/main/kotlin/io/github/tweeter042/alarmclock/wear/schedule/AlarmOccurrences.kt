package io.github.tweeter042.alarmclock.wear.schedule

import io.github.tweeter042.alarmclock.shared.wear.WearAlarm

/**
 * Every occurrence the phone computed for this alarm, ascending: [WearAlarm.upcomingOccurrences]
 * (about a week of them) and [WearAlarm.nextOccurrenceAt] (all an older phone sends, and the next
 * one when it is more than two weeks away). Empty while the alarm is off.
 */
fun WearAlarm.occurrences(): List<Long> {
    if (!enabled) return emptyList()
    val next = nextOccurrenceAt
    if (upcomingOccurrences.isEmpty()) return listOfNotNull(next)
    return (if (next == null) upcomingOccurrences else upcomingOccurrences + next).distinct().sorted()
}

/** True if [at] is one of the alarm's [occurrences]. */
fun WearAlarm.hasOccurrence(at: Long): Boolean = enabled && (at == nextOccurrenceAt || at in upcomingOccurrences)

/** The first of the alarm's [occurrences] after [now] that [skip] does not leave out (handled ones). */
fun WearAlarm.nextOccurrenceAfter(now: Long, skip: (Long) -> Boolean = { false }): Long? =
    occurrences().firstOrNull { it > now && !skip(it) }
