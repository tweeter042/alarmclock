package io.github.tweeter042.alarmclock.feature.integrations.ui.location

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFab
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSwitch
import io.github.tweeter042.alarmclock.core.designsystem.component.EmptyState
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.model.entity.GeofenceTrigger
import io.github.tweeter042.alarmclock.core.model.entity.LocationAlarm
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.LocationAlarmEditRoute
import io.github.tweeter042.alarmclock.core.ui.permission.PermissionPrompts
import io.github.tweeter042.alarmclock.core.ui.permission.rememberPermissionRequester
import io.github.tweeter042.alarmclock.feature.integrations.R
import io.github.tweeter042.alarmclock.feature.integrations.location.GeofenceRegistrar
import io.github.tweeter042.alarmclock.feature.integrations.location.GeofenceState
import io.github.tweeter042.alarmclock.feature.integrations.location.GeofenceStatus
import io.github.tweeter042.alarmclock.feature.integrations.location.LocationAlarmState
import io.github.tweeter042.alarmclock.feature.integrations.location.LocationPermissions
import io.github.tweeter042.alarmclock.feature.integrations.ui.IntegScaffold
import io.github.tweeter042.alarmclock.feature.integrations.ui.StatusLine
import io.github.tweeter042.alarmclock.feature.integrations.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.integrations.ui.distanceText
import io.github.tweeter042.alarmclock.feature.integrations.ui.thaiSafe
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.timeWindowText
import io.github.tweeter042.alarmclock.feature.integrations.ui.rememberFabExpanded
import io.github.tweeter042.alarmclock.feature.integrations.ui.toneColor

internal object LocationTestTags {
    const val LIST = "integ_location_list"
    const val EDIT = "integ_location_edit"
}

/** Where the location permissions stand (fine → background → location on, in that order). */
internal data class LocationPermissionState(val precise: Boolean, val background: Boolean, val locationOn: Boolean) {
    val complete: Boolean get() = precise && background && locationOn
}

internal class LocationAlarmsActions(
    val onBack: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onOpen: (LocationAlarm) -> Unit = {},
    val onToggle: (LocationAlarm, Boolean) -> Unit = { _, _ -> },
    val onAllowPrecise: () -> Unit = {},
    val onAllowBackground: () -> Unit = {},
    val onLocationSettings: () -> Unit = {},
)

