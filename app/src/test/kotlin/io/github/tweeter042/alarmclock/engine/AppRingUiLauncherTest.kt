package io.github.tweeter042.alarmclock.engine

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.util.TypedValue
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.MainActivity
import io.github.tweeter042.alarmclock.TestApplication
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmEditRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.ringing.RingActivity
import io.github.tweeter042.alarmclock.feature.ringing.RingScreens
import io.github.tweeter042.alarmclock.feature.ringing.SunriseActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import io.github.tweeter042.alarmclock.core.alarm.R as EngineR
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/** The screens the engine opens and the icon its notifications show. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestApplication::class)
class AppRingUiLauncherTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Suppress("DEPRECATION")
    private fun resolve(intent: Intent): ActivityInfo {
        val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        assertNotNull("${intent.component} must resolve", resolved)
        return resolved!!.activityInfo
    }

    @Test
    fun theRingScreenIsAnExplicitIntentToTheRingActivity() {
        val intent = AppRingUiLauncher.ringScreenIntent(context, "ring-1")

        assertEquals(context.packageName, intent.component?.packageName)
        assertEquals(RingActivity::class.java.name, intent.component?.className)
        assertEquals("ring-1", intent.getStringExtra(RingScreens.EXTRA_RING_ID))
        // Distinct per ring, so the PendingIntents of two rings never share extras.
        assertNotEquals(intent.identifier, AppRingUiLauncher.ringScreenIntent(context, "ring-2").identifier)
        val activity = resolve(intent)
        assertTrue("rings before the first unlock", activity.directBootAware)
        assertFalse("only this app opens it", activity.exported)
    }

    @Test
    fun theSunriseIsAnExplicitIntentToTheSunriseActivity() {
        val intent = AppRingUiLauncher.sunriseIntent(context, alarmId = 5L, occurrenceAt = 1_234L)

        assertEquals(context.packageName, intent.component?.packageName)
        assertEquals(SunriseActivity::class.java.name, intent.component?.className)
        assertEquals(5L, intent.getLongExtra(RingScreens.EXTRA_ALARM_ID, 0L))
        assertEquals(1_234L, intent.getLongExtra(RingScreens.EXTRA_OCCURRENCE_AT, 0L))
        val activity = resolve(intent)
        assertTrue(activity.directBootAware)
        assertFalse(activity.exported)
    }

    @Test
    fun theAppAndTheEditorOpenTheMainActivity() {
        val main = AppRingUiLauncher.mainIntent(context)
        val editor = AppRingUiLauncher.alarmEditorIntent(context, alarmId = 7L)

        listOf(main, editor).forEach { intent ->
            assertEquals(MainActivity::class.java.name, intent.component?.className)
            assertEquals(MainActivity::class.java.name, resolve(intent).name)
        }
        assertNull(MainIntents.destinationOf(main))
        assertEquals(AlarmEditRoute(alarmId = 7L), MainIntents.destinationOf(editor))
    }

    @Test
    fun theEngineNotificationsShowTheDesignSystemIcon() {
        // core:alarm cannot use the design system; the app points its icon at the shared one.
        val value = TypedValue()
        context.resources.getValue(EngineR.drawable.engine_ic_notification, value, false)
        assertEquals(TypedValue.TYPE_REFERENCE, value.type)
        assertEquals(DsR.drawable.ds_ic_notification, value.data)
    }
}
