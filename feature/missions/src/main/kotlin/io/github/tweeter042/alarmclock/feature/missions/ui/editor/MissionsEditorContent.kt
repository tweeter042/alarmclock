package io.github.tweeter042.alarmclock.feature.missions.ui.editor

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.permission.PermissionPrompts
import io.github.tweeter042.alarmclock.core.ui.permission.PermissionRequester
import io.github.tweeter042.alarmclock.core.ui.permission.rememberPermissionRequester
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionListAction
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionListReducer
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionRules
import io.github.tweeter042.alarmclock.feature.missions.ui.handwriting.InkModelStatus
import io.github.tweeter042.alarmclock.feature.missions.ui.icon
import io.github.tweeter042.alarmclock.feature.missions.ui.missionSummary
import io.github.tweeter042.alarmclock.feature.missions.ui.nameRes
import kotlinx.coroutines.delay

/** Permission and model state the editor shows warnings for. */
internal data class EditorEnvironment(
    val cameraGranted: Boolean = true,
    val activityGranted: Boolean = true,
    val inkStatus: InkModelStatus = InkModelStatus.DOWNLOADED,
)

/**
 * Callbacks of the editor's warnings (allow a permission, download the model) and of the model
 * row's "Manage" ([manageInk]: opens the handwriting models screen; null = not offered).
 */
internal class EditorFixes(
    val requestCamera: () -> Unit = {},
    val requestActivity: () -> Unit = {},
    val downloadInk: () -> Unit = {},
    val manageInk: (() -> Unit)? = null,
)

/**
 * The missions editor with permission requests: CAMERA when a QR / photo mission is added,
 * ACTIVITY_RECOGNITION when a steps mission is added.
 */
@Composable
internal fun MissionsEditorScreenContent(
    missions: List<MissionConfig>,
    codes: List<RegisteredCode>,
    photos: List<PhotoTarget>,
    inkStatus: InkModelStatus,
    onChange: (List<MissionConfig>) -> Unit,
    onManageAssets: () -> Unit,
    onTryMission: (MissionConfig) -> Unit,
    onDownloadInk: () -> Unit,
    modifier: Modifier = Modifier,
    onManageInk: (() -> Unit)? = null,
) {
    val camera = rememberPermissionRequester(listOf(Manifest.permission.CAMERA))
    val activity = rememberPermissionRequester(listOf(Manifest.permission.ACTIVITY_RECOGNITION))
    PermissionPrompts(
        camera,
        rationaleTitle = stringResource(R.string.mission_permission_camera_title),
        rationaleMessage = stringResource(R.string.mission_permission_camera_message),
        icon = AppIcons.Camera,
    )
    PermissionPrompts(
        activity,
        rationaleTitle = stringResource(R.string.mission_permission_activity_title),
        rationaleMessage = stringResource(R.string.mission_permission_activity_message),
        icon = AppIcons.Steps,
    )
    MissionsEditorContent(
        missions = missions,
        codes = codes,
        photos = photos,
        environment = EditorEnvironment(camera.isGranted, activity.isGranted, inkStatus),
        fixes = EditorFixes(requestCamera = camera::request, requestActivity = activity::request, downloadInk = onDownloadInk, manageInk = onManageInk),
        onChange = onChange,
        onManageAssets = onManageAssets,
        onTryMission = onTryMission,
        onAdded = { type ->
            when {
                MissionRules.permissionsFor(type).contains(Manifest.permission.CAMERA) && !camera.isGranted -> camera.request()
                type == MissionType.STEPS && !activity.isGranted -> activity.request()
            }
        },
        modifier = modifier,
    )
}

/**
 * The list of mission cards with the add / settings sheets. Stateless apart from which sheet is
 * open; every edit goes through [MissionListReducer] and [onChange].
 */