/** Opens the system location switch page. */
internal fun Context.openLocationSettings() {
    try {
        startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        runCatching { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** The location permissions and how to ask for each, in order (see [rememberLocationPermissions]). */
internal class LocationPermissionController(
    val state: LocationPermissionState,
    val requestPrecise: () -> Unit,
    val requestBackground: () -> Unit,
    val openLocationSettings: () -> Unit,
)

private class LastSeen(var value: LocationPermissionState? = null)

/**
 * The step-by-step location permission flow: precise location first, "Allow all the time" only
 * once that is granted (Android ignores a background request before), then the location switch.
 * [onChange] runs whenever any of them changed (also when granted in the system settings).
 */
@Composable
internal fun rememberLocationPermissions(onChange: () -> Unit): LocationPermissionController {
    val context = LocalContext.current
    val precise = rememberPermissionRequester(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    val background = rememberPermissionRequester(listOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
    PermissionPrompts(
        precise,
        rationaleTitle = stringResource(R.string.integ_location_step_precise),
        rationaleMessage = stringResource(R.string.integ_location_step_precise_body),
        icon = AppIcons.Location,
    )
    PermissionPrompts(
        background,
        rationaleTitle = stringResource(R.string.integ_location_step_background),
        rationaleMessage = stringResource(R.string.integ_location_step_background_body),
        icon = AppIcons.Location,
    )
    var locationOn by remember { mutableStateOf(LocationPermissions.isLocationEnabled(context)) }
    LifecycleResumeEffect(context) {
        locationOn = LocationPermissions.isLocationEnabled(context)
        onPauseOrDispose { }
    }
    val state = LocationPermissionState(precise = precise.isGranted, background = background.isGranted, locationOn = locationOn)
    val currentOnChange by rememberUpdatedState(onChange)
    val lastSeen = remember { LastSeen() }
    LaunchedEffect(state) {
        val before = lastSeen.value
        lastSeen.value = state
        if (before != null && before != state) currentOnChange()
    }
    return LocationPermissionController(
        state = state,
        requestPrecise = precise::request,
        requestBackground = { if (precise.isGranted) background.request() else precise.request() },
        openLocationSettings = { context.openLocationSettings() },
    )
}

@Composable
internal fun LocationAlarmsRoute(navController: NavHostController) {
    val context = LocalContext.current
    val vm = appViewModel { graph ->
        val app = context.applicationContext
        LocationAlarmsViewModel(
            repository = graph.locationAlarms,
            status = LocationAlarmState(app).observeStatus(),
            sync = { reason -> GeofenceRegistrar.create(app, graph.locationAlarms).sync(reason) },
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val permissions = rememberLocationPermissions(onChange = { vm.resync("permissions changed") })
    LocationAlarmsScreen(
        state = state,
        permissions = permissions.state,
        actions = LocationAlarmsActions(
            onBack = { navController.popBackStack() },
            onAdd = { navController.navigate(LocationAlarmEditRoute(0L)) },
            onOpen = { navController.navigate(LocationAlarmEditRoute(it.id)) },
            onToggle = vm::setEnabled,
            onAllowPrecise = permissions.requestPrecise,
            onAllowBackground = permissions.requestBackground,
            onLocationSettings = permissions.openLocationSettings,
        ),
    )
}

@Composable
internal fun LocationAlarmsScreen(state: LocationAlarmsUiState, permissions: LocationPermissionState, actions: LocationAlarmsActions) {
    val f = rememberUiFormatters()
    val listState = rememberLazyListState()
    IntegScaffold(
        title = stringResource(R.string.integ_location_title),
        onBack = actions.onBack,
        testTag = LocationTestTags.LIST,
        listState = listState,
        floatingActionButton = {
            if (state.alarms.isNotEmpty()) {
                AppFab(
                    icon = AppIcons.Add,
                    contentDescription = stringResource(R.string.integ_location_add),
                    onClick = actions.onAdd,
                    text = stringResource(R.string.integ_location_add),
                    expanded = rememberFabExpanded(listState),
                )
            }
        },
    ) {
        if (!permissions.complete) {
            item(key = "setup") { PermissionSetupCard(permissions, actions) }
        } else if (state.alarms.isNotEmpty()) {
            item(key = "status") { GeofenceStatusCard(state.status, state.alarms) }
        }
        if (state.loaded && state.alarms.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = AppIcons.Location,
                    title = stringResource(R.string.integ_location_empty_title),
                    body = stringResource(R.string.integ_location_empty_body),
                    actionLabel = stringResource(R.string.integ_location_add),
                    onAction = actions.onAdd,
                )
            }
        }
        items(state.alarms, key = { it.id }) { alarm -> LocationAlarmCard(alarm, f, actions) }
    }
}

@Composable
private fun GeofenceStatusCard(status: GeofenceStatus, alarms: List<LocationAlarm>) {
    val f = rememberUiFormatters()
    val enabled = alarms.count { it.enabled }
    val (text, tone) = when {
        enabled == 0 -> stringResource(R.string.integ_location_status_idle) to StatusTone.NEUTRAL
        status.state == GeofenceState.LOCATION_OFF -> stringResource(R.string.integ_location_status_off) to StatusTone.ERROR
        status.state == GeofenceState.ERROR -> stringResource(R.string.integ_location_status_error, (status.errorCode ?: 0).toString()) to StatusTone.WARNING
        status.state == GeofenceState.NEEDS_PERMISSION -> stringResource(R.string.integ_location_status_permission) to StatusTone.WARNING
        // The count in the user's numerals (the plural takes an Int: localize the result).
        else -> f.time.localize(pluralStringResource(R.plurals.integ_location_status_active, enabled, enabled)) to StatusTone.GOOD
    }
    AppCard(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = AppTheme.spacing.xs)) {
        StatusLine(text, tone)
    }
}

@Composable
private fun PermissionSetupCard(permissions: LocationPermissionState, actions: LocationAlarmsActions) {
    val tokens = AppTheme.tokens
    AppCard(Modifier.fillMaxWidth(), variant = AppCardVariant.Emphasis) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Location, contentDescription = null, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(tokens.spacing.md))
            val title = stringResource(R.string.integ_location_setup_title)
            Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = LocalContentColor.current)
        }
        Spacer(Modifier.size(tokens.spacing.xs))
        val body = stringResource(R.string.integ_location_setup_body)
        Text(body, style = tokens.typography.bodyMedium.thaiSafe(body), color = LocalContentColor.current.copy(alpha = 0.85f))
        Spacer(Modifier.size(tokens.spacing.md))
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
            PermissionStep(
                number = 1,
                title = stringResource(R.string.integ_location_step_precise),
                body = stringResource(R.string.integ_location_step_precise_body),
                done = permissions.precise,
                enabled = true,
                actionLabel = stringResource(R.string.integ_allow),
                onAction = actions.onAllowPrecise,
            )
            PermissionStep(
                number = 2,
                title = stringResource(R.string.integ_location_step_background),
                body = stringResource(R.string.integ_location_step_background_body),
                done = permissions.background,
                enabled = permissions.precise,
                actionLabel = stringResource(R.string.integ_open_settings),
                onAction = actions.onAllowBackground,
            )
            if (!permissions.locationOn) {
                PermissionStep(
                    number = 3,
                    title = stringResource(R.string.integ_location_step_location_on),
                    body = stringResource(R.string.integ_location_step_location_on_body),
                    done = false,
                    enabled = true,
                    actionLabel = stringResource(R.string.integ_open_settings),
                    onAction = actions.onLocationSettings,
                )
            }
        }
    }
}

