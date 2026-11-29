package io.github.tweeter042.alarmclock.feature.settings.backup

import io.github.tweeter042.alarmclock.core.model.service.BackupSummary
import io.github.tweeter042.alarmclock.core.model.settings.BackupSettings
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the automatic backup schedule depends on (changes of anything else do not reschedule). */
data class AutoBackupSchedule(val enabled: Boolean, val intervalDays: Int) {
    companion object {
        fun of(settings: BackupSettings): AutoBackupSchedule = AutoBackupSchedule(
            enabled = settings.autoBackupEnabled && !settings.treeUri.isNullOrBlank(),
            intervalDays = BackupLogic.coerceInterval(settings.intervalDays),
        )
    }
}

/** One line of a backup summary ("6 alarms"). */
enum class BackupCountKind { ALARMS, GROUPS, TIMERS, WORLD_CLOCKS, HOLIDAYS, OTHER }

/** Pure backup rules. */
object BackupLogic {
    const val MIME_TYPE = "application/json"
    val INTERVAL_OPTIONS: List<Int> = listOf(1, 2, 3, 7, 14, 30)
    private const val HOUR_MILLIS = 3_600_000L
    private const val DAY_MILLIS = 24 * HOUR_MILLIS

    /** A backup made this long before the next scheduled one makes it unnecessary. */
    private const val EARLY_MARGIN_MILLIS = 2 * HOUR_MILLIS

    private val dateStamp = DateTimeFormatter.ofPattern("uuuu-MM-dd", Locale.ROOT)

    /**
     * The suggested name of a manual export, e.g. `alarm-clock-backup-2026-11-29.json`. It is
     * deliberately different from the automatic backups' names, which old automatic backups
     * are pruned by, so an export saved in the backup folder is never deleted.
     */
    fun exportFileName(nowMillis: Long, zone: ZoneId): String =
        "alarm-clock-backup-" + dateStamp.format(Instant.ofEpochMilli(nowMillis).atZone(zone)) + ".json"

    fun coerceInterval(days: Int): Int = days.coerceIn(INTERVAL_OPTIONS.first(), INTERVAL_OPTIONS.last())

    /** The non-zero counts of a backup, in display order. */
    fun counts(summary: BackupSummary): List<Pair<BackupCountKind, Int>> = listOf(
        BackupCountKind.ALARMS to summary.alarms,
        BackupCountKind.GROUPS to summary.groups,
        BackupCountKind.TIMERS to summary.timers,
        BackupCountKind.WORLD_CLOCKS to summary.worldClocks,
        BackupCountKind.HOLIDAYS to summary.holidays,
        BackupCountKind.OTHER to summary.other,
    ).filter { it.second > 0 }

    /**
     * True when the automatic backup should run now: it is on, and the last backup (automatic or
     * "Back up now") is older than the interval (less a small margin, so a run that starts a bit
     * early still backs up).
     */
    fun isDue(settings: BackupSettings, nowMillis: Long): Boolean {
        if (!AutoBackupSchedule.of(settings).enabled) return false
        val last = settings.lastBackupAt ?: return true
        if (last > nowMillis) return true // clock went backwards: back up rather than wait
        return nowMillis - last >= coerceInterval(settings.intervalDays) * DAY_MILLIS - EARLY_MARGIN_MILLIS
    }
}
