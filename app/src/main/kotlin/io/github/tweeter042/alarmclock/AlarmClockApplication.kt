package io.github.tweeter042.alarmclock

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import io.github.tweeter042.alarmclock.backup.RestoredData
import io.github.tweeter042.alarmclock.core.alarm.AlarmEngineHost
import io.github.tweeter042.alarmclock.core.alarm.DefaultAlarmEngine
import io.github.tweeter042.alarmclock.core.data.DeviceStorage
import io.github.tweeter042.alarmclock.core.data.backup.BackupDeviceId
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.AppGraphProvider
import io.github.tweeter042.alarmclock.core.ui.locale.AppLocales
import io.github.tweeter042.alarmclock.feature.alarms.sound.AlarmSoundAccess
import io.github.tweeter042.alarmclock.feature.clock.notification.ClockNotificationSync
import io.github.tweeter042.alarmclock.feature.connected.ConnectedServices
import io.github.tweeter042.alarmclock.feature.connected.ConnectedServicesHost
import io.github.tweeter042.alarmclock.feature.settings.backup.AutoBackupScheduler
import io.github.tweeter042.alarmclock.feature.widgets.WidgetsApi
import io.github.tweeter042.alarmclock.startup.UnlockedStartup
import io.github.tweeter042.alarmclock.widgets.WidgetSettingsSync
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Application entry point. Builds the manual dependency graph lazily.
 *
 * Direct Boot: this class also runs before the first unlock after a reboot (for the alarm
 * receivers); [alarmEngine] starts in both states. Nothing here may touch credential-encrypted
 * storage then: the graph is lazy, WorkManager (whose database is credential-encrypted)
 * initializes on demand through [workManagerConfiguration] instead of at process start (its
 * startup initializer is removed in the manifest), and the start-up that needs the unlocked
 * phone ([unlockedStartup]) runs at once or, in a process started locked, at the first unlock.
 */
class AlarmClockApplication :
    Application(),
    AppGraphProvider,
    AlarmEngineHost,
    ConnectedServicesHost,
    Configuration.Provider {

    private val graph: DefaultAppGraph by lazy { AppGraphFactory.create(this) }

    override val appGraph: AppGraph get() = graph

    /** The single per-process alarm engine (also used by the engine's receivers and services). */
    override val alarmEngine: DefaultAlarmEngine get() = graph.alarmEngine

    /** feature:connected (its services, workers and activities find it here). */
    override val connectedServices: ConnectedServices get() = graph.connected

    /** Language sync, automatic backups, clock notifications, connected devices and file access: once unlocked. */
    internal val unlockedStartup: UnlockedStartup by lazy { UnlockedStartup(this) { startUnlocked() } }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(if (BuildConfig.DEBUG) Log.DEBUG else Log.WARN)
            .setInitializationExceptionHandler { error ->
                Log.e(TAG, "WorkManager could not initialize (${error.javaClass.simpleName})")
            }
            .build()

    override fun onCreate() {
        super.onCreate()
        // Direct Boot safe (device-protected settings and database): after Android restored the
        // app's data (a new phone, a reinstall), forget the other install's device state and mark
        // its calendar choices to be found again here, before anything reads them.
        try {
            RestoredData.resetIfRestored(this, appGraph.settings, appGraph.calendarRules) { BackupDeviceId.of(this) }
        } catch (e: Exception) {
            Log.e(TAG, "Restored data check failed", e)
        }
        // Afterwards (never over the restored settings' phone): later backups say where they were made.
        appGraph.appScope.launch {
            try {
                RestoredData.rememberThisPhone(this@AlarmClockApplication, appGraph.settings, BackupDeviceId.of(this@AlarmClockApplication))
            } catch (e: Exception) {
                Log.w(TAG, "Could not record this phone (${e.javaClass.simpleName})")
            }
        }
        // Direct Boot safe and returns immediately: restores rings, reschedules, repairs.
        alarmEngine.start()
        // Direct Boot safe and returns immediately (waits for the first unlock itself): geofences,
        // the periodic weather refresh and the weekly holiday calendar import.
        graph.integrations.start()
        // Direct Boot safe and idempotent (device-protected settings and state): notification
        // channels, and the bedtime reminder and bedtime kept registered as the settings change.
        graph.sleep.start()
        // Direct Boot safe (device-protected settings; refreshAll waits for the first unlock): idle
        // widgets, tiles, shortcut labels and picker previews follow theme, region and contrast.
        WidgetSettingsSync.start(appGraph.appScope, appGraph.settings) { WidgetsApi.refreshAll(this@AlarmClockApplication) }
        // Now if unlocked; in a process started in Direct Boot, at the first unlock.
        unlockedStartup.start()
    }

    /**
     * Everything that needs credential-encrypted storage; runs once per process ([unlockedStartup]).
     * At the first unlock an alarm may be ringing in this process: no part may take it down, and
     * one failing part does not keep the others from starting.
     */
    private fun startUnlocked() {
        step("language") { syncLanguage() }
        // Keeps the automatic-backup job in line with the settings (also after a restore).
        step("automatic backups") { AutoBackupScheduler.start(this, appGraph.settings, appGraph.appScope) }
        // Keeps timer and stopwatch notifications in step with changes made outside the clock
        // screens (engine, watch, widgets) and restores them after a process restart.
        step("clock notifications") { ClockNotificationSync(this, appGraph).start() }
        // Notification channels, the Galaxy Watch sync and the SmartThings token keep-alive.
        step("connected devices") { graph.connected.start() }
        // Restored calendar choices are found again as soon as calendar access is allowed — maybe
        // in the system settings, so also whenever the app comes to the foreground.
        step("calendar choices") {
            Handler(Looper.getMainLooper()).post {
                runCatching {
                    ProcessLifecycleOwner.get().lifecycle.addObserver(
                        object : DefaultLifecycleObserver {
                            override fun onStart(owner: LifecycleOwner) = graph.integrations.findRestoredCalendars()
                        },
                    )
                }.onFailure { Log.w(TAG, "Foreground observer unavailable (${it.javaClass.simpleName})") }
            }
        }
        // Android keeps 512 persisted file grants per app and silently drops the oldest: gives back
        // the alarm sounds' grants nothing uses and takes those in use (and the backup folder's)
        // again — a minute later, once the engine has restored its rings (a snoozed ring plays
        // the sound it started with).
        step("alarm sound access") {
            appGraph.appScope.launch {
                delay(SOUND_ACCESS_DELAY_MILLIS)
                AlarmSoundAccess(this@AlarmClockApplication, appGraph).maintain()
            }
        }
    }

    private inline fun step(name: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Log.e(TAG, "Unlocked start-up: $name failed", e)
        }
    }

    /**
     * English is the default language: a first start on a Thai phone still opens in English
     * (decided synchronously, before any activity is created), and the effective language is
     * mirrored into the settings for code that runs without a UI.
     */
    private fun syncLanguage() {
        try {
            val hasSettings = DeviceStorage.dataStoreFile(this, DeviceStorage.SETTINGS_FILE).exists()
            AppLocales.applyFirstRunDefault(this, hasStoredSettings = hasSettings)
        } catch (e: RuntimeException) {
            Log.w(TAG, "First-run language check failed (${e.javaClass.simpleName})")
        }
        appGraph.appScope.launch { AppLocales.syncWithSettings(this@AlarmClockApplication, appGraph.settings) }
    }

    private companion object {
        const val TAG = "AlarmClock/App"
        const val SOUND_ACCESS_DELAY_MILLIS = 60_000L
    }
}
