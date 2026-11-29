package io.github.tweeter042.alarmclock.stub

import io.github.tweeter042.alarmclock.core.model.entity.AlarmEvent
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.entity.HolidaySource
import io.github.tweeter042.alarmclock.core.model.entity.LocationAlarm
import io.github.tweeter042.alarmclock.core.model.entity.MorningRoutineItem
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.model.entity.SleepLog
import io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository
import io.github.tweeter042.alarmclock.core.model.repository.EventLogRepository
import io.github.tweeter042.alarmclock.core.model.repository.HolidayRepository
import io.github.tweeter042.alarmclock.core.model.repository.LocationAlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.MissionAssetRepository
import io.github.tweeter042.alarmclock.core.model.repository.RoutineRepository
import io.github.tweeter042.alarmclock.core.model.repository.SecretStore
import io.github.tweeter042.alarmclock.core.model.service.BackupManager
import io.github.tweeter042.alarmclock.core.model.service.BackupSummary
import io.github.tweeter042.alarmclock.core.model.theme.AppIconController
import io.github.tweeter042.alarmclock.core.model.theme.AppIconVariant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

/*
 * Inert core:data members (and the launcher icon) for the app shell tests (TestAppGraph): empty
 * lists, writes dropped, nothing on disk. Every screen the shell can reach opens on them; the app
 * itself uses core:data (AppGraphFactory).
 */

/** Secrets in memory. */
internal class MemorySecretStore : SecretStore {
    private val values = mutableMapOf<String, String>()
    override suspend fun get(key: String): String? = values[key]

    override suspend fun put(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}

internal class InertHolidayRepository : HolidayRepository {
    override fun observeAll(): Flow<List<Holiday>> = flowOf(emptyList())
    override suspend fun between(from: LocalDate, to: LocalDate): List<Holiday> = emptyList()
    override suspend fun upsert(holiday: Holiday): Long = 0L
    override suspend fun delete(id: Long) = Unit
    override suspend fun replaceSource(source: HolidaySource, holidays: List<Holiday>) = Unit
}

internal class InertEventLogRepository : EventLogRepository {
    override suspend fun insert(event: AlarmEvent): Long = 0L
    override suspend fun update(event: AlarmEvent) = Unit
    override fun observeBetween(fromMillis: Long, toMillis: Long): Flow<List<AlarmEvent>> = flowOf(emptyList())
    override suspend fun between(fromMillis: Long, toMillis: Long): List<AlarmEvent> = emptyList()
    override suspend fun insertSleepLog(log: SleepLog): Long = 0L
    override fun observeSleepLogs(fromMillis: Long, toMillis: Long): Flow<List<SleepLog>> = flowOf(emptyList())
    override suspend fun prune(beforeMillis: Long) = Unit
}

internal class InertRoutineRepository : RoutineRepository {
    override fun observeItems(): Flow<List<MorningRoutineItem>> = flowOf(emptyList())
    override suspend fun upsert(item: MorningRoutineItem): Long = 0L
    override suspend fun delete(id: Long) = Unit
    override suspend fun reorder(ids: List<Long>) = Unit
}

internal class InertMissionAssetRepository : MissionAssetRepository {
    override fun observeCodes(): Flow<List<RegisteredCode>> = flowOf(emptyList())
    override suspend fun getCodes(ids: List<Long>): List<RegisteredCode> = emptyList()
    override suspend fun upsertCode(code: RegisteredCode): Long = 0L
    override suspend fun deleteCode(id: Long) = Unit
    override fun observePhotoTargets(): Flow<List<PhotoTarget>> = flowOf(emptyList())
    override suspend fun getPhotoTargets(ids: List<Long>): List<PhotoTarget> = emptyList()
    override suspend fun upsertPhotoTarget(target: PhotoTarget): Long = 0L
    override suspend fun deletePhotoTarget(id: Long) = Unit
}

internal class InertCalendarRuleRepository : CalendarRuleRepository {
    override fun observe(): Flow<List<CalendarAlarmRule>> = flowOf(emptyList())
    override suspend fun getAll(): List<CalendarAlarmRule> = emptyList()
    override suspend fun get(id: Long): CalendarAlarmRule? = null
    override suspend fun upsert(rule: CalendarAlarmRule): Long = 0L
    override suspend fun delete(id: Long) = Unit
}

internal class InertLocationAlarmRepository : LocationAlarmRepository {
    override fun observe(): Flow<List<LocationAlarm>> = flowOf(emptyList())
    override suspend fun getAll(): List<LocationAlarm> = emptyList()
    override suspend fun get(id: Long): LocationAlarm? = null
    override suspend fun upsert(alarm: LocationAlarm): Long = 0L
    override suspend fun delete(id: Long) = Unit
}

/** Backups fail with [NotAvailableYet]: nothing is written or read. */
internal class InertBackupManager : BackupManager {
    override suspend fun exportTo(out: OutputStream): Result<BackupSummary> = Result.failure(NotAvailableYet("Backup"))
    override suspend fun importFrom(input: InputStream, replace: Boolean): Result<BackupSummary> = Result.failure(NotAvailableYet("Backup"))
    override suspend fun autoBackupNow(): Result<String> = Result.failure(NotAvailableYet("Backup"))
}

/** The launcher icon in memory (no activity-aliases are switched). */
internal class FakeAppIconController(private var variant: AppIconVariant = AppIconVariant.DEFAULT) : AppIconController {
    override val available: List<AppIconVariant> = AppIconVariant.entries
    override fun current(): AppIconVariant = variant

    override fun set(variant: AppIconVariant) {
        this.variant = variant
    }
}
