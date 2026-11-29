package io.github.tweeter042.alarmclock.feature.widgets.intent

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.common.BundleExtras
import io.github.tweeter042.alarmclock.feature.widgets.common.Feedback
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog
import io.github.tweeter042.alarmclock.feature.widgets.common.alarmListIntent
import io.github.tweeter042.alarmclock.feature.widgets.common.formatters
import io.github.tweeter042.alarmclock.feature.widgets.common.readableRingtoneTitle
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Handles the platform's AlarmClock intents (SET_ALARM, SET_TIMER, SHOW_ALARMS, SHOW_TIMERS,
 * DISMISS_ALARM, SNOOZE_ALARM, DISMISS_TIMER), e.g. from Google Assistant or other apps.
 *
 * Translucent and without UI of its own: it parses the request ([AlarmClockIntentParser]),
 * carries it out ([AlarmClockCommandHandler]), answers with a toast (or the voice assistant's
 * reply in voice interaction mode) and, unless EXTRA_SKIP_UI asked otherwise, opens the alarm
 * editor, the alarm list or the timer screen through [MainIntents]. The state-changing actions
 * require the caller to hold `com.android.alarm.permission.SET_ALARM` (manifest); showing
 * screens does not.
 */
class AlarmClockIntentActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated instance (configuration change) must not repeat the request.
        if (savedInstanceState != null) {
            finish()
            return
        }
        val request = intent
        val command = AlarmClockIntentParser.parse(request?.action, BundleExtras(request?.extras))
        WidgetLog.i("AlarmClock ${request?.action?.substringAfterLast('.')} -> ${command.javaClass.simpleName}")
        val graph = appGraph()
        lifecycleScope.launch {
            // Finish the work even if the user leaves meanwhile; only the reply needs the activity.
            val result = withContext(NonCancellable) {
                AlarmClockCommandHandler(
                    alarms = graph.alarms,
                    timers = graph.timers,
                    settings = graph.settings,
                    engine = graph.engine,
                    ringtoneTitle = { uri -> readableRingtoneTitle(applicationContext, uri, getString(R.string.widget_ringtone_fallback)) },
                ).handle(command)
            }
            val text = AlarmClockTexts(this@AlarmClockIntentActivity, graph.formatters(this@AlarmClockIntentActivity)).text(result.message)
            Feedback.report(this@AlarmClockIntentActivity, result.success, text)
            result.open?.let { Feedback.start(this@AlarmClockIntentActivity, it.intent(this@AlarmClockIntentActivity)) }
            finish()
        }
    }
}

/** The MainIntents intent that shows [this] screen. */
internal fun OpenScreen.intent(context: Context): Intent = when (this) {
    OpenScreen.AlarmList -> alarmListIntent(context)
    OpenScreen.Timers -> MainIntents.openRoute(context, MainIntents.ROUTE_TIMER)
    is OpenScreen.AlarmEditor -> MainIntents.openAlarm(context, alarmId)
    OpenScreen.NewAlarm -> MainIntents.newAlarm(context)
}
