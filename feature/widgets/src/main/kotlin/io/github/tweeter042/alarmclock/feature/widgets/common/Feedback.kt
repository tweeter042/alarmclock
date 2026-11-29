package io.github.tweeter042.alarmclock.feature.widgets.common

import android.app.Activity
import android.app.VoiceInteractor
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.UserManager
import android.widget.Toast
import androidx.core.net.toUri
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Short confirmations for actions that run without a screen (automation, AlarmClock intents, tiles). */
internal object Feedback {

    fun toast(context: Context, text: String?) {
        if (text.isNullOrBlank()) return
        runCatching { Toast.makeText(context.applicationContext, text, Toast.LENGTH_SHORT).show() }
            .onFailure { WidgetLog.w("Toast failed", it) }
    }

    /**
     * Reports to the voice assistant when [activity] was started in voice interaction mode
     * (Google Assistant); otherwise shows [text] as a toast.
     */
    fun report(activity: Activity, success: Boolean, text: String?) {
        val voice = runCatching { if (activity.isVoiceInteraction) activity.voiceInteractor else null }.getOrNull()
        if (voice != null) {
            val prompt = text?.let { VoiceInteractor.Prompt(it) }
            val request = if (success) VoiceInteractor.CompleteVoiceRequest(prompt, null) else VoiceInteractor.AbortVoiceRequest(prompt, null)
            if (runCatching { voice.submitRequest(request) }.getOrDefault(false)) return
        }
        toast(activity, text)
    }

    /** Starts [intent] from [activity]; false if nothing can open it. */
    fun start(activity: Activity, intent: Intent): Boolean = try {
        activity.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        WidgetLog.w("No activity for ${intent.component?.className ?: intent.action}", e)
        false
    } catch (e: SecurityException) {
        WidgetLog.w("Not allowed to start ${intent.component?.className ?: intent.action}", e)
        false
    }
}

/** Formatters for text shown outside Compose, in the app language and the user's region settings. */
internal suspend fun AppGraph.formatters(context: Context): UiFormatters {
    val region = try {
        withTimeoutOrNull(SETTINGS_WAIT_MILLIS) { settings.current().region } ?: RegionSettings()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        WidgetLog.w("Settings unavailable; default formats", e)
        RegionSettings()
    }
    return UiFormatters.from(context, region)
}

private const val SETTINGS_WAIT_MILLIS = 2_000L

/** True once the user has unlocked the device after boot (credential-encrypted storage is available). */
internal fun Context.isUserUnlocked(): Boolean =
    runCatching { getSystemService(UserManager::class.java)?.isUserUnlocked }.getOrNull() ?: true

/**
 * Runs [block] off the main thread while the broadcast stays alive (goAsync), bounded so the
 * receiver always finishes in time.
 */
internal fun BroadcastReceiver.runAsync(graph: AppGraph, budgetMillis: Long = RECEIVER_BUDGET_MILLIS, block: suspend () -> Unit) {
    val pending = goAsync()
    graph.appScope.launch {
        try {
            withTimeoutOrNull(budgetMillis) { block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WidgetLog.e("Broadcast work failed", e)
        } finally {
            pending.finish()
        }
    }
}

private const val RECEIVER_BUDGET_MILLIS = 9_000L

/** Title of a ringtone the app can read, else null (an unreadable sound would not play at ring time either). */
internal suspend fun readableRingtoneTitle(context: Context, uri: String, fallbackTitle: String): String? = withContext(Dispatchers.IO) {
    try {
        val parsed = uri.toUri()
        val readable = context.contentResolver.openAssetFileDescriptor(parsed, "r")?.use { true } ?: false
        if (!readable) return@withContext null
        RingtoneManager.getRingtone(context, parsed)?.getTitle(context)?.takeIf { it.isNotBlank() } ?: fallbackTitle
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        WidgetLog.w("Ringtone not readable", e)
        null
    }
}
