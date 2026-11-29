package io.github.tweeter042.alarmclock.feature.integrations.ui.weather

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSegmentedButtons
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.settings.LocationMode
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.permission.PermissionPrompts
import io.github.tweeter042.alarmclock.core.ui.permission.rememberPermissionRequester
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.feature.integrations.R
import io.github.tweeter042.alarmclock.feature.integrations.ui.FieldLabel
import io.github.tweeter042.alarmclock.feature.integrations.ui.Group
import io.github.tweeter042.alarmclock.feature.integrations.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.integrations.ui.HelpText
import io.github.tweeter042.alarmclock.feature.integrations.ui.IntegScaffold
import io.github.tweeter042.alarmclock.feature.integrations.ui.InfoCard
import io.github.tweeter042.alarmclock.feature.integrations.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.integrations.ui.degreesText
import io.github.tweeter042.alarmclock.feature.integrations.ui.groupContentPadding
import io.github.tweeter042.alarmclock.feature.integrations.ui.icon
import io.github.tweeter042.alarmclock.feature.integrations.ui.labelRes
import io.github.tweeter042.alarmclock.feature.integrations.ui.thaiSafe
import io.github.tweeter042.alarmclock.feature.integrations.ui.toneColor
import io.github.tweeter042.alarmclock.feature.integrations.weather.HourlyPoint
import io.github.tweeter042.alarmclock.feature.integrations.weather.OpenMeteoWeatherProvider
import io.github.tweeter042.alarmclock.feature.integrations.weather.WmoCodes

internal object WeatherTestTags {
    const val LIST = "integ_weather_list"
}

/** The callbacks of [WeatherSettingsScreen]. */
internal class WeatherActions(
    val onBack: () -> Unit = {},
    val onEnabled: (Boolean) -> Unit = {},
    val onMode: (LocationMode) -> Unit = {},
    val onUnit: (TemperatureUnit) -> Unit = {},
    val onQuery: (String) -> Unit = {},
    val onSearch: () -> Unit = {},
    val onClearSearch: () -> Unit = {},
    val onPlace: (PlaceResult) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onAllowLocation: () -> Unit = {},
)

@Composable
internal fun WeatherSettingsRoute(navController: NavHostController) {
    val clock = LocalUiClock.current
    val vm = appViewModel { graph ->
        WeatherSettingsViewModel(
            settings = graph.settings,
            weather = graph.weather,
            clock = clock,
            hourly = { (graph.weather as? OpenMeteoWeatherProvider)?.cachedHourly().orEmpty() },
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val requester = rememberPermissionRequester(listOf(Manifest.permission.ACCESS_COARSE_LOCATION)) { granted ->
        vm.onLocationPermissionResult(granted)
    }
    PermissionPrompts(
        requester,
        rationaleTitle = stringResource(R.string.integ_weather_permission_title),
        rationaleMessage = stringResource(R.string.integ_weather_permission_body),
        icon = AppIcons.Location,
    )
    WeatherSettingsScreen(
        state = state,
        locationGranted = requester.isGranted,
        actions = WeatherActions(
            onBack = { navController.popBackStack() },
            onEnabled = vm::setEnabled,
            onMode = vm::setMode,
            onUnit = vm::setUnit,
            onQuery = vm::onQueryChange,
            onSearch = vm::searchNow,
            onClearSearch = vm::clearSearch,
            onPlace = vm::choosePlace,
            onRefresh = { vm.refresh(force = true) },
            onAllowLocation = requester::request,
        ),
    )
}

@Composable
internal fun WeatherSettingsScreen(state: WeatherUiState, locationGranted: Boolean, actions: WeatherActions) {
    val f = rememberUiFormatters()
    val weather = state.settings.weather
    val unit = state.settings.region.temperatureUnit
    IntegScaffold(
        title = stringResource(R.string.integ_weather_title),
        onBack = actions.onBack,
        testTag = WeatherTestTags.LIST,
    ) {
        item(key = "now") { CurrentWeatherCard(state, locationGranted, f, actions) }
        if (weather.enabled && state.hourly.isNotEmpty()) {
            item(key = "hours") { NextHours(state.hourly, f) }
        }
        item(key = "general") {
            Group(title = stringResource(R.string.integ_weather_section_general)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.integ_weather_enabled),
                    summary = stringResource(R.string.integ_weather_enabled_summary),
                    checked = weather.enabled,
                    onCheckedChange = actions.onEnabled,
                    icon = AppIcons.Sun,
                )
            }
        }
        item(key = "location") {
            Group(
                title = stringResource(R.string.integ_weather_section_location),
                footer = if (weather.locationMode == LocationMode.DEVICE) stringResource(R.string.integ_weather_device_summary) else null,
            ) {
                AppSegmentedButtons(
                    options = listOf(stringResource(R.string.integ_weather_mode_device), stringResource(R.string.integ_weather_mode_manual)),
                    selectedIndex = if (weather.locationMode == LocationMode.DEVICE) 0 else 1,
                    onSelect = { actions.onMode(if (it == 0) LocationMode.DEVICE else LocationMode.MANUAL) },
                    icons = listOf(AppIcons.Location, AppIcons.Search),
                    modifier = Modifier.padding(groupContentPadding()),
                )
                when (weather.locationMode) {
                    LocationMode.DEVICE -> if (!locationGranted) {
                        GroupDivider()
                        AppListItem(
                            headline = stringResource(R.string.integ_weather_permission_title),
                            supporting = stringResource(R.string.integ_weather_permission_body),
                            leadingIcon = AppIcons.Lock,
                            trailing = {
                                AppButton(
                                    text = stringResource(R.string.integ_allow),
                                    onClick = actions.onAllowLocation,
                                    size = AppButtonSize.Small,
                                    variant = AppButtonVariant.Tonal,
                                )
                            },
                        )
                    }
                    LocationMode.MANUAL -> ManualPlace(state, actions)
                }
            }
        }
        item(key = "units") {
            Group(title = stringResource(R.string.integ_weather_section_units)) {
                FieldLabel(stringResource(R.string.integ_weather_unit))
                AppSegmentedButtons(
                    options = listOf(stringResource(R.string.integ_weather_unit_c), stringResource(R.string.integ_weather_unit_f)),
                    selectedIndex = if (unit == TemperatureUnit.CELSIUS) 0 else 1,
                    onSelect = { actions.onUnit(if (it == 0) TemperatureUnit.CELSIUS else TemperatureUnit.FAHRENHEIT) },
                    modifier = Modifier.padding(start = AppTheme.spacing.lg, end = AppTheme.spacing.lg, bottom = AppTheme.spacing.md),
                )
            }
        }
        item(key = "attribution") { HelpText(stringResource(R.string.integ_weather_attribution)) }
    }
}

