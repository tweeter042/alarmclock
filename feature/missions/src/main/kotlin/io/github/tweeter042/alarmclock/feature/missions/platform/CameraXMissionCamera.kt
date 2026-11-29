package io.github.tweeter042.alarmclock.feature.missions.platform

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.TorchState
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max

private const val TAG = "AlarmClock/Camera"
private const val SCANNER_ATTEMPTS = 5
private const val SCANNER_RETRY_MILLIS = 1_000L

/** CameraX previews (PreviewView in an AndroidView) with ML Kit barcode scanning. */
internal object CameraXMissionCamera : MissionCamera {

    @Composable
    override fun CodeScanner(
        torchOn: Boolean,
        onTorchAvailable: (Boolean) -> Unit,
        onTorchChanged: (Boolean) -> Unit,
        onCodes: (List<ScannedCode>) -> Unit,
        onError: (Throwable) -> Unit,
        modifier: Modifier,
    ) {
        val currentOnCodes by rememberUpdatedState(onCodes)
        val currentOnError by rememberUpdatedState(onError)
        // Right after the first unlock following a restart, ML Kit may still be starting up:
        // try a few times before reporting the scanner as unavailable.
        var scanner by remember { mutableStateOf<BarcodeScanner?>(null) }
        LaunchedEffect(Unit) {
            repeat(SCANNER_ATTEMPTS) { attempt ->
                val client = runCatching {
                    BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).build())
                }.onFailure { Log.w(TAG, "Barcode scanner not ready (${it.javaClass.simpleName}), attempt ${attempt + 1}") }.getOrNull()
                if (client != null) {
                    scanner = client
                    return@LaunchedEffect
                }
                delay(SCANNER_RETRY_MILLIS)
            }
            currentOnError(IllegalStateException("Barcode scanner unavailable"))
        }
        val ready = scanner ?: return
        DisposableEffect(ready) { onDispose { runCatching { ready.close() } } }
        val analyzer = remember(ready) { BarcodeAnalyzer(ready) { codes -> currentOnCodes(codes) } }
        CameraXPreview(
            useCase = CameraController.IMAGE_ANALYSIS,
            torchOn = torchOn,
            onTorchAvailable = onTorchAvailable,
            onTorchChanged = onTorchChanged,
            analyzer = analyzer,
            captureState = null,
            onError = { currentOnError(it) },
            modifier = modifier,
        )
    }

    @Composable
    override fun PhotoCamera(
        torchOn: Boolean,
        onTorchAvailable: (Boolean) -> Unit,
        onTorchChanged: (Boolean) -> Unit,
        captureState: PhotoCaptureState,
        onError: (Throwable) -> Unit,
        modifier: Modifier,
    ) {
        CameraXPreview(
            useCase = CameraController.IMAGE_CAPTURE,
            torchOn = torchOn,
            onTorchAvailable = onTorchAvailable,
            onTorchChanged = onTorchChanged,
            analyzer = null,
            captureState = captureState,
            onError = onError,
            modifier = modifier,
        )
    }
}

