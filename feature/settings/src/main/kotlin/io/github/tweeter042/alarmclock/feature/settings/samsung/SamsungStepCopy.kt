package io.github.tweeter042.alarmclock.feature.settings.samsung

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import io.github.tweeter042.alarmclock.feature.settings.R

/** The words of a wizard step: title, why it matters, how to do it and the open button's label. */
data class SamsungStepCopy(
    @param:StringRes val title: Int,
    @param:StringRes val why: Int,
    @param:ArrayRes val steps: Int,
    @param:StringRes val openLabel: Int,
) {
    companion object {
        fun of(step: SamsungStep): SamsungStepCopy = when (step) {
            SamsungStep.NOTIFICATIONS -> SamsungStepCopy(
                R.string.settings_samsung_notifications_title,
                R.string.settings_samsung_notifications_why,
                R.array.settings_samsung_notifications_steps,
                R.string.settings_samsung_open_setting,
            )
            SamsungStep.BATTERY -> SamsungStepCopy(
                R.string.settings_samsung_battery_title,
                R.string.settings_health_battery_why,
                R.array.settings_steps_battery,
                R.string.settings_health_action_allow,
            )
            SamsungStep.NEVER_SLEEPING -> SamsungStepCopy(
                R.string.settings_samsung_never_sleeping_title,
                R.string.settings_health_never_sleeping_why,
                R.array.settings_steps_never_sleeping,
                R.string.settings_health_action_battery_settings,
            )
            SamsungStep.UNUSED_APPS_SLEEP -> SamsungStepCopy(
                R.string.settings_samsung_unused_sleep_title,
                R.string.settings_health_unused_sleep_why,
                R.array.settings_steps_unused_sleep,
                R.string.settings_health_action_battery_settings,
            )
            SamsungStep.PAUSE_WHEN_UNUSED -> SamsungStepCopy(
                R.string.settings_samsung_pause_title,
                R.string.settings_health_hibernation_why,
                R.array.settings_steps_hibernation,
                R.string.settings_samsung_open_setting,
            )
            SamsungStep.RECENTS_LOCK -> SamsungStepCopy(
                R.string.settings_samsung_recents_title,
                R.string.settings_health_recents_why,
                R.array.settings_steps_recents,
                R.string.settings_samsung_open_setting,
            )
            SamsungStep.WATCH -> SamsungStepCopy(
                R.string.settings_samsung_watch_title,
                R.string.settings_samsung_watch_why,
                R.array.settings_samsung_watch_steps,
                R.string.settings_health_action_watch,
            )
            SamsungStep.AUTO_BLOCKER -> SamsungStepCopy(
                R.string.settings_samsung_auto_blocker_title,
                R.string.settings_samsung_auto_blocker_why,
                R.array.settings_samsung_auto_blocker_steps,
                R.string.settings_samsung_open_security,
            )
            SamsungStep.TEST_ALARM -> SamsungStepCopy(
                R.string.settings_samsung_test_title,
                R.string.settings_health_test_why,
                R.array.settings_samsung_test_steps,
                R.string.settings_test_start,
            )
        }
    }
}