@Composable
private fun CurrentWeatherCard(state: WeatherUiState, locationGranted: Boolean, f: UiFormatters, actions: WeatherActions) {
    val tokens = AppTheme.tokens
    val unit = state.settings.region.temperatureUnit
    val snapshot = state.snapshot
    val enabled = state.settings.weather.enabled
    AppCard(Modifier.fillMaxWidth(), variant = AppCardVariant.Emphasis) {
        when {
            !enabled -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Cloud, contentDescription = null, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.width(tokens.spacing.lg))
                    val text = stringResource(R.string.integ_weather_off_body)
                    Text(text, style = tokens.typography.bodyLarge.thaiSafe(text), color = LocalContentColor.current)
                }
            }
            snapshot == null -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Temperature, contentDescription = null, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.width(tokens.spacing.lg))
                    Column(Modifier.weight(1f)) {
                        val title = stringResource(R.string.integ_weather_no_data_title)
                        Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = LocalContentColor.current)
                        val body = stringResource(R.string.integ_weather_no_data_body)
                        Text(body, style = tokens.typography.bodyMedium.thaiSafe(body), color = LocalContentColor.current.copy(alpha = 0.85f))
                    }
                }
            }
            else -> SnapshotDetails(state, f)
        }
        if (enabled) {
            state.error?.let { error ->
                Spacer(Modifier.size(tokens.spacing.sm))
                val message = (error as? LocalizedError)?.let { stringResource(it.messageRes) } ?: stringResource(R.string.integ_error_server)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    Icon(AppIcons.Warning, contentDescription = null, tint = toneColor(StatusTone.WARNING), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(tokens.spacing.sm))
                    Text(message, style = tokens.typography.bodyMedium.thaiSafe(message), color = LocalContentColor.current)
                }
            }
            Spacer(Modifier.size(tokens.spacing.md))
            if (state.refreshing) AppLinearProgress(progress = null, modifier = Modifier.fillMaxWidth().padding(bottom = tokens.spacing.sm))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                val needsPermission = state.settings.weather.locationMode == LocationMode.DEVICE && !locationGranted
                AppButton(
                    text = stringResource(if (state.refreshing) R.string.integ_weather_refreshing else R.string.integ_weather_refresh),
                    onClick = if (needsPermission) actions.onAllowLocation else actions.onRefresh,
                    variant = AppButtonVariant.Tonal,
                    size = AppButtonSize.Small,
                    leadingIcon = AppIcons.Refresh,
                    enabled = !state.refreshing,
                )
            }
        }
    }
}

