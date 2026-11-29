package io.github.tweeter042.alarmclock.feature.missions.support

import io.github.tweeter042.alarmclock.feature.missions.logic.GRAVITY
import io.github.tweeter042.alarmclock.feature.missions.logic.MotionSample

object FakeSensorsHelper {
    /** Emits one vigorous shake (a spike well above every threshold, then calm). */
    fun FakeMotionSensors.shake(index: Int) {
        val t = index * 500L
        samples.tryEmit(MotionSample(0f, 0f, GRAVITY + 20f, t))
        samples.tryEmit(MotionSample(0f, 0f, GRAVITY, t + 20))
    }
}
