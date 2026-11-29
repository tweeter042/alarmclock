package io.github.tweeter042.alarmclock.feature.missions.ui.runner

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.permission.PermissionPrompts
import io.github.tweeter042.alarmclock.core.ui.permission.PermissionStatus
import io.github.tweeter042.alarmclock.core.ui.permission.rememberPermissionRequester
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.CodeMatcher
import io.github.tweeter042.alarmclock.feature.missions.logic.LabelSimilarity
import io.github.tweeter042.alarmclock.feature.missions.logic.MovementDetector
import io.github.tweeter042.alarmclock.feature.missions.platform.DeviceState
import io.github.tweeter042.alarmclock.feature.missions.platform.MissionPlatform
import io.github.tweeter042.alarmclock.feature.missions.platform.PhotoCaptureState
import io.github.tweeter042.alarmclock.feature.missions.platform.ScannedCode
import io.github.tweeter042.alarmclock.feature.missions.platform.rememberMissionPlatform
import io.github.tweeter042.alarmclock.feature.missions.ui.components.CapabilityProblem
import io.github.tweeter042.alarmclock.feature.missions.ui.components.FeedbackText
import io.github.tweeter042.alarmclock.feature.missions.ui.components.FitOrScrollColumn
import io.github.tweeter042.alarmclock.feature.missions.ui.components.MissionHeader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Why a camera mission cannot run right now. */
internal enum class CameraBlocker { NO_CAMERA, LOCKED, PERMISSION, CAMERA_ERROR, NO_OBJECTS }

/**
 * BARCODE: scan one of the registered codes (any code when none is configured). Torch toggle
 * for a dark bedroom.
 */
