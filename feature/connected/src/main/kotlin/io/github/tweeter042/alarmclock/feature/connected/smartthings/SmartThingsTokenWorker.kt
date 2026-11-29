package io.github.tweeter042.alarmclock.feature.connected.smartthings

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.tweeter042.alarmclock.core.model.repository.SecretStore
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsAuthMode
import io.github.tweeter042.alarmclock.feature.connected.connectedServices
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.catching

/**
 * Keeps an OAuth sign-in alive: refresh tokens expire when unused for a while, so every few days
 * (with network) the access token is refreshed even if no alarm used SmartThings. Personal access
 * tokens cannot be refreshed; nothing happens for them.
 */
class SmartThingsTokenWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val services = applicationContext.connectedServices() ?: return Result.success()
        val settings = services.smartThingsSettings()
        if (!settings.enabled || settings.authMode != SmartThingsAuthMode.OAUTH) return Result.success()
        if (services.secretsHave(SecretStore.SMARTTHINGS_REFRESH_TOKEN).not()) return Result.success()
        val refreshed = catching { services.smartThingsAuth.refreshNow() }
        val error = refreshed.exceptionOrNull() ?: return Result.success()
        ConnLog.w(ConnLog.SMART_THINGS, "Token keep-alive failed", error)
        // Expired sign-ins need the user; network problems are retried by WorkManager.
        return if ((error as? SmartThingsException)?.isAuthProblem == true) Result.success() else Result.retry()
    }

    companion object {
        const val NAME = "conn_smartthings_token_keepalive"
    }
}
