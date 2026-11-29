package io.github.tweeter042.alarmclock.wear.ui.timers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimePickerType
import io.github.tweeter042.alarmclock.wear.ui.TimersViewModel
import io.github.tweeter042.alarmclock.wear.ui.tickerFlow
import io.github.tweeter042.alarmclock.wear.ui.wearViewModel
import java.time.LocalTime

@Composable
fun TimerPickerRoute(onStarted: () -> Unit) {
    val viewModel = wearViewModel { TimersViewModel(it.engine, it.store.state, tickerFlow(it.clock)) }
    TimerPickerScreen(onPicked = { millis ->
        viewModel.start(millis)
        onStarted()
    })
}

/**
 * Picks a timer length with the Wear hours / minutes / seconds picker (rotary crown or swipe;
 * the confirm button starts the timer). Starts at the last length picked, 5 minutes the first time.
 */
@Composable
fun TimerPickerScreen(onPicked: (Long) -> Unit) {
    var initial by rememberSaveable { mutableIntStateOf(DEFAULT_SECONDS) }
    // The picker has its own heading where the time would be.
    ScreenScaffold(timeText = {}) {
        DurationPicker(initial) { seconds ->
            initial = seconds
            onPicked(seconds * 1_000L)
        }
    }
}

@Composable
private fun DurationPicker(initialSeconds: Int, onPicked: (Int) -> Unit) {
    TimePicker(
        initialTime = LocalTime.ofSecondOfDay(initialSeconds.toLong()),
        onTimePicked = { time ->
            val seconds = time.toSecondOfDay()
            if (seconds > 0) onPicked(seconds)
        },
        timePickerType = TimePickerType.HoursMinutesSeconds24H,
    )
}

private const val DEFAULT_SECONDS = 5 * 60
