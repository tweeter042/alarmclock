package io.github.tweeter042.alarmclock.feature.ringing.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingUiState

/** What the user can do on the ring screen. Every callback takes the id of the ring it acts on. */
@Immutable
internal class RingActions(
    val snooze: (ringId: String) -> Unit = {},
    val dismiss: (ringId: String) -> Unit = {},
    val confirmAwake: (ringId: String) -> Unit = {},
    val missionInteraction: (ringId: String) -> Unit = {},
    val missionSolved: (ringId: String, index: Int) -> Unit = { _, _ -> },
    val abandonMission: (ringId: String) -> Unit = {},
    val toggleRoutineItem: (itemId: Long) -> Unit = {},
    val close: () -> Unit = {},
    val openApp: (OpenAppTarget) -> Unit = {},
    /** Asks the system to unlock the phone (to see calendar details over the lock screen). */
    val unlock: () -> Unit = {},
)

/**
 * The ring screen for [state]. [deviceLocked]: shown over the lock screen, so personal details
 * (calendar event titles) stay hidden until the phone is unlocked.
 */
@Composable
internal fun RingScreen(
    state: RingUiState,
    actions: RingActions,
    deviceLocked: Boolean,
    modifier: Modifier = Modifier,
) {
    val motion = AppTheme.motion
    AnimatedContent(
        targetState = state,
        contentKey = { it.screenKey() },
        transitionSpec = { fadeIn(motion.fade(motion.mediumMillis)) togetherWith fadeOut(motion.fade(motion.shortMillis)) },
        modifier = modifier.fillMaxSize(),
        label = "ring-state",
    ) { shown ->
        when (shown) {
            RingUiState.Waiting, is RingUiState.Finished -> Box(Modifier.fillMaxSize())
            is RingUiState.Ringing -> RingingContent(shown, actions)
            is RingUiState.Mission -> MissionContent(shown, actions)
            is RingUiState.AwakeCheck -> AwakeCheckContent(shown, actions)
            is RingUiState.Timer -> TimerContent(shown, actions)
            is RingUiState.Snoozed -> SnoozedContent(shown, actions)
            is RingUiState.AfterDismiss -> AfterDismissContent(shown, actions, deviceLocked)
        }
    }
}

/** States with the same key are the same screen (no cross-fade when only their data changes). */
private fun RingUiState.screenKey(): String = when (this) {
    RingUiState.Waiting -> "waiting"
    is RingUiState.Finished -> "finished"
    is RingUiState.Ringing -> "ringing:${header.ringId}"
    is RingUiState.Mission -> "mission:${header.ringId}:$index"
    is RingUiState.AwakeCheck -> "awake:${header.ringId}"
    is RingUiState.Timer -> "timer:${header.ringId}"
    is RingUiState.Snoozed -> "snoozed:${header.ringId}"
    is RingUiState.AfterDismiss -> "morning:${header.ringId}"
}
