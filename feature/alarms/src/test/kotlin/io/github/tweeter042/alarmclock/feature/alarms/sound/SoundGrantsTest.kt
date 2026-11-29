package io.github.tweeter042.alarmclock.feature.alarms.sound

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.PlaylistItem
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules for the alarm sounds' persisted read grants (no Android). */
class SoundGrantsTest {

    private fun sound(source: SoundSource) = SoundConfig(source = source)
    private fun file(uri: String) = Alarm(sound = sound(SoundSource.LocalFile(uri, "Song")))
    private fun playlist(vararg uris: String) = Alarm(sound = sound(SoundSource.Playlist(uris.map { PlaylistItem(it, it) })))

    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day

    private fun grant(uri: String, takenDaysAgo: Int, write: Boolean = false) =
        HeldGrant(uri, read = true, write = write, persistedAt = now - takenDaysAgo * day)

    @Test
    fun `the documents a sound plays`() {
        assertEquals(setOf("content://f"), SoundGrants.uris(sound(SoundSource.LocalFile("content://f", "F"))))
        assertEquals(setOf("content://a", "content://b"), SoundGrants.uris(playlist("content://a", "content://b", "content://a").sound))
        assertEquals(setOf("content://media/1"), SoundGrants.uris(sound(SoundSource.SystemRingtone("content://media/1", "Bells"))))
        assertEquals(emptySet<String>(), SoundGrants.uris(sound(SoundSource.BuiltIn("marimba"))))
        assertEquals(emptySet<String>(), SoundGrants.uris(sound(SoundSource.Spotify("spotify:album:1", "Album"))))
        assertEquals(emptySet<String>(), SoundGrants.uris(sound(SoundSource.LocalFile(" ", ""))))
    }

    @Test
    fun `in use - the stored alarms, the templates and every ring's own snapshot`() {
        val ring = ActiveRing("r", RingKind.ALARM, 1, file("content://snoozed"), 0L, 0L, state = RingState.SNOOZED)
        assertEquals(
            setOf("content://a", "content://b", "content://defaults", "content://snoozed"),
            SoundGrants.inUse(listOf(file("content://a"), playlist("content://b")), listOf(file("content://defaults")), listOf(ring)),
        )
    }

    @Test
    fun `stale sounds nothing uses are given back, the rest is taken again once a day`() {
        val held = listOf(
            grant("content://unused-old", takenDaysAgo = 8),
            grant("content://unused-week", takenDaysAgo = 7),
            // Picked for a draft yesterday: left alone until it has been unused for a week.
            grant("content://unused-draft", takenDaysAgo = 1),
            grant("content://in-use-old", takenDaysAgo = 30),
            grant("content://in-use-fresh", takenDaysAgo = 0),
            // Another part of the app (the backup folder): never given back, kept the newest.
            grant("content://tree/backups", takenDaysAgo = 200, write = true),
        )
        val owned = setOf("content://unused-old", "content://unused-week", "content://unused-draft", "content://in-use-old", "content://in-use-fresh")
        val plan = SoundGrants.plan(held, owned, inUse = setOf("content://in-use-old", "content://in-use-fresh"), now = now)
        assertEquals(listOf("content://unused-old", "content://unused-week"), plan.release.map { it.uri })
        // Oldest first, so the ones taken last are the newest.
        assertEquals(listOf("content://tree/backups", "content://in-use-old"), plan.refresh.map { it.uri })
    }

    @Test
    fun `a grant that is not an alarm sound's is never given back`() {
        val plan = SoundGrants.plan(listOf(grant("content://other", takenDaysAgo = 400)), owned = emptySet(), inUse = emptySet(), now = now)
        assertTrue(plan.release.isEmpty())
        assertEquals(listOf("content://other"), plan.refresh.map { it.uri })
    }

    @Test
    fun `a playlist takes no duplicates and at most 100 songs`() {
        val current = (1..97).map { "content://song/$it" }
        val picked = listOf("content://song/5", "content://new/1", "content://new/1", "content://new/2", "content://new/3", "content://new/4", "content://new/5")
        val admission = SoundGrants.admit(picked, current, held = current.toSet())
        assertEquals(listOf("content://new/1", "content://new/2", "content://new/3"), admission.admitted)
        assertEquals(2, admission.overPlaylist)
        assertEquals(0, admission.overLimit)
        assertEquals(SoundGrants.PLAYLIST_MAX, current.size + admission.admitted.size)
    }

    @Test
    fun `no new grant past the app's limit, one held already costs nothing`() {
        val held = (1 until SoundGrants.MAX_HELD).mapTo(HashSet()) { "content://held/$it" }
        val admission = SoundGrants.admit(listOf("content://new/1", "content://held/7", "content://new/2", "content://new/3"), emptyList(), held)
        assertEquals(listOf("content://new/1", "content://held/7"), admission.admitted)
        assertEquals(2, admission.overLimit)
        assertEquals(0, admission.overPlaylist)
        // A single file (max 1) when the app holds as many as it may.
        val full = held + "content://held/last"
        val single = SoundGrants.admit(listOf("content://new/9"), emptyList(), full, max = 1)
        assertEquals(Admission(emptyList(), overPlaylist = 0, overLimit = 1), single)
        assertTrue(SoundGrants.MAX_HELD < SoundGrants.SYSTEM_LIMIT)
    }
}
