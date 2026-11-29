package io.github.tweeter042.alarmclock.feature.alarms.sound

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import io.github.tweeter042.alarmclock.core.model.alarm.PlaylistItem
import androidx.core.net.toUri

/**
 * Android plumbing of the sound picker: the system alarm-sound picker, persisted access to
 * audio documents and their display names. Every call is safe to fail (returns null / false).
 */
internal object SoundDocuments {
    private const val TAG = "AlarmClock/Alarms"

    /** The system's alarm-sound picker (RingtoneManager, TYPE_ALARM), preselecting [existing]. */
    fun ringtonePickerIntent(title: String, existing: String?): Intent =
        Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, title)
            .apply { existing?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, it.toUri()) } }

    /** The URI chosen in the ringtone picker's result, if any. */
    fun pickedRingtone(data: Intent?): Uri? =
        data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)

    /** The title of a ringtone (blocking: call off the main thread). */
    fun ringtoneTitle(context: Context, uri: Uri): String =
        runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull().orEmpty()

    /** Keeps read access to [uri] across reboots (the alarm needs it at ring time). */
    fun keepAccess(context: Context, uri: Uri): Boolean = try {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        true
    } catch (e: SecurityException) {
        Log.w(TAG, "No persistable permission for an audio document", e)
        false
    }

    /** The file's display name without its extension (blocking: call off the main thread). */
    fun displayName(context: Context, uri: Uri): String {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty()
        return titleFromFileName(name)
    }

    /** "Morning Song.mp3" → "Morning Song" (dot files and names without an extension are kept). */
    fun titleFromFileName(name: String): String {
        val base = name.substringAfterLast('/')
        val dot = base.lastIndexOf('.')
        return if (dot > 0) base.substring(0, dot) else base
    }

    /** Audio documents as playlist items, with access kept (blocking: call off the main thread). */
    fun playlistItems(context: Context, uris: List<Uri>): List<PlaylistItem> =
        uris.filter { keepAccess(context, it) }.map { PlaylistItem(it.toString(), displayName(context, it)) }
}
