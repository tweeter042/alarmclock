package io.github.tweeter042.alarmclock.startup

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.TestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The start-up that needs the unlocked phone: at once, or once at the first unlock (Direct Boot). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestApplication::class)
class UnlockedStartupTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val users get() = shadowOf(app.getSystemService(UserManager::class.java))

    private fun unlockReceivers() = shadowOf(app).registeredReceivers.filter { it.intentFilter.hasAction(Intent.ACTION_USER_UNLOCKED) }

    private fun broadcastUnlock() {
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun anUnlockedStartRunsAtOnceWithoutAReceiver() {
        users.setUserUnlocked(true)
        var runs = 0
        val startup = UnlockedStartup(app) { runs++ }

        startup.start()

        assertEquals(1, runs)
        assertTrue(startup.hasRun)
        assertFalse(startup.isWaiting)
        assertTrue("nothing waits for an unlock", unlockReceivers().isEmpty())
        startup.start()
        broadcastUnlock()
        assertEquals("never twice", 1, runs)
    }

    @Test
    fun aLockedStartRunsOnceAtTheFirstUnlockAndUnregisters() {
        users.setUserUnlocked(false)
        var runs = 0
        val startup = UnlockedStartup(app) { runs++ }

        startup.start()

        assertEquals("nothing before the unlock", 0, runs)
        assertTrue(startup.isWaiting)
        assertEquals(1, unlockReceivers().size)

        users.setUserUnlocked(true)
        broadcastUnlock()

        assertEquals(1, runs)
        assertTrue(startup.hasRun)
        assertFalse(startup.isWaiting)
        assertTrue("the receiver unregistered itself", unlockReceivers().isEmpty())

        broadcastUnlock()
        startup.start()
        assertEquals("never twice", 1, runs)
    }

    @Test
    fun otherBroadcastsDoNotRunIt() {
        users.setUserUnlocked(false)
        var runs = 0
        val startup = UnlockedStartup(app) { runs++ }
        startup.start()
        startup.start()

        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0, runs)
        assertEquals("a second start registers no second receiver", 1, unlockReceivers().size)
    }

    @Test
    fun aFailureAtTheUnlockNeverEscapesTheReceiver() {
        // An alarm may be ringing in this process when the phone is unlocked.
        users.setUserUnlocked(false)
        var runs = 0
        val startup = UnlockedStartup(app) {
            runs++
            throw IllegalStateException("WorkManager could not start")
        }
        startup.start()
        users.setUserUnlocked(true)

        broadcastUnlock()

        assertEquals(1, runs)
        assertTrue(startup.hasRun)
        assertTrue(unlockReceivers().isEmpty())
        broadcastUnlock()
        assertEquals("not retried", 1, runs)
    }

    @Test
    fun anUnlockWhileRegisteringIsNotMissed() {
        // Locked at the first check, unlocked by the time the receiver is registered: the
        // (not sticky) broadcast was already sent, so the second check runs it.
        val answers = ArrayDeque(listOf(false, true))
        var runs = 0
        val startup = UnlockedStartup(app, isUnlocked = { answers.removeFirstOrNull() ?: true }) { runs++ }

        startup.start()

        assertEquals(1, runs)
        assertFalse(startup.isWaiting)
        assertTrue(unlockReceivers().isEmpty())
        broadcastUnlock()
        assertEquals("the late broadcast does not run it again", 1, runs)
    }
}
