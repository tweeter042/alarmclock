package io.github.tweeter042.alarmclock.feature.sleep.sounds

import android.app.Notification
import android.content.Intent
import android.media.AudioManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.core.model.settings.SleepSoundSettings
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.core.ui.navigation.SleepSoundsRoute
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.SleepChannels
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.sleep.testing.TestSleepApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestSleepApplication::class)
class SleepSoundServiceTest {
    private val app: TestSleepApplication = ApplicationProvider.getApplicationContext()
    private val audio = app.getSystemService(AudioManager::class.java)
    private lateinit var controller: ServiceController<SleepSoundService>

    @Before
    fun setUp() {
        app.graph = FakeAppGraph(settings = FakeSettingsRepository(AppSettings(sleepSounds = SleepSoundSettings(lastSound = SleepSound.FAN, volumePercent = 30, timerMinutes = 15))))
    }

    @After
    fun tearDown() {
        runCatching { controller.destroy() }
    }

    private fun start(intent: Intent): SleepSoundService.Controls {
        controller = Robolectric.buildService(SleepSoundService::class.java, intent).create().startCommand(0, 1)
        idle()
        return (controller.get().onBind(intent) as SleepSoundService.LocalBinder).controls
    }

    private fun idle(millis: Long = 0) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
    }

    /** The player notification as last updated (startForeground posts the first one, then it is replaced). */
    private fun foregroundNotification(): Notification? =
        shadowOf(app.getSystemService(android.app.NotificationManager::class.java)).getNotification(SleepChannels.ID_SOUNDS)
            ?: shadowOf(controller.get()).lastForegroundNotification

    @Test
    fun `play runs in the foreground with the timer and media controls`() {
        val before = System.currentTimeMillis()
        val controls = start(SleepSoundService.playIntent(app, PlayRequest(SleepSound.RAIN, 60, 30, 60)))
        val state = controls.state.value
        assertEquals(SoundStatus.PLAYING, state.status)
        assertEquals(SleepSound.RAIN, state.sound)
        assertEquals(60, state.volumePercent)
        val endsAt = assertNotNullAndGet(state.endsAt)
        assertTrue(endsAt - before in (30 * 60_000L - 5_000)..(30 * 60_000L + 5_000))

        val notification = assertNotNullAndGet(foregroundNotification())
        assertEquals(SleepChannels.SOUNDS, notification.channelId)
        assertEquals(listOf("Pause", "+15 min", "Stop"), notification.actions.map { it.title.toString() })
        assertEquals("Rain", notification.extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun `tapping the player notification opens the sleep sounds screen`() {
        start(SleepSoundService.playIntent(app, PlayRequest(SleepSound.RAIN, 60, 30, 60)))
        val notification = assertNotNullAndGet(foregroundNotification())
        val opened = shadowOf(notification.contentIntent).savedIntent
        assertEquals(MainIntents.MAIN_ACTIVITY_CLASS, opened.component?.className)
        assertEquals(MainIntents.ROUTE_SLEEP_SOUNDS, opened.getStringExtra(MainIntents.EXTRA_OPEN_ROUTE))
        assertEquals(SleepSoundsRoute, MainIntents.destinationOf(opened))
    }

    @Test
    fun `the reminder action plays the remembered sound`() {
        val controls = start(SleepSoundService.playLastIntent(app))
        idle(100)
        assertEquals(SoundStatus.PLAYING, controls.state.value.status)
        assertEquals(SleepSound.FAN, controls.state.value.sound)
        assertEquals(30, controls.state.value.volumePercent)
        assertEquals(15, controls.state.value.timerMinutes)
    }

    @Test
    fun `pause keeps the time left, extend adds 15 minutes, resume continues`() {
        val controls = start(SleepSoundService.playIntent(app, PlayRequest(SleepSound.OCEAN, 50, 30, 60)))
        controls.pause()
        idle(600)
        val paused = controls.state.value
        assertEquals(SoundStatus.PAUSED, paused.status)
        val left = assertNotNullAndGet(paused.remainingMillis)
        assertTrue(left in (29 * 60_000L)..(30 * 60_000L))
        controls.extend()
        assertEquals(left + 15 * 60_000L, controls.state.value.remainingMillis)
        controls.resume()
        idle()
        assertEquals(SoundStatus.PLAYING, controls.state.value.status)
        assertNull(controls.state.value.remainingMillis)
    }

    @Test
    fun `an alarm taking audio focus stops the sound`() {
        val controls = start(SleepSoundService.playIntent(app, PlayRequest(SleepSound.WHITE_NOISE, 50, 0, 60)))
        assertNull(controls.state.value.endsAt)
        val request = assertNotNullAndGet(shadowOf(audio).lastAudioFocusRequest)
        request.listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        idle(1_000)
        assertEquals(SoundStatus.IDLE, controls.state.value.status)
        assertTrue(shadowOf(controller.get()).isStoppedBySelf)
    }

    @Test
    fun `a short ducking request only lowers the sound`() {
        val controls = start(SleepSoundService.playIntent(app, PlayRequest(SleepSound.PINK_NOISE, 50, 30, 60)))
        shadowOf(audio).lastAudioFocusRequest!!.listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        idle(1_000)
        assertEquals(SoundStatus.PLAYING, controls.state.value.status)
    }

    @Test
    fun `the timer fades out and stops the service`() {
        val controls = start(SleepSoundService.playIntent(app, PlayRequest(SleepSound.BROWN_NOISE, 50, 15, 30)))
        idle(15 * 60_000L - 25_000L)
        assertTrue(controls.state.value.fadingOut)
        idle(30_000L)
        assertEquals(SoundStatus.IDLE, controls.state.value.status)
        assertTrue(shadowOf(controller.get()).isStoppedBySelf)
    }

    @Test
    fun `stop from the notification ends everything`() {
        val controls = start(SleepSoundService.playIntent(app, PlayRequest(SleepSound.FOREST_NIGHT, 50, 45, 60)))
        controller.withIntent(SleepSoundService.commandIntent(app, SleepSoundService.ACTION_STOP)).startCommand(0, 2)
        idle(1_000)
        assertEquals(SoundStatus.IDLE, controls.state.value.status)
        assertTrue(shadowOf(controller.get()).isStoppedBySelf)
        assertTrue(shadowOf(controller.get()).isForegroundStopped)
        assertNotNull(shadowOf(audio).lastAbandonedAudioFocusRequest)
    }

    private fun <T : Any> assertNotNullAndGet(value: T?): T {
        assertNotNull(value)
        return value!!
    }
}
