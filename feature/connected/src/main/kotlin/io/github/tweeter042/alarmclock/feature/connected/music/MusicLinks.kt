package io.github.tweeter042.alarmclock.feature.connected.music

import java.net.URI

/** Music apps the app knows by name (others are found through the music-player category). */
internal object MusicApps {
    const val SPOTIFY = "com.spotify.music"
    const val YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"
    const val SAMSUNG_MUSIC = "com.sec.android.app.music"
    const val JOOX = "com.tencent.ibg.joox"
    const val APPLE_MUSIC = "com.apple.android.music"
    const val AMAZON_MUSIC = "com.amazon.mp3"
    const val DEEZER = "deezer.android.app"
    const val TIDAL = "com.aspiro.tidal"
    const val SOUNDCLOUD = "com.soundcloud.android"

    /** Display order: the popular ones first. Keep in sync with the manifest's <queries>. */
    val KNOWN: List<String> = listOf(SPOTIFY, YOUTUBE_MUSIC, SAMSUNG_MUSIC, JOOX, APPLE_MUSIC, AMAZON_MUSIC, DEEZER, TIDAL, SOUNDCLOUD)

    /** Apps whose links the playlist field understands (others take any link as typed). */
    fun acceptsLinks(packageName: String): Boolean = packageName == SPOTIFY || packageName == YOUTUBE_MUSIC

    fun sortKey(packageName: String): Int = KNOWN.indexOf(packageName).let { if (it < 0) KNOWN.size else it }
}

/** What a music link opens (for "Opens a playlist" under the picker). */
internal enum class LinkKind { PLAYLIST, ALBUM, TRACK, ARTIST, OTHER }

/** Result of checking a playlist / album link the user typed. */
internal sealed interface LinkCheck {
    data object Empty : LinkCheck
    data class Valid(val uri: String) : LinkCheck
    data object Invalid : LinkCheck
}

/**
 * Deep links for music apps (pure, unit tested).
 *
 * - Spotify: `spotify:playlist:<id>` URIs, `https://open.spotify.com/[intl-xx/]playlist/<id>?si=…`
 *   web links (tracking parameters removed) and `spotify.link` short links.
 * - YouTube Music: `https://music.youtube.com/playlist?list=…`, `…/watch?v=…`, `…/browse/…`;
 *   youtube.com and youtu.be links are turned into music.youtube.com links. YouTube Music has no
 *   public playback API, so it can only be opened after the alarm is dismissed.
 */
internal object MusicLinks {
    private val spotifyTypes = setOf("track", "album", "playlist", "artist", "show", "episode")
    private val spotifyId = Regex("^[A-Za-z0-9]{8,64}$")
    private val youtubeId = Regex("^[A-Za-z0-9_-]{6,128}$")

    /** Checks and normalizes [input] for [packageName]. */
    fun check(packageName: String, input: String): LinkCheck {
        val text = input.trim()
        if (text.isEmpty()) return LinkCheck.Empty
        val normalized = when (packageName) {
            MusicApps.SPOTIFY -> spotifyLink(text)
            MusicApps.YOUTUBE_MUSIC -> youtubeMusicLink(text)
            else -> genericLink(text)
        }
        return normalized?.let { LinkCheck.Valid(it) } ?: LinkCheck.Invalid
    }

    /** What [uri] opens: Spotify item types and YouTube Music playlists, albums and songs. */
    fun kindOf(uri: String): LinkKind {
        spotifyUri(uri)?.let { spotify ->
            return when (spotify.split(':')[1]) {
                "playlist" -> LinkKind.PLAYLIST
                "album" -> LinkKind.ALBUM
                "track" -> LinkKind.TRACK
                "artist" -> LinkKind.ARTIST
                else -> LinkKind.OTHER
            }
        }
        val youtube = youtubeMusicLink(uri) ?: return LinkKind.OTHER
        return when {
            youtube.contains("/playlist?") -> LinkKind.PLAYLIST
            youtube.contains("/browse/") -> LinkKind.ALBUM
            youtube.contains("/watch?") -> LinkKind.TRACK
            else -> LinkKind.OTHER
        }
    }

