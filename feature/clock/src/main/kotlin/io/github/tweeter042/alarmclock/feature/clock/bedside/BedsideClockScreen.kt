package io.github.tweeter042.alarmclock.feature.clock.bedside

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockDisplay
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSlider
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.BackgroundStyle
import io.github.tweeter042.alarmclock.core.designsystem.theme.LocalThemeTokens
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.ui.LocalAppSettings
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.clock.ClockTestTags
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.feature.clock.ui.ScaleToFit
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/** Callbacks of [BedsideClockScreen]. */
@Immutable
internal class BedsideActions(
    val onToggleControls: () -> Unit = {},
    val onBrightnessChange: (Float) -> Unit = {},
    val onRedTintChange: (Boolean) -> Unit = {},
    val onExit: () -> Unit = {},
)

/**
 * The night clock: a huge clock in the theme's face on pure black, the date, the next alarm and
 * the cached weather, everything dimmed (and optionally only red). The content moves a little
 * every minute against burn-in (instantly with reduce motion). Tapping shows the controls:
 * brightness, red night light and exit.
 *
 * Window effects (immersive, screen on, window brightness) belong to the destination.
 */
@Composable
internal fun BedsideClockScreen(
    state: BedsideUiState,
    controlsVisible: Boolean,
    actions: BedsideActions,
    modifier: Modifier = Modifier,
) {
    NightTheme {
        val toggleLabel = stringResource(if (controlsVisible) R.string.clock_bedside_hide_controls else R.string.clock_bedside_show_controls)
        val title = stringResource(R.string.clock_bedside_title)
        ThemedBackground(modifier.fillMaxSize().testTag(ClockTestTags.BEDSIDE).semantics { paneTitle = title }) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = toggleLabel,
                        onClick = actions.onToggleControls,
                    ),
            ) {
                val now = rememberNow(MINUTE)
                val motion = AppTheme.motion
                val density = LocalDensity.current
                // While the controls are shown the clock moves up into the space above them.
                var controlsHeight by remember { mutableIntStateOf(0) }
                val bottomSpace by animateDpAsState(
                    targetValue = if (controlsVisible) with(density) { controlsHeight.toDp() } else 0.dp,
                    animationSpec = motion.spec(),
                    label = "controlsSpace",
                )
                NightContent(
                    state = state,
                    nowMillis = now,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomSpace)
                        .burnInShift(now)
                        .redNightLight(state.prefs.redTint)
                        .alpha(BedsideMath.contentAlpha(state.prefs.brightness)),
                )
                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn(motion.fade()),
                    exit = fadeOut(motion.fade()),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    BedsideControls(state.prefs, actions, Modifier.onSizeChanged { controlsHeight = it.height })
                }
            }
        }
    }
}

/** The app theme in its dark palette over a pure-black page, whatever the theme's own background. */
@Composable
private fun NightTheme(content: @Composable () -> Unit) {
    val settings = LocalAppSettings.current
    AlarmClockTheme(appearance = settings.appearance, accessibility = settings.accessibility, forceDark = true) {
        val tokens = AppTheme.tokens
        CompositionLocalProvider(LocalThemeTokens provides tokens.copy(background = BackgroundStyle.PureBlack), content = content)
    }
}

