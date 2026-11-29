package io.github.tweeter042.alarmclock.feature.settings.backup

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import io.github.tweeter042.alarmclock.core.model.settings.BackupSettings
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream

/** The Android side of backups: SAF folder permissions, names and streams (faked in tests). */
interface BackupStorage {
    /** Keeps read/write access to a folder picked with ACTION_OPEN_DOCUMENT_TREE across restarts. */
    fun takeFolder(treeUri: String): Boolean

    /** Gives up the access of a folder that is no longer used. */
    fun releaseFolder(treeUri: String)

    /** True while the app still has write access to the folder. */
    fun canWrite(treeUri: String): Boolean

    /** The folder's name as the document provider shows it ("Backups", "My Drive"). */
    fun folderName(treeUri: String): String?

    fun openOutput(uri: String): OutputStream?
    fun openInput(uri: String): InputStream?

    /** Applies [settings]'s automatic backup schedule to WorkManager. */
    fun syncSchedule(settings: BackupSettings)
}

/** [BackupStorage] on the real ContentResolver and WorkManager. */
internal class AndroidBackupStorage(context: Context) : BackupStorage {
    private val app: Context = context.applicationContext ?: context
    private val resolver: ContentResolver get() = app.contentResolver

    override fun takeFolder(treeUri: String): Boolean = try {
        resolver.takePersistableUriPermission(Uri.parse(treeUri), FOLDER_FLAGS)
        true
    } catch (e: SecurityException) {
        Log.w(TAG, "Folder access could not be kept")
        false
    }

    override fun releaseFolder(treeUri: String) {
        try {
            resolver.releasePersistableUriPermission(Uri.parse(treeUri), FOLDER_FLAGS)
        } catch (e: SecurityException) {
            // Already gone.
        }
    }

    override fun canWrite(treeUri: String): Boolean {
        val uri = Uri.parse(treeUri)
        return resolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
    }

    override fun folderName(treeUri: String): String? = try {
        val tree = Uri.parse(treeUri)
        val document = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        resolver.query(document, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (e: Exception) {
        // SecurityException (access revoked), IllegalArgumentException (not a tree), provider errors.
        Log.w(TAG, "Folder name unavailable (${e.javaClass.simpleName})")
        null
    }

    /** "wt" truncates an existing file the user chose to overwrite; some providers only know "w". */
    override fun openOutput(uri: String): OutputStream? {
        val target = Uri.parse(uri)
        return try {
            resolver.openOutputStream(target, "wt")
        } catch (e: FileNotFoundException) {
            resolver.openOutputStream(target, "w")
        } catch (e: IllegalArgumentException) {
            resolver.openOutputStream(target, "w")
        } catch (e: UnsupportedOperationException) {
            resolver.openOutputStream(target, "w")
        }
    }

    override fun openInput(uri: String): InputStream? = resolver.openInputStream(Uri.parse(uri))

    override fun syncSchedule(settings: BackupSettings) = AutoBackupScheduler.sync(app, settings)

    private companion object {
        const val TAG = "AlarmClock/Backup"
        const val FOLDER_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
