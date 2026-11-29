package io.github.tweeter042.alarmclock.feature.missions.support

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.engine.ReliabilityChecker
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository
import io.github.tweeter042.alarmclock.core.model.repository.EventLogRepository
import io.github.tweeter042.alarmclock.core.model.repository.HolidayRepository
import io.github.tweeter042.alarmclock.core.model.repository.LocationAlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.MissionAssetRepository
import io.github.tweeter042.alarmclock.core.model.repository.RoutineRepository
import io.github.tweeter042.alarmclock.core.model.repository.SecretStore
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.repository.StopwatchRepository
import io.github.tweeter042.alarmclock.core.model.repository.TimerRepository
import io.github.tweeter042.alarmclock.core.model.repository.WorldClockRepository
import io.github.tweeter042.alarmclock.core.model.service.BackupManager
import io.github.tweeter042.alarmclock.core.model.service.BriefingComposer
import io.github.tweeter042.alarmclock.core.model.service.BuildInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.ChangelogRepository
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.NewsProvider
import io.github.tweeter042.alarmclock.core.model.service.QuoteProvider
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.Speaker
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.AppIconController
import io.github.tweeter042.alarmclock.feature.missions.logic.MotionSample
import io.github.tweeter042.alarmclock.feature.missions.platform.DeviceState
import io.github.tweeter042.alarmclock.feature.missions.platform.HandwritingRecognition
import io.github.tweeter042.alarmclock.feature.missions.platform.InkLanguage
import io.github.tweeter042.alarmclock.feature.missions.platform.InkRecognizerSession
import io.github.tweeter042.alarmclock.feature.missions.platform.InkStroke
import io.github.tweeter042.alarmclock.feature.missions.platform.MissionCamera
import io.github.tweeter042.alarmclock.feature.missions.platform.MissionPlatform
import io.github.tweeter042.alarmclock.feature.missions.platform.MotionSensors
import io.github.tweeter042.alarmclock.feature.missions.platform.PhotoCaptureState
import io.github.tweeter042.alarmclock.feature.missions.platform.PhotoLabeler
import io.github.tweeter042.alarmclock.feature.missions.platform.PhotoStore
import io.github.tweeter042.alarmclock.feature.missions.platform.ScannedCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> get() = state
    override suspend fun current(): AppSettings = state.value
    override suspend fun update(transform: (AppSettings) -> AppSettings) = state.update(transform)
}

/** Codes and photo targets in memory; ids are assigned from 1. */
class FakeMissionAssetRepository(
    codes: List<RegisteredCode> = emptyList(),
    photos: List<PhotoTarget> = emptyList(),
) : MissionAssetRepository {
    val codes = MutableStateFlow(codes)
    val photos = MutableStateFlow(photos)
    var failWrites = false
    private var nextId = 100L

    override fun observeCodes(): Flow<List<RegisteredCode>> = codes
    override suspend fun getCodes(ids: List<Long>): List<RegisteredCode> = ids.mapNotNull { id -> codes.value.firstOrNull { it.id == id } }
    override suspend fun upsertCode(code: RegisteredCode): Long {
        check(!failWrites) { "write failed" }
        val id = if (code.id == 0L) nextId++ else code.id
        codes.update { list -> list.filterNot { it.id == id } + code.copy(id = id) }
        return id
    }
    override suspend fun deleteCode(id: Long) = codes.update { list -> list.filterNot { it.id == id } }
    override fun observePhotoTargets(): Flow<List<PhotoTarget>> = photos
    override suspend fun getPhotoTargets(ids: List<Long>): List<PhotoTarget> = ids.mapNotNull { id -> photos.value.firstOrNull { it.id == id } }
    override suspend fun upsertPhotoTarget(target: PhotoTarget): Long {
        check(!failWrites) { "write failed" }
        val id = if (target.id == 0L) nextId++ else target.id
        photos.update { list -> list.filterNot { it.id == id } + target.copy(id = id) }
        return id
    }
    override suspend fun deletePhotoTarget(id: Long) = photos.update { list -> list.filterNot { it.id == id } }
}

/** An [AppGraph] with settings and mission assets; everything else is unused by this module. */
class TestAppGraph(
    override val missionAssets: MissionAssetRepository = FakeMissionAssetRepository(),
    override val settings: SettingsRepository = FakeSettingsRepository(),
) : AppGraph {
    override val buildInfo = BuildInfo("io.github.tweeter042.alarmclock", "1.0.0", 1, "2026-11-28T09:00:00+07:00", "", true)
    override val appScope: CoroutineScope = CoroutineScope(SupervisorJob())
    override val secrets: SecretStore get() = unused()
    override val alarms: AlarmRepository get() = unused()
    override val holidays: HolidayRepository get() = unused()
    override val timers: TimerRepository get() = unused()
    override val stopwatch: StopwatchRepository get() = unused()
    override val worldClocks: WorldClockRepository get() = unused()
    override val events: EventLogRepository get() = unused()
    override val routine: RoutineRepository get() = unused()
    override val calendarRules: CalendarRuleRepository get() = unused()
    override val locationAlarms: LocationAlarmRepository get() = unused()
    override val backup: BackupManager get() = unused()
    override val changelog: ChangelogRepository get() = unused()
    override val appIcons: AppIconController get() = unused()
    override val engine: AlarmEngine get() = unused()
    override val reliability: ReliabilityChecker get() = unused()
    override val weather: WeatherProvider get() = unused()
    override val holidayProvider: HolidayProvider get() = unused()
    override val calendar: CalendarSource get() = unused()
    override val speaker: Speaker get() = unused()
    override val briefing: BriefingComposer get() = unused()
    override val quotes: QuoteProvider get() = unused()
    override val news: NewsProvider get() = unused()
    override val smartHome: SmartHomeController get() = unused()
    override val wear: WearBridge get() = unused()
    override val health: HealthSleepSource get() = unused()
    override val music: MusicLauncher get() = unused()

    private fun unused(): Nothing = error("Not used by feature:missions tests")
}

