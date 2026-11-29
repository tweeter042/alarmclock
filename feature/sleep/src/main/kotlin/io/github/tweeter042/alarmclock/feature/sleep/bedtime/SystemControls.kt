package io.github.tweeter042.alarmclock.feature.sleep.bedtime

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.BatteryManager
import android.provider.Settings
import androidx.core.content.edit
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace

/** Do Not Disturb as the bedtime logic sees it (faked in tests). */
interface DndControl {
    /** The user granted notification-policy access ("Do Not Disturb access") to the app. */
    fun hasAccess(): Boolean
    fun current(): InterruptionMode
    /** True if the user's "priority only" policy lets alarms through. */
    fun alarmsAllowedInPriority(): Boolean
    /** Returns false if the system refused. */
    fun set(mode: InterruptionMode): Boolean
}

/** [DndControl] on top of [NotificationManager]. Never throws. */
class SystemDndControl(context: Context) : DndControl {
    private val manager: NotificationManager? = context.getSystemService(NotificationManager::class.java)

    override fun hasAccess(): Boolean = runCatching { manager?.isNotificationPolicyAccessGranted == true }.getOrDefault(false)

    override fun current(): InterruptionMode = runCatching { fromFilter(manager?.currentInterruptionFilter) }.getOrDefault(InterruptionMode.UNKNOWN)

    override fun alarmsAllowedInPriority(): Boolean = runCatching {
        val policy = manager?.notificationPolicy ?: return@runCatching true
        policy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS != 0
    }.getOrDefault(true)

    override fun set(mode: InterruptionMode): Boolean {
        val filter = toFilter(mode) ?: return false
        return try {
            if (manager?.isNotificationPolicyAccessGranted != true) return false
            manager.setInterruptionFilter(filter)
            true
        } catch (e: SecurityException) {
            SleepTrace.w("Do Not Disturb change refused", e)
            false
        } catch (e: RuntimeException) {
            SleepTrace.w("Do Not Disturb change failed", e)
            false
        }
    }

    companion object {
        fun fromFilter(filter: Int?): InterruptionMode = when (filter) {
            NotificationManager.INTERRUPTION_FILTER_ALL -> InterruptionMode.ALL
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> InterruptionMode.PRIORITY
            NotificationManager.INTERRUPTION_FILTER_ALARMS -> InterruptionMode.ALARMS
            NotificationManager.INTERRUPTION_FILTER_NONE -> InterruptionMode.NONE
            else -> InterruptionMode.UNKNOWN
        }

        fun toFilter(mode: InterruptionMode): Int? = when (mode) {
            InterruptionMode.ALL -> NotificationManager.INTERRUPTION_FILTER_ALL
            InterruptionMode.PRIORITY -> NotificationManager.INTERRUPTION_FILTER_PRIORITY
            InterruptionMode.ALARMS -> NotificationManager.INTERRUPTION_FILTER_ALARMS
            InterruptionMode.NONE -> NotificationManager.INTERRUPTION_FILTER_NONE
            InterruptionMode.UNKNOWN -> null
        }

        /** The system screen where the user grants Do Not Disturb access to apps. */
        fun accessSettingsIntent(): Intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
    }
}

/** Battery level and charging state. */
data class BatteryStatus(val levelPercent: Int?, val charging: Boolean)

fun interface BatteryReader {
    fun read(): BatteryStatus
}

/** Reads the sticky ACTION_BATTERY_CHANGED broadcast (falls back to BatteryManager properties). */
class SystemBatteryReader(private val context: Context) : BatteryReader {
    override fun read(): BatteryStatus = runCatching {
        val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val manager = context.getSystemService(BatteryManager::class.java)
        val level = sticky?.let { intent ->
            val raw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (raw >= 0 && scale > 0) raw * 100 / scale else null
        } ?: manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val charging = plugged || status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL ||
            manager?.isCharging == true
        BatteryStatus(level, charging)
    }.getOrElse { e ->
        SleepTrace.w("Battery state unreadable", e)
        BatteryStatus(null, charging = false)
    }
}

/**
 * The little state bedtime keeps between triggers: whether we switched Do Not Disturb on (and
 * to which mode). Lives in device-protected storage so the morning alarm can undo it even right
 * after a reboot, before the first unlock.
 */
interface BedtimeStateStore {
    /** The mode we switched Do Not Disturb to, or null if we did not. */
    var ownedDndMode: InterruptionMode?
    /** The bedtime whose actions already ran (so a repeated trigger does nothing twice). */
    var lastBedtimeHandled: Long
}

class PrefsBedtimeStateStore(context: Context) : BedtimeStateStore {
    private val prefs: SharedPreferences by lazy {
        val storage = context.createDeviceProtectedStorageContext()
        storage.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    override var ownedDndMode: InterruptionMode?
        get() = runCatching { prefs.getString(KEY_DND, null)?.let { InterruptionMode.valueOf(it) } }.getOrNull()
        set(value) {
            runCatching { prefs.edit(commit = true) { if (value == null) remove(KEY_DND) else putString(KEY_DND, value.name) } }
        }

    override var lastBedtimeHandled: Long
        get() = runCatching { prefs.getLong(KEY_LAST_BEDTIME, 0L) }.getOrDefault(0L)
        set(value) {
            runCatching { prefs.edit(commit = true) { putLong(KEY_LAST_BEDTIME, value) } }
        }

    private companion object {
        const val FILE = "sleep_bedtime_state"
        const val KEY_DND = "owned_dnd_mode"
        const val KEY_LAST_BEDTIME = "last_bedtime_handled"
    }
}
