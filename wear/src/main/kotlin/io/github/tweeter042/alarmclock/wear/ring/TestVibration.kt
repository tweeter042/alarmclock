package io.github.tweeter042.alarmclock.wear.ring

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeText
import io.github.tweeter042.alarmclock.shared.wear.WearTestVibration
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.ongoing.WatchNotifications
import io.github.tweeter042.alarmclock.wear.ui.WearAppRoot
import io.github.tweeter042.alarmclock.wear.ui.format.WatchText
import io.github.tweeter042.alarmclock.wear.ui.theme.WatchLocale
import io.github.tweeter042.alarmclock.wear.watchGraph
import kotlinx.coroutines.delay

/**
 * "Test vibration on watch" (MSG_TEST_VIBRATION): the alarm vibration (USAGE_ALARM, so it is felt
 * like a real alarm) for a few seconds, and a notification whose full-screen intent shows
 * [TestVibrationActivity] for as long. Nothing rings and nothing is stored; both end by themselves.
 */
class TestVibration(context: Context) {
    private val appContext = context.applicationContext ?: context
    private val vibrator by lazy { WatchVibrator(appContext) }

    fun play(test: WearTestVibration, language: String) {
        val duration = test.safeDurationMillis
        vibrator.playFor(test.vibration, duration)
        notify(test, language, duration)
    }

    @SuppressLint("MissingPermission")
    private fun notify(test: WearTestVibration, language: String, duration: Long) {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            WatchLog.ring.i("Notifications not allowed: test vibration without its screen")
            return
        }
        val context = WatchLocale.localized(appContext, language)
        val title = WatchText(context).testTitle(test.label)
        val screen = PendingIntent.getActivity(
            appContext,
            REQUEST_SCREEN,
            TestVibrationActivity.intent(appContext, title, SystemClock.elapsedRealtime() + duration),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, WatchNotifications.CHANNEL_RING)
            .setSmallIcon(R.drawable.wear_ic_notification)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.wear_test_body))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(duration + SCREEN_MARGIN_MILLIS)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .build()
        runCatching { NotificationManagerCompat.from(appContext).notify(WatchNotifications.ID_TEST, notification) }
            .onFailure { WatchLog.ring.w("Test vibration notification not shown", it) }
    }

    companion object {
        private const val REQUEST_SCREEN = 53

        /** The notification and screen stay a moment longer than the buzz. */
        const val SCREEN_MARGIN_MILLIS = 1_500L

        /** Stop pressed: end the buzz (unless an alarm took over meanwhile) and the notification. */
        fun stop(context: Context) {
            val ringing = runCatching { context.watchGraph().latest()?.rings?.anyRinging == true }.getOrDefault(true)
            if (!ringing) WatchVibrator(context).stop()
            NotificationManagerCompat.from(context).cancel(WatchNotifications.ID_TEST)
        }
    }
}

/** The brief "Test vibration" screen (shown over the watch face; closes by itself). */
class TestVibrationActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val graph = watchGraph()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val until = intent.getLongExtra(EXTRA_UNTIL_ELAPSED, 0L)
        setContent {
            WearAppRoot(graph) {
                LaunchedEffect(until) {
                    delay((until - SystemClock.elapsedRealtime()).coerceIn(0L, WearTestVibration.MAX_DURATION_MILLIS) + TestVibration.SCREEN_MARGIN_MILLIS)
                    finish()
                }
                AppScaffold(timeText = { TimeText() }) {
                    TestVibrationScreen(
                        title = title,
                        onStop = {
                            TestVibration.stop(this@TestVibrationActivity)
                            finish()
                        },
                    )
                }
            }
        }
    }

    companion object {
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_UNTIL_ELAPSED = "until_elapsed"

        /** For the notification's PendingIntents (its own task: see taskAffinity in the manifest). */
        fun intent(context: Context, title: String, untilElapsed: Long): Intent = Intent(context, TestVibrationActivity::class.java)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_UNTIL_ELAPSED, untilElapsed)
    }
}
