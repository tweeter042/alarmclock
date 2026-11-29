package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AwakeCheckConfig
import io.github.tweeter042.alarmclock.core.model.alarm.BriefingConfig
import io.github.tweeter042.alarmclock.core.model.alarm.DismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherAdjustConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.alarm.isRepeating

/**
 * The ranges the editor offers, and [normalize], which keeps every value of an alarm inside them
 * (so a hand-edited backup or an old default can never put the editor into an impossible state).
 * Pure and unit tested.
 */
object AlarmRules {
    val VOLUME_PERCENT = 1..100
    /** Fade-in choices, in seconds (0 = off). */
    val FADE_IN_SECONDS: List<Int> = listOf(0, 15, 30, 60, 120, 300)
    val SNOOZE_MINUTES = 1..30
    /** 0 = unlimited. */
    val SNOOZE_MAX_COUNT = 0..10
    val SNOOZE_DECREASE_STEP = 1..10
    val RING_DURATION_MINUTES = 1..30
    val AWAKE_DELAY_MINUTES = 1..30
    /** "Are you awake?" answer time choices, in seconds. */
    val AWAKE_RESPONSE_SECONDS: List<Int> = listOf(30, 60, 90, 120, 180, 300)
    val SMART_WAKE_WINDOW = 10..45
    /** Sunrise ramp choices, in minutes. */
    val SUNRISE_MINUTES: List<Int> = listOf(10, 15, 20, 30, 45, 60)
    val SUNRISE_BRIGHTNESS = 10..100
    val SPEECH_RATE_PERCENT = 50..200
    val WEATHER_MINUTES_EARLIER = 5..60
    /** Weather conditions a user can pick (UNKNOWN is never a forecast to react to). */
    val WEATHER_CHOICES: List<WeatherCondition> = WeatherCondition.entries - WeatherCondition.UNKNOWN
    const val LABEL_MAX_LENGTH = 60

    fun normalize(alarm: Alarm): Alarm = alarm.copy(
        label = alarm.label.take(LABEL_MAX_LENGTH),
        repeat = RepeatPresets.normalize(alarm.repeat),
        sound = normalize(alarm.sound),
        snooze = normalize(alarm.snooze),
        dismiss = normalize(alarm.dismiss),
        awakeCheck = normalize(alarm.awakeCheck),
        smartWake = normalize(alarm.smartWake),
        sunrise = normalize(alarm.sunrise),
        briefing = normalize(alarm.briefing),
        weatherAdjust = normalize(alarm.weatherAdjust),
    )

    fun normalize(sound: SoundConfig): SoundConfig = sound.copy(
        volumePercent = sound.volumePercent.coerceIn(VOLUME_PERCENT),
        fadeInSeconds = nearest(FADE_IN_SECONDS, sound.fadeInSeconds.coerceAtLeast(0)),
    )

    fun normalize(snooze: SnoozeConfig): SnoozeConfig {
        val duration = snooze.durationMinutes.coerceIn(SNOOZE_MINUTES)
        return snooze.copy(
            durationMinutes = duration,
            maxCount = snooze.maxCount.coerceIn(SNOOZE_MAX_COUNT),
            decreaseStepMinutes = snooze.decreaseStepMinutes.coerceIn(SNOOZE_DECREASE_STEP),
            minDurationMinutes = snooze.minDurationMinutes.coerceIn(1, duration),
        )
    }

    fun normalize(dismiss: DismissConfig): DismissConfig = dismiss.copy(
        ringDurationMinutes = dismiss.ringDurationMinutes.coerceIn(RING_DURATION_MINUTES),
        missionIdleTimeoutSeconds = dismiss.missionIdleTimeoutSeconds.coerceIn(10, 120),
    )

    fun normalize(check: AwakeCheckConfig): AwakeCheckConfig = check.copy(
        delayMinutes = check.delayMinutes.coerceIn(AWAKE_DELAY_MINUTES),
        responseSeconds = nearest(AWAKE_RESPONSE_SECONDS, check.responseSeconds),
    )

    /** The window in range; the sensor is always the watch (the phone source is no longer offered). */
    fun normalize(smartWake: SmartWakeConfig): SmartWakeConfig = smartWake.copy(
        windowMinutes = smartWake.windowMinutes.coerceIn(SMART_WAKE_WINDOW),
        source = SmartWakeSource.WATCH,
    )

    fun normalize(sunrise: SunriseConfig): SunriseConfig = sunrise.copy(
        durationMinutes = nearest(SUNRISE_MINUTES, sunrise.durationMinutes),
        maxBrightnessPercent = sunrise.maxBrightnessPercent.coerceIn(SUNRISE_BRIGHTNESS),
        lightDeviceIds = sunrise.lightDeviceIds.distinct(),
    )

    fun normalize(briefing: BriefingConfig): BriefingConfig =
        briefing.copy(speechRatePercent = briefing.speechRatePercent.coerceIn(SPEECH_RATE_PERCENT))

    fun normalize(weather: WeatherAdjustConfig): WeatherAdjustConfig = weather.copy(
        minutesEarlier = weather.minutesEarlier.coerceIn(WEATHER_MINUTES_EARLIER),
        conditions = weather.conditions - WeatherCondition.UNKNOWN,
    )

    /** The choice in [options] closest to [value] (ties go to the smaller one). */
    fun nearest(options: List<Int>, value: Int): Int = options.minBy { kotlin.math.abs(it - value) }

    /**
     * True if [alarm] deletes itself once it has rung: a one-time alarm with
     * `deleteAfterDismiss` (AlarmClock.ACTION_SET_ALARM with EXTRA_SKIP_UI, e.g. the assistant,
     * creates them). The engine ignores the flag while the alarm repeats.
     */
    fun deletesAfterUse(alarm: Alarm): Boolean = alarm.deleteAfterDismiss && !alarm.repeat.isRepeating

    /**
     * What gets saved: the editor's draft normalized, with the label trimmed. Saving from the
     * editor always turns the alarm on (like Samsung Clock). A one-time alarm that deletes itself
     * after use keeps doing so; saved as a repeating alarm it is kept for good (the flag is
     * cleared, so making it one-time again later does not bring the deletion back).
     */
    fun forSaving(draft: Alarm): Alarm = normalize(draft).let {
        it.copy(enabled = true, label = it.label.trim(), deleteAfterDismiss = deletesAfterUse(it))
    }
}