@Composable
private fun PermissionStep(
    number: Int,
    title: String,
    body: String,
    done: Boolean,
    enabled: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val tokens = AppTheme.tokens
    val f = rememberUiFormatters()
    val content = LocalContentColor.current
    val alpha = if (enabled || done) 1f else 0.55f
    Row(verticalAlignment = Alignment.Top) {
        // Grows with the font size (200 %) instead of clipping the step number.
        Box(Modifier.defaultMinSize(minWidth = 32.dp, minHeight = 32.dp).semantics(mergeDescendants = true) {}, contentAlignment = Alignment.Center) {
            if (done) {
                Icon(AppIcons.CheckCircle, contentDescription = stringResource(R.string.integ_step_done), tint = toneColor(StatusTone.GOOD), modifier = Modifier.size(28.dp))
            } else {
                val label = stringResource(R.string.integ_step_number, f.time.number(number))
                Box(
                    Modifier
                        .defaultMinSize(minWidth = 28.dp, minHeight = 28.dp)
                        .themedContainer(tokens.shapes.badge, SolidColor(tokens.colors.primary.copy(alpha = alpha)), null, ShadowSpec.None)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .semantics(mergeDescendants = true) { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(f.time.number(number), style = tokens.typography.labelLarge, color = tokens.colors.onPrimary)
                }
            }
        }
        Spacer(Modifier.width(tokens.spacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = tokens.typography.titleSmall.thaiSafe(title), color = content.copy(alpha = alpha))
            Text(body, style = tokens.typography.bodySmall.thaiSafe(body), color = content.copy(alpha = 0.85f * alpha))
            if (!done) {
                Spacer(Modifier.size(tokens.spacing.sm))
                AppButton(
                    text = actionLabel,
                    onClick = onAction,
                    enabled = enabled,
                    size = AppButtonSize.Small,
                    variant = if (enabled) AppButtonVariant.Primary else AppButtonVariant.Secondary,
                )
            }
        }
    }
}

@Composable
private fun LocationAlarmCard(alarm: LocationAlarm, f: UiFormatters, actions: LocationAlarmsActions) {
    val tokens = AppTheme.tokens
    val title = alarm.label.trim().ifEmpty { alarm.placeName.trim() }.ifEmpty { stringResource(R.string.integ_location_untitled) }
    AppCard(onClick = { actions.onOpen(alarm) }, modifier = Modifier.fillMaxWidth(), onClickLabel = title) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LeadingIcon(AppIcons.Location, enabled = alarm.enabled)
            Spacer(Modifier.width(tokens.spacing.lg))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
                Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = tokens.colors.onSurface)
                alarm.placeName.trim().takeIf { it.isNotEmpty() && it != title }?.let { place ->
                    Text(place, style = tokens.typography.bodyMedium.thaiSafe(place), color = tokens.colors.onSurfaceVariant, maxLines = 1)
                }
                locationSummaryLines(alarm, f).forEach { line ->
                    Text(line, style = tokens.typography.bodyMedium.thaiSafe(line), color = tokens.colors.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(tokens.spacing.md))
            AppSwitch(checked = alarm.enabled, onCheckedChange = { actions.onToggle(alarm, it) })
        }
    }
}

/** "When I arrive · 500 m · Once" and the active hours, if any. */
@Composable
internal fun locationSummaryLines(alarm: LocationAlarm, f: UiFormatters): List<String> {
    val trigger = stringResource(if (alarm.trigger == GeofenceTrigger.ENTER) R.string.integ_location_trigger_enter else R.string.integ_location_trigger_exit)
    var first = stringResource(R.string.integ_dot_join, trigger, distanceText(alarm.radiusMeters, f))
    if (alarm.oneShot) first = stringResource(R.string.integ_dot_join, first, stringResource(R.string.integ_location_once))
    return listOfNotNull(first, timeWindowText(alarm.activeFrom, alarm.activeTo, f))
}