@Composable
private fun CameraXPreview(
    useCase: Int,
    torchOn: Boolean,
    onTorchAvailable: (Boolean) -> Unit,
    onTorchChanged: (Boolean) -> Unit,
    analyzer: ImageAnalysis.Analyzer?,
    captureState: PhotoCaptureState?,
    onError: (Throwable) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnError by rememberUpdatedState(onError)
    val currentOnTorch by rememberUpdatedState(onTorchAvailable)
    val currentOnTorchChanged by rememberUpdatedState(onTorchChanged)
    val controller = remember { LifecycleCameraController(context) }
    // A shared pool that is never shut down, so a late camera callback can never be rejected.
    val worker = remember { Dispatchers.Default.asExecutor() }

    DisposableEffect(controller, lifecycleOwner) {
        val main = ContextCompat.getMainExecutor(context)
        try {
            controller.setEnabledUseCases(useCase)
            controller.cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            if (analyzer != null) {
                controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                controller.setImageAnalysisAnalyzer(worker, analyzer)
            }
            controller.bindToLifecycle(lifecycleOwner)
            controller.initializationFuture.addListener({
                try {
                    controller.initializationFuture.get()
                    // A phone without a back camera still gets a preview.
                    if (!controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) &&
                        controller.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                    ) {
                        controller.cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
                    }
                    currentOnTorch(controller.cameraInfo?.hasFlashUnit() == true)
                } catch (e: Exception) {
                    Log.w(TAG, "Camera could not start (${e.javaClass.simpleName})")
                    currentOnError(e)
                }
            }, main)
        } catch (e: Exception) {
            Log.w(TAG, "Camera could not be bound (${e.javaClass.simpleName})")
            currentOnError(e)
        }
        onDispose {
            runCatching { controller.clearImageAnalysisAnalyzer() }
            runCatching { controller.unbind() }
        }
    }

    // The light's real state: it goes off whenever the camera closes (screen off, app hidden).
    DisposableEffect(controller, lifecycleOwner) {
        val observer = Observer<Int> { state -> currentOnTorchChanged(state == TorchState.ON) }
        controller.torchState.observe(lifecycleOwner, observer)
        onDispose { controller.torchState.removeObserver(observer) }
    }

    LaunchedEffect(controller, torchOn) {
        val request = runCatching { controller.enableTorch(torchOn) }.getOrNull()
        if (request == null) {
            if (torchOn) currentOnTorchChanged(false)
            return@LaunchedEffect
        }
        // The camera is not running (yet): the light stays off, and the button says so.
        request.addListener({
            if (torchOn && runCatching { request.get() }.isFailure) currentOnTorchChanged(false)
        }, ContextCompat.getMainExecutor(context))
    }

    if (captureState != null) {
        DisposableEffect(captureState, controller) {
            captureState.taker = { controller.takePhoto(worker) }
            onDispose { captureState.taker = null }
        }
    }

    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                // TextureView: the preview clips correctly to rounded containers.
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                this.controller = controller
            }
        },
        modifier = modifier,
    )
}

/** Runs ML Kit on the latest frame; frames are dropped while one is being processed. */
private class BarcodeAnalyzer(
    private val scanner: BarcodeScanner,
    private val onCodes: (List<ScannedCode>) -> Unit,
) : ImageAnalysis.Analyzer {

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val media = image.image
        if (media == null) {
            image.close()
            return
        }
        val input = try {
            InputImage.fromMediaImage(media, image.imageInfo.rotationDegrees)
        } catch (e: Exception) {
            image.close()
            return
        }
        scanner.process(input)
            .addOnSuccessListener { barcodes ->
                val codes = barcodes.mapNotNull { b -> b.rawValue?.takeIf { it.isNotBlank() }?.let { ScannedCode(it, b.format) } }
                if (codes.isNotEmpty()) onCodes(codes)
            }
            .addOnCompleteListener { image.close() }
    }
}

/** Takes one picture, upright and scaled to at most [MAX_PHOTO_DIMENSION] px. */
private suspend fun LifecycleCameraController.takePhoto(worker: Executor): Bitmap =
    suspendCancellableCoroutine { continuation ->
        try {
            takePicture(worker, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val bitmap = image.toBitmap().uprightAndScaled(image.imageInfo.rotationDegrees, MAX_PHOTO_DIMENSION)
                        continuation.resume(bitmap)
                    } catch (e: Throwable) {
                        continuation.resumeWithException(e)
                    } finally {
                        image.close()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    continuation.resumeWithException(exception)
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "Photo could not be taken (${e.javaClass.simpleName})")
            continuation.resumeWithException(e)
        }
    }

internal fun Bitmap.uprightAndScaled(rotationDegrees: Int, maxDimension: Int): Bitmap {
    val longest = max(width, height)
    val scale = if (longest > maxDimension) maxDimension.toFloat() / longest else 1f
    if (rotationDegrees == 0 && scale == 1f) return this
    val matrix = Matrix().apply {
        postScale(scale, scale)
        postRotate(rotationDegrees.toFloat())
    }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}
