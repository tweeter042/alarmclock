package io.github.tweeter042.alarmclock.feature.settings.about

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.BuildInfo
import io.github.tweeter042.alarmclock.core.model.service.ChangelogEntry
import io.github.tweeter042.alarmclock.core.model.service.ChangelogRepository
import io.github.tweeter042.alarmclock.core.model.service.LocalizedText
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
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
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Pure helpers of the About and Changelog screens. */
object AboutLogic {
    const val SOURCE_URL = "https://github.com/tweeter042/alarmclock"
    const val MAX_WHATS_NEW_LINES = 5

    /** The build time (ISO-8601 with offset) in [zone], or null if it cannot be read. */
    fun buildTime(buildDate: String, zone: ZoneId): ZonedDateTime? =
        runCatching { OffsetDateTime.parse(buildDate).atZoneSameInstant(zone) }.getOrNull()
            ?: runCatching { LocalDate.parse(buildDate.take(10)).atStartOfDay(zone) }.getOrNull()

    /** The lines of the "What's new" sheet: the highlights, or the first notes when there are none. */
    fun whatsNewLines(entry: ChangelogEntry, max: Int = MAX_WHATS_NEW_LINES): List<LocalizedText> =
        entry.highlights.ifEmpty { entry.new + entry.improved + entry.fixed }.take(max)

    /** Newest first, whatever order the file has. */
    fun sorted(entries: List<ChangelogEntry>): List<ChangelogEntry> =
        entries.sortedWith(compareByDescending<ChangelogEntry> { it.versionCode }.thenByDescending { it.date })

    fun releaseDate(entry: ChangelogEntry): LocalDate? = runCatching { LocalDate.parse(entry.date) }.getOrNull()
}

data class AboutUiState(
    val icon: AppIconVariant = AppIconVariant.DEFAULT,
    /** The changelog entry of the installed version (or the newest one), for "What's new". */
    val current: ChangelogEntry? = null,
    val showWhatsNewOnUpdate: Boolean = true,
)

/** About and its "What's new" sheet. */
class AboutViewModel(
    val buildInfo: BuildInfo,
    private val changelog: ChangelogRepository,
    private val icons: AppIconController,
    private val settings: SettingsRepository,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val mutableState = MutableStateFlow(AboutUiState())
    val state: StateFlow<AboutUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            val icon = withContext(io) { runCatching { icons.current() }.getOrDefault(AppIconVariant.DEFAULT) }
            mutableState.update { it.copy(icon = icon) }
        }
        viewModelScope.launch {
            val entries = loadChangelog(changelog)
            val current = entries.firstOrNull { it.versionCode == buildInfo.versionCode } ?: entries.firstOrNull()
            mutableState.update { it.copy(current = current) }
        }
        viewModelScope.launch {
            settings.settings.catch { emit(AppSettings()) }.collect { s -> mutableState.update { it.copy(showWhatsNewOnUpdate = s.showWhatsNewOnUpdate) } }
        }
    }

    fun setShowWhatsNewOnUpdate(show: Boolean) {
        viewModelScope.launch { settings.update { it.copy(showWhatsNewOnUpdate = show) } }
    }
}

data class ChangelogUiState(val loaded: Boolean = false, val entries: List<ChangelogEntry> = emptyList())

/** The changelog: every entry, newest first. */
class ChangelogViewModel(private val changelog: ChangelogRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(ChangelogUiState())
    val state: StateFlow<ChangelogUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            val entries = loadChangelog(changelog)
            mutableState.update { ChangelogUiState(loaded = true, entries = entries) }
        }
    }
}

/** Every changelog entry, newest first; an unreadable changelog is shown as an empty one. */
private suspend fun loadChangelog(changelog: ChangelogRepository): List<ChangelogEntry> = try {
    AboutLogic.sorted(changelog.entries())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.w("AlarmClock/Settings", "Changelog unreadable (${e.javaClass.simpleName})")
    emptyList()
}
