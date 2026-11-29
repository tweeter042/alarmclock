package io.github.tweeter042.alarmclock.wear.mission

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TextButton
import androidx.wear.compose.material3.TextButtonDefaults
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.ui.common.rotaryVerticalScroll
import io.github.tweeter042.alarmclock.wear.ui.theme.LocalWearLook
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Math on the watch: [count] sums of [difficulty], each answered by tapping one of four answers. */
@Composable
fun MathMission(count: Int, difficulty: MissionDifficulty, onDone: () -> Unit, random: Random = remember { Random.Default }) {
    var solved by rememberSaveable { mutableIntStateOf(0) }
    var problem by remember { mutableStateOf(MathProblems.next(random, difficulty)) }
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
                if (solved >= count) onDone() else problem = MathProblems.next(random, difficulty)
            } else {
                wrong = true
                problem = MathProblems.next(random, difficulty)
            }
        },
    )
}

@Composable
fun MathMissionContent(problem: MathProblem, step: Int, count: Int, wrong: Boolean, onAnswer: (Int) -> Unit) {
    val look = LocalWearLook.current
    val op = stringResource(
        when (problem.op) {
            MathOp.PLUS -> R.string.wear_op_plus
            MathOp.MINUS -> R.string.wear_op_minus
            MathOp.TIMES -> R.string.wear_op_times
        },
    )
    val scroll = rememberScrollState()
    ScreenScaffold(scrollState = scroll) { contentPadding ->
        BoxWithConstraints {
            Column(
                modifier = Modifier
                    .rotaryVerticalScroll(scroll)
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .padding(contentPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (wrong) stringResource(R.string.wear_mission_wrong) else stringResource(R.string.wear_mission_progress, step.coerceAtMost(count), count),
                    modifier = Modifier.padding(horizontal = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
                val plus = stringResource(R.string.wear_op_plus)
                val sum = "${problem.left} $op ${problem.right}"
                Text(
                    // A product with something added: the product first, the addition below it.
                    text = problem.plus?.let { "$sum\n$plus $it" } ?: sum,
                    modifier = Modifier.padding(vertical = 2.dp).semantics { heading() },
                    style = (if (problem.plus == null) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleLarge)
                        .let { s -> look.clockFont?.let { s.copy(fontFamily = it) } ?: s },
                    color = look.clockDigit,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
                problem.options.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { option -> AnswerButton(option, onAnswer) }
                    }
                }
            }
        }
    }
}

/** A round answer button. */
@Composable
private fun AnswerButton(option: Int, onAnswer: (Int) -> Unit) {
    val description = stringResource(R.string.wear_mission_answer, option)
    TextButton(
        onClick = { onAnswer(option) },
        modifier = Modifier.size(TextButtonDefaults.LargeButtonSize).semantics { contentDescription = description },
        colors = TextButtonDefaults.filledTonalTextButtonColors(),
    ) {
        Text(text = option.toString(), style = MaterialTheme.typography.titleLarge, maxLines = 1)
    }
}

/** Shake on the watch: [target] wrist shakes, as vigorous as [difficulty] asks, from the accelerometer. */
@Composable
fun ShakeMission(target: Int, difficulty: MissionDifficulty, onDone: () -> Unit) {
    val context = LocalContext.current
    var count by rememberSaveable { mutableIntStateOf(0) }
    DisposableEffect(difficulty) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val counter = ShakeCounter.forDifficulty(difficulty)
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