@Composable
private fun NightContent(state: BedsideUiState, nowMillis: Long, modifier: Modifier) {
    val zone = rememberZone()
    BoxWithConstraints(modifier.padding(NIGHT_PADDING), contentAlignment = Alignment.Center) {
        val landscape = maxWidth > maxHeight
        val portraitClockHeight = maxHeight * 0.42f
        if (landscape) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxl)) {
                NightClock(nowMillis, zone, Modifier.weight(1.5f).fillMaxHeight(0.72f))
                NightInfo(state, nowMillis, zone, Alignment.Start, Modifier.weight(1f))
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                NightClock(nowMillis, zone, Modifier.fillMaxWidth().heightIn(max = portraitClockHeight))
                Spacer(Modifier.height(AppTheme.spacing.xl))
                NightInfo(state, nowMillis, zone, Alignment.CenterHorizontally, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun NightClock(nowMillis: Long, zone: ZoneId, modifier: Modifier) {
    val formatters = rememberUiFormatters()
    val time = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalTime()
    Box(modifier, contentAlignment = Alignment.Center) {
        ScaleToFit(maxScale = MAX_CLOCK_SCALE) {
            ClockDisplay(time = time, use24h = formatters.time.use24h, numerals = LocalRegionSettings.current.numerals, size = ClockSize.Hero)
        }
    }
}

@Composable
private fun NightInfo(state: BedsideUiState, nowMillis: Long, zone: ZoneId, alignment: Alignment.Horizontal, modifier: Modifier) {
    val formatters = rememberUiFormatters()
    val settings = LocalAppSettings.current
    val c = AppTheme.colors
    val textAlign = if (alignment == Alignment.Start) TextAlign.Start else TextAlign.Center
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    Column(modifier, horizontalAlignment = alignment, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)) {
        Text(
            text = formatters.time.dateLong(today, withYear = false),
            style = AppTheme.typography.headlineSmall,
            color = c.onBackground,
            textAlign = textAlign,
        )
        NightLine(AppIcons.Alarm, nextAlarmText(state.nextAlarm, nowMillis, zone))
        val weather = BedsideMath.visibleWeather(state.weather, settings.weather.enabled, nowMillis)
        if (weather != null) WeatherLine(weather, settings.region.temperatureUnit)
    }
}

@Composable
private fun nextAlarmText(next: NextAlarm?, nowMillis: Long, zone: ZoneId): String {
    if (next == null || next.triggerAt <= nowMillis) return stringResource(R.string.clock_bedside_no_alarm)
    val formatters = rememberUiFormatters()
    val time = if (BedsideMath.isWithinDay(next.triggerAt, nowMillis)) {
        formatters.time.time(next.triggerAt, zone)
    } else {
        formatters.time.dayAndTime(next.triggerAt, zone, nowMillis)
    }
    return stringResource(R.string.clock_bedside_next_alarm, time)
}

@Composable
private fun NightLine(icon: ImageVector, text: String, spoken: String = text) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clearAndSetSemantics { contentDescription = spoken }) {
        Icon(icon, contentDescription = null, tint = AppTheme.colors.onSurfaceVariant, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(AppTheme.spacing.sm))
        Text(text, style = AppTheme.typography.titleMedium, color = AppTheme.colors.onSurfaceVariant)
    }
}

@Composable
private fun WeatherLine(weather: WeatherSnapshot, unit: TemperatureUnit) {
    val formatters = rememberUiFormatters()
    val degrees = formatters.time.number(BedsideMath.degrees(weather.temperatureC, unit))
    val name = weatherName(weather.condition)
    val temperature = stringResource(R.string.clock_temperature, degrees)
    val spoken = stringResource(
        if (unit == TemperatureUnit.CELSIUS) R.string.clock_temperature_c_cd else R.string.clock_temperature_f_cd,
        degrees,
    ) + ", " + name
    NightLine(weatherIcon(weather.condition, weather.isDay), stringResource(R.string.clock_world_zone_line, temperature, name), spoken)
}

