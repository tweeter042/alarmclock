package io.github.tweeter042.alarmclock.feature.missions.platform

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionLanguage
import io.github.tweeter042.alarmclock.feature.missions.logic.MotionSample
import kotlinx.coroutines.flow.Flow
import java.io.Closeable

/*
 * Everything the missions need from the device (sensors, camera, ML Kit, files), behind small
 * interfaces. Composables get them from [rememberMissionPlatform]; tests and previews provide
 * fakes through [LocalMissionPlatform].
 */

/** Accelerometer and hardware step detector. */
interface MotionSensors {
    val hasAccelerometer: Boolean
    val hasStepDetector: Boolean

    /** Accelerometer samples (≈ 50 Hz) while collected. Completes at once if there is none. */
    fun accelerometer(): Flow<MotionSample>

    /** One emission per step of the hardware step detector (needs ACTIVITY_RECOGNITION). */
    fun steps(): Flow<Unit>
}

/** Device facts that decide whether a mission can run. */
interface DeviceState {
    val hasCamera: Boolean

    /**
     * False in Direct Boot: the phone restarted and has not been unlocked yet. ML Kit (camera
     * missions, handwriting) is not used then; those missions offer math or typing instead.
     */
    fun isUserUnlocked(): Boolean

    fun isGranted(permission: String): Boolean
}

/** A code seen by the scanner. [format] is an ML Kit `Barcode.FORMAT_*` value. */
data class ScannedCode(val value: String, val format: Int)

/** Lets a screen take a picture with the camera shown by [MissionCamera.PhotoCamera]. */
@Stable
class PhotoCaptureState {
    internal var taker: (suspend () -> Bitmap)? by mutableStateOf(null)

    /** True once the camera is running and can take a picture. */
    val isReady: Boolean get() = taker != null

    /** Takes a photo (upright, at most [MAX_PHOTO_DIMENSION] px on its longer side). */
    suspend fun capture(): Bitmap = (taker ?: throw CameraUnavailableException()).invoke()
}

class CameraUnavailableException : IllegalStateException("The camera is not ready")

/** Longest side of photos kept for labeling and as reference pictures. */
const val MAX_PHOTO_DIMENSION: Int = 1280

/**
 * Camera previews. The Android implementation uses CameraX; tests draw a placeholder.
 *
 * [torchOn][CodeScanner] is the light the user asked for. [onTorchChanged] reports whether it
 * is really on: the camera switches it off when it closes (screen off, app in the background),
 * so the light button never shows the wrong state.
 */
interface MissionCamera {
    /** Live preview that reports every QR code / barcode it sees. */
    @Composable
    fun CodeScanner(
        torchOn: Boolean,
        onTorchAvailable: (Boolean) -> Unit,
        onTorchChanged: (Boolean) -> Unit,
        onCodes: (List<ScannedCode>) -> Unit,
        onError: (Throwable) -> Unit,
        modifier: Modifier,
    )

    /** Live preview that can take a picture through [captureState]. */
    @Composable
    fun PhotoCamera(
        torchOn: Boolean,
        onTorchAvailable: (Boolean) -> Unit,
        onTorchChanged: (Boolean) -> Unit,
        captureState: PhotoCaptureState,
        onError: (Throwable) -> Unit,
        modifier: Modifier,
    )
}

/** On-device image labeling (bundled ML Kit model): label → confidence. */
fun interface PhotoLabeler {
    suspend fun label(bitmap: Bitmap): Map<String, Float>
}

/** Reference photos of registered objects (app-private, device-protected storage). */
interface PhotoStore {
    /** Saves [bitmap] as a JPEG and returns its path. */
    suspend fun save(bitmap: Bitmap): String

    /** Loads a photo scaled down to about [maxDimension] px, or null if it is gone. */
    suspend fun load(path: String, maxDimension: Int): Bitmap?

    /** Deletes a photo saved by [save] (other paths are ignored). */
    suspend fun delete(path: String)
}

/** Handwriting recognition models (ML Kit Digital Ink): "en-US" and "th". */
enum class InkLanguage(val tag: String) {
    ENGLISH("en-US"),
    THAI("th"),
    ;

    companion object {
        fun of(language: MissionLanguage): InkLanguage = if (language == MissionLanguage.THAI) THAI else ENGLISH
    }
}

/** One point of a stroke, in canvas pixels, with its time. */
data class InkPoint(val x: Float, val y: Float, val timeMillis: Long)

data class InkStroke(val points: List<InkPoint>)

/** A recognizer bound to one model; close it when the mission ends. */
interface InkRecognizerSession : Closeable {
    /** Recognition candidates, best first. */
    suspend fun recognize(strokes: List<InkStroke>, areaWidth: Float, areaHeight: Float): List<String>
}

interface HandwritingRecognition {
    suspend fun isDownloaded(language: InkLanguage): Boolean

    /** Downloads the model (about 20 MB). Throws on failure. */
    suspend fun download(language: InkLanguage)

    suspend fun delete(language: InkLanguage)

    /** Opens a recognizer; the model must be downloaded. */
    fun openRecognizer(language: InkLanguage): InkRecognizerSession
}

/** The device services used by missions. */
class MissionPlatform(
    val sensors: MotionSensors,
    val device: DeviceState,
    val camera: MissionCamera,
    val labeler: PhotoLabeler,
    val photos: PhotoStore,
    val handwriting: HandwritingRecognition,
)

/** Overrides the platform (tests, previews). Null = the real Android implementation. */
val LocalMissionPlatform = staticCompositionLocalOf<MissionPlatform?> { null }

/** The [MissionPlatform] for this composition. */
@Composable
fun rememberMissionPlatform(): MissionPlatform {
    LocalMissionPlatform.current?.let { return it }
    val context = LocalContext.current.applicationContext
    return remember(context) { AndroidMissionPlatform.create(context) }
}
