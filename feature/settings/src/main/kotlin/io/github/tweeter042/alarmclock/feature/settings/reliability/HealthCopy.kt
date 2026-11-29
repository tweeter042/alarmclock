package io.github.tweeter042.alarmclock.feature.settings.reliability

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.feature.settings.R

/** What the main button of a health item does. */
enum class HealthAction {
    /** Start the checker's fix intents, most specific first. */
    OPEN_SETTINGS,

    /** Ask for the notification permission (falls back to the notification settings). */
    REQUEST_NOTIFICATIONS,

    /** Samsung settings apps cannot read: open the screen if possible, then "I've done this". */
    CONFIRM_MANUAL,

    /** Ring a test alarm. */
    TEST_ALARM,

    /** Re-register missing alarms with Android. */
    REPAIR,

    /** Galaxy Watch settings (feature:connected). */
    OPEN_WATCH,

    /** The SmartThings connection screen (feature:connected). */
    OPEN_SMARTTHINGS,

    /** Nothing to do from the item itself. */
    NONE,
}

/**
 * The words for one health item: a title, what its state means ([ok] when fine, [problem] when
 * not; [failed] overrides [problem] for an ERROR), why it matters, the label of the main button
 * and, for settings the user changes by hand, numbered steps.
 */
data class HealthCopy(
    @param:StringRes val title: Int,
    @param:StringRes val ok: Int,
    @param:StringRes val problem: Int,
    @param:StringRes val why: Int,
    @param:StringRes val actionLabel: Int,
    val action: HealthAction,
    @param:ArrayRes val steps: Int? = null,
    @param:StringRes val failed: Int? = null,
    /** Label of the "I've done this" button for manual items. */
    @param:StringRes val confirmLabel: Int = R.string.settings_health_confirm,
) {
    /** The explanation of [status]. */
    @StringRes
    fun summaryFor(status: HealthStatus): Int = when (status) {
        HealthStatus.OK, HealthStatus.MANUAL_CONFIRMED, HealthStatus.NOT_APPLICABLE -> ok
        HealthStatus.ERROR -> failed ?: problem
        HealthStatus.WARNING, HealthStatus.MANUAL_UNCONFIRMED -> problem
    }

    companion object {
        /** The copy of every [HealthItemId] (exhaustive: a new id does not compile without words). */
        fun of(id: HealthItemId): HealthCopy = when (id) {
            HealthItemId.NOTIFICATIONS -> HealthCopy(
                title = R.string.settings_health_notifications_title,
                ok = R.string.settings_health_notifications_ok,
                problem = R.string.settings_health_notifications_problem,
                why = R.string.settings_health_notifications_why,
                actionLabel = R.string.settings_health_action_allow,
                action = HealthAction.REQUEST_NOTIFICATIONS,
            )
            HealthItemId.ALARM_CHANNEL -> HealthCopy(
                title = R.string.settings_health_channel_title,
                ok = R.string.settings_health_channel_ok,
                problem = R.string.settings_health_channel_problem,
                why = R.string.settings_health_channel_why,
                actionLabel = R.string.settings_health_action_open_settings,
                action = HealthAction.OPEN_SETTINGS,
            )
            HealthItemId.FULL_SCREEN_INTENT -> HealthCopy(
                title = R.string.settings_health_full_screen_title,
                ok = R.string.settings_health_full_screen_ok,
                problem = R.string.settings_health_full_screen_problem,
                why = R.string.settings_health_full_screen_why,
                actionLabel = R.string.settings_health_action_allow,
                action = HealthAction.OPEN_SETTINGS,
            )
            HealthItemId.EXACT_ALARMS -> HealthCopy(
                title = R.string.settings_health_exact_title,
                ok = R.string.settings_health_exact_ok,
                problem = R.string.settings_health_exact_problem,
                why = R.string.settings_health_exact_why,
                actionLabel = R.string.settings_health_action_allow,
                action = HealthAction.OPEN_SETTINGS,
            )
            HealthItemId.BATTERY_UNRESTRICTED -> HealthCopy(
                title = R.string.settings_health_battery_title,
                ok = R.string.settings_health_battery_ok,
                problem = R.string.settings_health_battery_problem,
                why = R.string.settings_health_battery_why,
                actionLabel = R.string.settings_health_action_allow,
                action = HealthAction.OPEN_SETTINGS,
                steps = R.array.settings_steps_battery,
            )
            HealthItemId.BACKGROUND_RESTRICTION -> HealthCopy(
                title = R.string.settings_health_background_title,
                ok = R.string.settings_health_background_ok,
                problem = R.string.settings_health_background_problem,
                why = R.string.settings_health_background_why,
                actionLabel = R.string.settings_health_action_open_app_settings,
                action = HealthAction.OPEN_SETTINGS,
            )
            HealthItemId.STANDBY_BUCKET -> HealthCopy(
                title = R.string.settings_health_standby_title,
                ok = R.string.settings_health_standby_ok,
                problem = R.string.settings_health_standby_problem,
                why = R.string.settings_health_standby_why,
                actionLabel = R.string.settings_health_action_open_app_settings,
                action = HealthAction.OPEN_SETTINGS,
                failed = R.string.settings_health_standby_failed,
            )
            HealthItemId.APP_HIBERNATION -> HealthCopy(
                title = R.string.settings_health_hibernation_title,
                ok = R.string.settings_health_hibernation_ok,
                problem = R.string.settings_health_hibernation_problem,
                why = R.string.settings_health_hibernation_why,
                actionLabel = R.string.settings_health_action_turn_off,
                action = HealthAction.OPEN_SETTINGS,
                steps = R.array.settings_steps_hibernation,
            )
            HealthItemId.DND_ACCESS -> HealthCopy(
                title = R.string.settings_health_dnd_title,
                ok = R.string.settings_health_dnd_ok,
                problem = R.string.settings_health_dnd_problem,
                why = R.string.settings_health_dnd_why,
                actionLabel = R.string.settings_health_action_allow,
                action = HealthAction.OPEN_SETTINGS,
            )
            HealthItemId.ALARM_VOLUME -> HealthCopy(
                title = R.string.settings_health_volume_title,
                ok = R.string.settings_health_volume_ok,
                problem = R.string.settings_health_volume_problem,
                why = R.string.settings_health_volume_why,
                actionLabel = R.string.settings_health_action_sound_settings,
                action = HealthAction.OPEN_SETTINGS,
            )
            HealthItemId.ALARMS_REGISTERED -> HealthCopy(
                title = R.string.settings_health_registered_title,
                ok = R.string.settings_health_registered_ok,
                problem = R.string.settings_health_registered_problem,
                why = R.string.settings_health_registered_why,
                actionLabel = R.string.settings_health_action_repair,
                action = HealthAction.REPAIR,
                failed = R.string.settings_health_registered_failed,
            )
            HealthItemId.SAMSUNG_NEVER_SLEEPING -> HealthCopy(
                title = R.string.settings_health_never_sleeping_title,
                ok = R.string.settings_health_never_sleeping_ok,
                problem = R.string.settings_health_never_sleeping_problem,
                why = R.string.settings_health_never_sleeping_why,
                actionLabel = R.string.settings_health_action_battery_settings,
                action = HealthAction.CONFIRM_MANUAL,
                steps = R.array.settings_steps_never_sleeping,
            )
            HealthItemId.SAMSUNG_UNUSED_APPS_SLEEP -> HealthCopy(
                title = R.string.settings_health_unused_sleep_title,
                ok = R.string.settings_health_unused_sleep_ok,
                problem = R.string.settings_health_unused_sleep_problem,
                why = R.string.settings_health_unused_sleep_why,
                actionLabel = R.string.settings_health_action_battery_settings,
                action = HealthAction.CONFIRM_MANUAL,
                steps = R.array.settings_steps_unused_sleep,
            )
            HealthItemId.SAMSUNG_AUTO_OPTIMIZATION -> HealthCopy(
                title = R.string.settings_health_auto_restart_title,
                ok = R.string.settings_health_auto_restart_ok,
                problem = R.string.settings_health_auto_restart_problem,
                why = R.string.settings_health_auto_restart_why,
                actionLabel = R.string.settings_health_action_device_care,
                action = HealthAction.CONFIRM_MANUAL,
                steps = R.array.settings_steps_auto_restart,
                confirmLabel = R.string.settings_health_confirm_noted,
            )
            HealthItemId.SAMSUNG_RECENTS_LOCK -> HealthCopy(
                title = R.string.settings_health_recents_title,
                ok = R.string.settings_health_recents_ok,
                problem = R.string.settings_health_recents_problem,
                why = R.string.settings_health_recents_why,
                actionLabel = R.string.settings_health_action_open_settings,
                action = HealthAction.CONFIRM_MANUAL,
                steps = R.array.settings_steps_recents,
            )
            HealthItemId.GUARD_SERVICE -> HealthCopy(
                title = R.string.settings_health_guard_title,
                ok = R.string.settings_health_guard_ok,
                problem = R.string.settings_health_guard_problem,
                why = R.string.settings_health_guard_why,
                actionLabel = R.string.settings_health_action_open_settings,
                action = HealthAction.NONE,
            )
            HealthItemId.WATCH_APP -> HealthCopy(
                title = R.string.settings_health_watch_title,
                ok = R.string.settings_health_watch_ok,
                problem = R.string.settings_health_watch_problem,
                why = R.string.settings_health_watch_why,
                actionLabel = R.string.settings_health_action_watch,
                action = HealthAction.OPEN_WATCH,
            )
            HealthItemId.SMARTTHINGS -> HealthCopy(
                title = R.string.settings_health_smartthings_title,
                ok = R.string.settings_health_smartthings_ok,
                problem = R.string.settings_health_smartthings_problem,
                why = R.string.settings_health_smartthings_why,
                actionLabel = R.string.settings_health_action_smartthings,
                action = HealthAction.OPEN_SMARTTHINGS,
                failed = R.string.settings_health_smartthings_failed,
            )
            HealthItemId.TEST_ALARM -> HealthCopy(
                title = R.string.settings_health_test_title,
                ok = R.string.settings_health_test_ok,
                problem = R.string.settings_health_test_problem,
                why = R.string.settings_health_test_why,
                actionLabel = R.string.settings_health_action_test,
                action = HealthAction.TEST_ALARM,
                failed = R.string.settings_health_test_failed,
            )
        }
    }
}
