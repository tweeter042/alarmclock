package io.github.tweeter042.alarmclock.feature.widgets.intent

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationConfig
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.repository.TimerRepository
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.widgets.common.TimerStarter
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog

/** A screen of the app to show after a request (opened through MainIntents). */
sealed interface OpenScreen {
    data object AlarmList : OpenScreen
    data object Timers : OpenScreen
    data class AlarmEditor(val alarmId: Long) : OpenScreen
    data object NewAlarm : OpenScreen
}

/** What to tell the user (a toast, or the voice assistant's reply). Turned into text by the activity. */
sealed interface AlarmClockMessage {
    data class AlarmSet(val alarmId: Long, val time: AlarmTime, val ringsAt: Long?, val reused: Boolean) : AlarmClockMessage
    data class TimerStarted(val timerId: Long, val durationMs: Long, val label: String) : AlarmClockMessage
    /** [time] set when exactly one alarm was dismissed. */
    data class AlarmsDismissed(val count: Int, val time: AlarmTime?) : AlarmClockMessage
    data object NothingToDismiss : AlarmClockMessage
    /** Several alarms match: the user picks in the alarm list. */
    data class ChooseAlarm(val count: Int) : AlarmClockMessage
    /** The matching alarm rings more than 24 hours from now (it can only be skipped from the app). */
    data class TooFarAhead(val time: AlarmTime) : AlarmClockMessage
    /** The ringing alarm has a wake-up mission: it is only dismissed by doing it. */
    data object MissionRequired : AlarmClockMessage
    data class Snoozed(val until: Long?) : AlarmClockMessage
    data object NothingToSnooze : AlarmClockMessage
    data object SnoozeNotAllowed : AlarmClockMessage
    data class TimersDismissed(val count: Int) : AlarmClockMessage
    data object NoTimerRinging : AlarmClockMessage
    data class Invalid(val reason: InvalidReason) : AlarmClockMessage
    data object Failed : AlarmClockMessage
}

data class AlarmClockResult(
    val success: Boolean,
    val message: AlarmClockMessage?,
    val open: OpenScreen? = null,
)

/**
 * Carries out an [AlarmClockCommand] with the repositories and the alarm engine.
 *
 * - SET_ALARM always ends with an enabled alarm: an identical one (same time, days and label, and
 *   the same sound/vibration when those were asked for) is switched on again instead of adding a
 *   duplicate, unless its group is off (it keeps its own settings, including whether it deletes
 *   itself after ringing). New alarms start from Settings › alarm defaults. A new one-time alarm
 *   set with EXTRA_SKIP_UI deletes itself once it has rung (`Alarm.deleteAfterDismiss`), as the
 *   platform clock does; with the editor shown, or with days, it stays.
 * - SET_TIMER starts an identical idle timer if there is one, otherwise a new timer.
 * - DISMISS_ALARM: a ringing alarm is dismissed unless it has a wake-up mission (the mission is the
 *   only way to turn it off, as on the ring screen); an upcoming alarm is dismissed in advance
 *   (a repeating alarm skips that ring, a one-time alarm is switched off) if it rings within 24
 *   hours. Several matches open the alarm list so the user can choose.
 * - SNOOZE_ALARM snoozes the ringing alarm for EXTRA_ALARM_SNOOZE_DURATION minutes (1–60), or
 *   for the alarm's own snooze length without it. The engine decides whether snoozing is allowed
 *   (snooze off, limit reached, missions first) with the alarm's own rules either way.
 */
