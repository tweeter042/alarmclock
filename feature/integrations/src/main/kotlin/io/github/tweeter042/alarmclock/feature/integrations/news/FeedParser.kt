package io.github.tweeter042.alarmclock.feature.integrations.news

import android.util.Xml
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationException
import io.github.tweeter042.alarmclock.feature.integrations.common.NotAFeedException
import io.github.tweeter042.alarmclock.feature.integrations.common.ParseException
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * Reads headlines from RSS 2.0, RSS 1.0 (RDF) and Atom feeds with XmlPullParser.
 *
 * - Titles: HTML tags and entities removed, whitespace collapsed; items without a title skipped.
 * - Links: RSS `<link>` text; Atom `<link href>` with `rel="alternate"` (or no rel).
 * - Dates: RSS `pubDate` (RFC 822) or `dc:date`; Atom `published`, else `updated` (ISO 8601).
 * - Source: the item's `<source>`, else the feed title.
 */
object FeedParser {

    /**
     * Throws [NotAFeedException] for other XML and for HTML (also when it is not well-formed: a
     * document that breaks before its root element is recognised is not a feed), and
     * [ParseException] for a feed that is broken further in.
     */
    fun parse(input: InputStream, limit: Int = Int.MAX_VALUE): List<NewsHeadline> {
        val progress = Progress()
        return try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(input, null)
            read(parser, limit, progress)
        } catch (e: IntegrationException) {
            throw e
        } catch (e: XmlPullParserException) {
            if (progress.rootRecognised) throw ParseException(e) else throw NotAFeedException()
        } catch (e: IOException) {
            throw ParseException(e)
        }
    }

    private class Progress {
        var rootRecognised = false
    }

    private enum class Kind { RSS, ATOM }

    private class Item {
        var title: String? = null
        var link: String? = null
        var date: Long? = null
        var updated: Long? = null
        var source: String? = null
    }

    private fun read(parser: XmlPullParser, limit: Int, progress: Progress): List<NewsHeadline> {
        var event = parser.eventType
        while (event != XmlPullParser.START_TAG && event != XmlPullParser.END_DOCUMENT) event = parser.next()
        if (event != XmlPullParser.START_TAG) throw NotAFeedException()
        val kind = when (name(parser)) {
            "rss", "rdf:rdf" -> Kind.RSS
            "feed" -> Kind.ATOM
            else -> throw NotAFeedException()
        }
        progress.rootRecognised = true
        val itemTag = if (kind == Kind.ATOM) "entry" else "item"
        val items = mutableListOf<Item>()
        var feedTitle: String? = null
        var item: Item? = null
        var itemDepth = -1
        while (true) {
            event = parser.next()
            if (event == XmlPullParser.END_DOCUMENT) break
            if (event == XmlPullParser.END_TAG) {
                if (item != null && parser.depth == itemDepth && name(parser) == itemTag) {
                    if (!item.title.isNullOrBlank()) items += item
                    item = null
                    if (items.size >= limit) break
                }
                continue
            }
            if (event != XmlPullParser.START_TAG) continue
            val name = name(parser)
            val current = item
            when {
                current == null && name == itemTag -> {
                    item = Item()
                    itemDepth = parser.depth
                }
                current == null -> if (name == "title" && feedTitle == null && isFeedTitle(parser, kind)) feedTitle = clean(text(parser))
                // Only the item's own children: <media:group><media:title> and the like are ignored.
                parser.depth != itemDepth + 1 -> Unit
                else -> when (name) {
                    "title" -> current.title = clean(text(parser))
                    "link" -> readLink(parser, kind, current)
                    "pubdate", "published", "dc:date", "issued" -> parseDate(text(parser))?.let { if (current.date == null) current.date = it }
                    "updated", "dc:modified" -> current.updated = parseDate(text(parser))
                    "source" -> if (kind == Kind.RSS) current.source = clean(text(parser)) else skip(parser)
                    "guid" -> if (current.link == null && parser.getAttributeValue(null, "isPermaLink") != "false") {
                        text(parser).trim().takeIf { it.startsWith("http") }?.let { current.link = it }
                    }
                }
            }
        }
        return items.map { NewsHeadline(title = it.title!!, link = it.link, source = it.source ?: feedTitle, publishedAt = it.date ?: it.updated) }
    }

    /** RSS: `<channel><title>`; Atom: the feed's own `<title>` (depth 2). */
    private fun isFeedTitle(parser: XmlPullParser, kind: Kind): Boolean = when (kind) {
        Kind.ATOM -> parser.depth == 2
        Kind.RSS -> parser.depth == 3
    }

    private fun readLink(parser: XmlPullParser, kind: Kind, item: Item) {
        if (kind == Kind.ATOM || parser.getAttributeValue(null, "href") != null) {
            val rel = parser.getAttributeValue(null, "rel")
            val href = parser.getAttributeValue(null, "href")?.trim()
            if (!href.isNullOrEmpty() && (rel == null || rel == "alternate") && item.link == null) item.link = href
            skip(parser)
        } else {
            text(parser).trim().takeIf { it.isNotEmpty() }?.let { item.link = it }
        }
    }

    /** Text content of the current element, including the text inside nested (HTML) tags. */
    private fun text(parser: XmlPullParser): String {
        val builder = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF -> builder.append(parser.text)
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return builder.toString()
            }
        }
        return builder.toString()
    }

    private fun skip(parser: XmlPullParser) {
        if (parser.isEmptyElementTag) {
            parser.next()
            return
        }
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return
            }
        }
    }

    private fun name(parser: XmlPullParser): String = parser.name.orEmpty().lowercase(Locale.ROOT)

    private val TAG = Regex("<[^>]*>")
    private val SPACE = Regex("\\s+")
    private val NUMERIC_ENTITY = Regex("&#(x?)([0-9a-fA-F]+);")
    private val NAMED_ENTITIES = mapOf(
        "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&apos;" to "'", "&#39;" to "'", "&nbsp;" to " ",
        "&ndash;" to "–", "&mdash;" to "—", "&hellip;" to "…", "&lsquo;" to "‘", "&rsquo;" to "’", "&ldquo;" to "“", "&rdquo;" to "”",
    )

    /** Plain text of a title that may contain escaped HTML. */
    fun clean(raw: String): String? {
        var text = raw.replace(TAG, " ")
        text = NUMERIC_ENTITY.replace(text) { match ->
            val radix = if (match.groupValues[1].isNotEmpty()) 16 else 10
            match.groupValues[2].toIntOrNull(radix)?.takeIf { Character.isValidCodePoint(it) }?.let { String(Character.toChars(it)) } ?: match.value
        }
        // "&amp;" last so "&amp;lt;" stays "&lt;" as written.
        for ((entity, replacement) in NAMED_ENTITIES.filterKeys { it != "&amp;" }) text = text.replace(entity, replacement)
        text = text.replace("&amp;", "&")
        return text.replace(SPACE, " ").trim().takeIf { it.isNotEmpty() }
    }

    private val RFC_822_FALLBACKS = listOf(
        "EEE, d MMM yyyy HH:mm:ss zzz",
        "EEE, d MMM yyyy HH:mm zzz",
        "d MMM yyyy HH:mm:ss zzz",
        "EEE, d MMM yyyy HH:mm:ss",
    ).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

    /** RFC 822 / RFC 1123 or ISO 8601 → epoch millis; null if unparseable. */
    fun parseDate(raw: String): Long? {
        val text = raw.trim().replace(SPACE, " ")
        if (text.isEmpty()) return null
        tryParse { ZonedDateTime.parse(text, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant() }?.let { return it.toEpochMilli() }
        tryParse { OffsetDateTime.parse(text).toInstant() }?.let { return it.toEpochMilli() }
        tryParse { Instant.parse(text) }?.let { return it.toEpochMilli() }
        tryParse { LocalDateTime.parse(text).toInstant(ZoneOffset.UTC) }?.let { return it.toEpochMilli() }
        for (formatter in RFC_822_FALLBACKS) {
            tryParse { ZonedDateTime.parse(text, formatter).toInstant() }?.let { return it.toEpochMilli() }
            tryParse { LocalDateTime.parse(text, formatter).toInstant(ZoneOffset.UTC) }?.let { return it.toEpochMilli() }
        }
        return null
    }

    private inline fun tryParse(block: () -> Instant): Instant? = try {
        block()
    } catch (e: DateTimeParseException) {
        null
    } catch (e: java.time.DateTimeException) {
        null
    }
}
