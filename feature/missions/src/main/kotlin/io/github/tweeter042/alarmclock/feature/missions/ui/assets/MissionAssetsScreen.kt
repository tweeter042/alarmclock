package io.github.tweeter042.alarmclock.feature.missions.ui.assets

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBackButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppConfirmDialog
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDialog
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDivider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFab
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.LabelSimilarity
import io.github.tweeter042.alarmclock.feature.missions.platform.MissionPlatform
import io.github.tweeter042.alarmclock.feature.missions.platform.rememberMissionPlatform
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.PhotoThumbnail

/** Which part of the screen is showing. */
internal enum class AssetMode { LIST, SCAN, CAPTURE }

/**
 * MissionAssetsRoute: registered QR codes / barcodes and photo objects. Scan to add a code,
 * photograph to add an object (labels are computed on the phone), delete, see a code's value.
 */
@Composable
internal fun MissionAssetsScreen(onBack: () -> Unit) {
    val platform = rememberMissionPlatform()
    val viewModel = appViewModel { graph -> MissionAssetsViewModel(graph.missionAssets, platform.labeler, platform.photos) }
    val codes by viewModel.codes.collectAsStateWithLifecycle()
    val objects by viewModel.objects.collectAsStateWithLifecycle()
    val pending by viewModel.pendingCode.collectAsStateWithLifecycle()
    val draft by viewModel.photoDraft.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf(AssetMode.LIST) }
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            val text = when (message) {
                is AssetMessage.CodeSaved -> resources.getString(R.string.mission_assets_code_saved, message.label)
                is AssetMessage.ObjectSaved -> resources.getString(R.string.mission_assets_object_saved, message.label)
                is AssetMessage.Deleted -> resources.getString(R.string.mission_assets_deleted, message.label)
                is AssetMessage.Duplicate -> resources.getString(R.string.mission_assets_duplicate, message.existing.label)
                AssetMessage.SaveFailed -> resources.getString(R.string.mission_assets_save_failed)
            }
            snackbar.showSnackbar(text)
        }
    }
    BackHandler(enabled = mode != AssetMode.LIST) {
        viewModel.cancelCode()
        viewModel.cancelPhoto()
        mode = AssetMode.LIST
    }
    val thumbnails = rememberAssetThumbnails(platform, objects.orEmpty())

    when (mode) {
        AssetMode.LIST -> MissionAssetsContent(
            codes = codes,
            objects = objects,
            thumbnails = thumbnails,
            snackbar = snackbar,
            onBack = onBack,
            onScanCode = { mode = AssetMode.SCAN },
            onAddObject = { mode = AssetMode.CAPTURE },
            onDeleteCode = viewModel::deleteCode,
            onDeleteObject = viewModel::deletePhoto,
        )
        AssetMode.SCAN -> CodeScanScreen(
            platform = platform,
            snackbar = snackbar,
            onCode = viewModel::onCodeScanned,
            onClose = { mode = AssetMode.LIST },
        )
        AssetMode.CAPTURE -> ObjectCaptureScreen(
            platform = platform,
            busy = draft != null,
            onCaptured = viewModel::onPhotoCaptured,
            onClose = {
                viewModel.cancelPhoto()
                mode = AssetMode.LIST
            },
        )
    }

    pending?.let { code ->
        // Cancelling goes back to the list: the camera would otherwise see the same code again
        // and reopen this sheet straight away.
        val cancel = {
            viewModel.cancelCode()
            mode = AssetMode.LIST
        }
        AppBottomSheet(onDismissRequest = cancel, title = stringResource(R.string.mission_assets_name_code)) {
            NameCodeContent(
                code = code,
                onSave = { label ->
                    viewModel.saveCode(label)
                    mode = AssetMode.LIST
                },
                onCancel = cancel,
            )
        }
    }
    draft?.let { photo ->
        AppBottomSheet(onDismissRequest = viewModel::cancelPhoto, title = stringResource(R.string.mission_assets_name_object)) {
            NameObjectContent(
                draft = photo,
                onSave = { label ->
                    viewModel.savePhoto(label)
                    mode = AssetMode.LIST
                },
                onRetake = viewModel::cancelPhoto,
            )
        }
    }
}

