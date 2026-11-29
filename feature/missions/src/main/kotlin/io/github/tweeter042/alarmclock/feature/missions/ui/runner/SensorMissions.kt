package io.github.tweeter042.alarmclock.feature.missions.ui.runner

import android.Manifest
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.tweeter042.alarmclock.core.designsystem.component.ProgressRing
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.AccelerometerStepDetector
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionRules
import io.github.tweeter042.alarmclock.feature.missions.logic.ShakeDetector
import io.github.tweeter042.alarmclock.feature.missions.platform.rememberMissionPlatform
import io.github.tweeter042.alarmclock.feature.missions.ui.components.CapabilityProblem
import io.github.tweeter042.alarmclock.feature.missions.ui.components.FitOrScrollColumn
import io.github.tweeter042.alarmclock.feature.missions.ui.components.MissionHeader
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** SHAKE: count shakes (threshold by difficulty), progress ring and a haptic tick per shake. */
@Composable
internal fun ShakeMission(mission: MissionConfig, difficulty: MissionDifficulty, events: MissionEvents, modifier: Modifier = Modifier) {
    val platform = rememberMissionPlatform()
    val total = MissionRules.count(mission)
    var count by rememberSaveable { mutableIntStateOf(0) }
    val haptics = rememberAppHaptics()
    val lifecycle = LocalLifecycleOwner.current
    val currentEvents by rememberUpdatedState(events)

    if (!platform.sensors.hasAccelerometer) {
        SensorMissing(AppIcons.Shake, events, modifier)
        return
    }
    LaunchedEffect(difficulty, lifecycle) {
        val detector = ShakeDetector.forDifficulty(difficulty)
        // Only while the screen is visible: shakes in a pocket do not count.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            platform.sensors.accelerometer().collect { sample ->
                if (count < total && detector.onSample(sample)) {
                    count++
                    haptics.tick()
                    currentEvents.onInteraction()
                    if (count >= total) currentEvents.onSolved()
                }
            }
        }
    }
    ShakeMissionContent(count = count, total = total, difficulty = difficulty, modifier = modifier)
}

@Composable
internal fun ShakeMissionContent(count: Int, total: Int, difficulty: MissionDifficulty, modifier: Modifier = Modifier) {
    val formatters = rememberUiFormatters()
    val n: (Int) -> String = { formatters.time.number(it) }
    val hint = stringResource(
        when (difficulty) {
            MissionDifficulty.EASY -> R.string.mission_shake_hint_easy
            MissionDifficulty.MEDIUM -> R.string.mission_shake_hint_medium
            MissionDifficulty.HARD -> R.string.mission_shake_hint_hard
            MissionDifficulty.EXPERT -> R.string.mission_shake_hint_expert
        },
    )
    CounterMissionContent(
        icon = AppIcons.Shake,
        title = pluralStringResource(R.plurals.mission_shake_title, total, n(total)),
        progressLabel = stringResource(R.string.mission_shake_progress, n(count.coerceAtMost(total)), n(total)),
        count = count,
        total = total,
        unitLabel = pluralStringResource(R.plurals.mission_shake_unit, total, n(total)),
        hint = hint,
        modifier = modifier,
    )
}

/**
 * STEPS: the hardware step detector (with the physical-activity permission) and an accelerometer
 * step detector run side by side; progress is the larger of the two counts, so a silent or
 * delayed hardware sensor never blocks the mission.
 */
@Composable
internal fun StepsMission(mission: MissionConfig, difficulty: MissionDifficulty, events: MissionEvents, modifier: Modifier = Modifier) {
    val platform = rememberMissionPlatform()
    val total = MissionRules.requiredSteps(mission, difficulty)
    var hardwareSteps by rememberSaveable { mutableIntStateOf(0) }
    var motionSteps by rememberSaveable { mutableIntStateOf(0) }
    val haptics = rememberAppHaptics()
    val lifecycle = LocalLifecycleOwner.current
    val currentEvents by rememberUpdatedState(events)
    val useHardware = platform.sensors.hasStepDetector && platform.device.isGranted(Manifest.permission.ACTIVITY_RECOGNITION)
    val useMotion = platform.sensors.hasAccelerometer

    if (!useHardware && !useMotion) {
        SensorMissing(AppIcons.Steps, events, modifier)
        return
    }
    val steps = maxOf(hardwareSteps, motionSteps)
    LaunchedEffect(lifecycle, useHardware, useMotion) {
        var reported = maxOf(hardwareSteps, motionSteps)
        fun progress() {
            val now = maxOf(hardwareSteps, motionSteps)
            if (now > reported && reported < total) {
                reported = now
                haptics.tick()
                currentEvents.onInteraction()
                if (now >= total) currentEvents.onSolved()
            }
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            coroutineScope {
                if (useHardware) {
                    launch {
                        platform.sensors.steps().collect {
                            hardwareSteps++
                            progress()
                        }
                    }
                }
                if (useMotion) {
                    launch {
                        val detector = AccelerometerStepDetector()
                        platform.sensors.accelerometer().collect { sample ->
                            if (detector.onSample(sample)) {
                                motionSteps++
                                progress()
                            }
                        }
                    }
                }
            }
        }
    }
    StepsMissionContent(steps = steps, total = total, usingStepCounter = useHardware, modifier = modifier)
}

