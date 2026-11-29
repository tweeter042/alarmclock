package io.github.tweeter042.alarmclock.feature.integrations.news

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.MorningSettings
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationException
import io.github.tweeter042.alarmclock.feature.integrations.common.JsonFileStore
import io.github.tweeter042.alarmclock.feature.integrations.common.NewsNotConfiguredException
import io.github.tweeter042.alarmclock.feature.integrations.common.NotAFeedException
import io.github.tweeter042.alarmclock.feature.integrations.common.OfflineException
import io.github.tweeter042.alarmclock.feature.integrations.common.ParseException
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeClock
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeHttp
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.fixture
import io.github.tweeter042.alarmclock.feature.integrations.testing.fixtureBytes
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.OffsetDateTime

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FeedParserTest {

    private fun parse(name: String, limit: Int = 20) = FeedParser.parse(fixtureBytes(name).inputStream(), limit)

    @Test
    fun `rss 2 items with links, dates and sources`() {
        val items = parse("rss2.xml")
        assertEquals(3, items.size)
        val rain = items[0]
        assertEquals("Rain expected across Bangkok this afternoon", rain.title)
        assertEquals("https://news.example.com/rain", rain.link)
        assertEquals("Morning Desk", rain.source)
        assertEquals(OffsetDateTime.parse("2026-11-29T06:30:00+07:00").toInstant().toEpochMilli(), rain.publishedAt)
        val markets = items[1]
        assertEquals("Markets open higher & steady", markets.title)
        assertEquals("guid is the link", "https://news.example.com/markets", markets.link)
        assertEquals("Example Wire", markets.source)
        assertEquals(OffsetDateTime.parse("2026-11-28T23:15:00Z").toInstant().toEpochMilli(), markets.publishedAt)
        assertEquals(OffsetDateTime.parse("2026-11-28T18:00:00Z").toInstant().toEpochMilli(), items[2].publishedAt)
    }

    @Test
    fun `atom entries use the alternate link and published date`() {
        val items = parse("atom.xml")
        assertEquals(2, items.size)
        assertEquals("Why the sky looks orange at dawn – explained", items[0].title)
        assertEquals("https://blog.example.org/dawn", items[0].link)
        assertEquals("Example Science Blog", items[0].source)
        assertEquals(OffsetDateTime.parse("2026-11-29T05:00:00+07:00").toInstant().toEpochMilli(), items[0].publishedAt)
        assertEquals("https://blog.example.org/sleep", items[1].link)
        assertEquals("updated when not published", OffsetDateTime.parse("2026-11-27T20:00:00Z").toInstant().toEpochMilli(), items[1].publishedAt)
    }

    @Test
    fun `rss 1 (rdf) feeds and limits`() {
        val items = parse("rdf.xml")
        assertEquals("Temple fair this weekend", items.single().title)
        assertEquals("Old Style News", items.single().source)
        assertEquals(1, parse("rss2.xml", limit = 1).size)
    }

    @Test
    fun `html and broken documents are errors`() {
        assertThrows(NotAFeedException::class.java) { parse("not_a_feed.html") }
        assertThrows(ParseException::class.java) { parse("broken.xml") }
        assertThrows(IntegrationException::class.java) { FeedParser.parse("".byteInputStream()) }
    }

    @Test
    fun `titles lose markup and entities`() {
        assertEquals("Tom & Jerry “live”", FeedParser.clean("  <i>Tom</i> &amp; Jerry &ldquo;live&rdquo; "))
        assertEquals("Price < 5", FeedParser.clean("Price &lt; 5"))
        assertEquals("€ 5", FeedParser.clean("&#8364; 5"))
        assertEquals("a b", FeedParser.clean("a\n\t b"))
        assertNull(FeedParser.clean("<br/>"))
    }

    @Test
    fun `dates in the formats feeds use`() {
        val expected = OffsetDateTime.parse("2026-11-29T06:30:00+07:00").toInstant().toEpochMilli()
        assertEquals(expected, FeedParser.parseDate("Sun, 29 Nov 2026 06:30:00 +0700"))
        assertEquals(expected, FeedParser.parseDate("2026-11-29T06:30:00+07:00"))
        assertEquals(expected, FeedParser.parseDate("2026-11-28T23:30:00Z"))
        assertEquals(expected, FeedParser.parseDate("Sat, 28 Nov 2026 23:30:00 GMT"))
        assertEquals(expected, FeedParser.parseDate("28 Nov 2026 23:30:00 GMT"))
        assertNull(FeedParser.parseDate("yesterday"))
        assertNull(FeedParser.parseDate(""))
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FeedNewsProviderTest {

    private val folder = java.nio.file.Files.createTempDirectory("integ-test").toFile().apply { deleteOnExit() }

    private val clock = FakeClock()
    private val http = FakeHttp()
    private val settings = FakeSettingsRepository(AppSettings(morning = MorningSettings(newsFeedUrl = "http://news.example.com/rss")))
    private val store = JsonFileStore(folder.resolve("news.json"), CachedFeed.serializer())

    private fun provider() = FeedNewsProvider(settings, http, store, clock)

    @Test
    fun `fetches over https and caches for an hour`() = runTest {
        http.respond("https://news.example.com/rss", fixture("rss2.xml"))
        val news = provider()
        assertEquals(2, news.headlines(2).getOrThrow().size)
        assertEquals(listOf("https://news.example.com/rss"), http.requests)
        clock.advanceMinutes(30)
        assertEquals(3, provider().headlines(5).getOrThrow().size)
        assertEquals("served from the cache file", 1, http.requests.size)
        clock.advanceMinutes(31)
        news.headlines().getOrThrow()
        assertEquals(2, http.requests.size)
    }

    @Test
    fun `when offline, headlines up to 12 hours old are kept`() = runTest {
        http.respond("https://news.example.com/rss", fixture("rss2.xml"))
        provider().headlines().getOrThrow()
        http.fail("https://news.example.com/rss", OfflineException())
        clock.advanceMinutes(5 * 60)
        assertEquals(3, provider().headlines().getOrThrow().size)
        clock.advanceMinutes(8 * 60)
        assertTrue(provider().headlines().exceptionOrNull() is OfflineException)
    }

    @Test
    fun `no feed and bad feeds`() = runTest {
        settings.state.value = AppSettings()
        assertTrue(provider().headlines().exceptionOrNull() is NewsNotConfiguredException)
        settings.state.value = AppSettings(morning = MorningSettings(newsFeedUrl = "https://example.com/login"))
        http.respond("https://example.com/login", fixture("not_a_feed.html"))
        assertTrue(provider().headlines().exceptionOrNull() is NotAFeedException)
    }

    @Test
    fun `feed addresses are normalised`() {
        assertNull(NewsFeeds.normalize("  "))
        assertEquals("https://a.example/rss", NewsFeeds.normalize("http://a.example/rss"))
        assertEquals("https://a.example/rss", NewsFeeds.normalize("feed://a.example/rss"))
        assertEquals("https://a.example/rss", NewsFeeds.normalize("a.example/rss"))
        assertEquals("HTTPS://A.example/Rss", NewsFeeds.normalize("HTTPS://A.example/Rss"))
        assertThrows(NotAFeedException::class.java) { NewsFeeds.normalize("ftp://a.example/rss") }
    }
}