class AlarmClockCommandHandler(
    private val alarms: AlarmRepository,
    private val timers: TimerRepository,
    private val settings: SettingsRepository,
    private val engine: AlarmEngine,
    private val now: () -> Long = System::currentTimeMillis,
    /** Title of a ringtone URI, or null if the app cannot read it (it would not play at ring time either). */
    private val ringtoneTitle: suspend (String) -> String? = { null },
) {
    suspend fun handle(command: AlarmClockCommand): AlarmClockResult = try {
        when (command) {
            is AlarmClockCommand.SetAlarm -> setAlarm(command)
            is AlarmClockCommand.SetTimer -> setTimer(command)
            AlarmClockCommand.ShowAlarms -> AlarmClockResult(true, null, OpenScreen.AlarmList)
            AlarmClockCommand.ShowTimers -> AlarmClockResult(true, null, OpenScreen.Timers)
            is AlarmClockCommand.DismissAlarm -> dismissAlarm(command.search)
            is AlarmClockCommand.SnoozeAlarm -> snooze(command.minutes)
            AlarmClockCommand.DismissTimers -> dismissTimers()
            is AlarmClockCommand.Invalid -> AlarmClockResult(false, AlarmClockMessage.Invalid(command.reason))
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        WidgetLog.e("AlarmClock intent ${command.javaClass.simpleName} failed", e)
        AlarmClockResult(false, AlarmClockMessage.Failed)
    }

    // --- SET_ALARM ------------------------------------------------------------------------------

    private suspend fun setAlarm(command: AlarmClockCommand.SetAlarm): AlarmClockResult {
        val time = command.time ?: return AlarmClockResult(true, null, OpenScreen.NewAlarm)
        val defaults = settings.current().alarmDefaults
        val repeat: RepeatRule = if (command.days.isEmpty()) RepeatRule.Once() else RepeatRule.Weekly(command.days)
        // Platform parity: a one-time alarm set without showing it to the user removes itself after use.
        val deleteAfterDismiss = command.skipUi && repeat is RepeatRule.Once
        val sound = sound(defaults.sound, command.ringtone)
        val vibration = vibration(defaults.vibration, command.vibrate, command.ringtone)
        val groups = alarms.getGroups().associateBy { it.id }
        val existing = alarms.getAlarms().firstOrNull { alarm ->
            alarm.time == time &&
                sameRepeat(alarm.repeat, repeat) &&
                alarm.label.trim().equals(command.label, ignoreCase = true) &&
                (command.ringtone == RingtoneRequest.Default || sameSound(alarm.sound, sound)) &&
                (command.vibrate == null || alarm.vibration.enabled == vibration.enabled) &&
                alarm.groupId?.let { groups[it]?.enabled } != false
        }
        val id = if (existing != null) {
            alarms.update(existing.id) { it.copy(enabled = true, skippedOccurrenceAt = null) }
            existing.id
        } else {
            alarms.upsert(
                defaults.copy(
                    id = 0L,
                    enabled = true,
                    time = time,
                    label = command.label,
                    repeat = repeat,
                    groupId = null,
                    skippedOccurrenceAt = null,
                    sound = sound,
                    vibration = vibration,
                    createdAt = 0L,
                    updatedAt = 0L,
                    deleteAfterDismiss = deleteAfterDismiss,
                ),
            )
        }
        val ringsAt = runCatching { engine.nextOccurrenceOf(id) }.getOrNull()
        val open = if (command.skipUi) null else OpenScreen.AlarmEditor(id)
        return AlarmClockResult(true, AlarmClockMessage.AlarmSet(id, time, ringsAt, reused = existing != null), open)
    }

    /** The sound of the new alarm. An unreadable ringtone URI falls back to the default sound, as the platform asks. */
    private suspend fun sound(defaults: SoundConfig, request: RingtoneRequest): SoundConfig = when (request) {
        RingtoneRequest.Default -> defaults
        RingtoneRequest.Silent -> defaults.copy(vibrateOnly = true)
        is RingtoneRequest.Uri -> {
            val title = ringtoneTitle(request.uri)
            if (title == null) {
                WidgetLog.w("SET_ALARM ringtone cannot be read; using the default sound")
                defaults
            } else {
                defaults.copy(source = SoundSource.SystemRingtone(request.uri, title), vibrateOnly = false)
            }
        }
    }

    private fun vibration(defaults: VibrationConfig, vibrate: Boolean?, ringtone: RingtoneRequest): VibrationConfig = when {
        vibrate != null -> defaults.copy(enabled = vibrate)
        // "Silent" without a word about vibration: vibrate, or the alarm would be screen-only.
        ringtone == RingtoneRequest.Silent -> defaults.copy(enabled = true)
        else -> defaults
    }

    private fun sameRepeat(a: RepeatRule, b: RepeatRule): Boolean = days(a) == days(b)

    /** ISO days of a weekly rule, empty for "once" (without a date); null for anything else. */
    private fun days(rule: RepeatRule): Set<Int>? = when (rule) {
        is RepeatRule.Once -> if (rule.date == null) emptySet() else null
        is RepeatRule.Weekly -> rule.days
        is RepeatRule.Rotation, is RepeatRule.SpecificDates -> null
    }

    private fun sameSound(a: SoundConfig, b: SoundConfig): Boolean =
        a.vibrateOnly == b.vibrateOnly && (a.vibrateOnly || a.source.uriOrId() == b.source.uriOrId())

    private fun SoundSource.uriOrId(): String = when (this) {
        is SoundSource.BuiltIn -> "builtin:$toneId"
        is SoundSource.SystemRingtone -> uri
        is SoundSource.LocalFile -> uri
        is SoundSource.Playlist -> "playlist:" + items.joinToString { it.uri }
        is SoundSource.Spotify -> uri
    }

    // --- SET_TIMER ------------------------------------------------------------------------------

    private suspend fun setTimer(command: AlarmClockCommand.SetTimer): AlarmClockResult {
        val seconds = command.lengthSeconds ?: return AlarmClockResult(true, null, OpenScreen.Timers)
        val durationMs = seconds * 1_000L
        val starter = TimerStarter(timers, engine, now)
        val id = starter.startIdenticalOrNew(durationMs, command.label)
        val open = if (command.skipUi) null else OpenScreen.Timers
        return AlarmClockResult(true, AlarmClockMessage.TimerStarted(id, durationMs, command.label), open)
    }

    // --- DISMISS_ALARM --------------------------------------------------------------------------

    private suspend fun dismissAlarm(search: AlarmSearch): AlarmClockResult {
        val ring = engine.activeRing.value?.takeIf { isAlarmRing(it) && ringMatches(it, search) }
        if (ring != null) {
            if (ring.hasMissions) return AlarmClockResult(false, AlarmClockMessage.MissionRequired)
            engine.dismiss(ring.ringId)
            if (search != AlarmSearch.All) {
                return AlarmClockResult(true, AlarmClockMessage.AlarmsDismissed(1, ring.alarm.time))
            }
        }
        val dismissedRing = if (ring != null) 1 else 0
        val at = now()
        val upcoming = alarms.getAlarms()
            .filter { it.enabled && alarmMatches(it, search) }
            .mapNotNull { alarm -> engine.nextOccurrenceOf(alarm.id)?.takeIf { it > at }?.let { alarm to it } }
            // The alarm that was ringing has moved on to its next ring, which "dismiss all" must not touch.
            .filter { (alarm, _) -> ring == null || ring.kind != RingKind.ALARM || alarm.id != ring.sourceId }
            .sortedBy { it.second }
        val soon = upcoming.filter { (_, occurrence) -> occurrence - at <= DISMISS_WINDOW_MILLIS }

        return when (search) {
            AlarmSearch.All -> {
                soon.forEach { (alarm, _) -> engine.dismissUpcoming(alarm.id) }
                val count = soon.size + dismissedRing
                when {
                    count > 0 -> AlarmClockResult(true, AlarmClockMessage.AlarmsDismissed(count, singleTime(soon, ring, dismissedRing)))
                    upcoming.isNotEmpty() -> AlarmClockResult(false, AlarmClockMessage.TooFarAhead(upcoming.first().first.time))
                    else -> AlarmClockResult(false, AlarmClockMessage.NothingToDismiss)
                }
            }
            AlarmSearch.Next -> {
                val next = upcoming.firstOrNull() ?: return AlarmClockResult(false, AlarmClockMessage.NothingToDismiss)
                dismissOne(next.first, next.second, at)
            }
            AlarmSearch.Unspecified, is AlarmSearch.Label, is AlarmSearch.Time -> when (upcoming.size) {
                0 -> AlarmClockResult(false, AlarmClockMessage.NothingToDismiss)
                1 -> dismissOne(upcoming[0].first, upcoming[0].second, at)
                else -> AlarmClockResult(false, AlarmClockMessage.ChooseAlarm(upcoming.size), OpenScreen.AlarmList)
            }
        }
    }

    private suspend fun dismissOne(alarm: Alarm, occurrence: Long, at: Long): AlarmClockResult {
        if (occurrence - at > DISMISS_WINDOW_MILLIS) return AlarmClockResult(false, AlarmClockMessage.TooFarAhead(alarm.time))
        engine.dismissUpcoming(alarm.id)
        return AlarmClockResult(true, AlarmClockMessage.AlarmsDismissed(1, alarm.time))
    }

    private fun singleTime(soon: List<Pair<Alarm, Long>>, ring: ActiveRing?, dismissedRing: Int): AlarmTime? = when {
        soon.size == 1 && dismissedRing == 0 -> soon[0].first.time
        soon.isEmpty() && dismissedRing == 1 -> ring?.alarm?.time
        else -> null
    }

    private fun isAlarmRing(ring: ActiveRing): Boolean =
        ring.kind != RingKind.TIMER && ring.state != RingState.FINISHED

    private fun ringMatches(ring: ActiveRing, search: AlarmSearch): Boolean = when (search) {
        AlarmSearch.Unspecified, AlarmSearch.Next, AlarmSearch.All -> true
        is AlarmSearch.Label -> ring.label.contains(search.text, ignoreCase = true)
        is AlarmSearch.Time -> search.matches(ring.alarm.time)
    }

    private fun alarmMatches(alarm: Alarm, search: AlarmSearch): Boolean = when (search) {
        AlarmSearch.Unspecified, AlarmSearch.Next, AlarmSearch.All -> true
        is AlarmSearch.Label -> alarm.label.contains(search.text, ignoreCase = true)
        is AlarmSearch.Time -> search.matches(alarm.time)
    }

    // --- SNOOZE_ALARM ---------------------------------------------------------------------------

    private suspend fun snooze(minutes: Int?): AlarmClockResult {
        val ring = engine.activeRing.value?.takeIf { isAlarmRing(it) && (it.state == RingState.RINGING || it.state == RingState.MISSION) }
            ?: return AlarmClockResult(false, AlarmClockMessage.NothingToSnooze)
        val snoozed = if (minutes != null) engine.snooze(ring.ringId, minutes) else engine.snooze(ring.ringId)
        if (!snoozed) return AlarmClockResult(false, AlarmClockMessage.SnoozeNotAllowed)
        // The snoozed ring may no longer be the current one (another alarm was waiting), so ask for it by id.
        val until = engine.ring(ring.ringId)?.snoozedUntil
        return AlarmClockResult(true, AlarmClockMessage.Snoozed(until))
    }

    // --- DISMISS_TIMER --------------------------------------------------------------------------

    private suspend fun dismissTimers(): AlarmClockResult {
        var count = 0
        val ring = engine.activeRing.value?.takeIf { it.kind == RingKind.TIMER && it.state != RingState.FINISHED }
        if (ring != null) {
            engine.dismiss(ring.ringId)
            count++
        }
        val starter = TimerStarter(timers, engine, now)
        for (timer in starter.ringingTimers()) {
            if (ring != null && timer.id == ring.sourceId) continue
            starter.stop(timer)
            count++
        }
        return if (count > 0) {
            AlarmClockResult(true, AlarmClockMessage.TimersDismissed(count))
        } else {
            AlarmClockResult(false, AlarmClockMessage.NoTimerRinging)
        }
    }

    companion object {
        /** Like the platform clock: upcoming alarms can be dismissed up to 24 hours ahead. */
        const val DISMISS_WINDOW_MILLIS: Long = 24 * 60 * 60 * 1_000L
    }
}