@Composable
private fun SnapshotDetails(state: WeatherUiState, f: UiFormatters) {
    val tokens = AppTheme.tokens
    val snapshot = state.snapshot ?: return
    val unit = state.settings.region.temperatureUnit
    val content = LocalContentColor.current
    val condition = stringResource(snapshot.condition.labelRes())
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Icon(snapshot.condition.icon(snapshot.isDay), contentDescription = condition, modifier = Modifier.size(56.dp))
        Spacer(Modifier.width(tokens.spacing.lg))
        Column(Modifier.weight(1f)) {
            Text(degreesText(snapshot.temperatureC, unit, f), style = tokens.typography.displaySmall, color = content)
            Text(condition, style = tokens.typography.titleMedium.thaiSafe(condition), color = content)
        }
    }
    Spacer(Modifier.size(tokens.spacing.sm))
    val lines = buildList {
        snapshot.apparentTemperatureC?.let { add(stringResource(R.string.integ_weather_feels_like, degreesText(it, unit, f))) }
        val high = snapshot.highC
        val low = snapshot.lowC
        if (high != null && low != null) add(stringResource(R.string.integ_weather_high_low, degreesText(high, unit, f), degreesText(low, unit, f)))
        snapshot.precipitationChance?.let {
            add(stringResource(R.string.integ_weather_rain_chance, stringResource(R.string.integ_percent, f.time.number(it))))
        }
    }
    lines.forEach { line -> Text(line, style = tokens.typography.bodyMedium.thaiSafe(line), color = content) }
    val now = rememberNow(60_000L)
    val place = snapshot.placeName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.integ_weather_your_location)
    val updated = stringResource(R.string.integ_updated_ago, f.duration.since((now - snapshot.fetchedAt).coerceAtLeast(0L)))
    val footer = stringResource(R.string.integ_dot_join, place, updated)
    Spacer(Modifier.size(tokens.spacing.xs))
    Text(footer, style = tokens.typography.bodySmall.thaiSafe(footer), color = content.copy(alpha = 0.8f))
}

@Composable
private fun NextHours(hours: List<HourlyPoint>, f: UiFormatters) {
    val tokens = AppTheme.tokens
    val zone = LocalUiClock.current.zone()
    Group(title = stringResource(R.string.integ_weather_next_hours)) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = tokens.spacing.lg, vertical = tokens.spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.lg),
        ) {
            items(hours, key = { it.startMillis }) { hour ->
                val condition = WmoCodes.condition(hour.weatherCode)
                val label = stringResource(condition.labelRes())
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
                    modifier = Modifier.widthIn(min = 56.dp).semantics(mergeDescendants = true) {},
                ) {
                    Text(f.time.time(hour.startMillis, zone), style = tokens.typography.labelMedium, color = tokens.colors.onSurfaceVariant)
                    Icon(condition.icon(), contentDescription = label, tint = tokens.colors.primary, modifier = Modifier.size(28.dp))
                    val rain = hour.precipitationChance?.let { stringResource(R.string.integ_percent, f.time.number(it)) } ?: "–"
                    Text(rain, style = tokens.typography.labelMedium, color = tokens.colors.onSurface)
                }
            }
        }
    }
}

@Composable
private fun ManualPlace(state: WeatherUiState, actions: WeatherActions) {
    val tokens = AppTheme.tokens
    val weather = state.settings.weather
    GroupDivider()
    AppListItem(
        headline = stringResource(R.string.integ_weather_place),
        supporting = weather.manualPlaceName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.integ_weather_place_none),
        leadingIcon = AppIcons.Location,
    )
    AppTextField(
        value = state.query,
        onValueChange = actions.onQuery,
        label = stringResource(R.string.integ_weather_search_label),
        placeholder = stringResource(R.string.integ_weather_search_placeholder),
        leadingIcon = AppIcons.Search,
        trailing = if (state.query.isNotEmpty()) {
            { AppIconButton(icon = AppIcons.Close, contentDescription = stringResource(R.string.integ_search_clear), onClick = actions.onClearSearch) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { actions.onSearch() }),
        errorText = state.searchError?.let { error -> (error as? LocalizedError)?.let { stringResource(it.messageRes) } },
        modifier = Modifier.fillMaxWidth().padding(groupContentPadding()),
    )
    if (state.searching) {
        AppLinearProgress(progress = null, modifier = Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.lg))
    }
    PlaceResults(state.results, state.searching, actions.onPlace)
}

/** Search results under a search field (shared with the location alarm editor). */
@Composable
internal fun PlaceResults(results: List<PlaceResult>?, searching: Boolean, onPick: (PlaceResult) -> Unit) {
    val list = results ?: return
    if (list.isEmpty() && !searching) {
        HelpText(stringResource(R.string.integ_search_none), Modifier.padding(bottom = AppTheme.spacing.sm))
        return
    }
    list.take(MAX_RESULTS).forEach { place ->
        val detail = listOfNotNull(place.admin, place.country).joinToString(stringResource(R.string.integ_list_separator)).ifEmpty { null }
        AppListItem(
            headline = place.name,
            supporting = detail,
            leadingIcon = AppIcons.Location,
            onClick = { onPick(place) },
        )
    }
}

private const val MAX_RESULTS = 8
