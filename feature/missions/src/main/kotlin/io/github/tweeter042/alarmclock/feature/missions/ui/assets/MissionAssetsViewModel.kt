package io.github.tweeter042.alarmclock.feature.missions.ui.assets

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.model.repository.MissionAssetRepository
import io.github.tweeter042.alarmclock.feature.missions.logic.CodeMatcher
import io.github.tweeter042.alarmclock.feature.missions.platform.PhotoLabeler
import io.github.tweeter042.alarmclock.feature.missions.platform.PhotoStore
import io.github.tweeter042.alarmclock.feature.missions.platform.ScannedCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A scanned code waiting for its name. */
data class PendingCode(val value: String, val format: Int)

/** The photo being registered. */
sealed interface PhotoDraft {
    val photo: Bitmap

    /** ML Kit is looking at the photo. */
    data class Labeling(override val photo: Bitmap) : PhotoDraft

    /** Labels found: ready to be named and saved. */
    data class Ready(override val photo: Bitmap, val labels: Map<String, Float>) : PhotoDraft

    /** Nothing recognisable (too dark, too blurry, blank wall): retake. */
    data class NothingFound(override val photo: Bitmap) : PhotoDraft

    /** Labeling failed. */
    data class Failed(override val photo: Bitmap) : PhotoDraft
}

/** One-off messages for the snackbar. */
sealed interface AssetMessage {
    data class CodeSaved(val label: String) : AssetMessage
    data class Duplicate(val existing: RegisteredCode) : AssetMessage
    data class ObjectSaved(val label: String) : AssetMessage
    data class Deleted(val label: String) : AssetMessage
    data object SaveFailed : AssetMessage
}

/**
 * Registered QR codes / barcodes and photo objects: scan → name → save, photograph → label →
 * name → save, and delete (photo files included).
 */
internal class MissionAssetsViewModel(
    private val assets: MissionAssetRepository,
    private val labeler: PhotoLabeler,
    private val photos: PhotoStore,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    val codes: StateFlow<List<RegisteredCode>?> = assets.observeCodes()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val objects: StateFlow<List<PhotoTarget>?> = assets.observePhotoTargets()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val pending = MutableStateFlow<PendingCode?>(null)
    val pendingCode: StateFlow<PendingCode?> = pending.asStateFlow()

    private val draft = MutableStateFlow<PhotoDraft?>(null)
    val photoDraft: StateFlow<PhotoDraft?> = draft.asStateFlow()

    private val messageChannel = Channel<AssetMessage>(Channel.BUFFERED)
    val messages: Flow<AssetMessage> = messageChannel.receiveAsFlow()

    private var labelJob: Job? = null

    private var checkingCode: String? = null

    /**
     * A code was scanned (called for every camera frame that shows one). A new code waits in
     * [pendingCode] for its name; a code that is already registered is reported once as
     * [AssetMessage.Duplicate].
     */
    fun onCodeScanned(code: ScannedCode) {
        val value = code.value.trim()
        if (value.isEmpty() || pending.value != null || checkingCode == value) return
        checkingCode = value
        viewModelScope.launch {
            try {
                val known = codes.value ?: runCatching { assets.observeCodes().first() }.getOrDefault(emptyList())
                val existing = CodeMatcher.find(value, known)
                if (existing != null) {
                    messageChannel.send(AssetMessage.Duplicate(existing))
                    // Keep ignoring the same code for a moment instead of repeating the message.
                    delay(DUPLICATE_QUIET_MILLIS)
                } else {
                    pending.value = PendingCode(value, code.format)
                }
            } finally {
                checkingCode = null
            }
        }
    }

    fun cancelCode() {
        pending.value = null
    }

    fun saveCode(label: String) {
        val code = pending.value ?: return
        val name = label.trim()
        viewModelScope.launch {
            try {
                assets.upsertCode(RegisteredCode(label = name, value = code.value, format = code.format, createdAt = clock()))
                pending.value = null
                messageChannel.send(AssetMessage.CodeSaved(name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Code could not be saved (${e.javaClass.simpleName})")
                messageChannel.send(AssetMessage.SaveFailed)
            }
        }
    }

    fun deleteCode(code: RegisteredCode) {
        viewModelScope.launch {
            try {
                assets.deleteCode(code.id)
                messageChannel.send(AssetMessage.Deleted(code.label))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messageChannel.send(AssetMessage.SaveFailed)
            }
        }
    }

    /** A reference photo was taken: find out what is on it. */
    fun onPhotoCaptured(photo: Bitmap) {
        labelJob?.cancel()
        draft.value = PhotoDraft.Labeling(photo)
        labelJob = viewModelScope.launch {
            draft.value = try {
                val labels = labeler.label(photo)
                if (labels.isEmpty()) PhotoDraft.NothingFound(photo) else PhotoDraft.Ready(photo, labels)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Photo could not be labelled (${e.javaClass.simpleName})")
                PhotoDraft.Failed(photo)
            }
        }
    }

    fun cancelPhoto() {
        labelJob?.cancel()
        draft.value = null
    }

    fun savePhoto(label: String) {
        val ready = draft.value as? PhotoDraft.Ready ?: return
        val name = label.trim()
        viewModelScope.launch {
            var path: String? = null
            try {
                path = photos.save(ready.photo)
                assets.upsertPhotoTarget(PhotoTarget(label = name, imagePath = path, labels = ready.labels, createdAt = clock()))
                draft.value = null
                messageChannel.send(AssetMessage.ObjectSaved(name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Photo object could not be saved (${e.javaClass.simpleName})")
                path?.let { runCatching { photos.delete(it) } }
                messageChannel.send(AssetMessage.SaveFailed)
            }
        }
    }

    fun deletePhoto(target: PhotoTarget) {
        viewModelScope.launch {
            try {
                assets.deletePhotoTarget(target.id)
                // The repository only removes the metadata; the picture is ours to delete.
                runCatching { photos.delete(target.imagePath) }
                messageChannel.send(AssetMessage.Deleted(target.label))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messageChannel.send(AssetMessage.SaveFailed)
            }
        }
    }

    /** Thumbnail of a registered object (null when the file is missing, e.g. after a restore). */
    suspend fun thumbnail(target: PhotoTarget): Bitmap? = runCatching { photos.load(target.imagePath, THUMBNAIL_PX) }.getOrNull()

    private companion object {
        const val TAG = "AlarmClock/Missions"
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val THUMBNAIL_PX = 256
        const val DUPLICATE_QUIET_MILLIS = 3_000L
    }
}