@Composable
internal fun BarcodeMission(mission: MissionConfig, events: MissionEvents, modifier: Modifier = Modifier) {
    val platform = rememberMissionPlatform()
    val graph = LocalAppGraph.current
    val targets by produceState<List<RegisteredCode>?>(null, mission.targetIds) {
        value = if (mission.targetIds.isEmpty()) {
            emptyList()
        } else {
            try {
                graph.missionAssets.getCodes(mission.targetIds)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
        }
    }
    CameraMissionGate(platform, events, modifier, AppIcons.QrCode) { onCameraError ->
        val loaded = targets
        if (loaded == null) {
            LoadingState()
        } else {
            BarcodeScannerContent(platform, loaded, events, onCameraError)
        }
    }
}

@Composable
private fun BarcodeScannerContent(
    platform: MissionPlatform,
    targets: List<RegisteredCode>,
    events: MissionEvents,
    onCameraError: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    val currentEvents by rememberUpdatedState(events)
    var torchOn by remember { mutableStateOf(false) }
    var torchAvailable by remember { mutableStateOf(false) }
    var wrongCode by remember { mutableStateOf<String?>(null) }
    var wrongAt by remember { mutableLongStateOf(0L) }
    var done by remember { mutableStateOf(false) }
    ReportMovement(platform, events)

    BarcodeMissionLayout(
        targets = targets,
        wrongCode = wrongCode != null,
        torchAvailable = torchAvailable,
        torchOn = torchOn,
        onTorch = { torchOn = !torchOn },
    ) {
        platform.camera.CodeScanner(
            torchOn = torchOn,
            onTorchAvailable = { torchAvailable = it },
            onTorchChanged = { torchOn = it },
            onCodes = { codes: List<ScannedCode> ->
                if (done) return@CodeScanner
                currentEvents.onInteraction()
                val match = codes.firstOrNull { CodeMatcher.accepts(it.value, targets) }
                if (match != null) {
                    done = true
                    currentEvents.onSolved()
                } else {
                    val value = codes.first().value
                    val now = System.currentTimeMillis()
                    // One buzz per wrong code, not one per camera frame.
                    if (value != wrongCode || now - wrongAt > WRONG_CODE_REPEAT_MILLIS) haptics.reject()
                    wrongCode = value
                    wrongAt = now
                }
            },
            onError = { onCameraError() },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Layout of the barcode mission around a camera [preview] (also used by screenshot tests). */
@Composable
internal fun BarcodeMissionLayout(
    targets: List<RegisteredCode>,
    wrongCode: Boolean,
    torchAvailable: Boolean,
    torchOn: Boolean,
    onTorch: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable BoxScope.() -> Unit,
) {
    val tokens = AppTheme.tokens
    val what = when {
        targets.isEmpty() -> stringResource(R.string.mission_barcode_any)
        targets.size == 1 -> stringResource(R.string.mission_barcode_find, targets.first().label.ifBlank { stringResource(R.string.mission_code_unnamed) })
        else -> stringResource(R.string.mission_barcode_find_any_of, targets.joinToString(stringResource(R.string.mission_list_separator)) { it.label })
    }
    Column(modifier.fillMaxSize().padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.md)) {
        MissionHeader(icon = AppIcons.QrCode, title = stringResource(R.string.mission_barcode_title), progressLabel = what)
        Spacer(Modifier.height(tokens.spacing.md))
        CameraFrame(Modifier.weight(1f), content = preview)
        Spacer(Modifier.height(tokens.spacing.sm))
        FeedbackText(
            text = if (wrongCode) stringResource(R.string.mission_barcode_wrong) else stringResource(R.string.mission_barcode_hint),
            error = wrongCode,
        )
        if (torchAvailable) {
            Spacer(Modifier.height(tokens.spacing.sm))
            TorchButton(torchOn, onTorch, Modifier.fillMaxWidth())
        }
    }
}

/**
 * PHOTO: photograph one of the registered objects. ML Kit labels the photo on the device and the
 * labels are compared with each object's labels (cosine similarity, threshold by difficulty).
 */
@Composable
internal fun PhotoMission(mission: MissionConfig, difficulty: MissionDifficulty, events: MissionEvents, modifier: Modifier = Modifier) {
    val platform = rememberMissionPlatform()
    val graph = LocalAppGraph.current
    val targets by produceState<List<PhotoTarget>?>(null, mission.targetIds) {
        value = try {
            val chosen = if (mission.targetIds.isEmpty()) emptyList() else graph.missionAssets.getPhotoTargets(mission.targetIds)
            // Nothing chosen, or the chosen objects were deleted: any registered object works.
            chosen.ifEmpty { graph.missionAssets.observePhotoTargets().first() }.filter { it.labels.isNotEmpty() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    CameraMissionGate(platform, events, modifier, AppIcons.Camera, blocker = if (targets?.isEmpty() == true) CameraBlocker.NO_OBJECTS else null) { onCameraError ->
        val loaded = targets
        if (loaded == null) LoadingState() else PhotoCaptureContent(platform, loaded, difficulty, events, onCameraError)
    }
}

/** Result of the last photo. */
internal sealed interface PhotoCheck {
    data object Idle : PhotoCheck
    data object Checking : PhotoCheck
    data class Mismatch(val seen: List<String>) : PhotoCheck
    data object Failed : PhotoCheck
}

@Composable
private fun PhotoCaptureContent(
    platform: MissionPlatform,
    targets: List<PhotoTarget>,
    difficulty: MissionDifficulty,
    events: MissionEvents,
    onCameraError: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    val captureState = remember { PhotoCaptureState() }
    var torchOn by remember { mutableStateOf(false) }
    var torchAvailable by remember { mutableStateOf(false) }
    var check by remember { mutableStateOf<PhotoCheck>(PhotoCheck.Idle) }
    var failures by remember { mutableIntStateOf(0) }
    val thumbnails = rememberThumbnails(platform, targets)
    ReportMovement(platform, events)

    PhotoMissionLayout(
        targets = targets,
        thumbnails = thumbnails,
        check = check,
        canCapture = captureState.isReady && check != PhotoCheck.Checking,
        torchAvailable = torchAvailable,
        torchOn = torchOn,
        onTorch = { torchOn = !torchOn },
        onCapture = {
            events.onInteraction()
            scope.launch {
                check = PhotoCheck.Checking
                check = try {
                    val photo = captureState.capture()
                    val labels = platform.labeler.label(photo)
                    if (LabelSimilarity.matchesAny(labels, targets, difficulty)) {
                        events.onSolved()
                        PhotoCheck.Idle
                    } else {
                        haptics.reject()
                        PhotoCheck.Mismatch(LabelSimilarity.topLabels(labels))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failures++
                    if (failures >= MAX_CAPTURE_FAILURES) onCameraError()
                    PhotoCheck.Failed
                }
            }
        },
    ) {
        platform.camera.PhotoCamera(
            torchOn = torchOn,
            onTorchAvailable = { torchAvailable = it },
            onTorchChanged = { torchOn = it },
            captureState = captureState,
            onError = { onCameraError() },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Layout of the photo mission around a camera [preview] (also used by screenshot tests). */
@Composable
internal fun PhotoMissionLayout(
    targets: List<PhotoTarget>,
    thumbnails: Map<Long, Bitmap>,
    check: PhotoCheck,
    canCapture: Boolean,
    torchAvailable: Boolean,
    torchOn: Boolean,
    onTorch: () -> Unit,
    onCapture: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable BoxScope.() -> Unit,
) {
    val tokens = AppTheme.tokens
    val title = if (targets.size == 1) {
        stringResource(R.string.mission_photo_title_one, targets.first().label.ifBlank { stringResource(R.string.mission_object_unnamed) })
    } else {
        stringResource(R.string.mission_photo_title_any)
    }
    Column(modifier.fillMaxSize().padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.md)) {
        MissionHeader(icon = AppIcons.Camera, title = title, progressLabel = stringResource(R.string.mission_photo_hint))
        if (targets.isNotEmpty()) {
            Spacer(Modifier.height(tokens.spacing.sm))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
                items(targets, key = { it.id }) { target -> ReferenceChip(target, thumbnails[target.id]) }
            }
        }
        Spacer(Modifier.height(tokens.spacing.md))
        CameraFrame(Modifier.weight(1f), content = preview)
        Spacer(Modifier.height(tokens.spacing.sm))
        when (check) {
            PhotoCheck.Checking -> Column(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalArrangement = Arrangement.Center) {
                AppLinearProgress(progress = null)
                Spacer(Modifier.height(tokens.spacing.xs))
                FeedbackText(text = stringResource(R.string.mission_photo_checking), error = false)
            }
            is PhotoCheck.Mismatch -> FeedbackText(
                text = if (check.seen.isEmpty()) {
                    stringResource(R.string.mission_photo_mismatch_nothing)
                } else {
                    stringResource(R.string.mission_photo_mismatch, check.seen.joinToString(stringResource(R.string.mission_list_separator)))
                },
                error = true,
            )
            PhotoCheck.Failed -> FeedbackText(text = stringResource(R.string.mission_photo_failed), error = true)
            PhotoCheck.Idle -> FeedbackText(text = null, error = false)
        }
        Spacer(Modifier.height(tokens.spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (torchAvailable) {
                AppIconButton(
                    icon = AppIcons.Lightbulb,
                    contentDescription = stringResource(if (torchOn) R.string.mission_torch_off else R.string.mission_torch_on),
                    onClick = onTorch,
                    variant = if (torchOn) AppIconButtonVariant.Filled else AppIconButtonVariant.Outlined,
                )
                Spacer(Modifier.width(tokens.spacing.md))
            }
            AppButton(
                text = stringResource(R.string.mission_photo_capture),
                onClick = onCapture,
                enabled = canCapture,
                leadingIcon = AppIcons.Camera,
                size = AppButtonSize.Large,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ReferenceChip(target: PhotoTarget, thumbnail: Bitmap?) {
    val tokens = AppTheme.tokens
    Row(
        Modifier
            .themedContainer(tokens.shapes.chip, SolidColor(tokens.colors.surfaceVariant), null, tokens.smallShadow)
            .padding(end = tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PhotoThumbnail(thumbnail, Modifier.size(44.dp))
        Spacer(Modifier.width(tokens.spacing.sm))
        Text(
            target.label.ifBlank { stringResource(R.string.mission_object_unnamed) },
            style = tokens.typography.labelLarge,
            color = tokens.colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A reference photo, or the camera icon when the file is missing (e.g. restored from a backup). */
@Composable
internal fun PhotoThumbnail(bitmap: Bitmap?, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    Box(
        modifier.themedContainer(tokens.shapes.iconContainer, SolidColor(tokens.colors.primaryContainer), null, ShadowSpec.None),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(AppIcons.Image, contentDescription = null, tint = tokens.colors.onPrimaryContainer, modifier = Modifier.fillMaxSize(0.5f))
        }
    }
}

/** Loads small thumbnails of [targets]' reference photos. */
@Composable
internal fun rememberThumbnails(platform: MissionPlatform, targets: List<PhotoTarget>): Map<Long, Bitmap> {
    val thumbnails by produceState(emptyMap<Long, Bitmap>(), targets) {
        val out = HashMap<Long, Bitmap>()
        targets.forEach { target ->
            runCatching { platform.photos.load(target.imagePath, THUMBNAIL_PX) }.getOrNull()?.let { out[target.id] = it }
        }
        value = out
    }
    return thumbnails
}

/** The rounded frame the camera preview sits in, with viewfinder corners. */
@Composable
internal fun CameraFrame(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 160.dp)
            .themedContainer(tokens.shapes.card, SolidColor(c.surfaceVariant), ContainerBorder(tokens.border.width.coerceAtLeast(1.dp), c.outline), tokens.shadow),
        contentAlignment = Alignment.Center,
    ) {
        Icon(AppIcons.Camera, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(40.dp))
        content()
        Viewfinder(Modifier.fillMaxSize().padding(tokens.spacing.xl))
    }
}

/**
 * Viewfinder corners. A camera image can be dark or bright, so the accent stroke sits on a wider
 * halo in the surface colour: one of the two always stands out.
 */
@Composable
private fun Viewfinder(modifier: Modifier) {
    val c = AppTheme.colors
    val accent = c.primary
    val halo = c.surface
    Canvas(modifier) {
        val len = minOf(size.width, size.height) * 0.16f
        val r = size.width
        val b = size.height
        val corners = listOf(
            Offset(0f, 0f) to listOf(Offset(len, 0f), Offset(0f, len)),
            Offset(r, 0f) to listOf(Offset(r - len, 0f), Offset(r, len)),
            Offset(0f, b) to listOf(Offset(len, b), Offset(0f, b - len)),
            Offset(r, b) to listOf(Offset(r - len, b), Offset(r, b - len)),
        )
        listOf(halo to 8.dp.toPx(), accent to 4.dp.toPx()).forEach { (color, width) ->
            corners.forEach { (corner, ends) -> ends.forEach { drawLine(color, corner, it, width, cap = StrokeCap.Round) } }
        }
    }
}

@Composable
private fun TorchButton(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    AppButton(
        text = stringResource(if (on) R.string.mission_torch_off else R.string.mission_torch_on),
        onClick = onToggle,
        variant = if (on) AppButtonVariant.Tonal else AppButtonVariant.Secondary,
        leadingIcon = AppIcons.Lightbulb,
        size = AppButtonSize.Large,
        modifier = modifier,
    )
}

/**
 * Shows [content] when the camera mission can run, otherwise the reason and the switch to math
 * (with "Allow camera" when the permission can still be granted).
 */
@Composable
private fun CameraMissionGate(
    platform: MissionPlatform,
    events: MissionEvents,
    modifier: Modifier,
    icon: ImageVector,
    blocker: CameraBlocker? = null,
    content: @Composable (onCameraError: () -> Unit) -> Unit,
) {
    val tokens = AppTheme.tokens
    val unlocked = rememberUserUnlocked(platform.device)
    val permission = rememberPermissionRequester(listOf(Manifest.permission.CAMERA))
    var cameraFailed by remember { mutableStateOf(false) }
    val problem = when {
        !platform.device.hasCamera -> CameraBlocker.NO_CAMERA
        !unlocked -> CameraBlocker.LOCKED
        !permission.isGranted -> CameraBlocker.PERMISSION
        cameraFailed -> CameraBlocker.CAMERA_ERROR
        else -> blocker
    }
    if (problem == null) {
        Box(modifier.fillMaxSize()) { content { cameraFailed = true } }
        return
    }
    PermissionPrompts(
        permission,
        rationaleTitle = stringResource(R.string.mission_problem_camera_permission_title),
        rationaleMessage = stringResource(R.string.mission_problem_camera_permission_message),
        icon = AppIcons.Camera,
    )
    val (title, message) = when (problem) {
        CameraBlocker.NO_CAMERA -> R.string.mission_problem_no_camera_title to R.string.mission_problem_no_camera_message
        CameraBlocker.LOCKED -> R.string.mission_problem_locked_title to R.string.mission_problem_locked_message
        CameraBlocker.PERMISSION -> R.string.mission_problem_camera_permission_title to R.string.mission_problem_camera_permission_message
        CameraBlocker.CAMERA_ERROR -> R.string.mission_problem_camera_error_title to R.string.mission_problem_camera_error_message
        CameraBlocker.NO_OBJECTS -> R.string.mission_problem_no_objects_title to R.string.mission_problem_no_objects_message
    }
    val canFixPermission = problem == CameraBlocker.PERMISSION && permission.status != PermissionStatus.PermanentlyDenied
    FitOrScrollColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = tokens.spacing.screen, vertical = tokens.spacing.md),
    ) {
        Spacer(Modifier.weight(1f))
        CapabilityProblem(
            icon = icon,
            title = stringResource(title),
            message = stringResource(message),
            onSwitchToMath = events.onSwitchToMath,
            fixLabel = if (canFixPermission) stringResource(R.string.mission_allow_camera) else null,
            onFix = if (canFixPermission) permission::request else null,
        )
    }
}

/** False until the user unlocks the phone after a restart (re-checked every few seconds). */
@Composable
private fun rememberUserUnlocked(device: DeviceState): Boolean {
    var unlocked by remember { mutableStateOf(device.isUserUnlocked()) }
    LaunchedEffect(unlocked) {
        while (!unlocked) {
            delay(UNLOCK_POLL_MILLIS)
            unlocked = device.isUserUnlocked()
        }
    }
    return unlocked
}

/** Carrying the phone around (to the QR code, to the kettle) counts as working on the mission. */
@Composable
private fun ReportMovement(platform: MissionPlatform, events: MissionEvents) {
    val lifecycle = LocalLifecycleOwner.current
    val currentEvents by rememberUpdatedState(events)
    LaunchedEffect(platform, lifecycle) {
        if (!platform.sensors.hasAccelerometer) return@LaunchedEffect
        val detector = MovementDetector()
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            platform.sensors.accelerometer().collect { if (detector.onSample(it)) currentEvents.onInteraction() }
        }
    }
}

private const val WRONG_CODE_REPEAT_MILLIS = 3_000L
private const val MAX_CAPTURE_FAILURES = 3
private const val UNLOCK_POLL_MILLIS = 2_000L
private const val THUMBNAIL_PX = 256
