package io.github.tweeter042.alarmclock.backup

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.os.ParcelFileDescriptor

/**
 * The app's Android backup agent, only to learn that Android restored the app's data (cloud
 * backup, or a device-to-device transfer such as Smart Switch): [onRestoreFinished] leaves the mark
 * of [RestoredData], and the next start forgets the device state the backup brought along.
 *
 * Declared with `android:fullBackupOnly="true"`: backups stay Auto Backup, whose files and rules
 * (`data_extraction_rules.xml`, `backup_rules.xml`) BackupAgent's own `onFullBackup` applies.
 * During a backup or restore Android runs the app with the plain Application class, so nothing
 * here may use the app graph.
 */
class RestoreMarkerAgent : BackupAgent() {

    /** Key/value backup is not used (Auto Backup only). */
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit

    /** Key/value backup is not used (Auto Backup only). */
    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit

    override fun onRestoreFinished() {
        RestoredData.mark(this)
    }
}
