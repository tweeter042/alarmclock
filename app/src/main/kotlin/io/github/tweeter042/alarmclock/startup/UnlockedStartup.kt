package io.github.tweeter042.alarmclock.startup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserManager
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Runs [block] exactly once per process, as soon as the user has unlocked the phone since it
 * booted: at once when [start] finds it unlocked, otherwise on the first
 * [Intent.ACTION_USER_UNLOCKED].
 *
 * The app process can start in Direct Boot (the alarm engine's boot receiver at
 * LOCKED_BOOT_COMPLETED, or an alarm that rings before the first unlock) and live on after the
 * unlock. Without this, the work that needs credential-encrypted storage (WorkManager, watch sync,
 * the clock notifications) would stay off until the next process start.
 *
 * ACTION_USER_UNLOCKED is only delivered to registered receivers (not to the manifest) and is not
 * sticky: the receiver is registered (not exported: the system still delivers its own broadcasts
 * to it) and the state is checked again right after, so an unlock in between is not missed. The
 * receiver unregisters itself; whichever path comes first runs [block], the other does nothing.
 *
 * [start] and the receiver run on the main thread, like the rest of `Application.onCreate`. An
 * exception from [block] is logged, never rethrown: at the first unlock an alarm may be ringing
 * in this process.
 */
internal class UnlockedStartup(
    context: Context,
    private val isUnlocked: () -> Boolean = context.userUnlockedCheck(),
    private val block: () -> Unit,
) {
    private val app: Context = context.applicationContext ?: context
    private val started = AtomicBoolean(false)
    private val ran = AtomicBoolean(false)
    private val receiver = AtomicReference<BroadcastReceiver?>(null)

    /** True once [block] has run (or is running). */
    val hasRun: Boolean get() = ran.get()

    /** True while waiting for the first unlock (the receiver is registered). */
    val isWaiting: Boolean get() = receiver.get() != null

    /** Runs [block] now, or once the user unlocks the phone. Idempotent. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        if (isUnlocked()) {
            runOnce("unlocked at start")
            return
        }
        Log.i(TAG, "Locked (Direct Boot): the unlocked start-up waits for the first unlock")
        val unlockReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_USER_UNLOCKED) runOnce("first unlock")
            }
        }
        receiver.set(unlockReceiver)
        try {
            app.registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_UNLOCKED), Context.RECEIVER_NOT_EXPORTED)
        } catch (e: RuntimeException) {
            receiver.set(null)
            Log.w(TAG, "Could not wait for the first unlock (${e.javaClass.simpleName}); the next app start runs it")
        }
        // The phone may have been unlocked between the check above and the registration.
        if (isUnlocked()) runOnce("unlocked while registering")
    }

    private fun runOnce(reason: String) {
        receiver.getAndSet(null)?.let { registered ->
            try {
                app.unregisterReceiver(registered)
            } catch (e: IllegalArgumentException) {
                // Never registered (registration failed) or already gone: nothing to undo.
            }
        }
        if (!ran.compareAndSet(false, true)) return
        Log.i(TAG, "Unlocked start-up ($reason)")
        try {
            block()
        } catch (e: Exception) {
            Log.e(TAG, "Unlocked start-up failed", e)
        }
    }

    private companion object {
        const val TAG = "AlarmClock/App"
    }
}

/** UserManager's answer; a missing UserManager counts as unlocked (nothing would ever unlock it). */
private fun Context.userUnlockedCheck(): () -> Boolean {
    val app = applicationContext ?: this
    return { app.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true }
}
