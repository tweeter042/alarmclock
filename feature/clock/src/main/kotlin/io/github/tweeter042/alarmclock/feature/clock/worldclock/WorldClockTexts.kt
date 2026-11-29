package io.github.tweeter042.alarmclock.feature.clock.worldclock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import io.github.tweeter042.alarmclock.core.ui.format.DurationStyle
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.clock.R
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/** "Tomorrow, +6 h" for the screen and "Tomorrow, 6 hours ahead" for TalkBack. */
@Immutable
data class OffsetTexts(val visible: String, val spoken: String)

/** How [city] relates to [local] at [nowMillis]: relative day and hour difference. */
@Composable
internal fun offsetTexts(city: ZoneId, local: ZoneId, nowMillis: Long): OffsetTexts {
    val formatters = rememberUiFormatters()
    val instant = Instant.ofEpochMilli(nowMillis)
    val day = formatters.time.relativeDay(instant.atZone(city).toLocalDate(), instant.atZone(local).toLocalDate())
    val minutes = WorldTime.differenceMinutes(city, local, instant)
    val same = stringResource(R.string.clock_world_same_time)
    val shortOffset = if (minutes == 0) same else signed(formatters, minutes)
    val longOffset = when {
        minutes > 0 -> stringResource(R.string.clock_world_ahead_cd, formatters.duration.duration(minutes * MINUTE, DurationStyle.LONG))
        minutes < 0 -> stringResource(R.string.clock_world_behind_cd, formatters.duration.duration(-minutes * MINUTE, DurationStyle.LONG))
        else -> same
    }
    return OffsetTexts(
        visible = stringResource(R.string.clock_world_day_offset, day, shortOffset),
        spoken = stringResource(R.string.clock_world_day_offset, day, longOffset),
    )
}

/** "+6 h", "−1 h 30 min". */
private fun signed(formatters: UiFormatters, minutes: Int): String =
    (if (minutes > 0) "+" else WorldTime.MINUS) + formatters.duration.duration(abs(minutes) * MINUTE)

/** "GMT+7", "GMT−3:30", "GMT" with the user's numerals. */
@Composable
internal fun gmtText(zone: ZoneId, nowMillis: Long): String {
    val formatters = rememberUiFormatters()
    val suffix = WorldTime.offsetSuffix(WorldTime.offsetMinutes(zone, Instant.ofEpochMilli(nowMillis)))
    return stringResource(R.string.clock_world_gmt, formatters.time.localize(suffix))
}

/** "6 h ahead of you", "Same time as you" (detail sheet). */
@Composable
internal fun differenceSentence(city: ZoneId, local: ZoneId, nowMillis: Long): String {
    val formatters = rememberUiFormatters()
    val minutes = WorldTime.differenceMinutes(city, local, Instant.ofEpochMilli(nowMillis))
    return when {
        minutes > 0 -> stringResource(R.string.clock_world_detail_ahead, formatters.duration.duration(minutes * MINUTE))
        minutes < 0 -> stringResource(R.string.clock_world_detail_behind, formatters.duration.duration(-minutes * MINUTE))
        else -> stringResource(R.string.clock_world_detail_same)
    }
}

private const val MINUTE = 60_000L
