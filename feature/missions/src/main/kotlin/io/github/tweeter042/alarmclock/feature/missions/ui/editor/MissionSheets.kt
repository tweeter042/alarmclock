package io.github.tweeter042.alarmclock.feature.missions.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCheckbox
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDivider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSegmentedButtons
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSlider
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.component.readableAccent
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDefaults
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.LabelSimilarity
import io.github.tweeter042.alarmclock.feature.missions.ui.countText
import io.github.tweeter042.alarmclock.feature.missions.ui.descriptionRes
import io.github.tweeter042.alarmclock.feature.missions.ui.difficultyExplanation
import io.github.tweeter042.alarmclock.feature.missions.ui.handwriting.InkModelStatus
import io.github.tweeter042.alarmclock.feature.missions.ui.icon
import io.github.tweeter042.alarmclock.feature.missions.ui.labelRes
import io.github.tweeter042.alarmclock.feature.missions.ui.nameRes
import io.github.tweeter042.alarmclock.feature.missions.ui.requirementRes
import kotlin.math.roundToInt

/** "Add a mission": every type with what it does and what it needs. */
@Composable
internal fun AddMissionSheet(onPick: (MissionType) -> Unit, onDismiss: () -> Unit) {
    AppBottomSheet(onDismissRequest = onDismiss, title = stringResource(R.string.mission_add_title)) {
        AddMissionSheetContent(onPick)
    }
}

@Composable
internal fun AddMissionSheetContent(onPick: (MissionType) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        MissionType.entries.forEach { type -> AddMissionRow(type, onClick = { onPick(type) }) }
    }
}

/** One mission type: name, what it does and (highlighted) what it needs from the phone. */
@Composable
private fun AddMissionRow(type: MissionType, onClick: () -> Unit) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val requirement = type.requirementRes?.let { stringResource(it) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LeadingIcon(type.icon)
        Spacer(Modifier.width(tokens.spacing.lg))
        Column(Modifier.weight(1f)) {
            Text(stringResource(type.nameRes), style = tokens.typography.titleMedium, color = c.onSurface)
            Text(stringResource(type.descriptionRes), style = tokens.typography.bodyMedium, color = c.onSurfaceVariant)
            if (requirement != null) {
                Spacer(Modifier.height(tokens.spacing.xxs))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(AppIcons.Info, contentDescription = null, tint = readableAccent(), modifier = Modifier.padding(top = tokens.spacing.xxs).size(16.dp))
                    Spacer(Modifier.width(tokens.spacing.xs))
                    Text(requirement, style = tokens.typography.bodySmall, color = readableAccent())
                }
            }
        }
        Spacer(Modifier.width(tokens.spacing.md))
        Icon(AppIcons.Add, contentDescription = null, tint = c.primary)
    }
}

/** Settings of one mission, in a bottom sheet. Every change is applied right away. */
@Composable
internal fun MissionSettingsSheet(
    mission: MissionConfig,
    codes: List<RegisteredCode>,
    photos: List<PhotoTarget>,
    environment: EditorEnvironment,
    fixes: EditorFixes,
    onUpdate: (MissionConfig) -> Unit,
    onRemove: () -> Unit,
    onTry: () -> Unit,
    onManageAssets: () -> Unit,
    onDismiss: () -> Unit,
    onManageInk: (() -> Unit)? = null,
) {
    AppBottomSheet(onDismissRequest = onDismiss, title = stringResource(mission.type.nameRes)) {
        MissionSettingsContent(mission, codes, photos, environment, fixes, onUpdate, onRemove, onTry, onManageAssets, onDone = onDismiss, onManageInk = onManageInk)
    }
}

