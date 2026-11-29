package io.github.tweeter042.alarmclock.feature.connected.music

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import kotlinx.coroutines.flow.Flow

/** Extra music functions for the Music apps screen and the picker. */
interface MusicSetup {
    /** True if [packageName] is installed (and visible to this app). */
    fun isInstalled(packageName: String): Boolean

    /** True if Spotify offers the media service the experimental alarm playback needs. */
    fun spotifyPlaybackPossible(): Boolean
}

/**
 * Music apps after dismissing (and the experimental Spotify alarm sound).
 *
 * Installed apps are the known music apps ([MusicApps.KNOWN]) plus every app in Android's
 * music-player category. [launch] opens the playlist link inside the chosen app when there is
 * one (ACTION_VIEW restricted to the app's package), otherwise the app's start screen.
 */
class AppMusicLauncher internal constructor(context: Context) : MusicLauncher, MusicSetup {

    private val appContext = context.applicationContext ?: context
    private val spotify = SpotifyPlayback(appContext)

    override fun installedTargets(): List<OpenAppTarget> {
        val pm = appContext.packageManager
        val known = MusicApps.KNOWN.filter(::isInstalled)
        val category = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC), 0).map { it.activityInfo.packageName }
        }.getOrDefault(emptyList())
        return (known + category)
            .distinct()
            .filter { it != appContext.packageName }
            .map { OpenAppTarget(packageName = it, label = labelOf(pm, it)) }
            .sortedWith(compareBy<OpenAppTarget>({ MusicApps.sortKey(it.packageName) }, { it.label.lowercase() }))
    }

    override fun launch(context: Context, target: OpenAppTarget): Boolean {
        for (intent in intentsFor(target)) {
            try {
                context.startActivity(intent)
                return true
            } catch (e: ActivityNotFoundException) {
                ConnLog.i(ConnLog.MUSIC, "Music app intent not handled; trying the next")
            } catch (e: SecurityException) {
                ConnLog.w(ConnLog.MUSIC, "Music app intent refused", e)
            }
        }
        return false
    }

    override suspend fun startSpotifyPlayback(uri: String): Boolean = runCatching { spotify.start(uri) }.getOrDefault(false)

    override fun stopSpotifyPlayback() = spotify.stop()

    override fun spotifyPlaying(): Flow<Boolean> = spotify.playing

    override fun isInstalled(packageName: String): Boolean = runCatching {
        appContext.packageManager.getApplicationInfo(packageName, 0).enabled
    }.getOrDefault(false)

    override fun spotifyPlaybackPossible(): Boolean = isInstalled(MusicApps.SPOTIFY) && spotify.serviceAvailable()

    /** The intents to try, best first: the deep link inside the app, then the app itself. */
    internal fun intentsFor(target: OpenAppTarget): List<Intent> = buildList {
        val link = target.uri?.takeIf { it.isNotBlank() }?.let { MusicLinks.check(target.packageName, it) as? LinkCheck.Valid }?.uri
        if (link != null) {
            add(Intent(Intent.ACTION_VIEW, link.toUri()).setPackage(target.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        runCatching { appContext.packageManager.getLaunchIntentForPackage(target.packageName) }.getOrNull()
            ?.let { add(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun labelOf(pm: PackageManager, packageName: String): String = runCatching {
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName
}
