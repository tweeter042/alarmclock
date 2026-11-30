package io.github.tweeter042.alarmclock.feature.settings.appearance

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.feature.settings.R
import kotlinx.coroutines.launch

/** MIME types of font files (file managers report .ttf/.otf in several ways). */
private val FONT_MIME_TYPES = arrayOf(
    "font/ttf", "font/otf", "font/sfnt", "font/*",
    "application/x-font-ttf", "application/x-font-otf", "application/font-sfnt", "application/vnd.ms-opentype",
    "application/octet-stream",
)

/** Settings › Appearance. [onEditPalette] opens the palette editor (a user palette id, or "" for a new one). */
@Composable
internal fun AppearanceRoute(onBack: () -> Unit, onEditPalette: (String) -> Unit = {}) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val vm = appViewModel { g -> AppearanceViewModel(g.settings, g.appIcons, CustomFontStore(context)) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val noPicker = stringResource(R.string.settings_no_file_picker)
    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFont(uri.toString())
    }
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        vm.consumeMessage()
        val text = when (message) {
            is AppearanceMessage.FontImported -> resources.getString(R.string.settings_font_imported_message, message.name)
            is AppearanceMessage.FontImportFailed -> resources.getString(message.messageRes)
            is AppearanceMessage.FontDeleted -> resources.getString(R.string.settings_font_deleted_message, message.name)
            AppearanceMessage.IconChanged -> resources.getString(R.string.settings_icon_changed)
            AppearanceMessage.Reset -> resources.getString(R.string.settings_appearance_reset_done)
        }
        snackbar.showSnackbar(text)
    }
    AppearanceScreen(
        state = state,
        snackbarHostState = snackbar,
        actions = AppearanceActions(
            onBack = onBack,
            onAction = vm::dispatch,
            onImportFont = {
                try {
                    pickFont.launch(FONT_MIME_TYPES)
                } catch (e: ActivityNotFoundException) {
                    scope.launch { snackbar.showSnackbar(noPicker) }
                }
            },
            onDeleteFont = vm::deleteFont,
            onSetIcon = vm::setIcon,
            onEditPalette = onEditPalette,
        ),
    )
}
