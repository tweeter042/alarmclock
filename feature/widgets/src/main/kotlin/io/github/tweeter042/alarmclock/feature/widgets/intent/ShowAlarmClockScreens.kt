package io.github.tweeter042.alarmclock.feature.widgets.intent

import android.os.Bundle
import androidx.activity.ComponentActivity
import io.github.tweeter042.alarmclock.feature.widgets.common.Feedback
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog

/**
 * SHOW_ALARMS and SHOW_TIMERS (`android.provider.AlarmClock`): opens the alarm list or the timer
 * screen. Exported without a permission, as the platform specifies for these two actions, so it
 * can do nothing else: every other action — also one sent to this component by name — is
 * ignored, and it never touches alarms, timers or the engine. Requests that change alarms or
 * timers are [AlarmClockIntentActivity]'s, which requires SET_ALARM from its callers.
 *
 * A separate activity, not an alias of [AlarmClockIntentActivity]: an activity-alias does not
 * inherit its target's permission, so an alias without one let any app send the protected
 * requests. The component keeps the alias's name, so a default choice the user made for
 * "Show alarms" stays valid.
 */
class ShowAlarmClockScreens : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated instance (configuration change) must not open the screen again.
        if (savedInstanceState == null) {
            val action = intent?.action
            val screen = screenFor(action)
            if (screen == null) {
                WidgetLog.w("ShowAlarmClockScreens ignored ${action?.substringAfterLast('.')}")
            } else {
                Feedback.report(this, success = true, text = null)
                Feedback.start(this, screen.intent(this))
            }
        }
        finish()
    }

    internal companion object {
        /** The screen [action] asks for; null for anything but SHOW_ALARMS and SHOW_TIMERS. */
        fun screenFor(action: String?): OpenScreen? = when (action) {
            AlarmClockApi.ACTION_SHOW_ALARMS -> OpenScreen.AlarmList
            AlarmClockApi.ACTION_SHOW_TIMERS -> OpenScreen.Timers
            else -> null
        }
    }
}
