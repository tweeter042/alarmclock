package io.github.tweeter042.alarmclock.wear.surfaces

import android.content.Context
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.data.NextAlarms
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ui.format.AmPm
import io.github.tweeter042.alarmclock.wear.ui.format.ClockTime
import io.github.tweeter042.alarmclock.wear.ui.format.WatchFormats
import io.github.tweeter042.alarmclock.wear.ui.format.WatchText
import java.time.ZoneId

/** The words the tile and the complication use (resources in the app; fixed in tests). */
interface SurfaceTexts {
    val amPm: AmPm
    val nextAlarm: String
    val noAlarms: String
    val notSynced: String
    val off: String
    val updating: String
    val turnOff: String
    val turnOn: String
    val nap20: String
    val none: String

    fun napUntil(time: String): String

    fun until(from: Long, to: Long): String

    fun day(at: Long, now: Long): String

    fun kindTitle(kind: RingKind): String

    fun dayAndUntil(day: String, until: String): String

    fun complicationDescription(text: String): String
}

/** [SurfaceTexts] from the wear_ string resources of a context in the app language. */
class ResourceSurfaceTexts(private val context: Context, private val language: String, zone: ZoneId = ZoneId.systemDefault()) : SurfaceTexts {
    private val text = WatchText(context, zone)
    private fun s(id: Int) = context.getString(id)

    override val amPm: AmPm get() = text.amPm
    override val nextAlarm: String get() = s(R.string.wear_next_alarm)
    override val noAlarms: String get() = s(R.string.wear_no_next_alarm)
    override val notSynced: String get() = s(R.string.wear_not_synced_title)
    override val off: String get() = s(R.string.wear_tile_off)
    override val updating: String get() = s(R.string.wear_alarm_updating)
    override val turnOff: String get() = s(R.string.wear_tile_turn_off)
    override val turnOn: String get() = s(R.string.wear_tile_turn_on)
    override val nap20: String get() = s(R.string.wear_tile_nap)
    override val none: String get() = s(R.string.wear_complication_none)

    override fun napUntil(time: String): String = context.getString(R.string.wear_nap_until, time)

    override fun until(from: Long, to: Long): String = text.until(from, to)

    override fun day(at: Long, now: Long): String = text.day(at, now, language)

    override fun kindTitle(kind: RingKind): String = text.kindTitle(kind)

    override fun dayAndUntil(day: String, until: String): String = context.getString(R.string.wear_day_and_until, day, until)

    override fun complicationDescription(text: String): String = context.getString(R.string.wear_complication_description, text)
}

/** The switch on the tile: sets [alarmId] to [enable]. */
data class TileToggle(val alarmId: Long, val enable: Boolean, val label: String)

/** What the tile shows (pure, unit tested). */
data class TileContent(
    val title: String,
    /** Big time; null when there is nothing to show. */
    val time: ClockTime?,
    val label: String,
    val detail: String?,
    val toggle: TileToggle?,
    val napLabel: String,
    /** A nap is set: the nap button opens the app instead of starting another one. */
    val napActive: Boolean,
) {
    companion object {
        const val NAP_MINUTES = 20

        fun build(state: WatchState, now: Long, zone: ZoneId, texts: SurfaceTexts, napRequestedAt: Long? = null): TileContent {
            val use24h = state.use24h
            val napUntil = listOfNotNull(
                state.nap?.until?.takeIf { it > now },
                state.alarms?.next?.takeIf { it.kind == RingKind.NAP && it.triggerAt > now }?.triggerAt,
                napRequestedAt?.let { it + NAP_MINUTES * 60_000L }?.takeIf { it > now },
            ).minOrNull()
            val napLabel = napUntil?.let { texts.napUntil(WatchFormats.clock(it, zone, use24h, texts.amPm).full) } ?: texts.nap20

            if (state.alarms == null) {
                return TileContent(texts.nextAlarm, null, texts.notSynced, null, null, napLabel, napUntil != null)
            }
            val subject = NextAlarms.tileSubject(state, now)
            if (subject != null) {
                val alarm = subject.alarm
                val time = WatchFormats.clock(alarm.hour, alarm.minute, use24h, texts.amPm)
                val next = NextAlarms.nextRing(state, alarm, now)?.takeIf { subject.enabled && !subject.pending }
                val detail = when {
                    subject.pending -> texts.updating
                    !subject.enabled -> texts.off
                    next != null -> texts.dayAndUntil(texts.day(next, now), texts.until(now, next))
                    else -> null
                }
                val toggle = TileToggle(alarm.id, enable = !subject.enabled, label = if (subject.enabled) texts.turnOff else texts.turnOn)
                return TileContent(texts.nextAlarm, time, alarm.label.ifBlank { texts.kindTitle(RingKind.ALARM) }, detail, toggle, napLabel, napUntil != null)
            }
            val other = NextAlarms.next(state, now)
            if (other != null) {
                val time = WatchFormats.clock(other.at, zone, use24h, texts.amPm)
                val detail = texts.dayAndUntil(texts.day(other.at, now), texts.until(now, other.at))
                return TileContent(texts.nextAlarm, time, other.label.ifBlank { texts.kindTitle(other.kind) }, detail, null, napLabel, napUntil != null)
            }
            return TileContent(texts.nextAlarm, null, texts.noAlarms, null, null, napLabel, napUntil != null)
        }
    }
}

/** What the complication shows (pure, unit tested): SHORT_TEXT "06:30", LONG_TEXT "06:30 Work". */
data class ComplicationContent(
    val shortText: String,
    /** 12-hour marker under the short text ("AM"); null in 24-hour mode. */
    val shortTitle: String?,
    val longText: String,
    val longTitle: String?,
    val description: String,
    val hasAlarm: Boolean,
) {
    companion object {
        fun build(state: WatchState, now: Long, zone: ZoneId, texts: SurfaceTexts): ComplicationContent {
            val next = NextAlarms.nextAlarm(state, now)
                ?: return ComplicationContent(texts.none, null, texts.noAlarms, null, texts.noAlarms, hasAlarm = false)
            val time = WatchFormats.clock(next.at, zone, state.use24h, texts.amPm)
            val label = next.label.trim()
            val long = if (label.isEmpty()) time.full else "${time.full} $label"
            return ComplicationContent(
                shortText = time.time,
                shortTitle = time.marker,
                longText = long,
                longTitle = texts.day(next.at, now),
                description = texts.complicationDescription(long),
                hasAlarm = true,
            )
        }
    }
}
