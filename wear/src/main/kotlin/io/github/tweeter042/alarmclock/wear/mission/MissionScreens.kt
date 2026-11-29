package io.github.tweeter042.alarmclock.wear.mission

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.ui.theme.LocalWearLook
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Math on the watch: [count] sums, each answered by tapping one of four answers. */
@Composable
fun MathMission(count: Int, onDone: () -> Unit, random: Random = remember { Random.Default }) {
    var solved by rememberSaveable { mutableIntStateOf(0) }
    var problem by remember { mutableStateOf(MathProblems.next(random)) }
    var wrong by remember { mutableStateOf(false) }
    LaunchedEffect(wrong) {
        if (wrong) {
            delay(WRONG_HINT_MILLIS)
            wrong = false
        }
    }
    MathMissionContent(
        problem = problem,
        step = solved + 1,
        count = count,
        wrong = wrong,
        onAnswer = { answer ->
            if (answer == problem.answer) {
                solved++
                if (solved >= count) onDone() else problem = MathProblems.next(random)
            } else {
                wrong = true
                problem = MathProblems.next(random)
            }
        },
    )
}

@Composable
fun MathMissionContent(problem: MathProblem, step: Int, count: Int, wrong: Boolean, onAnswer: (Int) -> Unit) {
    val look = LocalWearLook.current
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val op = stringResource(
        when (problem.op) {
            MathOp.PLUS -> R.string.wear_op_plus
            MathOp.MINUS -> R.string.wear_op_minus
            MathOp.TIMES -> R.string.wear_op_times
        },
    )
    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item(key = "title") {
                Column(Modifier.fillMaxWidth().transformedHeight(this, spec), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(if (wrong) R.string.wear_mission_wrong else R.string.wear_mission_math_title),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                    Text(
                        text = stringResource(R.string.wear_mission_progress, step.coerceAtMost(count), count),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(key = "question") {
                Text(
                    text = "${problem.left} $op ${problem.right}",
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec).padding(vertical = 4.dp),
                    style = MaterialTheme.typography.displaySmall.let { s -> look.clockFont?.let { s.copy(fontFamily = it) } ?: s },
                    color = look.clockDigit,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
            problem.options.chunked(2).forEachIndexed { index, pair ->
                item(key = "answers-$index") {
                    Row(modifier = Modifier.fillMaxWidth().transformedHeight(this, spec), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pair.forEach { option ->
                            val description = stringResource(R.string.wear_mission_answer, option)
                            FilledTonalButton(
                                onClick = { onAnswer(option) },
                                modifier = Modifier.weight(1f).semantics { contentDescription = description },
                                label = {
                                    Text(
                                        text = option.toString(),
                                        modifier = Modifier.fillMaxWidth(),
                                        style = MaterialTheme.typography.titleLarge,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Shake on the watch: [target] wrist shakes, counted from the accelerometer. */
@Composable
fun ShakeMission(target: Int, onDone: () -> Unit) {
    val context = LocalContext.current
    var count by rememberSaveable { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val counter = ShakeCounter()
        var done = false
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (done) return
                if (counter.onSample(event.timestamp / 1_000_000L, event.values[0], event.values[1], event.values[2])) {
                    count++
                    if (count >= target) {
                        done = true
                        onDone()
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager?.unregisterListener(listener) }
    }
    ShakeMissionContent(count = count, target = target)
}

@Composable
fun ShakeMissionContent(count: Int, target: Int) {
    val look = LocalWearLook.current
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = { (count.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxSize().padding(4.dp),
            strokeWidth = 8.dp,
        )
        Column(
            modifier = Modifier.padding(24.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.Vibration, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                text = stringResource(R.string.wear_mission_shake_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
            Text(
                text = stringResource(R.string.wear_mission_shake_progress, count.coerceAtMost(target), target),
                style = MaterialTheme.typography.displaySmall.let { s -> look.clockFont?.let { s.copy(fontFamily = it) } ?: s },
                color = look.clockDigit,
                maxLines = 1,
            )
        }
    }
}

private const val WRONG_HINT_MILLIS = 1_800L
