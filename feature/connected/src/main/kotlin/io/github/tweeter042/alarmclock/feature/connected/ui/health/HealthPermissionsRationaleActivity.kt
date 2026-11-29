package io.github.tweeter042.alarmclock.feature.connected.ui.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.ui.AlarmClockAppRoot
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ButtonRow
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ConnectedScaffold
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Group
import io.github.tweeter042.alarmclock.feature.connected.ui.common.InfoCard
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Steps

/**
 * The privacy explanation Health Connect shows from its permission screen
 * (`androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE`, and on Android 14+ the
 * `VIEW_PERMISSION_USAGE` activity-alias with category `HEALTH_PERMISSIONS`).
 */
class HealthPermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AlarmClockAppRoot(appGraph()) { HealthPrivacyScreen(onClose = ::finish) }
        }
    }
}

@Composable
internal fun HealthPrivacyScreen(onClose: () -> Unit) {
    ConnectedScaffold(title = stringResource(R.string.conn_health_privacy_screen_title), onBack = onClose) {
        item(key = "summary") {
            InfoCard(
                title = stringResource(R.string.conn_health_privacy_title),
                body = stringResource(R.string.conn_health_privacy_body),
                icon = AppIcons.Shield,
                variant = AppCardVariant.Emphasis,
            )
        }
        item(key = "details") {
            Group(title = stringResource(R.string.conn_health_privacy_section)) {
                Steps(
                    listOf(
                        stringResource(R.string.conn_health_privacy_what),
                        stringResource(R.string.conn_health_privacy_why),
                        stringResource(R.string.conn_health_privacy_where),
                        stringResource(R.string.conn_health_privacy_revoke),
                    ),
                )
                ButtonRow { AppButton(text = stringResource(R.string.conn_close), onClick = onClose) }
            }
        }
    }
}
