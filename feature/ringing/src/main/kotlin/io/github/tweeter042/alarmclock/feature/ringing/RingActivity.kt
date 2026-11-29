package io.github.tweeter042.alarmclock.feature.ringing

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.RingAppearance
import io.github.tweeter042.alarmclock.core.ui.AlarmClockRingRoot
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingUiState
import io.github.tweeter042.alarmclock.feature.ringing.platform.RingReturnNotifier
import io.github.tweeter042.alarmclock.feature.ringing.ui.RingActions
import io.github.tweeter042.alarmclock.feature.ringing.ui.RingScreen
import io.github.tweeter042.alarmclock.feature.ringing.ui.RingViewModel
import kotlinx.coroutines.launch

/**
 * The full-screen ring screen (alarms, naps, tests, calendar and location alarms, timers, the
 * awake check, and the morning screen after dismissing).
 *
 * - Shown over the lock screen and turns the screen on; Direct Boot aware; its own task.
 * - Shows the ring of EXTRA_RING_ID through [RingViewModel], current or not (a snoozed alarm opened
 *   from its notification); a ring that sounds always takes over, and a queued ring that becomes
 *   current is shown next. A full-screen intent may arrive a moment before its ring is published.
 * - Keeps the screen on while the alarm sounds; back does nothing then (in a mission it returns
 *   to the ring view); volume keys act as configured and never change the volume while ringing.
 * - Anti-cheat: leaving the screen while an anti-cheat alarm rings brings it back through a
 *   full-screen notification ([RingReturnNotifier]), again every time the screen turns on.
 */
class RingActivity : ComponentActivity() {

    private val graph: AppGraph by lazy { appGraph() }
    private val viewModel: RingViewModel by viewModels { RingViewModel.factory(graph, intent?.ringId()) }
    private val returnNotifier by lazy { RingReturnNotifier(applicationContext) }

    /** The phone is locked (this screen is shown over the lock screen): calendar details stay hidden. */
    private var deviceLocked by mutableStateOf(false)

    private var closing = false
    private val consumedKeys = HashSet<Int>()
    private var screenOnReceiver: BroadcastReceiver? = null
    private var unlockReceiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        viewModel.request(intent?.ringId())
        viewModel.screenReaderOn = screenReaderOn()
        deviceLocked = keyguardLocked()

