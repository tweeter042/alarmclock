package io.github.tweeter042.alarmclock.feature.alarms.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyLinksTest {

    private val id = "4uLU6hMCjMI75M1A2tKUQC"

    private fun uri(input: String): String? = (SpotifyLinks.parse(input) as? SpotifyParseResult.Success)?.uri

    private fun error(input: String): SpotifyParseError? = (SpotifyLinks.parse(input) as? SpotifyParseResult.Failure)?.reason

    @Test
    fun `open spotify links become URIs`() {
        assertEquals("spotify:track:$id", uri("https://open.spotify.com/track/$id"))
        assertEquals("spotify:album:$id", uri("https://open.spotify.com/album/$id"))
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", uri("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals("spotify:artist:$id", uri("https://open.spotify.com/artist/$id"))
        assertEquals("spotify:show:$id", uri("https://open.spotify.com/show/$id"))
        assertEquals("spotify:episode:$id", uri("https://open.spotify.com/episode/$id"))
    }

    @Test
    fun `share parameters, locale segments, embeds and trailing slashes are ignored`() {
        assertEquals("spotify:track:$id", uri("https://open.spotify.com/track/$id?si=a1b2c3d4e5f6"))
        assertEquals("spotify:track:$id", uri("https://open.spotify.com/intl-de/track/$id"))
        assertEquals("spotify:track:$id", uri("https://open.spotify.com/intl-pt-BR/track/$id?si=x&nd=1"))
        assertEquals("spotify:track:$id", uri("https://open.spotify.com/embed/track/$id"))
        assertEquals("spotify:track:$id", uri("https://open.spotify.com/track/$id/"))
        assertEquals("spotify:track:$id", uri("http://open.spotify.com/track/$id#top"))
        assertEquals("spotify:track:$id", uri("open.spotify.com/track/$id"))
        assertEquals("spotify:track:$id", uri("https://play.spotify.com/track/$id"))
    }

    @Test
    fun `links inside shared text are found`() {
        assertEquals("spotify:track:$id", uri("Listen to this on Spotify: https://open.spotify.com/track/$id?si=1 🎵"))
        assertEquals("spotify:track:$id", uri("  spotify:track:$id.  "))
    }

    @Test
    fun `URIs are accepted as they are, legacy user playlists are converted`() {
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", uri("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", uri("spotify:user:spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", uri("https://open.spotify.com/user/spotify/playlist/37i9dQZF1DXcBWIGoYBM5M"))
    }

    @Test
    fun `unusable input is explained`() {
        assertEquals(SpotifyParseError.EMPTY, error("   "))
        assertEquals(SpotifyParseError.SHORT_LINK, error("https://spotify.link/AbCdEf123"))
        assertEquals(SpotifyParseError.SHORT_LINK, error("spoti.fi/3xyz"))
        assertEquals(SpotifyParseError.UNSUPPORTED, error("https://open.spotify.com/user/somebody"))
        assertEquals(SpotifyParseError.UNSUPPORTED, error("https://open.spotify.com/search/rain"))
        assertEquals(SpotifyParseError.UNSUPPORTED, error("spotify:user:somebody"))
        assertEquals(SpotifyParseError.INVALID, error("https://open.spotify.com/track/tooShort"))
        assertEquals(SpotifyParseError.INVALID, error("https://example.com/track/$id"))
        assertEquals(SpotifyParseError.INVALID, error("good morning"))
        assertEquals(SpotifyParseError.INVALID, error("https://open.spotify.com/"))
    }

    @Test
    fun `the parsed type is reported`() {
        val result = SpotifyLinks.parse("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M") as SpotifyParseResult.Success
        assertEquals(SpotifyType.PLAYLIST, result.type)
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", result.id)
    }

    @Test
    fun `canonical URIs validate`() {
        assertTrue(SpotifyLinks.isValidUri("spotify:album:$id"))
        assertFalse(SpotifyLinks.isValidUri("https://open.spotify.com/album/$id"))
        assertFalse(SpotifyLinks.isValidUri("spotify:album:nope"))
    }
}
