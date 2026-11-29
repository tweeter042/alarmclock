package io.github.tweeter042.alarmclock.feature.connected.music

import android.app.NotificationManager
import android.media.session.MediaController
import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicLinksTest {

    @Test
    fun `Spotify URIs and web links become spotify URIs`() {
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", MusicLinks.spotifyUri("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", MusicLinks.spotifyUri(" https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=a1b2c3 "))
        assertEquals("spotify:album:4aawyAB9vmqN3uQ7FjRGTy", MusicLinks.spotifyUri("https://open.spotify.com/intl-th/album/4aawyAB9vmqN3uQ7FjRGTy"))
        assertEquals("spotify:track:11dFghVXANMlKmJXsNCbNl", MusicLinks.spotifyUri("https://open.spotify.com/track/11dFghVXANMlKmJXsNCbNl"))
        // The old form with a user name.
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", MusicLinks.spotifyUri("spotify:user:spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
    }

    @Test
    fun `things that are not Spotify items are refused`() {
        assertNull(MusicLinks.spotifyUri("https://open.spotify.com/user/someone"))
        assertNull(MusicLinks.spotifyUri("https://example.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(MusicLinks.spotifyUri("spotify:playlist:"))
        assertNull(MusicLinks.spotifyUri("my favourite playlist"))
    }

    @Test
    fun `playlist field for Spotify accepts links, URIs and short links`() {
        assertEquals(LinkCheck.Empty, MusicLinks.check(MusicApps.SPOTIFY, "  "))
        assertEquals(LinkCheck.Valid("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"), MusicLinks.check(MusicApps.SPOTIFY, "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=x"))
        assertEquals(LinkCheck.Valid("https://spotify.link/AbCdEf"), MusicLinks.check(MusicApps.SPOTIFY, "https://spotify.link/AbCdEf"))
        assertEquals(LinkCheck.Invalid, MusicLinks.check(MusicApps.SPOTIFY, "https://music.youtube.com/playlist?list=PL123456"))
    }

    @Test
    fun `YouTube Music links are normalized to music_youtube_com without tracking`() {
        assertEquals(
            LinkCheck.Valid("https://music.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG"),
            MusicLinks.check(MusicApps.YOUTUBE_MUSIC, "https://music.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG&si=tracking"),
        )
        assertEquals(
            LinkCheck.Valid("https://music.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG"),
            MusicLinks.check(MusicApps.YOUTUBE_MUSIC, "https://www.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG"),
        )
        assertEquals(
            LinkCheck.Valid("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RDAMVM"),
            MusicLinks.check(MusicApps.YOUTUBE_MUSIC, "https://m.youtube.com/watch?v=dQw4w9WgXcQ&list=RDAMVM&t=10"),
        )
        assertEquals(LinkCheck.Valid("https://music.youtube.com/watch?v=dQw4w9WgXcQ"), MusicLinks.check(MusicApps.YOUTUBE_MUSIC, "https://youtu.be/dQw4w9WgXcQ"))
        assertEquals(LinkCheck.Valid("https://music.youtube.com/browse/MPREb_abc123"), MusicLinks.check(MusicApps.YOUTUBE_MUSIC, "https://music.youtube.com/browse/MPREb_abc123"))
        assertEquals(LinkCheck.Invalid, MusicLinks.check(MusicApps.YOUTUBE_MUSIC, "https://music.youtube.com/"))
        assertEquals(LinkCheck.Invalid, MusicLinks.check(MusicApps.YOUTUBE_MUSIC, "spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
    }

    @Test
    fun `other apps take any web link or app link, but no unsafe schemes`() {
        assertEquals(LinkCheck.Valid("https://www.joox.com/th/playlist/abc"), MusicLinks.check(MusicApps.JOOX, "https://www.joox.com/th/playlist/abc"))
        assertEquals(LinkCheck.Valid("samsungmusic://playlist/7"), MusicLinks.check(MusicApps.SAMSUNG_MUSIC, "samsungmusic://playlist/7"))
        assertEquals(LinkCheck.Invalid, MusicLinks.check(MusicApps.JOOX, "javascript:alert(1)"))
        assertEquals(LinkCheck.Invalid, MusicLinks.check(MusicApps.JOOX, "file:///sdcard/a.mp3"))
        assertEquals(LinkCheck.Invalid, MusicLinks.check(MusicApps.JOOX, "just text"))
    }

    @Test
    fun `a pasted link tells which app it belongs to`() {
        assertEquals(MusicApps.SPOTIFY, MusicLinks.appFor("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals(MusicApps.SPOTIFY, MusicLinks.appFor("https://spotify.link/AbCdEf"))
        assertEquals(MusicApps.YOUTUBE_MUSIC, MusicLinks.appFor("https://music.youtube.com/playlist?list=PLx0sYbCqOb8TB"))
        assertNull(MusicLinks.appFor("https://example.com"))
    }

    @Test
    fun `links say what they open`() {
        assertEquals(LinkKind.PLAYLIST, MusicLinks.kindOf("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals(LinkKind.ALBUM, MusicLinks.kindOf("https://open.spotify.com/album/4aawyAB9vmqN3uQ7FjRGTy"))
        assertEquals(LinkKind.TRACK, MusicLinks.kindOf("spotify:track:11dFghVXANMlKmJXsNCbNl"))
        assertEquals(LinkKind.ARTIST, MusicLinks.kindOf("spotify:artist:0OdUWJ0sBjDrqHygGUXeCF"))
        assertEquals(LinkKind.OTHER, MusicLinks.kindOf("spotify:show:5CfCWKI5pZ28U0uOzXkDHe"))
        assertEquals(LinkKind.PLAYLIST, MusicLinks.kindOf("https://music.youtube.com/playlist?list=PLx0sYbCqOb8TB"))
        assertEquals(LinkKind.TRACK, MusicLinks.kindOf("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals(LinkKind.ALBUM, MusicLinks.kindOf("https://music.youtube.com/browse/MPREb_abc123"))
        assertEquals(LinkKind.OTHER, MusicLinks.kindOf("https://www.joox.com/th/playlist/abc"))
    }

    @Test
    fun `known apps come in a fixed order`() {
        assertEquals(0, MusicApps.sortKey(MusicApps.SPOTIFY))
        assertEquals(1, MusicApps.sortKey(MusicApps.YOUTUBE_MUSIC))
        assertEquals(MusicApps.KNOWN.size, MusicApps.sortKey("com.example.player"))
        assertTrue(MusicApps.acceptsLinks(MusicApps.SPOTIFY))
        assertFalse(MusicApps.acceptsLinks(MusicApps.JOOX))
    }

    @Test
    fun `Spotify is only trusted with Do Not Disturb off and media audible`() {
        assertTrue(SpotifyAudibility.allowed(NotificationManager.INTERRUPTION_FILTER_ALL, mediaMuted = false))
        assertFalse(SpotifyAudibility.allowed(NotificationManager.INTERRUPTION_FILTER_ALL, mediaMuted = true))
        assertFalse(SpotifyAudibility.allowed(NotificationManager.INTERRUPTION_FILTER_PRIORITY, mediaMuted = false))
        assertFalse(SpotifyAudibility.allowed(NotificationManager.INTERRUPTION_FILTER_ALARMS, mediaMuted = false))
        assertFalse(SpotifyAudibility.allowed(NotificationManager.INTERRUPTION_FILTER_NONE, mediaMuted = false))
        // A quiet media volume is raised to half; a loud one is left alone.
        assertEquals(8, SpotifyAudibility.targetVolume(current = 2, max = 15))
        assertEquals(12, SpotifyAudibility.targetVolume(current = 12, max = 15))
        assertEquals(3, SpotifyAudibility.targetVolume(current = 3, max = 0))
    }

    @Test
    fun `Spotify only counts while it plays on this phone`() {
        val local = MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL
        assertTrue(SpotifyAudibility.playingHere(PlaybackState.STATE_PLAYING, local))
        assertTrue("type unknown: this phone", SpotifyAudibility.playingHere(PlaybackState.STATE_PLAYING, null))
        assertFalse(
            "Spotify Connect: the phone's session only mirrors another device",
            SpotifyAudibility.playingHere(PlaybackState.STATE_PLAYING, MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE),
        )
        assertFalse(SpotifyAudibility.playingHere(PlaybackState.STATE_BUFFERING, local))
        assertFalse(SpotifyAudibility.playingHere(PlaybackState.STATE_PAUSED, local))
        assertFalse(SpotifyAudibility.playingHere(PlaybackState.STATE_ERROR, local))
        assertFalse(SpotifyAudibility.playingHere(null, null))
    }
}
