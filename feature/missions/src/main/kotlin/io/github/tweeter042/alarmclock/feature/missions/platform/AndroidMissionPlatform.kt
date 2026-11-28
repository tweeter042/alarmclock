package io.github.tweeter042.alarmclock.feature.missions.platform

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.UserManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.mlkit.common.MlKit
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import io.github.tweeter042.alarmclock.feature.missions.logic.MotionSample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val TAG = "AlarmClock/Missions"

/** The real [MissionPlatform]: SensorManager, CameraX, ML Kit and app-private files. */
internal object AndroidMissionPlatform {
    fun create(context: Context): MissionPlatform {
        val app = context.applicationContext ?: context
        return MissionPlatform(
            sensors = AndroidMotionSensors(app),
            device = AndroidDeviceState(app),
            camera = CameraXMissionCamera,
            labeler = MlKitPhotoLabeler(app),
            photos = FilePhotoStore(app),
            handwriting = MlKitHandwriting(app),
        )
    }
}

/**
 * ML Kit normally starts from a content provider, which does not run in Direct Boot. Calling this
 * first makes ML Kit usable in every case; it is a no-op when ML Kit is already initialised.
 */
internal object MlKitInit {
    @Volatile
    private var initialized = false

    fun ensure(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            try {
                MlKit.initialize(context.applicationContext ?: context)
            } catch (e: IllegalStateException) {
                // Already initialised by MlKitInitProvider.
            }
            initialized = true
        }
    }
}

internal class AndroidMotionSensors(context: Context) : MotionSensors {
    private val manager: SensorManager? = context.getSystemService(SensorManager::class.java)

    override val hasAccelerometer: Boolean get() = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
    override val hasStepDetector: Boolean get() = manager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null

    override fun accelerometer(): Flow<MotionSample> = callbackFlow {
        val sensorManager = manager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || sensor == null) {
            close()
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                trySend(MotionSample(event.values[0], event.values[1], event.values[2], event.timestamp / 1_000_000L))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (!sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)) {
            Log.w(TAG, "Accelerometer could not be registered")
            close()
            return@callbackFlow
        }
        awaitClose { sensorManager.unregisterListener(listener) }
    }

    override fun steps(): Flow<Unit> = callbackFlow {
        val sensorManager = manager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        if (sensorManager == null || sensor == null) {
            close()
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                repeat(event.values.firstOrNull()?.toInt()?.coerceIn(1, 4) ?: 1) { trySend(Unit) }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (!sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)) {
            Log.w(TAG, "Step detector could not be registered")
            close()
            return@callbackFlow
        }
        awaitClose { sensorManager.unregisterListener(listener) }
    }
}

internal class AndroidDeviceState(private val context: Context) : DeviceState {
    override val hasCamera: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

    override fun isUserUnlocked(): Boolean =
        context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true

    override fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

/** ML Kit image labeling with the bundled default model. */
internal class MlKitPhotoLabeler(private val context: Context) : PhotoLabeler {
    override suspend fun label(bitmap: Bitmap): Map<String, Float> = withContext(Dispatchers.Default) {
        MlKitInit.ensure(context)
        val labeler = ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(LABEL_CONFIDENCE).build())
        try {
            labeler.process(InputImage.fromBitmap(bitmap, 0)).await()
                .associate { it.text to it.confidence }
        } finally {
            labeler.close()
        }
    }

    private companion object {
        /** Low enough to give several labels per photo, so similar photos share some of them. */
        const val LABEL_CONFIDENCE = 0.3f
    }
}

/** Reference photos in device-protected app storage, so the ring screen can show them in Direct Boot. */
internal class FilePhotoStore(context: Context) : PhotoStore {
    private val dir: File by lazy {
        File(context.createDeviceProtectedStorageContext().filesDir, DIRECTORY).apply { mkdirs() }
    }

    override suspend fun save(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val file = File(dir, "object_${UUID.randomUUID()}.jpg")
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out) }
        file.absolutePath
    }

    override suspend fun load(path: String, maxDimension: Int): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.isFile) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDimension) sample *= 2
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    override suspend fun delete(path: String) {
        withContext(Dispatchers.IO) {
            val file = File(path)
            // Only ever delete our own pictures.
            if (file.canonicalFile.parentFile == dir.canonicalFile) file.delete()
        }
    }

    private companion object {
        const val DIRECTORY = "mission_photos"
        const val JPEG_QUALITY = 88
    }
}

/** ML Kit Digital Ink Recognition. Models are downloaded on demand. */
internal class MlKitHandwriting(private val context: Context) : HandwritingRecognition {

    private fun manager(): RemoteModelManager {
        MlKitInit.ensure(context)
        return RemoteModelManager.getInstance()
    }

    private fun model(language: InkLanguage): DigitalInkRecognitionModel {
        val id = DigitalInkRecognitionModelIdentifier.fromLanguageTag(language.tag)
            ?: throw IllegalArgumentException("No handwriting model for ${language.tag}")
        return DigitalInkRecognitionModel.builder(id).build()
    }

    override suspend fun isDownloaded(language: InkLanguage): Boolean =
        manager().isModelDownloaded(model(language)).await() == true

    override suspend fun download(language: InkLanguage) {
        manager().download(model(language), DownloadConditions.Builder().build()).await()
    }

    override suspend fun delete(language: InkLanguage) {
        manager().deleteDownloadedModel(model(language)).await()
    }

    override fun openRecognizer(language: InkLanguage): InkRecognizerSession {
        MlKitInit.ensure(context)
        val recognizer = DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model(language)).build())
        return object : InkRecognizerSession {
            override suspend fun recognize(strokes: List<InkStroke>, areaWidth: Float, areaHeight: Float): List<String> {
                val ink = Ink.builder()
                strokes.filter { it.points.isNotEmpty() }.forEach { stroke ->
                    val builder = Ink.Stroke.builder()
                    stroke.points.forEach { p -> builder.addPoint(Ink.Point.create(p.x, p.y, p.timeMillis)) }
                    ink.addStroke(builder.build())
                }
                val recognitionContext = RecognitionContext.builder()
                    .setPreContext("")
                    .setWritingArea(WritingArea(areaWidth.coerceAtLeast(1f), areaHeight.coerceAtLeast(1f)))
                    .build()
                return recognizer.recognize(ink.build(), recognitionContext).await().candidates.map { it.text }
            }

            override fun close() {
                runCatching { recognizer.close() }
            }
        }
    }
}
