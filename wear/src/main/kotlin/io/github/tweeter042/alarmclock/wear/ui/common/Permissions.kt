package io.github.tweeter042.alarmclock.wear.ui.common

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.tweeter042.alarmclock.wear.smartwake.SmartWakePermissions

/** Which of the app's runtime permissions are granted (re-read whenever the screen resumes). */
data class WatchPermissions(
    val notifications: Boolean,
    val motion: Boolean,
    val heartRate: Boolean,
    val heartRateInBackground: Boolean,
) {
    val sensors: Boolean get() = motion && heartRate

    companion object {
        fun of(context: Context): WatchPermissions = WatchPermissions(
            notifications = granted(context, Manifest.permission.POST_NOTIFICATIONS),
            motion = granted(context, Manifest.permission.ACTIVITY_RECOGNITION),
            heartRate = SmartWakePermissions.heartRateGranted(context),
            heartRateInBackground = SmartWakePermissions.backgroundGranted(context),
        )

        private fun granted(context: Context, permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}

/** Permission state plus launchers for the requests the app makes in-app. */
class PermissionRequests(
    val state: WatchPermissions,
    val requestNotifications: () -> Unit,
    val requestSensors: () -> Unit,
    val requestBackgroundHeartRate: () -> Unit,
)

@Composable
fun rememberPermissionRequests(): PermissionRequests {
    val context = LocalContext.current
    var generation by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        generation++
        onPauseOrDispose { }
    }
    val state = remember(generation) { WatchPermissions.of(context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { generation++ }
    return PermissionRequests(
        state = state,
        requestNotifications = { launcher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) },
        requestSensors = { launcher.launch(SmartWakePermissions.foreground) },
        requestBackgroundHeartRate = { launcher.launch(arrayOf(SmartWakePermissions.heartRateInBackground)) },
    )
}
