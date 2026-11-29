package io.github.tweeter042.alarmclock.feature.connected.ui.pickers

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCheckbox
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsAccount
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsCommands
import io.github.tweeter042.alarmclock.feature.connected.ui.common.BodyText
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ButtonRow
import io.github.tweeter042.alarmclock.feature.connected.ui.common.HelpText
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Load
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.capabilitySummary
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.errorText

/** The SmartThings device picker (behind the frozen [io.github.tweeter042.alarmclock.feature.connected.SmartThingsDevicePicker]). */
@Composable
internal fun DevicePickerImpl(
    selectedDeviceIds: List<String>,
    requiredCapability: String,
    onChange: (List<String>) -> Unit,
    onOpenSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val home = LocalAppGraph.current.smartHome
    val configured by home.isConfigured.collectAsStateWithLifecycle(initialValue = null)
    val catalog = rememberDeviceCatalog(home)
    var open by rememberSaveable { mutableStateOf(false) }
    val f = rememberUiFormatters()
    LaunchedEffect(configured, selectedDeviceIds.isEmpty()) { if (configured == true && selectedDeviceIds.isNotEmpty()) catalog.load() }
    when (configured) {
        null -> PickerField(AppIcons.Lightbulb, stringResource(R.string.conn_picker_checking), null, onClick = {}, modifier = modifier)
        false -> SetupField(modifier, onOpenSetup, hint = stringResource(R.string.conn_picker_device_setup_hint))
        true -> {
            val known = catalog.state.valueOrNull.orEmpty().associateBy { it.id }
            val names = selectedDeviceIds.mapNotNull { known[it]?.name }
            PickerField(
                icon = AppIcons.Lightbulb,
                value = if (selectedDeviceIds.isEmpty()) {
                    stringResource(R.string.conn_picker_no_devices)
                } else {
                    pluralStringResource(R.plurals.conn_picker_devices_selected, selectedDeviceIds.size, f.time.number(selectedDeviceIds.size))
                },
                hint = if (names.isNotEmpty()) names.joinToString(stringResource(R.string.conn_list_separator)) else stringResource(R.string.conn_picker_device_hint),
                onClick = {
                    open = true
                    catalog.load()
                },
                onClickLabel = stringResource(R.string.conn_picker_device_title),
                modifier = modifier,
            )
        }
    }
    if (open) {
        AppBottomSheet(onDismissRequest = { open = false }, title = stringResource(R.string.conn_picker_device_title)) {
            DevicePickerSheetContent(
                load = catalog.state,
                initialSelection = selectedDeviceIds,
                requiredCapability = requiredCapability,
                onRetry = { catalog.load(force = true) },
                onDone = { ids ->
                    open = false
                    if (ids != selectedDeviceIds) onChange(ids)
                },
            )
        }
    }
}

@Composable
private fun rememberDeviceCatalog(home: SmartHomeController): CatalogState<SmartDevice> {
    val account = home as? SmartThingsAccount
    return rememberCatalog(
        key = home,
        initial = { account?.cachedDevices() },
        loader = { force -> account?.devices(force) ?: home.devices() },
    )
}

/** Devices with [requiredCapability], grouped by room, as checkboxes; Done returns the selection. */
@Composable
internal fun ColumnScope.DevicePickerSheetContent(
    load: Load<List<SmartDevice>>,
    initialSelection: List<String>,
    requiredCapability: String,
    onRetry: () -> Unit,
    onDone: (List<String>) -> Unit,
) {
    var selection by rememberSaveable { mutableStateOf(initialSelection) }
    val noRoom = stringResource(R.string.conn_st_no_room)
    HelpText(
        stringResource(
            if (requiredCapability == SmartThingsCommands.SWITCH_LEVEL) R.string.conn_picker_device_dimmable_only else R.string.conn_picker_device_capable_only,
        ),
    )
    Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
        when (load) {
            Load.Idle, Load.Loading -> LoadingState(message = stringResource(R.string.conn_st_loading_devices))
            is Load.Failed -> {
                BodyText(errorText(load.error))
                ButtonRow {
                    AppButton(stringResource(R.string.conn_retry), onClick = onRetry, variant = AppButtonVariant.Tonal, size = AppButtonSize.Small, leadingIcon = AppIcons.Refresh)
                }
            }
            is Load.Ready -> {
                val capable = load.value.filter { requiredCapability.isBlank() || requiredCapability in it.capabilities }
                val missing = selection.filter { id -> load.value.none { it.id == id } }
                if (capable.isEmpty() && missing.isEmpty()) {
                    BodyText(stringResource(R.string.conn_picker_device_none))
                }
                capable.groupBy { it.roomName ?: noRoom }.forEach { (room, devices) ->
                    SectionHeader(room)
                    devices.forEach { device ->
                        val checked = device.id in selection
                        AppListItem(
                            headline = device.name,
                            supporting = capabilitySummary(device.capabilities).ifBlank { null },
                            leading = { AppCheckbox(checked = checked, onCheckedChange = null) },
                            modifier = Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = { on ->
                                selection = if (on) selection + device.id else selection - device.id
                            }),
                        )
                    }
                }
                if (missing.isNotEmpty()) {
                    SectionHeader(stringResource(R.string.conn_picker_device_missing_section))
                    missing.forEach { id ->
                        AppListItem(
                            headline = stringResource(R.string.conn_picker_device_missing),
                            supporting = stringResource(R.string.conn_picker_device_missing_hint),
                            leading = { AppCheckbox(checked = true, onCheckedChange = null) },
                            modifier = Modifier.toggleable(value = true, role = Role.Checkbox, onValueChange = { selection = selection - id }),
                        )
                    }
                }
            }
        }
    }
    ButtonRow {
        AppButton(text = stringResource(R.string.conn_done), onClick = { onDone(selection) }, leadingIcon = AppIcons.Check)
        if (selection.isNotEmpty()) {
            AppButton(text = stringResource(R.string.conn_picker_clear), onClick = { selection = emptyList() }, variant = AppButtonVariant.Text)
        }
    }
}
