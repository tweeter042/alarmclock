package io.github.tweeter042.alarmclock.feature.settings.backup

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.BackupManager
import io.github.tweeter042.alarmclock.core.model.service.BackupSummary
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BackupSettings
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

enum class BackupOperation { EXPORT, IMPORT, BACK_UP_NOW, CHOOSE_FOLDER }

/** The outcome shown after an operation (a dialog or a snackbar). */
sealed interface BackupResult {
    data class Exported(val summary: BackupSummary) : BackupResult
    data class Imported(val summary: BackupSummary, val replaced: Boolean) : BackupResult
    data class BackedUp(val atMillis: Long) : BackupResult

    /** [messageRes] is the error's own explanation ([LocalizedError]); null = generic message. */
    data class Failed(val operation: BackupOperation, @param:StringRes val messageRes: Int?) : BackupResult
}

data class BackupUiState(
    val loaded: Boolean = false,
    val backup: BackupSettings = BackupSettings(),
    /** Display name of the automatic-backup folder, when known. */
    val folderName: String? = null,
    /** False when the folder's access permission is gone (choose it again). */
    val folderWritable: Boolean = true,
    val running: BackupOperation? = null,
    val result: BackupResult? = null,
) {
    val hasFolder: Boolean get() = !backup.treeUri.isNullOrBlank()
    val busy: Boolean get() = running != null
}

/**
 * Export, import and automatic backups. Streams and folder permissions go through
 * [BackupStorage]; the backup itself is [BackupManager] (core:data).
 */
class BackupViewModel(
    private val settings: SettingsRepository,
    private val backup: BackupManager,
    private val storage: BackupStorage,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val mutableState = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            settings.settings
                .catch { emit(AppSettings()) }
                .collect { appSettings ->
                    val previous = mutableState.value
                    val backupSettings = appSettings.backup
                    mutableState.update { it.copy(loaded = true, backup = backupSettings) }
                    if (backupSettings.treeUri != previous.backup.treeUri || !previous.loaded) refreshFolder()
                }
        }
    }

    /** Re-reads the folder's name and access (the user may have revoked it in the meantime). */
    fun refreshFolder() {
        val tree = mutableState.value.backup.treeUri?.takeIf { it.isNotBlank() }
        if (tree == null) {
            mutableState.update { it.copy(folderName = null, folderWritable = true) }
            return
        }
        viewModelScope.launch {
            val (name, writable) = withContext(io) { storage.folderName(tree) to storage.canWrite(tree) }
            if (mutableState.value.backup.treeUri == tree) mutableState.update { it.copy(folderName = name, folderWritable = writable) }
        }
    }

    /** Writes a backup to the document the user created (ACTION_CREATE_DOCUMENT). */
    fun export(documentUri: String) = run(BackupOperation.EXPORT) {
        val result = withContext(io) {
            val out = storage.openOutput(documentUri) ?: throw IOException("The file could not be opened")
            out.use { backup.exportTo(it) }
        }
        result.fold({ BackupResult.Exported(it) }, { failure(BackupOperation.EXPORT, it) })
    }

    /** Restores the backup the user picked; [replace] wipes the current data first. */
    fun import(documentUri: String, replace: Boolean) = run(BackupOperation.IMPORT) {
        val result = withContext(io) {
            val input = storage.openInput(documentUri) ?: throw IOException("The file could not be opened")
            input.use { backup.importFrom(it, replace) }
        }
        // A restore can bring other backup settings along.
        runCatching { storage.syncSchedule(settings.current().backup) }
        result.fold({ BackupResult.Imported(it, replace) }, { failure(BackupOperation.IMPORT, it) })
    }

    /** An automatic-style backup into the chosen folder, right now. */
    fun backUpNow() = run(BackupOperation.BACK_UP_NOW) {
        val result = withContext(io) { backup.autoBackupNow() }
        result.fold({ BackupResult.BackedUp(clock()) }, { failure(BackupOperation.BACK_UP_NOW, it) })
            .also { if (it is BackupResult.Failed) refreshFolder() }
    }

    /** Turning automatic backup on needs a folder; the screen asks for one first if there is none. */
    fun setAutoBackup(enabled: Boolean) {
        if (enabled && !mutableState.value.hasFolder) return
        updateBackup { it.copy(autoBackupEnabled = enabled) }
    }

    /**
     * The folder picked with ACTION_OPEN_DOCUMENT_TREE becomes the automatic-backup folder;
     * [enable] also turns automatic backup on (when the switch asked for a folder).
     */
    fun chooseFolder(treeUri: String, enable: Boolean = false) {
        viewModelScope.launch {
            val kept = withContext(io) { storage.takeFolder(treeUri) }
            if (!kept) {
                mutableState.update { it.copy(result = BackupResult.Failed(BackupOperation.CHOOSE_FOLDER, null)) }
                return@launch
            }
            val old = mutableState.value.backup.treeUri
            updateBackup { it.copy(treeUri = treeUri, autoBackupEnabled = it.autoBackupEnabled || enable) }
            if (!old.isNullOrBlank() && old != treeUri) withContext(io) { storage.releaseFolder(old) }
            refreshFolder()
        }
    }

    fun setInterval(days: Int) = updateBackup { it.copy(intervalDays = BackupLogic.coerceInterval(days)) }

    fun consumeResult() = mutableState.update { it.copy(result = null) }

    private fun updateBackup(transform: (BackupSettings) -> BackupSettings) {
        viewModelScope.launch {
            try {
                settings.update { it.copy(backup = transform(it.backup)) }
                val updated = settings.current().backup
                withContext(io) { storage.syncSchedule(updated) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(result = BackupResult.Failed(BackupOperation.CHOOSE_FOLDER, null)) }
            }
        }
    }

    private fun run(operation: BackupOperation, block: suspend () -> BackupResult) {
        if (mutableState.value.running != null) return
        mutableState.update { it.copy(running = operation, result = null) }
        viewModelScope.launch {
            val result = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure(operation, e)
            }
            mutableState.update { it.copy(running = null, result = result) }
        }
    }

    private fun failure(operation: BackupOperation, error: Throwable): BackupResult.Failed =
        BackupResult.Failed(operation, (error as? LocalizedError)?.messageRes)
}
