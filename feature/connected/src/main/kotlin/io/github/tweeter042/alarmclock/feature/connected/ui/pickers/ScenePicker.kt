package io.github.tweeter042.alarmclock.feature.connected.ui.pickers

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsAccount
import io.github.tweeter042.alarmclock.feature.connected.ui.common.BodyText
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ButtonRow
import io.github.tweeter042.alarmclock.feature.connected.ui.common.GroupDivider
import io.github.tweeter042.alarmclock.feature.connected.ui.common.HelpText
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Load
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.errorText
import kotlinx.coroutines.launch

/** The SmartThings scene picker (behind the frozen [io.github.tweeter042.alarmclock.feature.connected.SmartThingsScenePicker]). */
@Composable
internal fun ScenePickerImpl(
    selectedSceneId: String?,
    onSelected: (SmartScene?) -> Unit,
    onOpenSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val home = LocalAppGraph.current.smartHome
    val configured by home.isConfigured.collectAsStateWithLifecycle(initialValue = null)
    val catalog = rememberSceneCatalog(home)
    var open by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(configured, selectedSceneId) { if (configured == true && selectedSceneId != null) catalog.load() }
    when (configured) {
        null -> PickerField(AppIcons.Sparkle, stringResource(R.string.conn_picker_checking), null, onClick = {}, modifier = modifier)
        false -> SetupField(modifier, onOpenSetup, hint = stringResource(R.string.conn_picker_scene_setup_hint))
        true -> {
            val selectedName = selectedSceneId?.let { id -> catalog.state.valueOrNull?.firstOrNull { it.id == id }?.name }
            PickerField(
                icon = AppIcons.Sparkle,
                value = when {
                    selectedSceneId == null -> stringResource(R.string.conn_picker_no_scene)
                    selectedName != null -> selectedName
                    else -> stringResource(R.string.conn_picker_scene_selected)
                },
                hint = stringResource(if (selectedSceneId == null) R.string.conn_picker_scene_hint else R.string.conn_picker_change_hint),
                onClick = {
                    open = true
                    catalog.load()
                },
                onClickLabel = stringResource(R.string.conn_picker_scene_title),
                modifier = modifier,
            )
        }
    }
    if (open) {
        val scope = rememberCoroutineScope()
        var running by remember { mutableStateOf<String?>(null) }
        AppBottomSheet(onDismissRequest = { open = false }, title = stringResource(R.string.conn_picker_scene_title)) {
            ScenePickerSheetContent(
                load = catalog.state,
                selectedSceneId = selectedSceneId,
                running = running,
                onSelect = { scene ->
                    open = false
                    onSelected(scene)
                },
                onRun = { scene ->
                    running = scene.id
                    scope.launch {
                        home.runScene(scene.id)
                        running = null
                    }
                },
                onRetry = { catalog.load(force = true) },
            )
        }
    }
}

@Composable
private fun rememberSceneCatalog(home: SmartHomeController): CatalogState<SmartScene> {
    val account = home as? SmartThingsAccount
    return rememberCatalog(
        key = home,
        initial = { account?.cachedScenes() },
        loader = { force -> account?.scenes(force) ?: home.scenes() },
    )
}

/** The sheet's list: "No scene", then every scene (with a "run now" test button). */
@Composable
internal fun ColumnScope.ScenePickerSheetContent(
    load: Load<List<SmartScene>>,
    selectedSceneId: String?,
    running: String?,
    onSelect: (SmartScene?) -> Unit,
    onRun: (SmartScene) -> Unit,
    onRetry: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
        AppListItem(
            headline = stringResource(R.string.conn_picker_no_scene),
            leading = { AppRadioButton(selected = selectedSceneId == null, onClick = null) },
            modifier = Modifier.selectable(selected = selectedSceneId == null, role = Role.RadioButton, onClick = { onSelect(null) }),
        )
        GroupDivider()
        when (load) {
            Load.Idle, Load.Loading -> LoadingState(message = stringResource(R.string.conn_st_loading_scenes))
            is Load.Failed -> {
                BodyText(errorText(load.error))
                ButtonRow {
                    AppButton(stringResource(R.string.conn_retry), onClick = onRetry, variant = AppButtonVariant.Tonal, size = AppButtonSize.Small, leadingIcon = AppIcons.Refresh)
                }
            }
            is Load.Ready -> if (load.value.isEmpty()) {
                BodyText(stringResource(R.string.conn_st_no_scenes))
            } else {
                load.value.forEach { scene ->
                    val selected = scene.id == selectedSceneId
                    AppListItem(
                        headline = scene.name,
                        leading = { AppRadioButton(selected = selected, onClick = null) },
                        trailing = {
                            AppIconButton(
                                icon = AppIcons.Play,
                                contentDescription = stringResource(R.string.conn_picker_run_scene, scene.name),
                                onClick = { onRun(scene) },
                                enabled = running != scene.id,
                            )
                        },
                        modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(scene) }),
                    )
                }
            }
        }
    }
    HelpText(stringResource(R.string.conn_picker_scene_footer))
}

/** "SmartThings isn't set up" with a link to the setup screen. */
@Composable
internal fun SetupField(modifier: Modifier, onOpenSetup: () -> Unit, hint: String) {
    PickerField(
        icon = AppIcons.Lightbulb,
        value = stringResource(R.string.conn_picker_not_set_up),
        hint = hint,
        onClick = onOpenSetup,
        onClickLabel = stringResource(R.string.conn_picker_set_up),
        modifier = modifier,
        trailing = {
            AppButton(
                text = stringResource(R.string.conn_picker_set_up),
                onClick = onOpenSetup,
                variant = AppButtonVariant.Text,
                size = AppButtonSize.Small,
            )
        },
    )
}
