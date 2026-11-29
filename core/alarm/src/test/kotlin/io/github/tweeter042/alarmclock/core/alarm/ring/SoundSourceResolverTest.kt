package io.github.tweeter042.alarmclock.core.alarm.ring

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.alarm.internal.EnginePrefs
import io.github.tweeter042.alarmclock.core.model.alarm.PlaylistItem
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** Finding the alarm sound may never keep a ring silent: bounded however slow the documents are. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SoundSourceResolverTest {

    /** Audio documents behind a provider that takes [delayMillis] per open (a cloud provider offline). */
    class SlowDocuments : ContentProvider() {
        override fun onCreate() = true

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            opens.incrementAndGet()
            if (delayMillis > 0) Thread.sleep(delayMillis)
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? = null
        override fun getType(uri: Uri): String = "audio/ogg"
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0

        companion object {
            const val AUTHORITY = "io.github.tweeter042.alarmclock.test.sounds"
            val opens = AtomicInteger()
            @Volatile var delayMillis = 0L
            lateinit var file: File
        }
    }

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Before fun setUp() {
        SlowDocuments.file = File.createTempFile("song", ".ogg").apply { writeBytes(ByteArray(16)) }
        SlowDocuments.opens.set(0)
        SlowDocuments.delayMillis = 0
        Robolectric.buildContentProvider(SlowDocuments::class.java).create(SlowDocuments.AUTHORITY)
    }

    @After fun tearDown() {
        scope.cancel()
        SlowDocuments.file.delete()
    }

    private fun playlist(size: Int) = SoundSource.Playlist(
        items = (1..size).map { PlaylistItem(uri = "content://${SlowDocuments.AUTHORITY}/song$it.ogg", title = "Song $it") },
        shuffle = false,
    )

    @Test fun aLongPlaylistOpensOnlyTheItemsItMayPlay() {
        val plan = SoundSourceResolver(context, EnginePrefs(context)).plan(playlist(20), sourceId = 7)
        assertEquals("the next items, then the fallback tone", SoundSourceResolver.MAX_CANDIDATES + 1, plan.uris.size)
        assertEquals(Uri.parse("content://${SlowDocuments.AUTHORITY}/song1.ogg"), plan.uris.first())
        assertEquals("only as many documents as can be played are opened", SoundSourceResolver.MAX_CANDIDATES, SlowDocuments.opens.get())
        // The next ring starts with the next item.
        assertEquals(1, EnginePrefs(context).playlistPosition(7))
    }

    @Test fun aSlowProviderCannotHoldTheRingPastTheBound() = runBlocking {
        SlowDocuments.delayMillis = 1_000
        val resolver = SoundSourceResolver(context, EnginePrefs(context))
        val fallback = AudioPlan(listOf(ToneResources.fallbackUri(context)))
        val started = System.nanoTime()
        val plan = planWithin(scope, timeoutMillis = 500, fallback = { fallback }) { resolver.plan(playlist(20), sourceId = 7) }
        val waited = (System.nanoTime() - started) / 1_000_000
        assertEquals("the fallback tone plays", fallback, plan)
        assertTrue("the ring waited $waited ms for its sound (bound 500 ms)", waited < 1_500)
    }

    @Test fun aSoundThatIsFoundInTimeIsPlayedAndAFailureFallsBack() = runBlocking {
        val resolver = SoundSourceResolver(context, EnginePrefs(context))
        val fallback = AudioPlan(listOf(ToneResources.fallbackUri(context)))
        val plan = planWithin(scope, timeoutMillis = 2_000, fallback = { fallback }) { resolver.plan(playlist(2), sourceId = 8) }
        assertEquals(3, plan.uris.size)
        val failed = planWithin(scope, timeoutMillis = 2_000, fallback = { fallback }) { error("provider gone") }
        assertEquals(fallback, failed)
    }
}
