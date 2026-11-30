package io.github.tweeter042.alarmclock.feature.widgets.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.common.BundleExtras
import io.github.tweeter042.alarmclock.feature.widgets.common.Feedback
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog
import io.github.tweeter042.alarmclock.feature.widgets.common.formatters
import io.github.tweeter042.alarmclock.feature.widgets.common.runAsync
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

/** Parses and runs one automation intent. */
internal suspend fun runAutomation(context: Context, graph: AppGraph, intent: Intent?): AutomationResult {
    val action = intent?.action
    val result = when (val parsed = AutomationActionParser.parse(action, BundleExtras(intent?.extras))) {
        is AutomationParse.Ok -> AutomationExecutor(graph.alarms, graph.engine, PreferencesAutomationMemory(context)).execute(parsed.action)
        is AutomationParse.Error -> {
            WidgetLog.w("Automation ${action?.substringAfterLast('.')} rejected: ${parsed.error}")
            AutomationResult.Failed(AutomationError.INVALID_REQUEST)
        }
    }
    WidgetLog.i("Automation ${action?.substringAfterLast('.')} -> ${result.javaClass.simpleName}")
    return result
}

/**
 * Broadcast entry point for automation apps (Tasker "Send Intent", MacroDroid, Automate, adb):
 * runs the action in the background without any UI. Exported with explicit actions only, and
 * the sender must hold `com.android.alarm.permission.SET_ALARM` (manifest). That is a normal
 * permission: Android grants it at install, without asking, to every app that declares it
 * (automation apps with alarm features do). It keeps out apps that do not declare it, not apps
 * that do — the same rule as Android's own AlarmClock intents, which let such apps set and
 * dismiss alarms in any clock app.
 */
class AutomationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in AutomationContract.ACTIONS) return
        val graph = context.appGraph()
        runAsync(graph) { runAutomation(context.applicationContext, graph, intent) }
    }
}

/**
 * Activity entry point for "open an app with an action" automations and the app shortcuts
 * (Nap 20 min, alarm-group shortcuts). Translucent: it runs the action, confirms it with a toast
 * and closes, leaving the user where they were.
 *
 * Callers need `com.android.alarm.permission.SET_ALARM` too (manifest), as for
 * [AutomationReceiver]: any app in the foreground could start an unprotected activity and switch
 * every alarm off behind a toast. Launchers start the app's own shortcuts (static, dynamic and
 * pinned) as the app itself, which holds the permission.
 */
class AutomationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null || intent?.action !in AutomationContract.ACTIONS) {
            finish()
            return
        }
        val graph = appGraph()
        val request = intent
        lifecycleScope.launch {
            val result = withContext(NonCancellable) { runAutomation(applicationContext, graph, request) }
            Feedback.toast(this@AutomationActivity, AutomationTexts(this@AutomationActivity, graph.formatters(this@AutomationActivity)).text(result))
            finish()
        }
    }
}

/** The toast text of an [AutomationResult]. */
internal class AutomationTexts(
    private val context: Context,
    private val formatters: UiFormatters,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: Long = System.currentTimeMillis(),
) {
    fun text(result: AutomationResult): String = when (result) {
        is AutomationResult.GroupChanged -> context.getString(
            if (result.enabled) R.string.widget_msg_group_on else R.string.widget_msg_group_off,
            result.name,
        )
        is AutomationResult.AllAlarmsChanged -> when {
            result.count == 0 && result.enabled -> context.getString(R.string.widget_msg_none_to_turn_on)
            result.count == 0 -> context.getString(R.string.widget_msg_all_already_off)
            // Counts in the user's numerals, like the times in the other messages.
            result.enabled -> formatters.time.localize(context.resources.getQuantityString(R.plurals.widget_msg_alarms_turned_on, result.count, result.count))
            else -> formatters.time.localize(context.resources.getQuantityString(R.plurals.widget_msg_alarms_turned_off, result.count, result.count))
        }
        is AutomationResult.NapStarted -> context.getString(R.string.widget_msg_nap_started, formatters.time.time(result.ringsAt, zone))
        is AutomationResult.Skipped -> {
            val at = result.occurrenceAt?.let { formatters.time.dayAndTime(it, zone, now) } ?: formatters.time.time(result.time)
            context.getString(if (result.turnedOff) R.string.widget_msg_one_time_off else R.string.widget_msg_skipped, at)
        }
        is AutomationResult.Failed -> context.getString(
            when (result.error) {
                AutomationError.GROUP_NOT_FOUND -> R.string.widget_msg_group_not_found
                AutomationError.ALARM_NOT_FOUND -> R.string.widget_msg_alarm_not_found
                AutomationError.ALARM_OFF -> R.string.widget_msg_alarm_off
                AutomationError.NOTHING_TO_SKIP -> R.string.widget_msg_nothing_to_skip
                AutomationError.INVALID_REQUEST -> R.string.widget_msg_invalid_automation
                AutomationError.FAILED -> R.string.widget_msg_failed
            },
        )
    }
}