@Composable
internal fun MissionSettingsContent(
    mission: MissionConfig,
    codes: List<RegisteredCode>,
    photos: List<PhotoTarget>,
    environment: EditorEnvironment,
    fixes: EditorFixes,
    onUpdate: (MissionConfig) -> Unit,
    onRemove: () -> Unit,
    onTry: () -> Unit,
    onManageAssets: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the handwriting models screen ("Manage" once the model is downloaded); null: not offered. */
    onManageInk: (() -> Unit)? = null,
) {
    val tokens = AppTheme.tokens
    val type = mission.type
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(
            text = stringResource(type.descriptionRes),
            style = tokens.typography.bodyMedium,
            color = tokens.colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = tokens.spacing.xl),
        )
        if (type != MissionType.BARCODE && type != MissionType.STEPS) {
            SectionHeader(stringResource(R.string.mission_settings_difficulty), Modifier.padding(horizontal = tokens.spacing.sm))
            Column(Modifier.padding(horizontal = tokens.spacing.xl)) {
                AppSegmentedButtons(
                    options = MissionDifficulty.entries.map { stringResource(it.labelRes) },
                    selectedIndex = mission.difficulty.ordinal,
                    onSelect = { onUpdate(mission.copy(difficulty = MissionDifficulty.entries[it])) },
                )
                Spacer(Modifier.height(tokens.spacing.sm))
                Text(
                    difficultyExplanation(type, mission.difficulty),
                    style = tokens.typography.bodySmall,
                    color = tokens.colors.onSurfaceVariant,
                )
            }
        } else {
            Spacer(Modifier.height(tokens.spacing.sm))
            Text(
                difficultyExplanation(type, mission.difficulty),
                style = tokens.typography.bodySmall,
                color = tokens.colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = tokens.spacing.xl),
            )
        }
        CountSlider(mission, onUpdate)
        when (type) {
            MissionType.BARCODE -> TargetsPicker(
                title = stringResource(R.string.mission_settings_codes),
                emptyText = stringResource(R.string.mission_settings_codes_empty),
                noneSelectedText = stringResource(R.string.mission_settings_codes_none),
                items = codes.map { Target(it.id, it.label.ifBlank { stringResource(R.string.mission_code_unnamed) }, it.value) },
                selected = mission.targetIds,
                onSelectedChange = { onUpdate(mission.copy(targetIds = it)) },
                manageLabel = stringResource(R.string.mission_settings_manage_codes),
                onManage = onManageAssets,
            )
            MissionType.PHOTO -> TargetsPicker(
                title = stringResource(R.string.mission_settings_objects),
                emptyText = stringResource(R.string.mission_settings_objects_empty),
                noneSelectedText = stringResource(R.string.mission_settings_objects_none),
                items = photos.map {
                    Target(
                        id = it.id,
                        label = it.label.ifBlank { stringResource(R.string.mission_object_unnamed) },
                        detail = LabelSimilarity.topLabels(it.labels).joinToString(stringResource(R.string.mission_list_separator)),
                    )
                },
                selected = mission.targetIds,
                onSelectedChange = { onUpdate(mission.copy(targetIds = it)) },
                manageLabel = stringResource(R.string.mission_settings_manage_objects),
                onManage = onManageAssets,
            )
            MissionType.HANDWRITING -> {
                SectionHeader(stringResource(R.string.mission_settings_input), Modifier.padding(horizontal = tokens.spacing.sm))
                SettingsSwitchRow(
                    title = stringResource(R.string.mission_settings_stylus_only),
                    summary = stringResource(R.string.mission_settings_stylus_only_summary),
                    checked = mission.stylusOnly,
                    onCheckedChange = { onUpdate(mission.copy(stylusOnly = it)) },
                    icon = AppIcons.Handwriting,
                )
                InkModelRow(environment.inkStatus, fixes.downloadInk, onManageInk)
            }
            else -> Unit
        }
        PermissionRow(type, environment, fixes)
        Spacer(Modifier.height(tokens.spacing.lg))
        AppDivider(Modifier.padding(horizontal = tokens.spacing.xl))
        Spacer(Modifier.height(tokens.spacing.lg))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.xl),
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        ) {
            AppButton(
                text = stringResource(R.string.mission_settings_try),
                onClick = onTry,
                variant = AppButtonVariant.Secondary,
                leadingIcon = AppIcons.Play,
                size = AppButtonSize.Large,
                modifier = Modifier.weight(1f),
            )
            AppButton(
                text = stringResource(R.string.mission_settings_done),
                onClick = onDone,
                size = AppButtonSize.Large,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(tokens.spacing.sm))
        AppButton(
            text = stringResource(R.string.mission_settings_remove),
            onClick = onRemove,
            variant = AppButtonVariant.Text,
            leadingIcon = AppIcons.Delete,
            modifier = Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.xl),
        )
    }
}

/** The count slider (not shown for missions without a count). SHAKE and STEPS move in tens. */
@Composable
private fun CountSlider(mission: MissionConfig, onUpdate: (MissionConfig) -> Unit) {
    val tokens = AppTheme.tokens
    val range = MissionDefaults.countRange(mission.type)
    if (range.first >= range.last) return
    val step = if (mission.type == MissionType.SHAKE || mission.type == MissionType.STEPS) 10 else 1
    val positions = (range.last - range.first) / step + 1
    val count = mission.count.coerceIn(range.first, range.last)
    // Follows the finger smoothly; the mission is updated with whole, snapped values.
    var dragging by remember(mission.type) { mutableFloatStateOf(Float.NaN) }
    val shown = if (dragging.isNaN()) count.toFloat() else dragging
    fun snap(v: Float): Int = (range.first + ((v - range.first) / step).roundToInt() * step).coerceIn(range.first, range.last)
    val label = countText(mission.type, snap(shown)).orEmpty()
    SectionHeader(stringResource(R.string.mission_settings_count), Modifier.padding(horizontal = tokens.spacing.sm))
    AppSlider(
        value = shown,
        onValueChange = { v ->
            dragging = v
            val snapped = snap(v)
            if (snapped != mission.count) onUpdate(mission.copy(count = snapped))
        },
        onValueChangeFinished = { dragging = Float.NaN },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = (positions - 2).coerceAtLeast(0),
        valueLabel = { label },
        modifier = Modifier.padding(horizontal = tokens.spacing.xl),
    )
}

