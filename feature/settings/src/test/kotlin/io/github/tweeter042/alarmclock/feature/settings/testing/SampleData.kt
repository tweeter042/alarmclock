package io.github.tweeter042.alarmclock.feature.settings.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.model.engine.HealthItem
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.core.model.service.BackupSummary
import io.github.tweeter042.alarmclock.core.model.service.BuildInfo
import io.github.tweeter042.alarmclock.core.model.service.ChangelogEntry
import io.github.tweeter042.alarmclock.core.model.service.LocalizedText
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.ProvideAppEnvironment
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.time.ZoneId
import java.time.ZonedDateTime

/** Runs `Dispatchers.Main` (viewModelScope) on a test dispatcher. */
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

/** The tests' clock: Sunday 29 November 2026, 07:10 in Bangkok. */
object TestTime {
    val ZONE: ZoneId = ZoneId.of("Asia/Bangkok")
    val NOW: ZonedDateTime = ZonedDateTime.of(2026, 11, 29, 7, 10, 0, 0, ZONE)
    val NOW_MILLIS: Long = NOW.toInstant().toEpochMilli()
}

object SampleHealth {
    fun item(id: HealthItemId, status: HealthStatus, required: Boolean = id in REQUIRED, fixable: Boolean = true, detail: String? = null) =
        HealthItem(id = id, status = status, detail = detail, fixable = fixable, required = required)

    private val REQUIRED = setOf(
        HealthItemId.NOTIFICATIONS, HealthItemId.ALARM_CHANNEL, HealthItemId.FULL_SCREEN_INTENT, HealthItemId.EXACT_ALARMS,
        HealthItemId.BATTERY_UNRESTRICTED, HealthItemId.BACKGROUND_RESTRICTION, HealthItemId.ALARMS_REGISTERED,
        HealthItemId.SAMSUNG_NEVER_SLEEPING, HealthItemId.SAMSUNG_UNUSED_APPS_SLEEP,
    )

    /** Every item fine (Samsung items confirmed). */
    val allGood: List<HealthItem> = HealthItemId.entries.map { id ->
        when (id) {
            HealthItemId.SAMSUNG_NEVER_SLEEPING, HealthItemId.SAMSUNG_UNUSED_APPS_SLEEP,
            HealthItemId.SAMSUNG_AUTO_OPTIMIZATION, HealthItemId.SAMSUNG_RECENTS_LOCK,
            -> item(id, HealthStatus.MANUAL_CONFIRMED, fixable = id != HealthItemId.SAMSUNG_RECENTS_LOCK)
            HealthItemId.GUARD_SERVICE -> item(id, HealthStatus.NOT_APPLICABLE, fixable = false)
            else -> item(id, HealthStatus.OK)
        }
    }

    /** A typical first run on a Galaxy: battery optimisation on, Samsung settings unconfirmed, never tested. */
    val mixed: List<HealthItem> = HealthItemId.entries.map { id ->
        when (id) {
            HealthItemId.BATTERY_UNRESTRICTED -> item(id, HealthStatus.ERROR)
            HealthItemId.APP_HIBERNATION -> item(id, HealthStatus.WARNING, detail = "enabled")
            HealthItemId.DND_ACCESS -> item(id, HealthStatus.WARNING)
            HealthItemId.SAMSUNG_NEVER_SLEEPING, HealthItemId.SAMSUNG_UNUSED_APPS_SLEEP, HealthItemId.SAMSUNG_AUTO_OPTIMIZATION ->
                item(id, HealthStatus.MANUAL_UNCONFIRMED)
            HealthItemId.SAMSUNG_RECENTS_LOCK -> item(id, HealthStatus.MANUAL_CONFIRMED, fixable = false)
            HealthItemId.GUARD_SERVICE -> item(id, HealthStatus.NOT_APPLICABLE, fixable = false)
            HealthItemId.WATCH_APP -> item(id, HealthStatus.WARNING, fixable = false, detail = "nodes=0")
            HealthItemId.TEST_ALARM -> item(id, HealthStatus.WARNING, fixable = false, detail = "never tested")
            HealthItemId.ALARMS_REGISTERED -> item(id, HealthStatus.OK, fixable = false)
            else -> item(id, HealthStatus.OK)
        }
    }

