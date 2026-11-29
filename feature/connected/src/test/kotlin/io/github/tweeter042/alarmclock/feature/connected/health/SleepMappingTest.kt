package io.github.tweeter042.alarmclock.feature.connected.health

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageType
import io.github.tweeter042.alarmclock.feature.connected.ui.health.stageTotals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class SleepMappingTest {

    private val bed = Instant.parse("2026-11-28T16:40:00Z")
    private val up = Instant.parse("2026-11-28T23:55:00Z")

    @Test
    fun `every Health Connect stage maps to the app's stages`() {
        assertEquals(SleepStageType.AWAKE, SleepMapping.stage(SleepSessionRecord.STAGE_TYPE_AWAKE))
        assertEquals(SleepStageType.AWAKE, SleepMapping.stage(SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED))
        assertEquals(SleepStageType.SLEEPING, SleepMapping.stage(SleepSessionRecord.STAGE_TYPE_SLEEPING))
        assertEquals(SleepStageType.OUT_OF_BED, SleepMapping.stage(SleepSessionRecord.STAGE_TYPE_OUT_OF_BED))
        assertEquals(SleepStageType.LIGHT, SleepMapping.stage(SleepSessionRecord.STAGE_TYPE_LIGHT))
        assertEquals(SleepStageType.DEEP, SleepMapping.stage(SleepSessionRecord.STAGE_TYPE_DEEP))
        assertEquals(SleepStageType.REM, SleepMapping.stage(SleepSessionRecord.STAGE_TYPE_REM))
        assertEquals(SleepStageType.UNKNOWN, SleepMapping.stage(SleepSessionRecord.STAGE_TYPE_UNKNOWN))
        assertEquals(SleepStageType.UNKNOWN, SleepMapping.stage(99))
    }

    @Test
    fun `stages are sorted, clipped to the session and empty ones dropped`() {
        val raw = RawSleepSession(
            start = bed,
            end = up,
            title = "  ",
            stages = listOf(
                RawSleepStage(bed.plusSeconds(3_600), bed.plusSeconds(7_200), SleepSessionRecord.STAGE_TYPE_DEEP),
                RawSleepStage(bed.minusSeconds(600), bed.plusSeconds(3_600), SleepSessionRecord.STAGE_TYPE_LIGHT),
                RawSleepStage(up.minusSeconds(60), up.plusSeconds(600), SleepSessionRecord.STAGE_TYPE_AWAKE),
                RawSleepStage(up.plusSeconds(60), up.plusSeconds(120), SleepSessionRecord.STAGE_TYPE_REM),
            ),
            source = "com.sec.android.app.shealth",
        )
        val session = SleepMapping.session(raw)
        assertEquals(bed.toEpochMilli(), session.start)
        assertEquals(up.toEpochMilli(), session.end)
        assertNull(session.title)
        assertEquals("com.sec.android.app.shealth", session.source)
        assertEquals(listOf(SleepStageType.LIGHT, SleepStageType.DEEP, SleepStageType.AWAKE), session.stages.map { it.stage })
        assertEquals(bed.toEpochMilli(), session.stages.first().start)
        assertEquals(up.toEpochMilli(), session.stages.last().end)
    }

    @Test
    fun `a Health Connect record converts with its stages and origin`() {
        val record = SleepSessionRecord(
            startTime = bed,
            startZoneOffset = ZoneOffset.ofHours(7),
            endTime = up,
            endZoneOffset = ZoneOffset.ofHours(7),
            metadata = Metadata.manualEntry(),
            title = "Night",
            stages = listOf(SleepSessionRecord.Stage(bed, bed.plusSeconds(1_800), SleepSessionRecord.STAGE_TYPE_REM)),
        )
        val session = SleepMapping.session(SleepMapping.fromRecord(record))
        assertEquals("Night", session.title)
        assertEquals(listOf(SleepStageInfo(bed.toEpochMilli(), bed.plusSeconds(1_800).toEpochMilli(), SleepStageType.REM)), session.stages)
        // Health Connect fills in the origin; a manual test record has none.
        assertNull(session.source)
    }

    @Test
    fun `SDK status maps to availability (Health Connect is built in from Android 14)`() {
        assertEquals(HealthAvailability.AVAILABLE, SleepMapping.availability(HealthConnectClient.SDK_AVAILABLE, 35))
        assertEquals(HealthAvailability.UPDATE_REQUIRED, SleepMapping.availability(HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED, 35))
        assertEquals(HealthAvailability.NOT_SUPPORTED, SleepMapping.availability(HealthConnectClient.SDK_UNAVAILABLE, 35))
        assertEquals(HealthAvailability.NOT_INSTALLED, SleepMapping.availability(HealthConnectClient.SDK_UNAVAILABLE, 33))
    }

    @Test
    fun `stage totals for the summary line, sleep stages in a fixed order`() {
        val start = 0L
        val session = SleepSessionInfo(
            start = start,
            end = 8 * 3_600_000L,
            title = null,
            stages = listOf(
                SleepStageInfo(0, 3_600_000, SleepStageType.LIGHT),
                SleepStageInfo(3_600_000, 5_400_000, SleepStageType.DEEP),
                SleepStageInfo(5_400_000, 6_000_000, SleepStageType.AWAKE),
                SleepStageInfo(6_000_000, 9_600_000, SleepStageType.LIGHT),
                SleepStageInfo(9_600_000, 12_000_000, SleepStageType.REM),
                SleepStageInfo(12_000_000, 12_000_000, SleepStageType.OUT_OF_BED),
            ),
            source = null,
        )
        assertEquals(
            listOf(SleepStageType.DEEP to 1_800_000L, SleepStageType.REM to 2_400_000L, SleepStageType.LIGHT to 7_200_000L, SleepStageType.AWAKE to 600_000L),
            stageTotals(session),
        )
    }
}
