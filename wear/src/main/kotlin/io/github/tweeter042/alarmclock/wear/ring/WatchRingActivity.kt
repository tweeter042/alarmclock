package io.github.tweeter042.alarmclock.wear.ring

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeText
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.wear.WatchGraph
import io.github.tweeter042.alarmclock.wear.mission.MathMission
import io.github.tweeter042.alarmclock.wear.mission.ShakeMission
import io.github.tweeter042.alarmclock.wear.ui.WearAppRoot
import io.github.tweeter042.alarmclock.wear.watchGraph
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The ring screen on the watch (shown over the lock screen, turns the screen on, Direct-Boot
 * aware): what rings, the time, a big Snooze and Dismiss. Watch missions (math, shake) run here
 * before Dismiss, with the difficulty and count set on the phone; for missions only the phone can
 * run it says so and keeps going until the phone reports the alarm stopped. Back does not leave a
 * ringing alarm.
 */
class WatchRingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val graph = watchGraph()
        setContent {
            WearAppRoot(graph) {
                RingRoute(graph, onFinished = ::finish)
            }
        }
    }

    companion object {
        /** For PendingIntents (full-screen intent, notification taps). */
        fun intent(context: Context): Intent = Intent(context, WatchRingActivity::class.java)

        /** For starting it directly from the ring service (outside an activity, so a new task). */
        @SuppressLint("WearRecents")
        fun directIntent(context: Context): Intent = intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}

@Composable
private fun RingRoute(graph: WatchGraph, onFinished: () -> Unit) {
    val initial = remember(graph) { graph.latest() }
    val state by graph.store.state.collectAsStateWithLifecycle(initialValue = initial)
    val ring = state?.rings?.sounding
    var missionStep by rememberSaveable(ring?.seq) { mutableStateOf<Int?>(null) }

    // The ring ended (dismissed, stopped on the phone): leave after a moment.
    LaunchedEffect(ring == null, state == null) {
        if (state != null && ring == null) {
            delay(FINISH_DELAY_MILLIS)
            onFinished()
        }
    }
    // Is the phone there to finish phone-only missions? Re-checked while the screen is up.
    LaunchedEffect(ring?.seq) {
        if (ring == null) return@LaunchedEffect
        while (true) {
            graph.commands.checkPhone()
            delay(PHONE_CHECK_MILLIS)
        }
    }
    BackHandler(enabled = ring != null) { missionStep = null }

    AppScaffold(timeText = { TimeText() }) {
        if (ring == null) return@AppScaffold
        val reachable = state?.phone?.reachable ?: true
        val mode = RingRules.dismissMode(ring, reachable)
        val missions = (mode as? DismissMode.WatchMissions)?.missions.orEmpty()
        val step = missionStep
        // The process scope: the message to the phone must go out even as this screen closes. Only
        // this screen ends a ring with missions: it called this after them (or there are none).
        val dismiss = { graph.scope.launch { graph.engine.dismissAfterMissions(ring.seq) } }
        when {
            // Keyed by the step: two missions of one kind in a row each start from scratch.
            step != null && step < missions.size -> key(step) {
                val mission = missions[step]
                val next = { if (step + 1 >= missions.size) dismiss() else missionStep = step + 1 }
                when (mission.type) {
                    MissionType.SHAKE -> ShakeMission(target = mission.count, difficulty = mission.difficulty, onDone = { next() })
                    else -> MathMission(count = mission.count, difficulty = mission.difficulty, onDone = { next() })
                }
            }
            else -> RingScreen(
                ring = ring,
                mode = mode,
                use24h = state?.use24h ?: true,
                now = remember(ring.seq) { graph.clock::now },
                onSnooze = { graph.scope.launch { graph.engine.snooze(ring.seq) } },
                onDismiss = {
                    if (missions.isEmpty()) dismiss() else missionStep = 0
                },
            )
        }
    }
}

private const val FINISH_DELAY_MILLIS = 600L
private const val PHONE_CHECK_MILLIS = 45_000L
