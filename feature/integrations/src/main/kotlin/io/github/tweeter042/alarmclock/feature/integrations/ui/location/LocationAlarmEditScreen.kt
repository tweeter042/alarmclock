package io.github.tweeter042.alarmclock.feature.integrations.ui.location

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppConfirmDialog
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSegmentedButtons
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSlider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.entity.GeofenceTrigger
import io.github.tweeter042.alarmclock.core.model.entity.LocationAlarm
import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.LocationAlarmEditRoute
import io.github.tweeter042.alarmclock.core.ui.picker.TimePickerSheet
import io.github.tweeter042.alarmclock.feature.integrations.R
import io.github.tweeter042.alarmclock.feature.integrations.location.LocationAlarmRules
import io.github.tweeter042.alarmclock.feature.integrations.ui.BottomActionBar
import io.github.tweeter042.alarmclock.feature.integrations.ui.FieldLabel
import io.github.tweeter042.alarmclock.feature.integrations.ui.Group
import io.github.tweeter042.alarmclock.feature.integrations.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.integrations.ui.HelpText
import io.github.tweeter042.alarmclock.feature.integrations.ui.InfoCard
import io.github.tweeter042.alarmclock.feature.integrations.ui.IntegScaffold
import io.github.tweeter042.alarmclock.feature.integrations.ui.OptionalTimeRow
import io.github.tweeter042.alarmclock.feature.integrations.ui.TemplatePickerSheet
import io.github.tweeter042.alarmclock.feature.integrations.ui.formatDistance
import io.github.tweeter042.alarmclock.feature.integrations.ui.groupContentPadding
import io.github.tweeter042.alarmclock.feature.integrations.ui.templateSummary
import io.github.tweeter042.alarmclock.feature.integrations.ui.weather.PlaceResults
import io.github.tweeter042.alarmclock.feature.integrations.weather.AndroidDeviceLocator
import io.github.tweeter042.alarmclock.feature.integrations.weather.GeocoderPlaceNamer
import kotlin.math.roundToInt

internal class LocationEditActions(
    val onBack: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onUpdate: ((LocationAlarm) -> LocationAlarm) -> Unit = {},
    val onPlaceName: (String) -> Unit = {},
    val onRadius: (Int) -> Unit = {},
    val onMapTap: (Double, Double) -> Unit = { _, _ -> },
    val onQuery: (String) -> Unit = {},
    val onSearch: () -> Unit = {},
    val onClearSearch: () -> Unit = {},
    val onPlace: (PlaceResult) -> Unit = {},
    val onUseCurrentLocation: () -> Unit = {},
    val onCopyTemplate: (Alarm) -> Unit = {},
    val onUseDefaults: () -> Unit = {},
)

