package io.github.tweeter042.alarmclock.feature.ringing.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.TextUnit
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.ringing.R
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingHeader
import io.github.tweeter042.alarmclock.feature.ringing.logic.WeatherMath

/** The ring's label, or the title of its kind ("Alarm", "Nap", …) when it has none. */
@Composable
@ReadOnlyComposable
internal fun ringTitle(header: RingHeader): String = header.label.ifBlank { kindTitle(header.kind) }

@Composable
@ReadOnlyComposable
internal fun kindTitle(kind: RingKind): String = stringResource(
    when (kind) {
        RingKind.ALARM -> R.string.ring_kind_alarm
        RingKind.NAP -> R.string.ring_kind_nap
        RingKind.TEST -> R.string.ring_kind_test
        RingKind.TIMER -> R.string.ring_kind_timer
        RingKind.CALENDAR -> R.string.ring_kind_calendar
        RingKind.LOCATION -> R.string.ring_kind_location
    },
)

@Composable
internal fun kindIcon(kind: RingKind): ImageVector = when (kind) {
    RingKind.ALARM -> AppIcons.Alarm
    RingKind.NAP -> AppIcons.Nap
    RingKind.TEST -> AppIcons.Alarm
    RingKind.TIMER -> AppIcons.Hourglass
    RingKind.CALENDAR -> AppIcons.Event
    RingKind.LOCATION -> AppIcons.Location
}

@Composable
@ReadOnlyComposable
internal fun missionName(type: MissionType): String = stringResource(
    when (type) {
        MissionType.MATH -> R.string.ring_mission_math
        MissionType.SHAKE -> R.string.ring_mission_shake
        MissionType.BARCODE -> R.string.ring_mission_barcode
        MissionType.PHOTO -> R.string.ring_mission_photo
        MissionType.STEPS -> R.string.ring_mission_steps
        MissionType.TYPING -> R.string.ring_mission_typing
        MissionType.MEMORY -> R.string.ring_mission_memory
        MissionType.HANDWRITING -> R.string.ring_mission_handwriting
    },
)

@Composable
internal fun missionIcon(type: MissionType): ImageVector = when (type) {
    MissionType.MATH -> AppIcons.Math
    MissionType.SHAKE -> AppIcons.Shake
    MissionType.BARCODE -> AppIcons.QrCode
    MissionType.PHOTO -> AppIcons.Camera
    MissionType.STEPS -> AppIcons.Steps
    MissionType.TYPING -> AppIcons.Keyboard
    MissionType.MEMORY -> AppIcons.Memory
    MissionType.HANDWRITING -> AppIcons.Handwriting
}

/** "Math · Shake" (each type once, in order). */
@Composable
internal fun missionList(types: List<MissionType>): String {
    val separator = stringResource(R.string.ring_missions_separator)
    return types.distinct().map { missionName(it) }.joinToString(separator)
}

@Composable
@ReadOnlyComposable
internal fun weatherName(condition: WeatherCondition): String = stringResource(
    when (condition) {
        WeatherCondition.CLEAR -> R.string.ring_weather_clear
        WeatherCondition.PARTLY_CLOUDY -> R.string.ring_weather_partly_cloudy
        WeatherCondition.CLOUDY -> R.string.ring_weather_cloudy
        WeatherCondition.FOG -> R.string.ring_weather_fog
        WeatherCondition.DRIZZLE -> R.string.ring_weather_drizzle
        WeatherCondition.RAIN -> R.string.ring_weather_rain
        WeatherCondition.HEAVY_RAIN -> R.string.ring_weather_heavy_rain
        WeatherCondition.THUNDERSTORM -> R.string.ring_weather_thunderstorm
        WeatherCondition.SNOW -> R.string.ring_weather_snow
        WeatherCondition.UNKNOWN -> R.string.ring_weather_unknown
    },
)

@Composable
internal fun weatherIcon(condition: WeatherCondition, isDay: Boolean): ImageVector = when (condition) {
    WeatherCondition.CLEAR -> if (isDay) AppIcons.Sun else AppIcons.Night
    WeatherCondition.PARTLY_CLOUDY -> AppIcons.Cloudy
    WeatherCondition.CLOUDY, WeatherCondition.FOG -> AppIcons.Cloud
    WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> AppIcons.Rain
    WeatherCondition.THUNDERSTORM -> AppIcons.Thunderstorm
    WeatherCondition.SNOW -> AppIcons.Snow
    WeatherCondition.UNKNOWN -> AppIcons.Temperature
}

/** A temperature for display: [number] ("28", user's numerals), [shown] ("28°") and [spoken] ("28 degrees Celsius"). */
internal data class TemperatureText(val number: String, val shown: String, val spoken: String)

@Composable
internal fun temperature(celsius: Double, unit: TemperatureUnit): TemperatureText {
    val f = rememberUiFormatters()
    val number = f.time.number(WeatherMath.degrees(celsius, unit))
    val spoken = stringResource(if (unit == TemperatureUnit.FAHRENHEIT) R.string.ring_temperature_f_cd else R.string.ring_temperature_c_cd, number)
    return TemperatureText(number, stringResource(R.string.ring_temperature, number), spoken)
}

/** [count] in the user's numerals inside a plural string. */
@Composable
internal fun countString(id: Int, count: Int): String = pluralStringResource(id, count, rememberUiFormatters().time.number(count))

/** Thai is never letter-spaced or slanted (tone marks would drift; Thai fonts have no italics). */
internal fun TextStyle.forScript(text: String): TextStyle =
    if (text.any { it in '฀'..'๿' }) copy(letterSpacing = TextUnit.Unspecified, fontStyle = FontStyle.Normal) else this
