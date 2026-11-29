package io.github.tweeter042.alarmclock.feature.settings.reliability

import android.Manifest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.ReliabilityChecker
import io.github.tweeter042.alarmclock.core.ui.permission.PermissionPrompts
import io.github.tweeter042.alarmclock.core.ui.permission.appNotificationSettingsIntent
import io.github.tweeter042.alarmclock.core.ui.permission.rememberPermissionRequester
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.ui.rememberSystemScreens

/**
 * Opens what fixes a health item: the notification permission dialog, or the checker's settings
 * screens (most specific first). Returns false when nothing could be opened.
 */
@Stable
internal class HealthFixer(private val fixer: (HealthItemId) -> Boolean) {
    fun fix(id: HealthItemId): Boolean = fixer(id)
}

/**
 * A [HealthFixer] for this screen. [onChanged] runs when the user may have changed something
 * (permission answered, settings screen closed); screens also re-check on resume.
 */
@Composable
internal fun rememberHealthFixer(checker: ReliabilityChecker, onChanged: () -> Unit): HealthFixer {
    val context = LocalContext.current
    val changed by rememberUpdatedState(onChanged)
    val screens = rememberSystemScreens(onReturn = { changed() })
    val notifications = rememberPermissionRequester(
        permissions = listOf(Manifest.permission.POST_NOTIFICATIONS),
        settingsIntent = ::appNotificationSettingsIntent,
        onResult = { changed() },
    )
    PermissionPrompts(
        requester = notifications,
        rationaleTitle = stringResource(R.string.settings_health_notifications_title),
        rationaleMessage = stringResource(R.string.settings_health_notifications_why),
        icon = AppIcons.Notifications,
    )
    return remember(checker, context, screens, notifications) {
        HealthFixer { id ->
            val intents = { runCatching { checker.fixIntents(context, id) }.getOrDefault(emptyList()) }
            if (HealthCopy.of(id).action == HealthAction.REQUEST_NOTIFICATIONS && !notifications.isGranted) {
                notifications.request()
                true
            } else {
                screens.open(intents())
            }
        }
    }
}
