package io.github.tweeter042.alarmclock.feature.connected.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Installed music apps and the intents that open them (Robolectric package manager). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppMusicLauncherTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var launcher: AppMusicLauncher

    private fun install(packageName: String, label: String, musicCategory: Boolean = false) {
        val pm = shadowOf(context.packageManager)
        pm.installPackage(
            PackageInfo().apply {
                this.packageName = packageName
                applicationInfo = ApplicationInfo().apply {
                    this.packageName = packageName
                    nonLocalizedLabel = label
                    enabled = true
                }
            },
        )
        val main = ComponentName(packageName, "$packageName.Main")
        pm.addActivityIfNotPresent(main)
        pm.addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        if (musicCategory) pm.addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_MUSIC) })
    }

    @Before
    fun setUp() {
        launcher = AppMusicLauncher(context)
    }

    @Test
    fun `known apps first in their order, then other music players by name`() {
        install("com.example.zplayer", "Z Player", musicCategory = true)
        install(MusicApps.YOUTUBE_MUSIC, "YouTube Music")
        install(MusicApps.SPOTIFY, "Spotify")
        install("com.example.aplayer", "A Player", musicCategory = true)
        install("com.example.notes", "Notes")

        val targets = launcher.installedTargets()

        assertEquals(listOf("Spotify", "YouTube Music", "A Player", "Z Player"), targets.map { it.label })
        assertTrue(targets.all { it.uri == null })
        assertTrue(launcher.isInstalled(MusicApps.SPOTIFY))
        assertFalse(launcher.isInstalled(MusicApps.TIDAL))
    }

    @Test
    fun `a playlist link opens inside the chosen app first, then the app itself`() {
        install(MusicApps.SPOTIFY, "Spotify")
        val intents = launcher.intentsFor(OpenAppTarget(MusicApps.SPOTIFY, "Spotify", uri = "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=x"))
        assertEquals(2, intents.size)
        val view = intents[0]
        assertEquals(Intent.ACTION_VIEW, view.action)
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", view.dataString)
        assertEquals(MusicApps.SPOTIFY, view.`package`)
        assertTrue(view.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertEquals(MusicApps.SPOTIFY, intents[1].component?.packageName ?: intents[1].`package`)
    }

    @Test
    fun `no or an unusable link opens the app`() {
        install(MusicApps.YOUTUBE_MUSIC, "YouTube Music")
        assertEquals(1, launcher.intentsFor(OpenAppTarget(MusicApps.YOUTUBE_MUSIC, "YouTube Music")).size)
        assertEquals(1, launcher.intentsFor(OpenAppTarget(MusicApps.YOUTUBE_MUSIC, "YouTube Music", uri = "not a link")).size)
        // An app that is gone has nothing to open.
        assertTrue(launcher.intentsFor(OpenAppTarget("com.example.gone", "Gone")).isEmpty())
        assertFalse(launcher.launch(context, OpenAppTarget("com.example.gone", "Gone")))
    }
}
