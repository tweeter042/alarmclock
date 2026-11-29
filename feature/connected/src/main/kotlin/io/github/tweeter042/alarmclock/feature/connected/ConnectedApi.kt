package io.github.tweeter042.alarmclock.feature.connected

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.feature.connected.ui.pickers.DevicePickerImpl
import io.github.tweeter042.alarmclock.feature.connected.ui.pickers.MusicPickerImpl
import io.github.tweeter042.alarmclock.feature.connected.ui.pickers.ScenePickerImpl

/*
 * PUBLIC API of :feature:connected used by other modules. Signatures are FROZEN.
 *
 * Each picker is a compact field (current choice + hint) that opens a bottom sheet. They read
 * `LocalAppGraph` (smartHome / music), so they work anywhere inside `AlarmClockAppRoot`.
 */

/** Pick a SmartThings scene (or none). Shows a "Set up SmartThings" link if not configured. */
@Composable
fun SmartThingsScenePicker(
    selectedSceneId: String?,
    onSelected: (SmartScene?) -> Unit,
    onOpenSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ScenePickerImpl(selectedSceneId, onSelected, onOpenSetup, modifier)
}

/**
 * Pick SmartThings devices that have [requiredCapability] (e.g. "switchLevel" for sunrise lights).
 */
@Composable
fun SmartThingsDevicePicker(
    selectedDeviceIds: List<String>,
    requiredCapability: String,
    onChange: (List<String>) -> Unit,
    onOpenSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DevicePickerImpl(selectedDeviceIds, requiredCapability, onChange, onOpenSetup, modifier)
}

/** Pick an installed music app (+ optional playlist link) to open after dismissing. */
@Composable
fun MusicAppPicker(
    selected: OpenAppTarget?,
    onSelected: (OpenAppTarget?) -> Unit,
    modifier: Modifier = Modifier,
) {
    MusicPickerImpl(selected, onSelected, modifier)
}
