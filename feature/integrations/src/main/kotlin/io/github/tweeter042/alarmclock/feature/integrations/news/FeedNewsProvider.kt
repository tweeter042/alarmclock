package io.github.tweeter042.alarmclock.feature.integrations.news

import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.service.NewsProvider
import io.github.tweeter042.alarmclock.feature.integrations.common.HttpFetcher
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegLog
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationClock
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationException
import io.github.tweeter042.alarmclock.feature.integrations.common.JsonFileStore
import io.github.tweeter042.alarmclock.feature.integrations.common.NewsNotConfiguredException
import io.github.tweeter042.alarmclock.feature.integrations.common.NotAFeedException
import io.github.tweeter042.alarmclock.feature.integrations.common.bounded
import io.github.tweeter042.alarmclock.feature.integrations.common.integrationResult
import io.github.tweeter042.alarmclock.feature.integrations.common.orNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.ByteArrayInputStream

@Serializable
internal data class CachedFeed(
    val url: String,
    val fetchedAt: Long,
    val headlines: List<NewsHeadline> = emptyList(),
)

/**
 * [NewsProvider] for the feed in `settings.morning.newsFeedUrl` (RSS 2.0, RSS 1.0 or Atom).
 * Headlines are cached for an hour (memory + device-protected file); when the feed cannot be
 * fetched, headlines up to 12 hours old are returned instead of an error.
 */
class FeedNewsProvider internal constructor(
    private val settings: SettingsRepository,
    private val http: HttpFetcher,
    private val store: JsonFileStore<CachedFeed>,
    private val clock: IntegrationClock = IntegrationClock.System,
) : NewsProvider {
    private val log = IntegLog.news
    private val lock = Mutex()
    private var memory: CachedFeed? = null

    override suspend fun headlines(limit: Int): Result<List<NewsHeadline>> = integrationResult {
        val url = NewsFeeds.normalize(settings.current().morning.newsFeedUrl) ?: throw NewsNotConfiguredException()
        lock.withLock {
            val now = clock.now()
            val cached = memory ?: orNull(log, "Reading the news cache") { store.read() }?.also { memory = it }
            if (cached != null && cached.url == url && now - cached.fetchedAt in 0 until FRESH_MILLIS) {
                return@withLock cached.headlines.take(limit.coerceAtLeast(0))
            }
            val fetched = try {
                fetch(url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IntegrationException) {
                val stale = cached?.takeIf { it.url == url && now - it.fetchedAt in 0 until STALE_MILLIS }
                if (stale != null) {
                    log.w("Feed unavailable; using cached headlines", e)
                    return@withLock stale.headlines.take(limit.coerceAtLeast(0))
                }
                throw e
            }
            val updated = CachedFeed(url, now, fetched)
            memory = updated
            orNull(log, "Saving the news cache") { store.write(updated) }
            fetched.take(limit.coerceAtLeast(0))
        }
    }

    private suspend fun fetch(url: String): List<NewsHeadline> {
        val body = bounded(FETCH_TIMEOUT_MILLIS) { http.get(url, ACCEPT, MAX_BYTES) }
        return withContext(Dispatchers.Default) { FeedParser.parse(ByteArrayInputStream(body.bytes), MAX_STORED) }
    }

    private companion object {
        const val FRESH_MILLIS = 60L * 60 * 1000
        const val STALE_MILLIS = 12L * 60 * 60 * 1000
        const val FETCH_TIMEOUT_MILLIS = 20_000L
        const val MAX_BYTES = 3L * 1024 * 1024
        const val MAX_STORED = 20
        const val ACCEPT = "application/rss+xml, application/atom+xml, application/xml;q=0.9, text/xml;q=0.8, */*;q=0.5"
    }
}

/** Feed URL rules (pure). */
object NewsFeeds {
    /**
     * The URL to fetch, or null when none is set. Plain-HTTP feeds are fetched over HTTPS (the app
     * allows no clear-text traffic); anything that is not a web URL is rejected.
     */
    fun normalize(raw: String): String? {
        val url = raw.trim()
        if (url.isEmpty()) return null
        val lower = url.lowercase()
        return when {
            lower.startsWith("https://") -> url
            lower.startsWith("http://") -> "https://" + url.substring("http://".length)
            lower.startsWith("feed://") -> "https://" + url.substring("feed://".length)
            "://" in url -> throw NotAFeedException()
            else -> "https://$url"
        }
    }
}
