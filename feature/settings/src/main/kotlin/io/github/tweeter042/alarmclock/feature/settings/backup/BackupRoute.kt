package io.github.tweeter042.alarmclock.feature.settings.backup

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.settings.R
import kotlinx.coroutines.launch

/** What "Restore backup" may pick: JSON files are reported in several ways by file providers. */
private val BACKUP_MIME_TYPES = arrayOf(BackupLogic.MIME_TYPE, "text/plain", "application/octet-stream")

/** Settings › Backup & restore. */
@Composable
internal fun BackupRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    val clock = LocalUiClock.current
    val vm = appViewModel { g -> BackupViewModel(g.settings, g.backup, AndroidBackupStorage(context)) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val f = rememberUiFormatters()
    var pendingImport by rememberSaveable { mutableStateOf<String?>(null) }
    val noPicker = stringResource(R.string.settings_no_file_picker)

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupLogic.MIME_TYPE)) { uri ->
        if (uri != null) vm.export(uri.toString())
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingImport = uri.toString()
    }
    // Whether the folder picker was opened by the switch (then automatic backup turns on).
    var enableAfterPick by rememberSaveable { mutableStateOf(false) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.chooseFolder(uri.toString(), enable = enableAfterPick)
    }
    fun launching(block: () -> Unit) {
        try {
            block()
        } catch (e: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar(noPicker) }
        }
    }

    LifecycleResumeEffect(vm) {
        vm.refreshFolder()
        onPauseOrDispose { }
    }
    // Short outcomes go to the snackbar; restores and failures get a dialog.
    val result = state.result
    val snackbarText = when (result) {
        is BackupResult.Exported -> stringResource(R.string.settings_backup_exported, summaryText(result.summary, f))
        is BackupResult.BackedUp -> state.folderName?.let { stringResource(R.string.settings_backup_backed_up_to, it) }
            ?: stringResource(R.string.settings_backup_backed_up)
        else -> null
    }
    LaunchedEffect(result) {
        val text = snackbarText ?: return@LaunchedEffect
        vm.consumeResult()
        snackbar.showSnackbar(text)
    }

    BackupScreen(
        state = state,
        snackbarHostState = snackbar,
        actions = BackupActions(
            onBack = onBack,
            onExport = { launching { export.launch(BackupLogic.exportFileName(clock.now(), clock.zone())) } },
            onImport = { launching { import.launch(BACKUP_MIME_TYPES) } },
            onAutoBackup = vm::setAutoBackup,
            onChooseFolder = { enableAfter ->
                enableAfterPick = enableAfter
                launching { folder.launch(null) }
            },
            onInterval = vm::setInterval,
            onBackUpNow = vm::backUpNow,
        ),
    )
    pendingImport?.let { uri ->
        ImportModeDialog(
            onChoose = { replace ->
                pendingImport = null
                vm.import(uri, replace)
            },
            onDismiss = { pendingImport = null },
        )
    }
    if (result is BackupResult.Imported || result is BackupResult.Failed) {
        BackupResultDialog(result, onDismiss = vm::consumeResult)
    }
}
