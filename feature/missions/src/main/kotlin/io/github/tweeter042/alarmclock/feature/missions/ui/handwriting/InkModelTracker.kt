package io.github.tweeter042.alarmclock.feature.missions.ui.handwriting

import android.util.Log
import io.github.tweeter042.alarmclock.feature.missions.platform.HandwritingRecognition
import io.github.tweeter042.alarmclock.feature.missions.platform.InkLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where a handwriting model stands on this phone. */
internal enum class InkModelStatus { CHECKING, DOWNLOADED, NOT_DOWNLOADED, DOWNLOADING, DELETING, FAILED }

/**
 * Status of the handwriting models, with download and delete. Used by the editor and the
 * "Handwriting recognition" screen. Every failure ends in [InkModelStatus.FAILED] (never thrown).
 */
internal class InkModelTracker(
    private val handwriting: HandwritingRecognition,
    private val scope: CoroutineScope,
) {
    private val state = MutableStateFlow(InkLanguage.entries.associateWith { InkModelStatus.CHECKING })
    val statuses: StateFlow<Map<InkLanguage, InkModelStatus>> = state.asStateFlow()

    /** Looks again; [quietly] keeps the known status on show meanwhile (no "Checking" flash). */
    fun refresh(language: InkLanguage, quietly: Boolean = false) {
        val now = status(language)
        if (now == InkModelStatus.DOWNLOADING || now == InkModelStatus.DELETING) return
        val during = if (quietly) now else InkModelStatus.CHECKING
        run(language, during) { if (handwriting.isDownloaded(language)) InkModelStatus.DOWNLOADED else InkModelStatus.NOT_DOWNLOADED }
    }

    fun refreshAll() = InkLanguage.entries.forEach(::refresh)

    fun download(language: InkLanguage) {
        if (status(language) == InkModelStatus.DOWNLOADING) return
        run(language, InkModelStatus.DOWNLOADING) {
            handwriting.download(language)
            if (handwriting.isDownloaded(language)) InkModelStatus.DOWNLOADED else InkModelStatus.FAILED
        }
    }

    fun delete(language: InkLanguage) {
        run(language, InkModelStatus.DELETING) {
            handwriting.delete(language)
            InkModelStatus.NOT_DOWNLOADED
        }
    }

    fun status(language: InkLanguage): InkModelStatus = state.value.getValue(language)

    private fun run(language: InkLanguage, during: InkModelStatus, block: suspend () -> InkModelStatus) {
        set(language, during)
        scope.launch {
            val result = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Handwriting model ${language.tag}: ${during.name.lowercase()} failed (${e.javaClass.simpleName})")
                InkModelStatus.FAILED
            }
            set(language, result)
        }
    }

    private fun set(language: InkLanguage, status: InkModelStatus) = state.update { it + (language to status) }

    private companion object {
        const val TAG = "AlarmClock/Missions"
    }
}