@Composable
internal fun StepsMissionContent(steps: Int, total: Int, usingStepCounter: Boolean, modifier: Modifier = Modifier) {
    val formatters = rememberUiFormatters()
    val n: (Int) -> String = { formatters.time.number(it) }
    CounterMissionContent(
        icon = AppIcons.Steps,
        title = pluralStringResource(R.plurals.mission_steps_title, total, n(total)),
        progressLabel = stringResource(R.string.mission_steps_progress, n(steps.coerceAtMost(total)), n(total)),
        count = steps,
        total = total,
        unitLabel = pluralStringResource(R.plurals.mission_steps_unit, total, n(total)),
        hint = stringResource(if (usingStepCounter) R.string.mission_steps_hint_counter else R.string.mission_steps_hint_motion),
        modifier = modifier,
    )
}

/** Header, a big progress ring with the count inside, and a hint below. */
@Composable
private fun CounterMissionContent(
    icon: ImageVector,
    title: String,
    progressLabel: String,
    count: Int,
    total: Int,
    unitLabel: String,
    hint: String,
    modifier: Modifier = Modifier,
) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(count) {
        if (count == 0 || tokens.motion.reduceMotion) return@LaunchedEffect
        pulse.snapTo(1.06f)
        pulse.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
    }
    val remainingText = stringResource(R.string.mission_counter_description, formatters.time.number(count.coerceAtMost(total)), formatters.time.number(total))
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MissionHeader(icon = icon, title = title, progressLabel = progressLabel)
        Spacer(Modifier.height(tokens.spacing.md))
        // The ring and the hint, centred in the space left; the ring shrinks to fit a short window.
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val ring = minOf(maxWidth * 0.78f, maxHeight, MAX_RING_SIZE)
                ProgressRing(
                    progress = if (total == 0) 1f else count.toFloat() / total,
                    size = ring,
                    strokeWidth = 14.dp,
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = pulse.value
                            scaleY = pulse.value
                        }
                        .clearAndSetSemantics {
                            contentDescription = remainingText
                            liveRegion = LiveRegionMode.Polite
                        },
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, contentDescription = null, tint = tokens.colors.primary, modifier = Modifier.size(36.dp))
                        Text(
                            text = formatters.time.number(count.coerceAtMost(total)),
                            style = tokens.typography.displayLarge,
                            color = tokens.colors.onBackground,
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = tokens.typography.displayLarge.fontSize, stepSize = 2.sp),
                            modifier = Modifier.padding(horizontal = tokens.spacing.xl),
                        )
                        Text(
                            text = unitLabel,
                            style = tokens.typography.titleMedium,
                            color = tokens.colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            modifier = Modifier.padding(horizontal = tokens.spacing.xxl),
                        )
                    }
                }
            }
            Spacer(Modifier.height(tokens.spacing.xl))
            Text(
                text = hint,
                style = tokens.typography.titleMedium,
                color = tokens.colors.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The motion sensor this mission needs is missing: offer the math mission. */
@Composable
private fun SensorMissing(icon: ImageVector, events: MissionEvents, modifier: Modifier) {
    val tokens = AppTheme.tokens
    FitOrScrollColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = tokens.spacing.screen, vertical = tokens.spacing.md),
    ) {
        Spacer(Modifier.weight(1f))
        CapabilityProblem(
            icon = icon,
            title = stringResource(R.string.mission_problem_sensor_title),
            message = stringResource(R.string.mission_problem_sensor_message),
            onSwitchToMath = events.onSwitchToMath,
        )
    }
}

/** The progress ring of the shake and steps missions is never bigger than this. */
private val MAX_RING_SIZE = 300.dp