@Composable
internal fun MissionsEditorContent(
    missions: List<MissionConfig>,
    codes: List<RegisteredCode>,
    photos: List<PhotoTarget>,
    environment: EditorEnvironment,
    fixes: EditorFixes,
    onChange: (List<MissionConfig>) -> Unit,
    onManageAssets: () -> Unit,
    onTryMission: (MissionConfig) -> Unit,
    onAdded: (MissionType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val haptics = rememberAppHaptics()
    var sheet by rememberSaveable { mutableStateOf<EditorSheet?>(null) }
    fun dispatch(action: MissionListAction): List<MissionConfig> {
        val next = MissionListReducer.reduce(missions, action)
        if (next != missions) onChange(next)
        return next
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(tokens.spacing.gutter)) {
        if (missions.isEmpty()) {
            AppCard(Modifier.fillMaxWidth(), variant = AppCardVariant.Outlined) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LeadingIcon(AppIcons.Mission)
                    Spacer(Modifier.width(tokens.spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.mission_editor_empty_title), style = tokens.typography.titleMedium)
                        Text(stringResource(R.string.mission_editor_empty_body), style = tokens.typography.bodyMedium, color = tokens.colors.onSurfaceVariant)
                    }
                }
            }
        }
        missions.forEachIndexed { index, mission ->
            MissionCard(
                index = index,
                count = missions.size,
                mission = mission,
                summary = missionSummary(mission, codes, photos),
                warning = warningFor(mission, photos, environment),
                onOpen = { sheet = EditorSheet.Settings(index) },
                onFix = fixFor(mission, environment, fixes, onOpenSettings = { sheet = EditorSheet.Settings(index) }),
                onMoveUp = {
                    haptics.tick()
                    dispatch(MissionListAction.MoveUp(index))
                },
                onMoveDown = {
                    haptics.tick()
                    dispatch(MissionListAction.MoveDown(index))
                },
            )
        }
        val canAdd = MissionListReducer.canAdd(missions)
        AppButton(
            text = stringResource(R.string.mission_editor_add),
            onClick = { sheet = EditorSheet.Add },
            enabled = canAdd,
            variant = if (missions.isEmpty()) AppButtonVariant.Primary else AppButtonVariant.Tonal,
            leadingIcon = AppIcons.Add,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = if (canAdd) {
                pluralStringResource(R.plurals.mission_editor_limit, MissionListReducer.MAX_MISSIONS, formatters.time.number(MissionListReducer.MAX_MISSIONS))
            } else {
                stringResource(R.string.mission_editor_limit_reached)
            },
            style = tokens.typography.bodySmall,
            color = tokens.colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = tokens.spacing.xs),
        )
    }

    when (val open = sheet) {
        EditorSheet.Add -> AddMissionSheet(
            onPick = { type ->
                val next = dispatch(MissionListAction.Add(type))
                sheet = if (next.size > missions.size) EditorSheet.Settings(next.lastIndex) else null
                onAdded(type)
            },
            onDismiss = { sheet = null },
        )
        is EditorSheet.Settings -> {
            val mission = missions.getOrNull(open.index)
            if (mission == null) {
                // Right after "add" the host's list may arrive a moment later (e.g. through a
                // view model); close the sheet only if the mission stays missing (the list was
                // replaced from outside).
                LaunchedEffect(open) {
                    delay(MISSING_MISSION_GRACE_MILLIS)
                    sheet = null
                }
            } else {
                MissionSettingsSheet(
                    mission = mission,
                    codes = codes,
                    photos = photos,
                    environment = environment,
                    fixes = fixes,
                    onUpdate = { dispatch(MissionListAction.Update(open.index, it)) },
                    onRemove = {
                        sheet = null
                        dispatch(MissionListAction.Remove(open.index))
                    },
                    onTry = {
                        sheet = null
                        onTryMission(mission)
                    },
                    onManageAssets = {
                        sheet = null
                        onManageAssets()
                    },
                    onManageInk = fixes.manageInk?.let { manage ->
                        {
                            sheet = null
                            manage()
                        }
                    },
                    onDismiss = { sheet = null },
                )
            }
        }
        null -> Unit
    }
}

/** How long the settings sheet waits for the host to deliver a just-added mission. */
private const val MISSING_MISSION_GRACE_MILLIS = 600L

/** Which sheet of the editor is open. */
internal sealed interface EditorSheet : java.io.Serializable {
    data object Add : EditorSheet

    data class Settings(val index: Int) : EditorSheet
}

/** A problem to point out on a mission card. */
internal data class MissionWarning(val text: String, val actionLabel: String?, val isError: Boolean)