        val actions = RingActions(
            snooze = viewModel::snooze,
            dismiss = viewModel::dismiss,
            confirmAwake = viewModel::confirmAwake,
            missionInteraction = viewModel::missionInteraction,
            missionSolved = viewModel::missionSolved,
            abandonMission = viewModel::abandonMission,
            toggleRoutineItem = viewModel::toggleRoutineItem,
            close = viewModel::close,
            openApp = { target -> openApp(target, closeIfCancelled = false) },
            unlock = ::requestUnlock,
        )
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            BackHandler { onBack(state) }
            // Keep the ring's theme while the screen closes (no flash of the app theme).
            var lastAppearance by remember { mutableStateOf<RingAppearance?>(null) }
            LaunchedEffect(state.appearance) { state.appearance?.let { lastAppearance = it } }
            AlarmClockRingRoot(graph, state.appearance ?: lastAppearance) {
                RingScreen(state, actions, deviceLocked)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) { viewModel.state.collect(::render) }
        }
        watchUnlock()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.request(intent.ringId())
    }

    override fun onStart() {
        super.onStart()
        // Back on screen: the anti-cheat reminder has done its job.
        returnNotifier.cancel()
        stopWatchingScreen()
    }

    override fun onResume() {
        super.onResume()
        deviceLocked = keyguardLocked()
        viewModel.screenReaderOn = screenReaderOn()
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations || isFinishing || closing) return
        // The display went off (power key, timeout): the screen comes back with it by itself.
        if (getSystemService(PowerManager::class.java)?.isInteractive != true) return
        val ringId = viewModel.onScreenLeft() ?: return
        Log.i(TAG, "Ring screen left while an anti-cheat alarm rings; bringing it back")
        returnNotifier.show(ringId)
        watchScreen(ringId)
    }

    override fun onDestroy() {
        stopWatchingScreen()
        unlockReceiver?.let { receiver -> runCatching { unregisterReceiver(receiver) } }
        unlockReceiver = null
        if (isFinishing) returnNotifier.cancel()
        super.onDestroy()
    }

    // --- volume keys ------------------------------------------------------------------------------

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode in VOLUME_KEYS) {
            val action = viewModel.volumeKeyAction()
            if (action.consumes) {
                consumedKeys += keyCode
                if (event.repeatCount == 0) viewModel.onVolumeKey(action)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode in VOLUME_KEYS && consumedKeys.remove(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }

    // --- state ------------------------------------------------------------------------------------

    private fun render(state: RingUiState) {
        if (state.sounding) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            returnNotifier.cancel()
            stopWatchingScreen()
        }
        if (state is RingUiState.Finished) close(state.openApp)
    }

    private fun onBack(state: RingUiState) {
        when (state) {
            // No escape while the alarm sounds.
            RingUiState.Waiting, is RingUiState.Ringing, is RingUiState.AwakeCheck, is RingUiState.Timer -> Unit
            is RingUiState.Mission -> viewModel.abandonMission(state.header.ringId)
            is RingUiState.Snoozed, is RingUiState.AfterDismiss -> viewModel.close()
            is RingUiState.Finished -> close(state.openApp)
        }
    }

    private fun close(openApp: OpenAppTarget?) {
        if (closing) return
        closing = true
        if (openApp == null) {
            finish()
        } else {
            openApp(openApp, closeIfCancelled = true)
        }
    }

    // --- opening the alarm's app ------------------------------------------------------------------

    /**
     * Opens [target] (deep link if set) once the phone is unlocked: over the lock screen the
     * system asks for the PIN / fingerprint first. Afterwards this screen closes.
     */
    private fun openApp(target: OpenAppTarget, closeIfCancelled: Boolean) {
        val launch = {
            val opened = try {
                graph.music.launch(this, target)
            } catch (t: Throwable) {
                Log.w(TAG, "Could not open the alarm's app", t)
                false
            }
            if (!opened) Toast.makeText(this, getString(R.string.ring_open_app_failed, target.label), Toast.LENGTH_LONG).show()
            finishClosing()
        }
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard?.isKeyguardLocked == true) {
            keyguard.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() = launch()
                    override fun onDismissError() = launch()
                    override fun onDismissCancelled() {
                        if (closeIfCancelled) finishClosing()
                    }
                },
            )
        } else {
            launch()
        }
    }

    private fun finishClosing() {
        closing = true
        viewModel.close()
        finish()
    }

    private fun requestUnlock() {
        val keyguard = getSystemService(KeyguardManager::class.java) ?: return
        if (!keyguard.isKeyguardLocked) {
            deviceLocked = false
            return
        }
        keyguard.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    deviceLocked = false
                }
            },
        )
    }

    // --- receivers --------------------------------------------------------------------------------

    /** Anti-cheat: every time the screen turns on, the full-screen notification fires again. */
    private fun watchScreen(ringId: String) {
        stopWatchingScreen()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (viewModel.stillRinging(ringId)) {
                    returnNotifier.show(ringId)
                } else {
                    returnNotifier.cancel()
                    stopWatchingScreen()
                }
            }
        }
        try {
            ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_SCREEN_ON), ContextCompat.RECEIVER_NOT_EXPORTED)
            screenOnReceiver = receiver
        } catch (t: Throwable) {
            Log.w(TAG, "Screen-on receiver unavailable", t)
        }
    }

    private fun stopWatchingScreen() {
        screenOnReceiver?.let { receiver -> runCatching { unregisterReceiver(receiver) } }
        screenOnReceiver = null
    }

    /** The user unlocked the phone while this screen showed over the lock screen. */
    private fun watchUnlock() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                deviceLocked = keyguardLocked()
            }
        }
        try {
            ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED)
            unlockReceiver = receiver
        } catch (t: Throwable) {
            Log.w(TAG, "Unlock receiver unavailable", t)
        }
    }

    private fun keyguardLocked(): Boolean = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun screenReaderOn(): Boolean = getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

    private companion object {
        const val TAG = "AlarmClock/Ring"
        val VOLUME_KEYS = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)

        fun Intent.ringId(): String? = getStringExtra(RingScreens.EXTRA_RING_ID)
    }
}