@Composable
internal fun LocationAlarmEditRoute(route: LocationAlarmEditRoute, navController: NavHostController) {
    val graph = LocalAppGraph.current
    val context = LocalContext.current
    val vm: LocationAlarmEditViewModel = viewModel {
        val app = context.applicationContext
        LocationAlarmEditViewModel(
            alarmId = route.locationAlarmId,
            savedState = createSavedStateHandle(),
            repository = graph.locationAlarms,
            alarms = graph.alarms,
            settings = graph.settings,
            weather = graph.weather,
            locator = AndroidDeviceLocator(app),
            namer = GeocoderPlaceNamer(app),
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val permissions = rememberLocationPermissions(onChange = { })
    LaunchedEffect(vm) {
        vm.events.collect { navController.popBackStack() }
    }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = state.dirty) { confirmDiscard = true }
    LocationAlarmEditScreen(
        state = state,
        permissionsComplete = permissions.state.complete,
        actions = LocationEditActions(
            onBack = { if (state.dirty) confirmDiscard = true else navController.popBackStack() },
            onSave = vm::save,
            onDelete = vm::delete,
            onUpdate = vm::update,
            onPlaceName = vm::setPlaceName,
            onRadius = vm::setRadius,
            onMapTap = vm::moveTo,
            onQuery = vm::onQueryChange,
            onSearch = vm::searchNow,
            onClearSearch = vm::clearSearch,
            onPlace = vm::choosePlace,
            onUseCurrentLocation = { if (permissions.state.precise) vm.useCurrentLocation() else permissions.requestPrecise() },
            onCopyTemplate = vm::copyTemplateFrom,
            onUseDefaults = vm::useDefaults,
        ),
    )
    if (confirmDiscard) {
        AppConfirmDialog(
            title = stringResource(R.string.integ_discard_title),
            message = stringResource(R.string.integ_discard_message),
            confirmLabel = stringResource(R.string.integ_discard),
            dismissLabel = stringResource(R.string.integ_keep_editing),
            onConfirm = {
                confirmDiscard = false
                navController.popBackStack()
            },
            onDismiss = { confirmDiscard = false },
            destructive = true,
        )
    }
}

@Composable
internal fun LocationAlarmEditScreen(
    state: LocationEditUiState,
    permissionsComplete: Boolean,
    actions: LocationEditActions,
    map: LocationMapContent = { target, onTap, modifier -> OsmLocationMap(target, onTap, modifier) },
) {
    val f = rememberUiFormatters()
    val resources = LocalResources.current
    val tokens = AppTheme.tokens
    val alarm = state.alarm
    var pickFrom by rememberSaveable { mutableStateOf(false) }
    var pickUntil by rememberSaveable { mutableStateOf(false) }
    var pickTemplate by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    IntegScaffold(
        title = stringResource(if (state.isNew) R.string.integ_location_new_title else R.string.integ_location_edit_title),
        onBack = actions.onBack,
        testTag = LocationTestTags.EDIT,
        actions = {
            if (!state.isNew) {
                AppIconButton(icon = AppIcons.Delete, contentDescription = stringResource(R.string.integ_delete), onClick = { confirmDelete = true })
            }
        },
        bottomBar = {
            BottomActionBar {
                AppButton(
                    text = stringResource(R.string.integ_save),
                    onClick = actions.onSave,
                    size = AppButtonSize.Large,
                    leadingIcon = AppIcons.Check,
                    enabled = state.loaded && !state.saving,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) {
        if (!permissionsComplete) {
            item(key = "permission") {
                InfoCard(
                    title = stringResource(R.string.integ_location_setup_title),
                    body = stringResource(R.string.integ_location_need_permission),
                    icon = AppIcons.Warning,
                    variant = AppCardVariant.Outlined,
                )
            }
        }
        item(key = "map") {
            Column(Modifier.fillMaxWidth()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(MAP_HEIGHT)
                        .themedContainer(tokens.shapes.card, tokens.colors.surfaceVariant, null, ShadowSpec.None)
                        .clip(tokens.shapes.card),
                ) {
                    if (state.loaded) {
                        map(
                            MapTarget(alarm.latitude, alarm.longitude, LocationAlarmRules.clampRadius(alarm.radiusMeters), state.cameraVersion),
                            actions.onMapTap,
                            Modifier.fillMaxSize(),
                        )
                    }
                    AppIconButton(
                        icon = AppIcons.Location,
                        contentDescription = stringResource(R.string.integ_map_my_location),
                        onClick = actions.onUseCurrentLocation,
                        variant = AppIconButtonVariant.Filled,
                        enabled = !state.locating,
                        modifier = Modifier.align(Alignment.TopEnd).padding(tokens.spacing.sm),
                    )
                }
                if (state.locating) {
                    AppLinearProgress(progress = null, modifier = Modifier.fillMaxWidth().padding(top = tokens.spacing.xs))
                    HelpText(stringResource(R.string.integ_map_locating))
                } else if (state.locateFailed) {
                    HelpText(stringResource(R.string.integ_location_current_failed), color = tokens.colors.error)
                }
            }
        }
        item(key = "search") {
            Group(title = stringResource(R.string.integ_location_section_place)) {
                AppTextField(
                    value = state.query,
                    onValueChange = actions.onQuery,
                    label = stringResource(R.string.integ_location_search_label),
                    placeholder = stringResource(R.string.integ_location_search_placeholder),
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
                if (state.searching) AppLinearProgress(progress = null, modifier = Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.lg))
                PlaceResults(state.results, state.searching, actions.onPlace)
                GroupDivider()
                AppTextField(
                    value = alarm.placeName,
                    onValueChange = actions.onPlaceName,
                    label = stringResource(R.string.integ_location_place_name),
                    placeholder = stringResource(R.string.integ_location_place_placeholder),
                    leadingIcon = AppIcons.Location,
                    supportingText = stringResource(
                        R.string.integ_location_coordinates,
                        f.time.localize(String.format(java.util.Locale.ROOT, "%.5f", alarm.latitude)),
                        f.time.localize(String.format(java.util.Locale.ROOT, "%.5f", alarm.longitude)),
                    ),
                    modifier = Modifier.fillMaxWidth().padding(groupContentPadding()),
                )
            }
        }
        item(key = "basics") {
            Group(title = null) {
                SettingsSwitchRow(
                    title = stringResource(R.string.integ_location_enabled),
                    checked = alarm.enabled,
                    onCheckedChange = { on -> actions.onUpdate { it.copy(enabled = on) } },
                    icon = AppIcons.AlarmOn,
                )
                GroupDivider()
                AppTextField(
                    value = alarm.label,
                    onValueChange = { label -> actions.onUpdate { it.copy(label = label) } },
                    label = stringResource(R.string.integ_location_label),
                    placeholder = stringResource(R.string.integ_location_label_placeholder),
                    leadingIcon = AppIcons.Label,
                    modifier = Modifier.fillMaxWidth().padding(groupContentPadding()),
                )
            }
        }
        item(key = "ring") {
            Group(title = stringResource(R.string.integ_location_section_ring)) {
                FieldLabel(stringResource(R.string.integ_location_trigger))
                AppSegmentedButtons(
                    options = listOf(stringResource(R.string.integ_location_trigger_enter), stringResource(R.string.integ_location_trigger_exit)),
                    selectedIndex = if (alarm.trigger == GeofenceTrigger.ENTER) 0 else 1,
                    onSelect = { index -> actions.onUpdate { it.copy(trigger = if (index == 0) GeofenceTrigger.ENTER else GeofenceTrigger.EXIT) } },
                    modifier = Modifier.padding(start = tokens.spacing.lg, end = tokens.spacing.lg, bottom = tokens.spacing.sm),
                )
                GroupDivider()
                AppSlider(
                    value = LocationAlarmRules.clampRadius(alarm.radiusMeters).toFloat(),
                    onValueChange = { actions.onRadius(radiusStep(it)) },
                    valueRange = LocationAlarmRules.MIN_RADIUS_METERS.toFloat()..LocationAlarmRules.MAX_RADIUS_METERS.toFloat(),
                    steps = (LocationAlarmRules.MAX_RADIUS_METERS - LocationAlarmRules.MIN_RADIUS_METERS) / RADIUS_STEP - 1,
                    label = stringResource(R.string.integ_location_radius),
                    valueLabel = { formatDistance(radiusStep(it), f, resources) },
                    modifier = Modifier.fillMaxWidth().padding(groupContentPadding()),
                )
                GroupDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.integ_location_one_shot),
                    summary = stringResource(R.string.integ_location_one_shot_summary),
                    checked = alarm.oneShot,
                    onCheckedChange = { on -> actions.onUpdate { it.copy(oneShot = on) } },
                    icon = AppIcons.Repeat,
                )
            }
        }
        item(key = "window") {
            Group(title = stringResource(R.string.integ_location_window), footer = stringResource(R.string.integ_location_window_help)) {
                OptionalTimeRow(
                    title = stringResource(R.string.integ_location_from),
                    time = alarm.activeFrom,
                    emptyText = stringResource(R.string.integ_any_time),
                    formatters = f,
                    onPick = { pickFrom = true },
                    onClear = { actions.onUpdate { it.copy(activeFrom = null) } },
                )
                GroupDivider()
                OptionalTimeRow(
                    title = stringResource(R.string.integ_location_until),
                    time = alarm.activeTo,
                    emptyText = stringResource(R.string.integ_any_time),
                    formatters = f,
                    onPick = { pickUntil = true },
                    onClear = { actions.onUpdate { it.copy(activeTo = null) } },
                )
            }
        }
        item(key = "sound") {
            Group(title = stringResource(R.string.integ_section_sound)) {
                SettingsValueRow(
                    title = stringResource(R.string.integ_template_label),
                    value = if (state.usesDefaults) stringResource(R.string.integ_template_defaults) else templateSummary(alarm.template),
                    onClick = { pickTemplate = true },
                    icon = AppIcons.Music,
                )
            }
        }
    }

    if (pickFrom) {
        TimePickerSheet(
            initialTime = alarm.activeFrom ?: AlarmTime(7, 0),
            title = stringResource(R.string.integ_location_from),
            onConfirm = { time ->
                pickFrom = false
                actions.onUpdate { it.copy(activeFrom = time) }
            },
            onDismiss = { pickFrom = false },
        )
    }
    if (pickUntil) {
        TimePickerSheet(
            initialTime = alarm.activeTo ?: AlarmTime(9, 0),
            title = stringResource(R.string.integ_location_until),
            onConfirm = { time ->
                pickUntil = false
                actions.onUpdate { it.copy(activeTo = time) }
            },
            onDismiss = { pickUntil = false },
        )
    }
    if (pickTemplate) {
        TemplatePickerSheet(
            alarms = state.alarms,
            onPick = { picked ->
                pickTemplate = false
                actions.onCopyTemplate(picked)
            },
            onUseDefaults = {
                pickTemplate = false
                actions.onUseDefaults()
            },
            onDismiss = { pickTemplate = false },
        )
    }
    if (confirmDelete) {
        AppConfirmDialog(
            title = stringResource(R.string.integ_location_delete_title),
            message = stringResource(R.string.integ_location_delete_message),
            confirmLabel = stringResource(R.string.integ_delete),
            onConfirm = {
                confirmDelete = false
                actions.onDelete()
            },
            onDismiss = { confirmDelete = false },
            destructive = true,
            icon = AppIcons.Delete,
        )
    }
}

private val MAP_HEIGHT = 300.dp
private const val RADIUS_STEP = 100

private fun radiusStep(value: Float): Int = LocationAlarmRules.clampRadius((value / RADIUS_STEP).roundToInt() * RADIUS_STEP)
