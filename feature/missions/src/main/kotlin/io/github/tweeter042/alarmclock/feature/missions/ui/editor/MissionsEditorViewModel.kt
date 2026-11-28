package io.github.tweeter042.alarmclock.feature.missions.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.model.repository.MissionAssetRepository
import io.github.tweeter042.alarmclock.feature.missions.platform.HandwritingRecognition
import io.github.tweeter042.alarmclock.feature.missions.ui.handwriting.InkModelTracker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn

/** Data the missions editor shows besides the missions themselves. */
internal class MissionsEditorViewModel(
    assets: MissionAssetRepository,
    handwriting: HandwritingRecognition,
) : ViewModel() {

    /** Registered QR codes / barcodes (targets of BARCODE missions). */
    val codes: StateFlow<List<RegisteredCode>> = assets.observeCodes()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    /** Registered photo objects (targets of PHOTO missions). */
    val photos: StateFlow<List<PhotoTarget>> = assets.observePhotoTargets()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    /** Handwriting models, for HANDWRITING missions. */
    val ink = InkModelTracker(handwriting, viewModelScope)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
