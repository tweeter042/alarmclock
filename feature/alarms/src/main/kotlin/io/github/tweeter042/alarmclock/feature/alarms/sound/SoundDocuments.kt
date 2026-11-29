package io.github.tweeter042.alarmclock.feature.alarms.sound

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.net.toUri

/**
 * Android plumbing of the sound picker: the system alarm-sound picker and the display names of
 * audio documents (lasting access to them: [AlarmSoundAccess]). Every call is safe to fail.
 */
internal object SoundDocuments {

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
}
