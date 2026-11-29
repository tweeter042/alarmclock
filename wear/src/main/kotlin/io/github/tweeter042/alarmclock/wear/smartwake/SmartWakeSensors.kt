package io.github.tweeter042.alarmclock.wear.smartwake

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import androidx.core.content.ContextCompat
import io.github.tweeter042.alarmclock.wear.WatchLog

/** The runtime permissions smart wake asks for, by Wear OS version. */
object SmartWakePermissions {
    /** Wear OS 6 (API 36) replaced BODY_SENSORS with the Health permissions. */
    private val healthPermissions: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA

    const val READ_HEART_RATE = "android.permission.health.READ_HEART_RATE"
    const val READ_IN_BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"

    val heartRate: String get() = if (healthPermissions) READ_HEART_RATE else Manifest.permission.BODY_SENSORS

    /** Heart rate while the screen is off (the window opens from an alarm, in the background). */
    val heartRateInBackground: String get() = if (healthPermissions) READ_IN_BACKGROUND else Manifest.permission.BODY_SENSORS_BACKGROUND

    /** Asked together first (motion for the foreground service, heart rate for the detector). */
    val foreground: Array<String> get() = arrayOf(Manifest.permission.ACTIVITY_RECOGNITION, heartRate)

    fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun heartRateGranted(context: Context): Boolean = granted(context, heartRate)

    fun backgroundGranted(context: Context): Boolean = granted(context, heartRateInBackground)
}

/**
 * Reads the accelerometer (10 Hz, batched by the sensor hub so the watch can sleep between
 * deliveries) and, when allowed, the heart-rate sensor, and turns them into 30-s [Epoch]s.
 * A wake-up accelerometer wakes the watch for each batch; without one a partial wake lock keeps
 * the samples flowing for the (bounded) window.
 */
class SmartWakeSensors(context: Context, private val heartRate: Boolean, private val onEpoch: (Epoch) -> Unit) : SensorEventListener {
    private val manager: SensorManager? = context.getSystemService(SensorManager::class.java)
    private val power: PowerManager? = context.getSystemService(PowerManager::class.java)
    private var thread: HandlerThread? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val accumulator = EpochAccumulator()

    /** True when heart rate is being read (permission granted and a sensor exists). */
    var heartRateActive: Boolean = false
        private set

    /** Starts reading; false when the watch has no accelerometer. */
    fun start(maxMillis: Long): Boolean {
        val sensors = manager ?: return false
        val accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, true)
            ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: return false
        val worker = HandlerThread("AlarmClock-SmartWake").also { it.start() }
        thread = worker
        val handler = Handler(worker.looper)
        sensors.registerListener(this, accelerometer, ACCEL_PERIOD_US, BATCH_LATENCY_US, handler)
        if (!accelerometer.isWakeUpSensor) {
            wakeLock = power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)?.apply {
                setReferenceCounted(false)
                acquire(maxMillis.coerceIn(60_000L, MAX_WAKE_LOCK_MILLIS))
            }
        }
        if (heartRate) {
            sensors.getDefaultSensor(Sensor.TYPE_HEART_RATE)?.let { hr ->
                heartRateActive = runCatching { sensors.registerListener(this, hr, SensorManager.SENSOR_DELAY_NORMAL, BATCH_LATENCY_US, handler) }.getOrDefault(false)
            }
        }
        WatchLog.smartWake.i("Sensors on (wake-up accelerometer: ${accelerometer.isWakeUpSensor}, heart rate: $heartRateActive)")
        return true
    }

    fun stop() {
        runCatching { manager?.unregisterListener(this) }
        runCatching { thread?.quitSafely() }
        thread = null
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        // Sensor time is nanoseconds on the elapsed-realtime clock.
        val at = event.timestamp / 1_000_000L
        val closed = when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> accumulator.addAcceleration(at, event.values[0], event.values[1], event.values[2])
            Sensor.TYPE_HEART_RATE ->
                if (event.accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_LOW) accumulator.addHeartRate(at, event.values[0]) else null
            else -> null
        }
        closed?.let(onEpoch)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    private companion object {
        const val ACCEL_PERIOD_US = 100_000
        const val BATCH_LATENCY_US = 10_000_000
        const val WAKE_LOCK_TAG = "AlarmClock:SmartWake"
        const val MAX_WAKE_LOCK_MILLIS = 90 * 60_000L
    }
}
