package io.github.tweeter042.alarmclock.feature.connected.health

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.core.net.toUri
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageType
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.catching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

/** A sleep session as read from Health Connect, before mapping (keeps the mapping pure and testable). */
internal data class RawSleepSession(
    val start: Instant,
    val end: Instant,
    val title: String?,
    val stages: List<RawSleepStage>,
    val source: String?,
)

internal data class RawSleepStage(val start: Instant, val end: Instant, val type: Int)

/** Health Connect → app model (pure). */
internal object SleepMapping {

    fun stage(type: Int): SleepStageType = when (type) {
        SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED -> SleepStageType.AWAKE
        SleepSessionRecord.STAGE_TYPE_SLEEPING -> SleepStageType.SLEEPING
        SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> SleepStageType.OUT_OF_BED
        SleepSessionRecord.STAGE_TYPE_LIGHT -> SleepStageType.LIGHT
        SleepSessionRecord.STAGE_TYPE_DEEP -> SleepStageType.DEEP
        SleepSessionRecord.STAGE_TYPE_REM -> SleepStageType.REM
        else -> SleepStageType.UNKNOWN
    }

    /** Stages sorted, clipped to the session and without empty intervals. */
    fun session(raw: RawSleepSession): SleepSessionInfo {
        val start = raw.start.toEpochMilli()
        val end = maxOf(start, raw.end.toEpochMilli())
        val stages = raw.stages
            .map { SleepStageInfo(it.start.toEpochMilli().coerceIn(start, end), it.end.toEpochMilli().coerceIn(start, end), stage(it.type)) }
            .filter { it.end > it.start }
            .sortedBy { it.start }
        return SleepSessionInfo(
            start = start,
            end = end,
            title = raw.title?.takeIf { it.isNotBlank() },
            stages = stages,
            source = raw.source?.takeIf { it.isNotBlank() },
        )
    }

    fun fromRecord(record: SleepSessionRecord): RawSleepSession = RawSleepSession(
        start = record.startTime,
        end = record.endTime,
        title = record.title,
        stages = record.stages.map { RawSleepStage(it.startTime, it.endTime, it.stage) },
        source = record.metadata.dataOrigin.packageName,
    )

    /** [HealthConnectClient.getSdkStatus] → availability. Health Connect is part of Android 14+. */
    fun availability(sdkStatus: Int, sdkInt: Int): HealthAvailability = when (sdkStatus) {
        HealthConnectClient.SDK_AVAILABLE -> HealthAvailability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthAvailability.UPDATE_REQUIRED
        else -> if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) HealthAvailability.NOT_SUPPORTED else HealthAvailability.NOT_INSTALLED
    }
}

/** What the Health Connect screen needs beyond [HealthSleepSource]. */
interface HealthConnectSetup {
    /** The permissions this app asks for (sleep, read only). */
    val permissions: Set<String>

    /** Health Connect's own permission screen. */
    fun permissionContract(): ActivityResultContract<Set<String>, Set<String>>

    /** Health Connect settings (data, app permissions), or null if not available. */
    fun settingsIntent(): Intent?

    /** Samsung Health, if installed (to switch on its Health Connect sync). */
    fun samsungHealthIntent(): Intent?

    /** Health Connect in the app store (only before Android 14, where it is a separate app). */
    fun installIntent(): Intent
}

/**
 * Sleep sessions (with stages) from Health Connect — Samsung Health syncs the Galaxy Watch's sleep
 * there. Read only, permission `android.permission.health.READ_SLEEP`.
 */
class HealthConnectSleepSource internal constructor(context: Context) : HealthSleepSource, HealthConnectSetup {

    private val appContext = context.applicationContext ?: context
    private val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(appContext) }

    override val permissions: Set<String> = setOf(HealthPermission.getReadPermission(SleepSessionRecord::class))

    override fun availability(): HealthAvailability {
        val status = runCatching { HealthConnectClient.getSdkStatus(appContext) }.getOrDefault(HealthConnectClient.SDK_UNAVAILABLE)
        return SleepMapping.availability(status, Build.VERSION.SDK_INT)
    }

    override suspend fun hasPermissions(): Boolean {
        if (availability() != HealthAvailability.AVAILABLE) return false
        return catching { client.permissionController.getGrantedPermissions().containsAll(permissions) }
            .onFailure { ConnLog.w(ConnLog.HEALTH, "Permission check failed", it) }
            .getOrDefault(false)
    }

    override suspend fun sleepSessions(fromMillis: Long, toMillis: Long): Result<List<SleepSessionInfo>> = catching {
        if (toMillis <= fromMillis) return@catching emptyList()
        if (availability() != HealthAvailability.AVAILABLE) throw HealthUnavailableException()
        withContext(Dispatchers.IO) {
            val sessions = ArrayList<SleepSessionInfo>()
            var pageToken: String? = null
            var pages = 0
            do {
                val response = client.readRecords(
                    ReadRecordsRequest(
                        recordType = SleepSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(Instant.ofEpochMilli(fromMillis), Instant.ofEpochMilli(toMillis)),
                        ascendingOrder = true,
                        pageSize = PAGE_SIZE,
                        pageToken = pageToken,
                    ),
                )
                response.records.mapTo(sessions) { SleepMapping.session(SleepMapping.fromRecord(it)) }
                pageToken = response.pageToken?.takeIf { it.isNotEmpty() }
                pages++
            } while (pageToken != null && pages < MAX_PAGES)
            sessions.sortedBy { it.start }
        }
    }.onFailure { ConnLog.w(ConnLog.HEALTH, "Reading sleep failed", it) }

    override fun permissionContract(): ActivityResultContract<Set<String>, Set<String>> =
        PermissionController.createRequestPermissionResultContract()

    override fun settingsIntent(): Intent? {
        val candidates = listOf(
            Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS),
            runCatching { HealthConnectClient.getHealthConnectManageDataIntent(appContext) }.getOrNull(),
        )
        return candidates.firstOrNull { it != null && it.resolveActivity(appContext.packageManager) != null }
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    override fun samsungHealthIntent(): Intent? =
        runCatching { appContext.packageManager.getLaunchIntentForPackage(SAMSUNG_HEALTH) }.getOrNull()?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    override fun installIntent(): Intent =
        Intent(Intent.ACTION_VIEW, "market://details?id=$HEALTH_CONNECT_APP".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    companion object {
        const val SAMSUNG_HEALTH = "com.sec.android.app.shealth"

        /** The Health Connect app before Android 14 (part of the system since). */
        const val HEALTH_CONNECT_APP = "com.google.android.apps.healthdata"
        private const val PAGE_SIZE = 200
        private const val MAX_PAGES = 20
    }
}

/** Health Connect is not available (not installed, needs an update, or not supported). */
class HealthUnavailableException : Exception("Health Connect is not available")
