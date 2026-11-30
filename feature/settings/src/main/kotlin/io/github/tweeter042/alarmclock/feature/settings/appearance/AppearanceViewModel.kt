package io.github.tweeter042.alarmclock.feature.settings.appearance

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.designsystem.font.CustomFonts
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.AppIconController
import io.github.tweeter042.alarmclock.core.model.theme.AppIconVariant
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
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/** Imported fonts on disk (CustomFonts in core:designsystem; faked in tests). */
interface FontStore {
    suspend fun list(): List<ImportedFont>

    /** Copies the picked file into the app. Failures carry a localized message ([FontImportError]). */
    suspend fun import(uri: String): Result<ImportedFont>
    suspend fun delete(id: String): Boolean
}

/** A font import failure with the designsystem's explanation (`ds_font_import_*`). */
class FontImportError(@param:StringRes val messageRes: Int, cause: Throwable? = null) : Exception(cause)

internal class CustomFontStore(context: Context) : FontStore {
    private val app = context.applicationContext ?: context

    override suspend fun list(): List<ImportedFont> =
        CustomFonts.list(app).map { ImportedFont(it.id, it.displayName, it.sizeBytes, it.supportsThai) }

    override suspend fun import(uri: String): Result<ImportedFont> =
        CustomFonts.import(app, uri.toUri())
            .map { ImportedFont(it.id, it.displayName, it.sizeBytes, it.supportsThai) }
            .recoverCatching { error -> throw FontImportError(messageFor(error), error) }

    override suspend fun delete(id: String): Boolean = CustomFonts.delete(app, id)

    private fun messageFor(error: Throwable): Int = when (error) {
        is CustomFonts.ImportException.TooLarge -> DsR.string.ds_font_import_too_large
        is CustomFonts.ImportException.NotAFont -> DsR.string.ds_font_import_not_font
        else -> DsR.string.ds_font_import_unreadable
    }
}

/** A one-off message after an action (snackbar). */
sealed interface AppearanceMessage {
    data class FontImported(val name: String) : AppearanceMessage
    data class FontImportFailed(@param:StringRes val messageRes: Int) : AppearanceMessage
    data class FontDeleted(val name: String) : AppearanceMessage
    data object IconChanged : AppearanceMessage
    data object Reset : AppearanceMessage
}

data class AppearanceUiState(
    val loaded: Boolean = false,
    val appearance: AppearanceSettings = AppearanceSettings(),
    val imported: List<ImportedFont> = emptyList(),
    val icons: List<AppIconVariant> = emptyList(),
    val currentIcon: AppIconVariant = AppIconVariant.DEFAULT,
    val importing: Boolean = false,
    val message: AppearanceMessage? = null,
)

/** Settings › Appearance: theme, palette, dark mode, fonts, ring-screen theme and app icon. */
class AppearanceViewModel(
    private val settings: SettingsRepository,
    private val icons: AppIconController,
    private val fonts: FontStore,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val mutableState = MutableStateFlow(AppearanceUiState(icons = icons.available))
    val state: StateFlow<AppearanceUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            settings.settings.catch { emit(AppSettings()) }.collect { s ->
                mutableState.update { it.copy(loaded = true, appearance = s.appearance) }
            }
        }
        viewModelScope.launch {
            val current = withContext(io) { runCatching { icons.current() }.getOrDefault(AppIconVariant.DEFAULT) }
            mutableState.update { it.copy(currentIcon = current) }
        }
        reloadFonts()
    }

    fun dispatch(action: AppearanceAction) {
        viewModelScope.launch {
            settings.update { it.copy(appearance = AppearanceReducer.reduce(it.appearance, action)) }
            if (action == AppearanceAction.Reset) mutableState.update { it.copy(message = AppearanceMessage.Reset) }
        }
    }

    private fun reloadFonts() {
        viewModelScope.launch {
            val list = try {
                withContext(io) { fonts.list() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Imported fonts unavailable (${e.javaClass.simpleName})")
                emptyList()
            }
            mutableState.update { it.copy(imported = list) }
        }
    }

    /** Imports the font file picked with the system file picker. */
    fun importFont(uri: String) {
        if (mutableState.value.importing) return
        mutableState.update { it.copy(importing = true) }
        viewModelScope.launch {
            val result = withContext(io) { fonts.import(uri) }
            val message = result.fold(
                onSuccess = { AppearanceMessage.FontImported(it.displayName) },
                onFailure = { AppearanceMessage.FontImportFailed((it as? FontImportError)?.messageRes ?: DsR.string.ds_font_import_unreadable) },
            )
            mutableState.update { it.copy(importing = false, message = message) }
            reloadFonts()
        }
    }

    /** Deletes an imported font; settings that used it fall back to the theme font. */
    fun deleteFont(font: ImportedFont) {
        viewModelScope.launch {
            settings.update { it.copy(appearance = AppearanceReducer.reduce(it.appearance, AppearanceAction.CustomFontRemoved(font.id))) }
            val deleted = withContext(io) { runCatching { fonts.delete(font.id) }.getOrDefault(false) }
            if (deleted) mutableState.update { it.copy(message = AppearanceMessage.FontDeleted(font.displayName)) }
            reloadFonts()
        }
    }

    /** Switches the launcher icon (after the user confirmed). */
    fun setIcon(variant: AppIconVariant) {
        viewModelScope.launch {
            val current = withContext(io) {
                runCatching { icons.set(variant) }
                runCatching { icons.current() }.getOrDefault(variant)
            }
            mutableState.update { it.copy(currentIcon = current, message = AppearanceMessage.IconChanged) }
        }
    }

    fun consumeMessage() = mutableState.update { it.copy(message = null) }

    private companion object {
        const val TAG = "AlarmClock/Settings"
    }
}