    /** The app a pasted link belongs to (to pick it automatically), or null. */
    fun appFor(input: String): String? {
        val text = input.trim()
        return when {
            spotifyUri(text) != null || hostOf(text)?.let { it == "open.spotify.com" || it == "spotify.link" } == true -> MusicApps.SPOTIFY
            youtubeMusicLink(text) != null -> MusicApps.YOUTUBE_MUSIC
            else -> null
        }
    }

    /** The `spotify:<type>:<id>` URI of a Spotify URI or open.spotify.com link (needed to play it), or null. */
    fun spotifyUri(input: String): String? {
        val text = input.trim()
        if (text.startsWith("spotify:", ignoreCase = true)) {
            val parts = text.split(':')
            // spotify:playlist:<id>, or the legacy spotify:user:<name>:playlist:<id>
            val type = parts.getOrNull(parts.size - 2)?.lowercase()
            val id = parts.lastOrNull()
            return if (parts.size >= 3 && type in spotifyTypes && id != null && spotifyId.matches(id)) "spotify:$type:$id" else null
        }
        val uri = parse(text) ?: return null
        if (uri.host?.lowercase() != "open.spotify.com") return null
        val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }.dropWhile { it.startsWith("intl-") }
        val type = segments.getOrNull(0)?.lowercase()
        val id = segments.getOrNull(1)
        return if (type in spotifyTypes && id != null && spotifyId.matches(id)) "spotify:$type:$id" else null
    }

    private fun spotifyLink(text: String): String? {
        spotifyUri(text)?.let { return it }
        val uri = parse(text) ?: return null
        // Short links cannot be resolved offline: Spotify opens them itself.
        return if (uri.scheme == "https" && uri.host?.lowercase() == "spotify.link" && !uri.path.isNullOrBlank() && uri.path != "/") text else null
    }

    /** A music.youtube.com link for YouTube Music, YouTube or youtu.be input, or null. */
    fun youtubeMusicLink(text: String): String? {
        val uri = parse(text.trim()) ?: return null
        if (uri.scheme != "https" && uri.scheme != "http") return null
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
        val params = query(uri.rawQuery)
        return when (host) {
            "music.youtube.com", "youtube.com" -> {
                val path = uri.path.orEmpty()
                when {
                    path.startsWith("/playlist") -> params["list"]?.takeIf(youtubeId::matches)?.let { "https://music.youtube.com/playlist?list=$it" }
                    path.startsWith("/watch") -> params["v"]?.takeIf(youtubeId::matches)?.let { v ->
                        val list = params["list"]?.takeIf(youtubeId::matches)
                        if (list != null) "https://music.youtube.com/watch?v=$v&list=$list" else "https://music.youtube.com/watch?v=$v"
                    }
                    host == "music.youtube.com" && path.startsWith("/browse/") ->
                        path.removePrefix("/browse/").takeIf(youtubeId::matches)?.let { "https://music.youtube.com/browse/$it" }
                    else -> null
                }
            }
            "youtu.be" -> uri.path.orEmpty().trim('/').takeIf(youtubeId::matches)?.let { "https://music.youtube.com/watch?v=$it" }
            else -> null
        }
    }

    /** Any absolute link for other apps (http(s) or the app's own scheme). */
    private fun genericLink(text: String): String? {
        val uri = parse(text) ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme == "javascript" || scheme == "file" || scheme == "content" || scheme == "intent") return null
        return if ((scheme == "http" || scheme == "https") && uri.host.isNullOrBlank()) null else text
    }

    private fun hostOf(text: String): String? = parse(text)?.host?.lowercase()

    private fun parse(text: String): URI? = runCatching { URI(text) }.getOrNull()?.takeIf { it.isAbsolute }

    private fun query(raw: String?): Map<String, String> =
        raw.orEmpty().split('&').filter { it.contains('=') }.associate { it.substringBefore('=') to it.substringAfter('=') }
}
