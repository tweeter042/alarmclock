package io.github.tweeter042.alarmclock.feature.clock.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import kotlinx.coroutines.delay

/**
 * The current time (epoch millis) from [LocalUiClock]. While [active] it updates on every frame
 * (smooth stopwatch digits and timer rings) — or every [intervalMillis] when that is > 0 — and
 * only while the screen is visible. A frozen clock (screenshots) never ticks.
 *
 * Read the returned state only where the value is drawn (or through `derivedStateOf`) so a
 * frame tick recomposes as little as possible.
 */
@Composable
fun rememberTickingNow(active: Boolean, intervalMillis: Long = 0L): State<Long> {
    val clock = LocalUiClock.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val now = remember(clock) { mutableLongStateOf(clock.now()) }
    LaunchedEffect(clock, active, intervalMillis, lifecycleOwner) {
        now.longValue = clock.now()
        if (!active || clock is FixedUiClock) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                if (intervalMillis > 0) {
                    val current = clock.now()
                    now.longValue = current
                    delay(intervalMillis - Math.floorMod(current, intervalMillis))
                } else {
                    withFrameMillis { now.longValue = clock.now() }
                }
            }
        }
    }
    return now
}
