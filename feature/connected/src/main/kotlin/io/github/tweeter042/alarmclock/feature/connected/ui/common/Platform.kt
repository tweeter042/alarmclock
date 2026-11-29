package io.github.tweeter042.alarmclock.feature.connected.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import io.github.tweeter042.alarmclock.core.ui.component.ErrorState
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog

/** Opens [url] in the browser (or the app that handles it). False if nothing can. */
internal fun Context.openExternal(url: String): Boolean = startSafely(Intent(Intent.ACTION_VIEW, url.toUri()))

/** Starts [intent] from a screen; false (logged) if no app handles it. */
internal fun Context.startSafely(intent: Intent?): Boolean {
    if (intent == null) return false
    return try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        ConnLog.w(ConnLog.HOOKS, "No app for ${intent.action}", e)
        false
    } catch (e: SecurityException) {
        ConnLog.w(ConnLog.HOOKS, "Not allowed to open ${intent.action}", e)
        false
    }
}

/** Shown if the app was built without this module's real services (e.g. a stand-in graph). */
@Composable
internal fun UnavailableScreen(title: String, onBack: () -> Unit) {
    ConnectedScaffold(title = title, onBack = onBack) {
        item {
            ErrorState(
                title = stringResource(R.string.conn_unavailable_title),
                message = stringResource(R.string.conn_unavailable_body),
            )
        }
    }
}