@Composable
private fun BedsideControls(prefs: BedsidePrefs, actions: BedsideActions, modifier: Modifier = Modifier) {
    val spacing = AppTheme.spacing
    val formatters = rememberUiFormatters()
    val resources = LocalResources.current
    AppCard(
        modifier = modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .padding(spacing.lg)
            .testTag(ClockTestTags.BEDSIDE_CONTROLS),
    ) {
        AppSlider(
            value = prefs.brightness,
            onValueChange = actions.onBrightnessChange,
            valueRange = BedsideMath.MIN_BRIGHTNESS..1f,
            label = stringResource(R.string.clock_bedside_brightness),
            valueLabel = { resources.getString(R.string.clock_bedside_percent, formatters.time.number((it * 100).roundToInt())) },
        )
        Spacer(Modifier.height(spacing.sm))
        SettingsSwitchRow(
            title = stringResource(R.string.clock_bedside_red_tint),
            summary = stringResource(R.string.clock_bedside_red_tint_summary),
            checked = prefs.redTint,
            onCheckedChange = actions.onRedTintChange,
            icon = AppIcons.Night,
        )
        Spacer(Modifier.height(spacing.sm))
        AppButton(
            text = stringResource(R.string.clock_bedside_exit),
            onClick = actions.onExit,
            variant = AppButtonVariant.Secondary,
            leadingIcon = AppIcons.Close,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Moves the content to the burn-in spot of the current minute (animated unless motion is reduced). */
@Composable
private fun Modifier.burnInShift(nowMillis: Long): Modifier {
    val density = LocalDensity.current
    val motion = AppTheme.motion
    val (fx, fy) = BurnInShift.fraction(nowMillis)
    val target = with(density) { IntOffset((fx * MAX_SHIFT_X.toPx()).roundToInt(), (fy * MAX_SHIFT_Y.toPx()).roundToInt()) }
    val offset by animateIntOffsetAsState(target, if (motion.reduceMotion) snap() else tween(SHIFT_MILLIS), label = "burnIn")
    return offset { offset }
}

/**
 * Red night light: the content is drawn through a colour matrix that keeps only its brightness,
 * in the red channel (black stays black), so the theme's face and layout stay as they are.
 */
private fun Modifier.redNightLight(enabled: Boolean): Modifier {
    if (!enabled) return this
    val paint = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix(RED_ONLY)) }
    return drawWithContent {
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
            drawContent()
            canvas.restore()
        }
    }
}

@Composable
private fun weatherName(condition: WeatherCondition): String = stringResource(
    when (condition) {
        WeatherCondition.CLEAR -> R.string.clock_weather_clear
        WeatherCondition.PARTLY_CLOUDY -> R.string.clock_weather_partly_cloudy
        WeatherCondition.CLOUDY -> R.string.clock_weather_cloudy
        WeatherCondition.FOG -> R.string.clock_weather_fog
        WeatherCondition.DRIZZLE -> R.string.clock_weather_drizzle
        WeatherCondition.RAIN -> R.string.clock_weather_rain
        WeatherCondition.HEAVY_RAIN -> R.string.clock_weather_heavy_rain
        WeatherCondition.THUNDERSTORM -> R.string.clock_weather_thunderstorm
        WeatherCondition.SNOW -> R.string.clock_weather_snow
        WeatherCondition.UNKNOWN -> R.string.clock_weather_unknown
    },
)

@Composable
private fun weatherIcon(condition: WeatherCondition, isDay: Boolean): ImageVector = when (condition) {
    WeatherCondition.CLEAR -> if (isDay) AppIcons.Sun else AppIcons.Night
    WeatherCondition.PARTLY_CLOUDY -> AppIcons.Cloudy
    WeatherCondition.CLOUDY, WeatherCondition.FOG -> AppIcons.Cloud
    WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> AppIcons.Rain
    WeatherCondition.THUNDERSTORM -> AppIcons.Thunderstorm
    WeatherCondition.SNOW -> AppIcons.Snow
    WeatherCondition.UNKNOWN -> AppIcons.Temperature
}

/** Luminance (Rec. 601) into red, nothing into green and blue, alpha unchanged. */
private val RED_ONLY = floatArrayOf(
    0.30f, 0.59f, 0.11f, 0f, 0f,
    0f, 0f, 0f, 0f, 0f,
    0f, 0f, 0f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f,
)

private const val MINUTE = 60_000L
private const val SHIFT_MILLIS = 1_600
private const val MAX_CLOCK_SCALE = 2.6f
private val MAX_SHIFT_X = 14.dp
private val MAX_SHIFT_Y = 20.dp
private val NIGHT_PADDING = 32.dp