    /** Notifications off and exact alarms denied: alarms may not ring. */
    val critical: List<HealthItem> = mixed.map {
        when (it.id) {
            HealthItemId.NOTIFICATIONS, HealthItemId.EXACT_ALARMS -> it.copy(status = HealthStatus.ERROR)
            else -> it
        }
    }
}

object SampleBackup {
    val summary = BackupSummary(alarms = 6, groups = 2, timers = 3, worldClocks = 4, holidays = 19, other = 7, createdAt = TestTime.NOW_MILLIS, appVersion = "1.0.0")
}

object SampleBuild {
    val info = BuildInfo(
        applicationId = "io.github.tweeter042.alarmclock",
        versionName = "1.0.0",
        versionCode = 1,
        buildDate = "2026-11-28T21:40:00+07:00",
        aiModelName = "",
        isDebug = true,
    )
}

object SampleChangelog {
    private fun t(en: String, th: String) = LocalizedText(en, th)

    val entries = listOf(
        ChangelogEntry(
            versionName = "1.0.0",
            versionCode = 1,
            date = "2026-11-27",
            highlights = listOf(
                t("Alarms your way: weekly repeats, one-off dates and shift rotations.", "ตั้งปลุกได้ตามใจ ทั้งปลุกซ้ำรายสัปดาห์ ปลุกครั้งเดียว และปลุกตามรอบเข้ากะ"),
                t("Built to ring every time, with a Samsung setup check.", "ออกแบบมาให้ดังทุกครั้ง พร้อมหน้าตรวจความพร้อมสำหรับ Samsung"),
                t("12 design themes with light and dark palettes.", "ธีมดีไซน์ 12 แบบ พร้อมคู่สีโหมดสว่างและมืด"),
            ),
            new = listOf(
                t("Set alarms in 12- or 24-hour format.", "ตั้งปลุกได้ทั้งแบบ 12 และ 24 ชั่วโมง"),
                t("Wake-up missions: math, shake, QR code and more.", "ภารกิจปลุก: โจทย์เลข เขย่าเครื่อง สแกน QR และอื่น ๆ"),
            ),
            improved = listOf(t("Bigger buttons on the ring screen.", "ปุ่มบนหน้าจอปลุกใหญ่ขึ้น")),
            fixed = listOf(t("Alarms are restored after a restart.", "ตั้งปลุกใหม่ให้หลังรีสตาร์ตเครื่อง")),
        ),
        ChangelogEntry(
            versionName = "0.9.0",
            versionCode = 0,
            date = "2026-11-20",
            new = listOf(t("First test build.", "เวอร์ชันทดสอบแรก")),
        ),
    )
}

/** Settings for screenshots: static frames (reduce motion), the given theme and 24-hour time. */
fun sampleSettings(themeId: ThemeId = ThemeId.MINIMAL, use24h: Boolean = true): AppSettings = AppSettings(
    appearance = AppearanceSettings(themeId = themeId),
    region = RegionSettings(timeFormat = if (use24h) TimeFormatPref.H24 else TimeFormatPref.H12),
    accessibility = AccessibilitySettings(reduceMotion = true),
    onboardingCompleted = true,
)

/** The app environment of a screenshot: fake graph, settings, a fixed clock and the theme. */
@Composable
fun ScreenshotHost(settings: AppSettings, dark: Boolean, graph: FakeAppGraph? = null, content: @Composable () -> Unit) {
    val appGraph = graph ?: remember { FakeAppGraph(settings = FakeSettingsRepository(settings)) }
    ProvideAppEnvironment(appGraph, settings) {
        CompositionLocalProvider(LocalUiClock provides FixedUiClock(TestTime.NOW_MILLIS, TestTime.ZONE)) {
            AlarmClockTheme(settings.appearance, settings.accessibility, forceDark = dark, content = content)
        }
    }
}
