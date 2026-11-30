package io.github.tweeter042.alarmclock.feature.connected

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class ConnectedNotifierTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val notifier = ConnectedNotifier(context)
    private val manager = context.getSystemService(NotificationManager::class.java)

    @Before
    fun allowNotifications() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun PendingIntent.route(): String? = shadowOf(this).savedIntent.getStringExtra(MainIntents.EXTRA_OPEN_ROUTE)

    @Test
    fun `a lights or scene notice opens the SmartThings screen`() {
        notifier.showFailure(ConnectedNotifier.Failure.SCENE, SmartThingsException(SmartThingsException.Kind.UNAUTHORIZED, 401))
        notifier.showFailure(ConnectedNotifier.Failure.SUNRISE_LIGHTS, IllegalStateException("network"))

        val notifications = shadowOf(manager).allNotifications
        assertEquals(2, notifications.size)
        notifications.forEach { notification ->
            assertEquals(ConnectedNotifier.CHANNEL_SMART_HOME, notification.channelId)
            assertEquals(MainIntents.ROUTE_SMARTTHINGS, notification.contentIntent.route())
            assertEquals(MainIntents.MAIN_ACTIVITY_CLASS, shadowOf(notification.contentIntent).savedIntent.component?.className)
        }
        assertNotNull(shadowOf(manager).getNotification(ConnectedNotifier.failureId(ConnectedNotifier.Failure.SCENE)))
    }

    @Test
    fun `the sunrise notification still opens the app where it was`() {
        notifier.showFailure(ConnectedNotifier.Failure.SCENE, SmartThingsException(SmartThingsException.Kind.NETWORK))
        val stop = PendingIntent.getBroadcast(context, 1, android.content.Intent("stop"), PendingIntent.FLAG_IMMUTABLE)
        val sunrise = notifier.sunrise(occurrenceAt = 1_800_000_000_000L, lights = 2, region = RegionSettings(), stopIntent = stop)
        // Its own PendingIntent: the notice's route did not leak into it.
        assertNull(sunrise.contentIntent.route())
        assertEquals(MainIntents.ROUTE_SMARTTHINGS, shadowOf(manager).allNotifications.single().contentIntent.route())
    }

    @Test
    fun `a bedtime lights notice does not talk about an alarm that rang`() {
        notifier.showFailure(ConnectedNotifier.Failure.BEDTIME_LIGHTS, SmartThingsException(SmartThingsException.Kind.NETWORK))
        val notice = shadowOf(manager).getNotification(ConnectedNotifier.failureId(ConnectedNotifier.Failure.BEDTIME_LIGHTS))
        assertEquals("Lights didn't dim for bedtime", shadowOf(notice).contentTitle.toString())
        assertEquals(
            "Couldn't reach SmartThings. Check your internet connection. Your alarms are not affected.",
            shadowOf(notice).contentText.toString(),
        )
        assertEquals(MainIntents.ROUTE_SMARTTHINGS, notice.contentIntent.route())
        // Its own id: it never replaces a sunrise or scene notice.
        assertEquals(
            3,
            ConnectedNotifier.Failure.entries.map(ConnectedNotifier::failureId).toSet().size,
        )
    }

    @Test
    fun `the dimming notification can stop it and opens the app`() {
        val stop = PendingIntent.getBroadcast(context, 1, android.content.Intent("stop"), PendingIntent.FLAG_IMMUTABLE)
        val dimming = notifier.dimming(stop)
        assertEquals(ConnectedNotifier.CHANNEL_SUNRISE, dimming.channelId)
        assertEquals("Bedtime lights", shadowOf(dimming).contentTitle.toString())
        assertEquals(stop, dimming.actions.single().actionIntent)
        assertNull(dimming.contentIntent.route())
    }
}
