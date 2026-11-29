package io.github.tweeter042.alarmclock.feature.alarms.model

import java.util.Locale

/** What a Spotify link points at. */
enum class SpotifyType(val segment: String) {
    TRACK("track"),
    ALBUM("album"),
    PLAYLIST("playlist"),
    ARTIST("artist"),
    SHOW("show"),
    EPISODE("episode"),
    ;

    companion object {
        fun of(segment: String): SpotifyType? = entries.firstOrNull { it.segment == segment.lowercase(Locale.ROOT) }
    }
}

/** Result of reading what the user pasted. */
sealed interface SpotifyParseResult {
    /** [uri] is the canonical `spotify:{type}:{id}` form the engine hands to Spotify. */
    data class Success(val type: SpotifyType, val id: String) : SpotifyParseResult {
        val uri: String get() = "spotify:${type.segment}:$id"
    }

    data class Failure(val reason: SpotifyParseError) : SpotifyParseResult
}

enum class SpotifyParseError {
    /** Nothing was entered. */
    EMPTY,

    /** A spotify.link / spoti.fi short link: it needs the network to resolve; open it and copy the full link. */
    SHORT_LINK,

    /** A Spotify link to something that cannot be played (a user profile, a search, …). */
    UNSUPPORTED,

    /** Not a Spotify link or URI at all, or the id is malformed. */
    INVALID,
}

/**
 * Turns whatever the user pasted from Spotify's "Share" menu into a `spotify:{type}:{id}` URI.
 * Pure and unit tested. Accepted:
 *
 * - URIs: `spotify:track:{id}`, legacy `spotify:user:{name}:playlist:{id}`
 * - Links: `https://open.spotify.com/{type}/{id}`, with or without `https://`, `www.`, a locale
 *   segment (`/intl-de/`), `/embed/`, a legacy `/user/{name}/playlist/{id}` path, a trailing
 *   slash, `?si=…` / `#…`, and `play.spotify.com`
 * - Text around the link ("Listen to this on Spotify: https://open.spotify.com/…")
 *
 * Ids are Spotify's 22-character base-62 ids.
 */
object SpotifyLinks {
    private val ID = Regex("^[A-Za-z0-9]{22}$")
    private val URL_IN_TEXT = Regex("""(?i)(?:https?://)?(?:www\.)?(?:open|play)\.spotify\.com/[^\s]+""")
    private val URI_IN_TEXT = Regex("""(?i)spotify:[A-Za-z0-9:._-]+""")
    private val SHORT_LINK = Regex("""(?i)(?:https?://)?(?:spotify\.link|spoti\.fi)/\S+""")
    private val LOCALE_SEGMENT = Regex("""(?i)^intl-[a-z]{2}(?:-[a-z]{2,4})?$""")

    fun parse(input: String): SpotifyParseResult {
        val text = input.trim()
        if (text.isEmpty()) return SpotifyParseResult.Failure(SpotifyParseError.EMPTY)
        URL_IN_TEXT.find(text)?.let { return parseUrl(it.value) }
        URI_IN_TEXT.find(text)?.let { return parseUri(it.value) }
        if (SHORT_LINK.containsMatchIn(text)) return SpotifyParseResult.Failure(SpotifyParseError.SHORT_LINK)
        return SpotifyParseResult.Failure(SpotifyParseError.INVALID)
    }

    /** True if [uri] is a canonical URI this parser would produce. */
    fun isValidUri(uri: String): Boolean {
        val result = parse(uri)
        return result is SpotifyParseResult.Success && result.uri == uri
    }

    private fun parseUri(uri: String): SpotifyParseResult {
        val parts = uri.trimEnd('.', ',', ';').split(':')
        // spotify:{type}:{id}
        if (parts.size == 3) return build(parts[1], parts[2])
        // spotify:user:{name}:playlist:{id}
        if (parts.size == 5 && parts[1].equals("user", ignoreCase = true)) return build(parts[3], parts[4])
        if (parts.size >= 2 && parts[1].equals("user", ignoreCase = true)) return SpotifyParseResult.Failure(SpotifyParseError.UNSUPPORTED)
        return SpotifyParseResult.Failure(SpotifyParseError.INVALID)
    }

    private fun parseUrl(url: String): SpotifyParseResult {
        val withoutScheme = url.substringAfter("://", url)
        val path = withoutScheme
            .substringAfter('/', "")
            .substringBefore('?')
            .substringBefore('#')
        val segments = path.split('/').filter { it.isNotBlank() }.toMutableList()
        if (segments.firstOrNull()?.let(LOCALE_SEGMENT::matches) == true) segments.removeAt(0)
        if (segments.firstOrNull().equals("embed", ignoreCase = true)) segments.removeAt(0)
        // Legacy /user/{name}/playlist/{id}
        if (segments.firstOrNull().equals("user", ignoreCase = true)) {
            return if (segments.size >= 4) build(segments[2], segments[3]) else SpotifyParseResult.Failure(SpotifyParseError.UNSUPPORTED)
        }
        if (segments.size < 2) return SpotifyParseResult.Failure(if (segments.isEmpty()) SpotifyParseError.INVALID else SpotifyParseError.UNSUPPORTED)
        return build(segments[0], segments[1])
    }

    private fun build(typeSegment: String, rawId: String): SpotifyParseResult {
        val type = SpotifyType.of(typeSegment) ?: return SpotifyParseResult.Failure(SpotifyParseError.UNSUPPORTED)
        val id = rawId.trimEnd('.', ',', ';', ')')
        if (!ID.matches(id)) return SpotifyParseResult.Failure(SpotifyParseError.INVALID)
        return SpotifyParseResult.Success(type, id)
    }
}
