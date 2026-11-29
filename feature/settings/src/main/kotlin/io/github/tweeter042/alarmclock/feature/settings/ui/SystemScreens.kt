package io.github.tweeter042.alarmclock.feature.settings.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri

private const val TAG = "AlarmClock/Settings"

/**
 * Opens system settings screens. Candidates are tried in order (Samsung screens first, Android
 * fallbacks last) until one starts; `ActivityNotFoundException` and `SecurityException` (a
 * Samsung screen that is not exported on this One UI version) move on to the next candidate.
 *
 * Intents without `FLAG_ACTIVITY_NEW_TASK` are started for a result (Android requires that for
 * the "unused app restrictions" screen); [onReturn] runs when such a screen closes.
 */
@Stable
internal class SystemScreens(
    private val context: Context,
    private val launcher: ActivityResultLauncher<Intent>?,
) {
    /** Starts the first candidate that works. Returns false if none could be opened. */
    fun open(candidates: List<Intent>): Boolean {
        for (intent in candidates) {
            try {
                val resultLauncher = launcher
                if (resultLauncher != null && intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK == 0) {
                    resultLauncher.launch(intent)
                } else {
                    context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                return true
            } catch (e: ActivityNotFoundException) {
                Log.i(TAG, "Settings screen not available: ${intent.component?.className ?: intent.action}")
            } catch (e: SecurityException) {
                Log.i(TAG, "Settings screen not allowed: ${intent.component?.className ?: intent.action}")
            }
        }
        return false
    }

    /** A web page in the browser. */
    fun openUrl(url: String): Boolean = open(listOf(Intent(Intent.ACTION_VIEW, url.toUri())))

    /** Settings › Apps › Alarm Clock. */
    fun appDetails(): Boolean = open(
        listOf(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)), Intent(Settings.ACTION_SETTINGS)),
    )
}

@Composable
internal fun rememberSystemScreens(onReturn: () -> Unit = {}): SystemScreens {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onReturn)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { latest() }
    return remember(context, launcher) { SystemScreens(context, launcher) }
}