class FakeMotionSensors(
    override var hasAccelerometer: Boolean = true,
    override var hasStepDetector: Boolean = true,
) : MotionSensors {
    val samples = MutableSharedFlow<MotionSample>(extraBufferCapacity = 256)
    val stepEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 256)
    override fun accelerometer(): Flow<MotionSample> = samples
    override fun steps(): Flow<Unit> = stepEvents.map { }
}

class FakeDeviceState(
    override var hasCamera: Boolean = true,
    var unlocked: Boolean = true,
    val granted: MutableSet<String> = mutableSetOf(),
) : DeviceState {
    override fun isUserUnlocked(): Boolean = unlocked
    override fun isGranted(permission: String): Boolean = permission in granted
}

/** Draws a soft gradient instead of a camera feed; scanned codes are pushed with [scan]. */
class FakeMissionCamera(private val photo: () -> Bitmap = { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }) : MissionCamera {
    private var listener: ((List<ScannedCode>) -> Unit)? = null

    fun scan(value: String, format: Int = 256) = listener?.invoke(listOf(ScannedCode(value, format)))

    @Composable
    override fun CodeScanner(
        torchOn: Boolean,
        onTorchAvailable: (Boolean) -> Unit,
        onTorchChanged: (Boolean) -> Unit,
        onCodes: (List<ScannedCode>) -> Unit,
        onError: (Throwable) -> Unit,
        modifier: Modifier,
    ) {
        DisposableEffect(onCodes) {
            listener = onCodes
            onTorchAvailable(true)
            onDispose { listener = null }
        }
        CameraPlaceholder(modifier)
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
        DisposableEffect(captureState) {
            captureState.taker = { photo() }
            onTorchAvailable(true)
            onDispose { captureState.taker = null }
        }
        CameraPlaceholder(modifier)
    }
}

/** A dim "camera feed" for screenshots. */
@Composable
fun CameraPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF3A3F47), Color(0xFF1C1F24), Color(0xFF2B2E33)))),
    )
}

class FakePhotoLabeler(var result: Map<String, Float> = mapOf("Kettle" to 0.9f, "Kitchen appliance" to 0.7f)) : PhotoLabeler {
    var failure: Exception? = null
    override suspend fun label(bitmap: Bitmap): Map<String, Float> {
        failure?.let { throw it }
        return result
    }
}

class FakePhotoStore : PhotoStore {
    val files = mutableMapOf<String, Bitmap>()
    val deleted = mutableListOf<String>()
    private var next = 1
    override suspend fun save(bitmap: Bitmap): String = "/photos/object_${next++}.jpg".also { files[it] = bitmap }
    override suspend fun load(path: String, maxDimension: Int): Bitmap? = files[path]
    override suspend fun delete(path: String) {
        deleted += path
        files.remove(path)
    }
}

class FakeHandwriting(
    val downloaded: MutableSet<InkLanguage> = mutableSetOf(),
    var candidates: List<String> = emptyList(),
) : HandwritingRecognition {
    var failDownload = false
    var failRecognize = false
    val recognized = mutableListOf<List<InkStroke>>()

    override suspend fun isDownloaded(language: InkLanguage): Boolean = language in downloaded
    override suspend fun download(language: InkLanguage) {
        check(!failDownload) { "offline" }
        downloaded += language
    }
    override suspend fun delete(language: InkLanguage) {
        downloaded -= language
    }
    override fun openRecognizer(language: InkLanguage): InkRecognizerSession = object : InkRecognizerSession {
        override suspend fun recognize(strokes: List<InkStroke>, areaWidth: Float, areaHeight: Float): List<String> {
            check(!failRecognize) { "recognizer failed" }
            recognized += strokes
            return candidates
        }
        override fun close() = Unit
    }
}

/** A complete fake platform; tweak the parts a test needs. */
class FakePlatform(
    val sensors: FakeMotionSensors = FakeMotionSensors(),
    val device: FakeDeviceState = FakeDeviceState(),
    val camera: FakeMissionCamera = FakeMissionCamera(),
    val labeler: FakePhotoLabeler = FakePhotoLabeler(),
    val photos: FakePhotoStore = FakePhotoStore(),
    val handwriting: FakeHandwriting = FakeHandwriting(),
) {
    val platform = MissionPlatform(sensors, device, camera, labeler, photos, handwriting)
}