@Composable
private fun warningFor(mission: MissionConfig, photos: List<PhotoTarget>, env: EditorEnvironment): MissionWarning? = when (mission.type) {
    MissionType.BARCODE ->
        if (!env.cameraGranted) cameraWarning(mission.type) else null
    MissionType.PHOTO -> when {
        !env.cameraGranted -> cameraWarning(mission.type)
        photos.none { it.labels.isNotEmpty() } -> MissionWarning(stringResource(R.string.mission_warning_no_objects), stringResource(R.string.mission_action_register), true)
        else -> null
    }
    MissionType.STEPS -> if (!env.activityGranted) {
        // Steps still work without it (accelerometer), so this is a hint, not an error.
        MissionWarning(stringResource(R.string.mission_warning_activity), stringResource(R.string.mission_action_allow), MissionRules.permissionIsEssential(mission.type))
    } else {
        null
    }
    MissionType.HANDWRITING -> when (env.inkStatus) {
        InkModelStatus.NOT_DOWNLOADED, InkModelStatus.FAILED ->
            MissionWarning(stringResource(R.string.mission_warning_ink_model), stringResource(R.string.mission_action_download), false)
        InkModelStatus.DOWNLOADING -> MissionWarning(stringResource(R.string.mission_warning_ink_downloading), null, false)
        else -> null
    }
    else -> null
}

@Composable
private fun cameraWarning(type: MissionType) = MissionWarning(
    text = stringResource(R.string.mission_warning_camera),
    actionLabel = stringResource(R.string.mission_action_allow),
    isError = MissionRules.permissionIsEssential(type),
)

private fun fixFor(mission: MissionConfig, env: EditorEnvironment, fixes: EditorFixes, onOpenSettings: () -> Unit): () -> Unit = when (mission.type) {
    MissionType.BARCODE, MissionType.PHOTO -> if (!env.cameraGranted) fixes.requestCamera else onOpenSettings
    MissionType.STEPS -> fixes.requestActivity
    MissionType.HANDWRITING -> fixes.downloadInk
    else -> onOpenSettings
}

@Composable
private fun MissionCard(
    index: Int,
    count: Int,
    mission: MissionConfig,
    summary: String,
    warning: MissionWarning?,
    onOpen: () -> Unit,
    onFix: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val formatters = rememberUiFormatters()
    val name = stringResource(mission.type.nameRes)
    AppCard(
        onClick = onOpen,
        onClickLabel = stringResource(R.string.mission_editor_open_settings),
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = tokens.spacing.card, top = tokens.spacing.md, bottom = tokens.spacing.md, end = tokens.spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LeadingIcon(mission.type.icon)
            Spacer(Modifier.width(tokens.spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.mission_editor_position, formatters.time.number(index + 1)),
                    style = tokens.typography.labelMedium,
                    color = c.onSurfaceVariant,
                )
                Text(
                    text = name,
                    style = tokens.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                Text(text = summary, style = tokens.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (count > 1) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AppIconButton(
                        icon = AppIcons.ExpandLess,
                        contentDescription = stringResource(R.string.mission_editor_move_up, name),
                        onClick = onMoveUp,
                        enabled = index > 0,
                    )
                    AppIconButton(
                        icon = AppIcons.ExpandMore,
                        contentDescription = stringResource(R.string.mission_editor_move_down, name),
                        onClick = onMoveDown,
                        enabled = index < count - 1,
                    )
                }
            } else {
                Icon(AppIcons.ChevronRight, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.padding(end = tokens.spacing.sm))
            }
        }
        if (warning != null) {
            Spacer(Modifier.height(tokens.spacing.sm))
            WarningRow(warning, onFix)
        }
    }
}

@Composable
private fun WarningRow(warning: MissionWarning, onFix: () -> Unit) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val container = c.card.takeIf { it.alpha >= 1f } ?: c.surface
    val tint = if (warning.isError) ColorContrast.ensure(c.error, container, 4.5f) else c.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = tokens.spacing.sm)) {
        Icon(if (warning.isError) AppIcons.Warning else AppIcons.Info, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(tokens.spacing.sm))
        Text(warning.text, style = tokens.typography.bodySmall, color = tint, modifier = Modifier.weight(1f))
        if (warning.actionLabel != null) {
            Spacer(Modifier.width(tokens.spacing.xs))
            AppButton(text = warning.actionLabel, onClick = onFix, variant = AppButtonVariant.Text, size = AppButtonSize.Small)
        }
    }
}
