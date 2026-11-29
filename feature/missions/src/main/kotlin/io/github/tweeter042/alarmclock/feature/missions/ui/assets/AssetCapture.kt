package io.github.tweeter042.alarmclock.feature.missions.ui.assets

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppChip
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.ui.permission.PermissionGate
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.LabelSimilarity
import io.github.tweeter042.alarmclock.feature.missions.platform.MissionPlatform
import io.github.tweeter042.alarmclock.feature.missions.platform.PhotoCaptureState
import io.github.tweeter042.alarmclock.feature.missions.platform.ScannedCode
import io.github.tweeter042.alarmclock.feature.missions.ui.components.FeedbackText
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.CameraFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Full-screen scanner for registering a code. */
@Composable
internal fun CodeScanScreen(
    platform: MissionPlatform,
    snackbar: SnackbarHostState,
    onCode: (ScannedCode) -> Unit,
    onClose: () -> Unit,
) {
    var torchOn by remember { mutableStateOf(false) }
    var torchAvailable by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    CameraScreenScaffold(
        title = stringResource(R.string.mission_assets_scan),
        onClose = onClose,
        snackbar = snackbar,
        torchAvailable = torchAvailable,
        torchOn = torchOn,
        onTorch = { torchOn = !torchOn },
        hint = stringResource(if (failed) R.string.mission_problem_camera_error_message else R.string.mission_assets_scan_hint),
        hintIsError = failed,
    ) {
        platform.camera.CodeScanner(
            torchOn = torchOn,
            onTorchAvailable = { torchAvailable = it },
            onTorchChanged = { torchOn = it },
            onCodes = { codes -> codes.firstOrNull()?.let(onCode) },
            onError = { failed = true },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Full-screen camera for photographing an object to register. */
@Composable
internal fun ObjectCaptureScreen(
    platform: MissionPlatform,
    busy: Boolean,
    onCaptured: (Bitmap) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val captureState = remember { PhotoCaptureState() }
    var torchOn by remember { mutableStateOf(false) }
    var torchAvailable by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    CameraScreenScaffold(
        title = stringResource(R.string.mission_assets_photograph),
        onClose = onClose,
        snackbar = null,
        torchAvailable = torchAvailable,
        torchOn = torchOn,
        onTorch = { torchOn = !torchOn },
        hint = stringResource(if (failed) R.string.mission_problem_camera_error_message else R.string.mission_assets_photo_hint),
        hintIsError = failed,
        primaryLabel = stringResource(R.string.mission_photo_capture),
        primaryEnabled = captureState.isReady && !capturing && !busy,
        onPrimary = {
            capturing = true
            scope.launch {
                try {
                    onCaptured(captureState.capture())
                    failed = false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed = true
                } finally {
                    capturing = false
                }
            }
        },
    ) {
        platform.camera.PhotoCamera(
            torchOn = torchOn,
            onTorchAvailable = { torchAvailable = it },
            onTorchChanged = { torchOn = it },
            captureState = captureState,
            onError = { failed = true },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** A compact-title screen with the camera, a hint and the actions in the lower half. */
@Composable
internal fun CameraScreenScaffold(
    title: String,
    onClose: () -> Unit,
    snackbar: SnackbarHostState?,
    torchAvailable: Boolean,
    torchOn: Boolean,
    onTorch: () -> Unit,
    hint: String,
    hintIsError: Boolean,
    primaryLabel: String? = null,
    primaryEnabled: Boolean = true,
    onPrimary: () -> Unit = {},
    camera: @Composable () -> Unit,
) {
    val tokens = AppTheme.tokens
    AppScaffold(
        title = title,
        largeTitle = false,
        navigationIcon = { AppIconButton(icon = AppIcons.Close, contentDescription = stringResource(R.string.mission_assets_close), onClick = onClose) },
        snackbarHostState = snackbar,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.md),
        ) {
            PermissionGate(
                permissions = CameraPermission,
                title = stringResource(R.string.mission_permission_camera_title),
                message = stringResource(R.string.mission_permission_camera_message),
                icon = AppIcons.Camera,
            ) {
                Column(Modifier.fillMaxSize()) {
                    CameraFrame(Modifier.weight(1f)) { camera() }
                    Spacer(Modifier.height(tokens.spacing.md))
                    FeedbackText(text = hint, error = hintIsError)
                    Spacer(Modifier.height(tokens.spacing.md))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
                        if (torchAvailable) {
                            AppButton(
                                text = stringResource(if (torchOn) R.string.mission_torch_off else R.string.mission_torch_on),
                                onClick = onTorch,
                                variant = if (torchOn) AppButtonVariant.Tonal else AppButtonVariant.Secondary,
                                leadingIcon = AppIcons.Lightbulb,
                                size = AppButtonSize.Large,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (primaryLabel != null) {
                            AppButton(
                                text = primaryLabel,
                                onClick = onPrimary,
                                enabled = primaryEnabled,
                                leadingIcon = AppIcons.Camera,
                                size = AppButtonSize.Large,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** "Name this code": the scanned value and a name (with quick suggestions). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NameCodeContent(code: PendingCode, onSave: (String) -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    var name by rememberSaveable(code.value) { mutableStateOf("") }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = tokens.spacing.xl)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LeadingIcon(AppIcons.QrCode)
            Spacer(Modifier.width(tokens.spacing.md))
            Column(Modifier.weight(1f)) {
                Text(barcodeFormatName(code.format), style = tokens.typography.labelLarge, color = tokens.colors.onSurfaceVariant)
                Text(code.value, style = tokens.typography.bodyMedium, maxLines = 3)
            }
        }
        Spacer(Modifier.height(tokens.spacing.lg))
        AppTextField(
            value = name,
            onValueChange = { name = it.take(MAX_NAME_LENGTH) },
            label = stringResource(R.string.mission_assets_name_label),
            placeholder = stringResource(R.string.mission_assets_code_name_placeholder),
            supportingText = stringResource(R.string.mission_assets_code_name_supporting),
        )
        Spacer(Modifier.height(tokens.spacing.sm))
        Suggestions(
            listOf(
                stringResource(R.string.mission_assets_place_bathroom),
                stringResource(R.string.mission_assets_place_kitchen),
                stringResource(R.string.mission_assets_place_front_door),
                stringResource(R.string.mission_assets_place_desk),
            ),
            onPick = { name = it },
        )
        Spacer(Modifier.height(tokens.spacing.xl))
        SheetActions(
            cancelLabel = stringResource(R.string.mission_assets_cancel),
            onCancel = onCancel,
            saveLabel = stringResource(R.string.mission_assets_save),
            saveEnabled = name.isNotBlank(),
            onSave = { onSave(name) },
        )
    }
}

/** "Name this object": the photo, what ML Kit saw on it and a name; or why it cannot be used. */
@Composable
internal fun NameObjectContent(draft: PhotoDraft, onSave: (String) -> Unit, onRetake: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    var name by rememberSaveable { mutableStateOf("") }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = tokens.spacing.xl)) {
        Image(
            bitmap = draft.photo.asImageBitmap(),
            contentDescription = stringResource(R.string.mission_assets_photo_description),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .themedContainer(tokens.shapes.card, SolidColor(tokens.colors.surfaceVariant), null, ShadowSpec.None),
        )
        Spacer(Modifier.height(tokens.spacing.md))
        when (draft) {
            is PhotoDraft.Labeling -> {
                AppLinearProgress(progress = null)
                Spacer(Modifier.height(tokens.spacing.sm))
                Text(stringResource(R.string.mission_assets_labeling), style = tokens.typography.bodyMedium)
            }
            is PhotoDraft.NothingFound -> FeedbackText(stringResource(R.string.mission_assets_nothing_found), error = true)
            is PhotoDraft.Failed -> FeedbackText(stringResource(R.string.mission_assets_label_failed), error = true)
            is PhotoDraft.Ready -> {
                Text(stringResource(R.string.mission_assets_seen), style = tokens.typography.labelLarge, color = tokens.colors.onSurfaceVariant)
                Spacer(Modifier.height(tokens.spacing.xs))
                Suggestions(LabelSimilarity.topLabels(draft.labels, 5), onPick = { if (name.isBlank()) name = it })
                Spacer(Modifier.height(tokens.spacing.md))
                AppTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_NAME_LENGTH) },
                    label = stringResource(R.string.mission_assets_name_label),
                    placeholder = stringResource(R.string.mission_assets_object_name_placeholder),
                    supportingText = stringResource(R.string.mission_assets_object_name_supporting),
                )
            }
        }
        Spacer(Modifier.height(tokens.spacing.xl))
        SheetActions(
            cancelLabel = stringResource(R.string.mission_assets_retake),
            onCancel = onRetake,
            saveLabel = stringResource(R.string.mission_assets_save),
            saveEnabled = draft is PhotoDraft.Ready && name.isNotBlank(),
            onSave = { onSave(name) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Suggestions(items: List<String>, onPick: (String) -> Unit) {
    val tokens = AppTheme.tokens
    FlowRow(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
        items.forEach { item -> AppChip(text = item, onClick = { onPick(item) }) }
    }
}

@Composable
private fun SheetActions(cancelLabel: String, onCancel: () -> Unit, saveLabel: String, saveEnabled: Boolean, onSave: () -> Unit) {
    val tokens = AppTheme.tokens
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
        AppButton(text = cancelLabel, onClick = onCancel, variant = AppButtonVariant.Secondary, size = AppButtonSize.Large, modifier = Modifier.weight(1f))
        AppButton(text = saveLabel, onClick = onSave, enabled = saveEnabled, size = AppButtonSize.Large, leadingIcon = AppIcons.Check, modifier = Modifier.weight(1f))
    }
}

private const val MAX_NAME_LENGTH = 40
