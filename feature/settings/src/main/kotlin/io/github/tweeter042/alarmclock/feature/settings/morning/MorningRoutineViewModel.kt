package io.github.tweeter042.alarmclock.feature.settings.morning

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.entity.MorningRoutineItem
import io.github.tweeter042.alarmclock.core.model.repository.RoutineRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.service.NewsProvider
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.MorningSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URI

/** Pure rules of the morning routine settings. */
object RoutineLogic {
    const val MAX_TEXT_LENGTH = 120

    /** The ids after moving [id] by [delta] places (clamped to the list). */
    fun move(ids: List<Long>, id: Long, delta: Int): List<Long> {
        val from = ids.indexOf(id)
        if (from < 0 || delta == 0) return ids
        val to = (from + delta).coerceIn(0, ids.lastIndex)
        if (to == from) return ids
        return ids.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** Trimmed item text, or null when there is nothing to save. */
    fun cleanText(text: String): String? = text.trim().replace(Regex("\\s+"), " ").take(MAX_TEXT_LENGTH).takeIf { it.isNotEmpty() }

    /** Blank (no news) or an http(s) address with a host. */
    fun isValidFeedUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return true
        return try {
            val uri = URI(trimmed)
            (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()
        } catch (e: Exception) {
            false
        }
    }
}

/** The result of "Test feed". */
sealed interface FeedTest {
    data object Running : FeedTest
    data class Headlines(val items: List<NewsHeadline>) : FeedTest
    data object Empty : FeedTest
    data object Failed : FeedTest
    data object InvalidUrl : FeedTest
}

data class MorningRoutineUiState(
    val loaded: Boolean = false,
    val items: List<MorningRoutineItem> = emptyList(),
    val morning: MorningSettings = MorningSettings(),
    val feedTest: FeedTest? = null,
)

/** Settings › Morning routine: checklist items, quotes and the news feed. */
class MorningRoutineViewModel(
    private val routine: RoutineRepository,
    private val settings: SettingsRepository,
    private val news: NewsProvider,
) : ViewModel() {

    private val mutableState = MutableStateFlow(MorningRoutineUiState())
    val state: StateFlow<MorningRoutineUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            routine.observeItems().catch { emit(emptyList()) }.collect { items ->
                mutableState.update { it.copy(loaded = true, items = items.sortedWith(compareBy({ item -> item.sortOrder }, { item -> item.id }))) }
            }
        }
        viewModelScope.launch {
            settings.settings.catch { emit(AppSettings()) }.collect { s -> mutableState.update { it.copy(morning = s.morning) } }
        }
    }

    fun add(text: String) {
        val clean = RoutineLogic.cleanText(text) ?: return
        val nextOrder = (mutableState.value.items.maxOfOrNull { it.sortOrder } ?: -1) + 1
        launchSafely { routine.upsert(MorningRoutineItem(text = clean, sortOrder = nextOrder)) }
    }

    /** The latest version of [item] (its order may have changed since the screen got it). */
    private fun latest(item: MorningRoutineItem): MorningRoutineItem = mutableState.value.items.firstOrNull { it.id == item.id } ?: item

    fun rename(item: MorningRoutineItem, text: String) {
        val clean = RoutineLogic.cleanText(text) ?: return
        val current = latest(item)
        launchSafely { routine.upsert(current.copy(text = clean)) }
    }

    fun setEnabled(item: MorningRoutineItem, enabled: Boolean) {
        val current = latest(item)
        launchSafely { routine.upsert(current.copy(enabled = enabled)) }
    }

    fun delete(item: MorningRoutineItem) = launchSafely { routine.delete(item.id) }

    /** Moves an item up (-1) or down (+1). */
    fun move(item: MorningRoutineItem, delta: Int) {
        val ids = mutableState.value.items.map { it.id }
        val reordered = RoutineLogic.move(ids, item.id, delta)
        if (reordered == ids) return
        // Show the new order at once (with matching sort orders); the repository confirms it.
        mutableState.update { current ->
            current.copy(items = reordered.mapIndexedNotNull { index, id -> current.items.firstOrNull { it.id == id }?.copy(sortOrder = index) })
        }
        launchSafely { routine.reorder(reordered) }
    }

    fun setRoutineEnabled(enabled: Boolean) = updateMorning { it.copy(routineEnabled = enabled) }
    fun setQuotesEnabled(enabled: Boolean) = updateMorning { it.copy(quotesEnabled = enabled) }

    /** Saves the feed address (blank turns the news off). Returns false for an invalid address. */
    fun saveFeedUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!RoutineLogic.isValidFeedUrl(trimmed)) {
            mutableState.update { it.copy(feedTest = FeedTest.InvalidUrl) }
            return false
        }
        updateMorning { it.copy(newsFeedUrl = trimmed) }
        return true
    }

    /** Saves [url], then loads a few headlines from it. */
    fun testFeed(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || !RoutineLogic.isValidFeedUrl(trimmed)) {
            mutableState.update { it.copy(feedTest = FeedTest.InvalidUrl) }
            return
        }
        mutableState.update { it.copy(feedTest = FeedTest.Running) }
        viewModelScope.launch {
            settings.update { it.copy(morning = it.morning.copy(newsFeedUrl = trimmed)) }
            val result = try {
                withTimeoutOrNull(FEED_TIMEOUT_MILLIS) { news.headlines(TEST_HEADLINES) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val test = when {
                result == null -> FeedTest.Failed
                result.isFailure -> FeedTest.Failed
                result.getOrNull().isNullOrEmpty() -> FeedTest.Empty
                else -> FeedTest.Headlines(result.getOrThrow())
            }
            mutableState.update { it.copy(feedTest = test) }
        }
    }

    fun clearFeedTest() = mutableState.update { it.copy(feedTest = null) }

    private fun updateMorning(transform: (MorningSettings) -> MorningSettings) =
        launchSafely { settings.update { it.copy(morning = transform(it.morning)) } }

    private fun launchSafely(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AlarmClock/Settings", "Morning routine change failed (${e.javaClass.simpleName})")
            }
        }
    }

    private companion object {
        const val TEST_HEADLINES = 3
        const val FEED_TIMEOUT_MILLIS = 20_000L
    }
}