/** The list of registered codes and objects with tips and the add button. */
@Composable
internal fun MissionAssetsContent(
    codes: List<RegisteredCode>?,
    objects: List<PhotoTarget>?,
    thumbnails: Map<Long, Bitmap>,
    snackbar: SnackbarHostState?,
    onBack: () -> Unit,
    onScanCode: () -> Unit,
    onAddObject: () -> Unit,
    onDeleteCode: (RegisteredCode) -> Unit,
    onDeleteObject: (PhotoTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = AppTheme.tokens
    var addSheet by rememberSaveable { mutableStateOf(false) }
    var deleteCode by remember { mutableStateOf<RegisteredCode?>(null) }
    var deleteObject by remember { mutableStateOf<PhotoTarget?>(null) }
    var shownCode by remember { mutableStateOf<RegisteredCode?>(null) }
    val addLabel = stringResource(R.string.mission_assets_add)

    AppScaffold(
        title = stringResource(R.string.mission_assets_title),
        subtitle = stringResource(R.string.mission_assets_subtitle),
        navigationIcon = { AppBackButton(onBack) },
        floatingActionButton = { AppFab(icon = AppIcons.Add, contentDescription = addLabel, onClick = { addSheet = true }, text = addLabel) },
        snackbarHostState = snackbar,
        modifier = modifier,
    ) { padding ->
        val direction = LocalLayoutDirection.current
        LazyColumn(
            contentPadding = PaddingValues(
                start = padding.calculateStartPadding(direction) + tokens.spacing.screen,
                end = padding.calculateEndPadding(direction) + tokens.spacing.screen,
                top = padding.calculateTopPadding(),
                // Room for the FAB over the last row.
                bottom = padding.calculateBottomPadding() + tokens.spacing.xxxl * 2,
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.spacing.gutter),
        ) {
            // Tips first while nothing is registered, after the lists once there is something.
            val hasItems = !codes.isNullOrEmpty() || !objects.isNullOrEmpty()
            if (!hasItems) item(key = "tips") { TipsCard() }
            item(key = "codes_header") { SectionHeader(stringResource(R.string.mission_assets_codes)) }
            when {
                codes == null -> item(key = "codes_loading") { LoadingState() }
                codes.isEmpty() -> item(key = "codes_empty") {
                    EmptyGroup(
                        icon = AppIcons.QrCode,
                        text = stringResource(R.string.mission_assets_codes_empty),
                        action = stringResource(R.string.mission_assets_scan),
                        onAction = onScanCode,
                    )
                }
                else -> item(key = "codes") {
                    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                        codes.forEachIndexed { index, code ->
                            if (index > 0) AppDivider(Modifier.padding(start = tokens.spacing.xxxl + tokens.spacing.lg))
                            CodeRow(code, onShow = { shownCode = code }, onDelete = { deleteCode = code })
                        }
                    }
                }
            }
            item(key = "objects_header") { SectionHeader(stringResource(R.string.mission_assets_objects)) }
            when {
                objects == null -> item(key = "objects_loading") { LoadingState() }
                objects.isEmpty() -> item(key = "objects_empty") {
                    EmptyGroup(
                        icon = AppIcons.Camera,
                        text = stringResource(R.string.mission_assets_objects_empty),
                        action = stringResource(R.string.mission_assets_photograph),
                        onAction = onAddObject,
                    )
                }
                else -> item(key = "objects") {
                    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                        objects.forEachIndexed { index, target ->
                            if (index > 0) AppDivider(Modifier.padding(start = tokens.spacing.xxxl + tokens.spacing.lg))
                            ObjectRow(target, thumbnails[target.id], onDelete = { deleteObject = target })
                        }
                    }
                }
            }
            if (hasItems) {
                item(key = "tips_spacer") { Spacer(Modifier.height(tokens.spacing.sm)) }
                item(key = "tips") { TipsCard() }
            }
        }
    }

    if (addSheet) {
        AppBottomSheet(onDismissRequest = { addSheet = false }, title = addLabel) {
            AppListItem(
                headline = stringResource(R.string.mission_assets_scan),
                supporting = stringResource(R.string.mission_assets_scan_summary),
                leadingIcon = AppIcons.QrCode,
                onClick = {
                    addSheet = false
                    onScanCode()
                },
            )
            AppListItem(
                headline = stringResource(R.string.mission_assets_photograph),
                supporting = stringResource(R.string.mission_assets_photograph_summary),
                leadingIcon = AppIcons.Camera,
                onClick = {
                    addSheet = false
                    onAddObject()
                },
            )
        }
    }
    deleteCode?.let { code ->
        AppConfirmDialog(
            title = stringResource(R.string.mission_assets_delete_code_title),
            message = stringResource(R.string.mission_assets_delete_code_message, code.label),
            confirmLabel = stringResource(R.string.mission_assets_delete),
            destructive = true,
            icon = AppIcons.Delete,
            onConfirm = {
                deleteCode = null
                onDeleteCode(code)
            },
            onDismiss = { deleteCode = null },
        )
    }
    deleteObject?.let { target ->
        AppConfirmDialog(
            title = stringResource(R.string.mission_assets_delete_object_title),
            message = stringResource(R.string.mission_assets_delete_object_message, target.label),
            confirmLabel = stringResource(R.string.mission_assets_delete),
            destructive = true,
            icon = AppIcons.Delete,
            onConfirm = {
                deleteObject = null
                onDeleteObject(target)
            },
            onDismiss = { deleteObject = null },
        )
    }
    shownCode?.let { code ->
        AppDialog(
            onDismissRequest = { shownCode = null },
            title = code.label.ifBlank { stringResource(R.string.mission_code_unnamed) },
            icon = AppIcons.QrCode,
            confirmButton = { AppButton(text = stringResource(R.string.mission_assets_close), onClick = { shownCode = null }) },
        ) {
            Text(stringResource(R.string.mission_assets_code_format, barcodeFormatName(code.format)), style = AppTheme.typography.labelLarge)
            Spacer(Modifier.height(AppTheme.spacing.sm))
            Text(code.value, style = AppTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun TipsCard() {
    val tokens = AppTheme.tokens
    AppCard(Modifier.fillMaxWidth(), variant = AppCardVariant.Emphasis) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(AppIcons.Lightbulb, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(tokens.spacing.md))
            Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                Text(stringResource(R.string.mission_assets_tips_title), style = tokens.typography.titleMedium)
                Text(stringResource(R.string.mission_assets_tip_qr), style = tokens.typography.bodyMedium)
                Text(stringResource(R.string.mission_assets_tip_barcode), style = tokens.typography.bodyMedium)
                Text(stringResource(R.string.mission_assets_tip_photo), style = tokens.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun EmptyGroup(icon: ImageVector, text: String, action: String, onAction: () -> Unit) {
    val tokens = AppTheme.tokens
    AppCard(Modifier.fillMaxWidth(), variant = AppCardVariant.Outlined) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LeadingIcon(icon)
            Spacer(Modifier.width(tokens.spacing.md))
            Text(text, style = tokens.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(tokens.spacing.md))
        AppButton(text = action, onClick = onAction, variant = AppButtonVariant.Tonal, leadingIcon = icon, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun CodeRow(code: RegisteredCode, onShow: () -> Unit, onDelete: () -> Unit) {
    val name = code.label.ifBlank { stringResource(R.string.mission_code_unnamed) }
    AppListItem(
        headline = name,
        supporting = barcodeFormatName(code.format) + stringResource(R.string.mission_summary_separator) + code.value.lines().first(),
        leadingIcon = AppIcons.QrCode,
        onClick = onShow,
        trailing = {
            AppIconButton(icon = AppIcons.Delete, contentDescription = stringResource(R.string.mission_assets_delete_named, name), onClick = onDelete)
        },
    )
}

@Composable
private fun ObjectRow(target: PhotoTarget, thumbnail: Bitmap?, onDelete: () -> Unit) {
    val name = target.label.ifBlank { stringResource(R.string.mission_object_unnamed) }
    val labels = LabelSimilarity.topLabels(target.labels, 3)
    AppListItem(
        headline = name,
        supporting = if (labels.isEmpty()) stringResource(R.string.mission_assets_no_labels) else labels.joinToString(stringResource(R.string.mission_list_separator)),
        leading = { PhotoThumbnail(thumbnail, Modifier.size(48.dp)) },
        trailing = {
            AppIconButton(icon = AppIcons.Delete, contentDescription = stringResource(R.string.mission_assets_delete_named, name), onClick = onDelete)
        },
    )
}

/** Thumbnails of the registered objects, loaded off the main thread. */
@Composable
private fun rememberAssetThumbnails(platform: MissionPlatform, objects: List<PhotoTarget>): Map<Long, Bitmap> {
    val thumbnails by produceState(emptyMap<Long, Bitmap>(), objects) {
        val out = HashMap<Long, Bitmap>()
        objects.forEach { target -> runCatching { platform.photos.load(target.imagePath, 192) }.getOrNull()?.let { out[target.id] = it } }
        value = out
    }
    return thumbnails
}

/** Camera permission explanation used by the scan and capture screens. */
internal val CameraPermission = listOf(Manifest.permission.CAMERA)

/** Human-readable name of an ML Kit barcode format. */
@Composable
internal fun barcodeFormatName(format: Int): String = stringResource(
    when (format) {
        Barcode.FORMAT_QR_CODE -> R.string.mission_format_qr
        Barcode.FORMAT_DATA_MATRIX -> R.string.mission_format_data_matrix
        Barcode.FORMAT_AZTEC -> R.string.mission_format_aztec
        Barcode.FORMAT_PDF417 -> R.string.mission_format_pdf417
        Barcode.FORMAT_EAN_13 -> R.string.mission_format_ean13
        Barcode.FORMAT_EAN_8 -> R.string.mission_format_ean8
        Barcode.FORMAT_UPC_A -> R.string.mission_format_upca
        Barcode.FORMAT_UPC_E -> R.string.mission_format_upce
        Barcode.FORMAT_CODE_128 -> R.string.mission_format_code128
        Barcode.FORMAT_CODE_39 -> R.string.mission_format_code39
        Barcode.FORMAT_CODE_93 -> R.string.mission_format_code93
        Barcode.FORMAT_CODABAR -> R.string.mission_format_codabar
        Barcode.FORMAT_ITF -> R.string.mission_format_itf
        else -> R.string.mission_format_barcode
    },
)