/** One selectable target (registered code or photo object). */
internal data class Target(val id: Long, val label: String, val detail: String)

@Composable
private fun TargetsPicker(
    title: String,
    emptyText: String,
    noneSelectedText: String,
    items: List<Target>,
    selected: List<Long>,
    onSelectedChange: (List<Long>) -> Unit,
    manageLabel: String,
    onManage: () -> Unit,
) {
    val tokens = AppTheme.tokens
    val haptics = rememberAppHaptics()
    SectionHeader(title, Modifier.padding(horizontal = tokens.spacing.sm))
    if (items.isEmpty()) {
        Text(emptyText, style = tokens.typography.bodyMedium, color = tokens.colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = tokens.spacing.xl))
        Spacer(Modifier.height(tokens.spacing.md))
        AppButton(
            text = manageLabel,
            onClick = onManage,
            variant = AppButtonVariant.Tonal,
            leadingIcon = AppIcons.Add,
            modifier = Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.xl),
        )
        return
    }
    val valid = selected.filter { id -> items.any { it.id == id } }
    items.forEach { item ->
        val checked = item.id in valid
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Checkbox) { on ->
                    haptics.toggle(on)
                    onSelectedChange(if (on) valid + item.id else valid - item.id)
                }
                .padding(horizontal = tokens.spacing.xl, vertical = tokens.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppCheckbox(checked = checked, onCheckedChange = null)
            Spacer(Modifier.width(tokens.spacing.lg))
            Column(Modifier.weight(1f)) {
                Text(item.label, style = tokens.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.detail.isNotBlank()) {
                    Text(item.detail, style = tokens.typography.bodySmall, color = tokens.colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    if (valid.isEmpty()) {
        Text(noneSelectedText, style = tokens.typography.bodySmall, color = tokens.colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = tokens.spacing.xl))
    }
    AppButton(
        text = manageLabel,
        onClick = onManage,
        variant = AppButtonVariant.Text,
        modifier = Modifier.padding(horizontal = tokens.spacing.lg),
    )
}

/**
 * The handwriting model for the app language: Download while it is missing; once it is there,
 * Manage opens the handwriting models screen (both languages, delete, download) when [onManage]
 * is given.
 */
@Composable
private fun InkModelRow(status: InkModelStatus, onDownload: () -> Unit, onManage: (() -> Unit)?) {
    val text = when (status) {
        InkModelStatus.DOWNLOADED -> R.string.mission_settings_ink_ready
        InkModelStatus.DOWNLOADING -> R.string.mission_settings_ink_downloading
        InkModelStatus.CHECKING, InkModelStatus.DELETING -> R.string.mission_settings_ink_checking
        InkModelStatus.FAILED -> R.string.mission_settings_ink_failed
        InkModelStatus.NOT_DOWNLOADED -> R.string.mission_settings_ink_missing
    }
    val manageLabel = stringResource(R.string.mission_settings_ink_manage_label)
    AppListItem(
        headline = stringResource(R.string.mission_settings_ink_model),
        supporting = stringResource(text),
        leadingIcon = AppIcons.Translate,
        trailing = when {
            status == InkModelStatus.NOT_DOWNLOADED || status == InkModelStatus.FAILED -> {
                { AppButton(text = stringResource(R.string.mission_action_download), onClick = onDownload, variant = AppButtonVariant.Tonal, size = AppButtonSize.Small) }
            }
            status == InkModelStatus.DOWNLOADED && onManage != null -> {
                {
                    AppButton(
                        text = stringResource(R.string.mission_action_manage),
                        onClick = onManage,
                        variant = AppButtonVariant.Tonal,
                        size = AppButtonSize.Small,
                        // "Manage" alone does not say what: TalkBack hears "Manage handwriting recognition".
                        modifier = Modifier.semantics { contentDescription = manageLabel },
                    )
                }
            }
            else -> null
        },
    )
}

@Composable
private fun PermissionRow(type: MissionType, env: EditorEnvironment, fixes: EditorFixes) {
    val (missing, text, fix) = when (type) {
        MissionType.BARCODE, MissionType.PHOTO -> Triple(!env.cameraGranted, R.string.mission_settings_camera_off, fixes.requestCamera)
        MissionType.STEPS -> Triple(!env.activityGranted, R.string.mission_settings_activity_off, fixes.requestActivity)
        else -> return
    }
    if (!missing) return
    AppListItem(
        headline = stringResource(text),
        leadingIcon = AppIcons.Lock,
        trailing = { AppButton(text = stringResource(R.string.mission_action_allow), onClick = fix, variant = AppButtonVariant.Tonal, size = AppButtonSize.Small) },
    )
}
