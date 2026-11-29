package io.github.tweeter042.alarmclock.feature.alarms.sound

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.PlaylistItem
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.alarms.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.alarms.testing.FakeAppGraph
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Lasting access to alarm sounds on Android's persisted URI grants (Robolectric keeps them like
 * the system: taking one again makes it the newest). "Later" is a clock moved ahead.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AlarmSoundAccessTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver: ContentResolver get() = context.contentResolver
    private val day = 24L * 60 * 60 * 1000
    private var now = System.currentTimeMillis()

    private fun doc(name: String): Uri = "content://com.android.providers.media.documents/document/audio%3A$name".toUri()
    private val backupFolder = "content://com.android.externalstorage.documents/tree/primary%3ABackups".toUri()

    private val morning = doc("morning")
    private val rain = doc("rain")
    private val birds = doc("birds")
    private val meeting = doc("meeting")
    private val old = doc("old")

    private val alarms = FakeAlarmRepository(
        listOf(
            Alarm(id = 1, time = AlarmTime(6, 30), sound = SoundConfig(source = SoundSource.LocalFile(morning.toString(), "Morning"))),
            Alarm(
                id = 2,
                time = AlarmTime(7, 0),
                sound = SoundConfig(source = SoundSource.Playlist(listOf(PlaylistItem(rain.toString(), "Rain"), PlaylistItem(birds.toString(), "Birds")))),
            ),
        ),
    )
    private val fakes = FakeAppGraph(alarms = alarms)

    /** The fake graph with a calendar rule whose template plays [meeting]. */
    private val graph: AppGraph = object : AppGraph by fakes {
        override val calendarRules: CalendarRuleRepository = object : CalendarRuleRepository by fakes.calendarRules {
            private val rule = CalendarAlarmRule(
                id = 9,
                name = "Work",
                template = Alarm(sound = SoundConfig(source = SoundSource.LocalFile(meeting.toString(), "Meeting"))),
            )
            override fun observe(): Flow<List<CalendarAlarmRule>> = flowOf(listOf(rule))
            override suspend fun getAll(): List<CalendarAlarmRule> = listOf(rule)
        }
    }

    private val access = AlarmSoundAccess(context, graph) { now }

    private fun held(): Set<Uri> = resolver.persistedUriPermissions.mapTo(HashSet()) { it.uri }

    private fun add(vararg uris: Uri, current: List<String> = emptyList(), max: Int = SoundGrants.PLAYLIST_MAX) =
        runBlocking { access.add(uris.toList(), current, max) }

    private fun maintain() = runBlocking { access.runMaintenance() }

    private fun takeBackupFolder() =
        resolver.takePersistableUriPermission(backupFolder, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)

    @Test
    fun `a week later the sounds nothing uses are given back, the rest is kept and taken again`() {
        takeBackupFolder()
        val added = add(morning, rain, birds, meeting, old)
        assertEquals(5, added.items.size)
        assertEquals(setOf(morning, rain, birds, meeting, old, backupFolder), held())

        // A day later the file picked for a draft that was never saved is still kept.
        now += day
        assertEquals(GrantMaintenance(released = 0, refreshed = 0), maintain())
        assertEquals(setOf(morning, rain, birds, meeting, old, backupFolder), held())

        now += 7 * day
        // Given back: the unused file. Taken again: the alarms' and the rule's sounds and the backup folder.
        assertEquals(GrantMaintenance(released = 1, refreshed = 5), maintain())
        assertEquals(setOf(morning, rain, birds, meeting, backupFolder), held())
        // The backup folder keeps write access.
        assertEquals(true, resolver.persistedUriPermissions.single { it.uri == backupFolder }.isWritePermission)
    }

    @Test
    fun `a snoozed ring keeps the sound it started with`() {
        add(old)
        fakes.engine.rings.value = listOf(
            ActiveRing(
                ringId = "r",
                kind = RingKind.ALARM,
                sourceId = 1,
                alarm = Alarm(id = 1, sound = SoundConfig(source = SoundSource.LocalFile(old.toString(), "Old"))),
                occurrenceAt = 0L,
                startedAt = 0L,
                state = RingState.SNOOZED,
                snoozedUntil = now + 600_000L,
            ),
        )
        now += 8 * day
        maintain()
        assertEquals(setOf(old), held())
    }

    @Test
    fun `nothing is given back while the alarms or rings cannot be read`() {
        add(old)
        fakes.engine.failRings = true
        now += 30 * day
        assertNull(maintain())
        assertEquals(setOf(old), held())
    }

    @Test
    fun `grants taken before the record existed are alarm sounds, folders are not`() {
        takeBackupFolder()
        resolver.takePersistableUriPermission(old, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        resolver.takePersistableUriPermission(morning, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        now += 8 * day
        assertEquals(1, maintain()?.released)
        assertEquals(setOf(morning, backupFolder), held())
    }

    @Test
    fun `the picker takes access to no more songs than the playlist and the app may hold`() {
        val current = (1..98).map { doc("song$it").toString() }
        val added = add(doc("a"), doc("b"), doc("c"), current = current)
        assertEquals(listOf(doc("a").toString(), doc("b").toString()), added.items.map { it.uri })
        assertEquals(1, added.overPlaylist)
        // No access was taken for the song left out.
        assertEquals(setOf(doc("a"), doc("b")), held())

        // Other grants up to one below the app's limit: one more file fits, the next does not.
        repeat(SoundGrants.MAX_HELD - 3) { resolver.takePersistableUriPermission("content://other/tree/$it".toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        val more = add(doc("d"), doc("e"))
        assertEquals(listOf(doc("d").toString()), more.items.map { it.uri })
        assertEquals(1, more.overLimit)
        assertEquals(SoundGrants.MAX_HELD, held().size)
    }

    @Test
    fun `a file the saved alarm no longer plays is given back at once, unless something else plays it`() {
        add(morning, old)
        runBlocking {
            access.forget(setOf(old.toString(), morning.toString()))?.join()
        }
        // Alarm 1 still plays "morning".
        assertEquals(setOf(morning), held())
    }
}
