package io.github.tweeter042.alarmclock.core.data.backup

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import java.security.MessageDigest

/**
 * Which phone a backup was made on, as far as the device-local ids in it are concerned: calendar
 * row ids (CalendarContract.Calendars._ID) are numbered by each phone's calendar provider in sync
 * order, so id 7 is "Holidays in Thailand" on one phone and "Birthdays" on another.
 *
 * A hash of ANDROID_ID, which is per app signing key, user and device: the same after a reinstall
 * of the app (like the calendar provider's ids), different on another phone or after a factory
 * reset. Only the hash is written into backups (JSON backups, and `AppSettings.deviceId`, which
 * :app writes at every start so that data restored by Android's backup says where it was made).
 * Blank when it cannot be read.
 */
object BackupDeviceId {

    @SuppressLint("HardwareIds") // Never sent anywhere: only compared with the phone a backup is restored on.
    fun of(context: Context): String {
        val androidId = runCatching { Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) }.getOrNull()
        if (androidId.isNullOrBlank()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest("alarmclock-backup-device:$androidId".encodeToByteArray())
        return digest.take(HASH_BYTES).joinToString("") { "%02x".format(it) }
    }

    private const val HASH_BYTES = 12
}
