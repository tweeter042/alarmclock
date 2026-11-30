package io.github.tweeter042.alarmclock.shell

import android.app.Application
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.FakeSettingsRepository
import io.github.tweeter042.alarmclock.TestAppGraph
import io.github.tweeter042.alarmclock.TestApplication
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.ui.AlarmClockAppRoot
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsTestTags
import io.github.tweeter042.alarmclock.feature.ringing.RingActivity
import io.github.tweeter042.alarmclock.feature.ringing.RingScreens
import io.github.tweeter042.alarmclock.stub.NoOpAlarmEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/**
 * While an alarm or timer needs its ring screen, the shell shows "Ringing · … — Open" on every
 * tab: the way back to RingActivity, which is not in Recents. It goes away when the ring ends or is
 * snoozed, and a broken engine never takes the shell down with it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
class RingingBannerTest {

    @get:Rule
    val compose = createComposeRule()

    private val zone = ZoneId.of("Asia/Bangkok")

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
    }

    private val ring = MutableStateFlow<ActiveRing?>(null)

    private fun ring(
        state: RingState = RingState.RINGING,
        kind: RingKind = RingKind.ALARM,
        label: String = "Work",
        prompt: Boolean = false,
    ) = ActiveRing(
        ringId = "ring-7",
        kind = kind,
        sourceId = 1L,
        alarm = Alarm(id = 1L, label = label),
        occurrenceAt = LocalDate.of(2026, 11, 30).atTime(6, 30).atZone(zone).toInstant().toEpochMilli(),
        startedAt = 0L,
        state = state,
        awakePromptShowing = prompt,
    )

    private fun showShell(engine: AlarmEngine = NoOpAlarmEngine(ring = ring)) {
        val settings = AppSettings(
            region = RegionSettings(timeFormat = TimeFormatPref.H24),
            accessibility = AccessibilitySettings(reduceMotion = true),
            onboardingCompleted = true,
            lastSeenVersionCode = 1,
        )
        val graph = TestAppGraph(FakeSettingsRepository(settings), engine = engine)
        compose.setContent { AlarmClockAppRoot(graph) { AppShell(pendingDestination = null, onPendingHandled = {}) } }
        compose.waitForIdle()
    }

    @Test
    fun aRingingAlarmOffersItsRingScreen() {
        ring.value = ring()
        showShell()

        // One element for TalkBack: a button with a clear name and action.
        val banner = compose.onNodeWithContentDescription("Alarm ringing: Work")
            .assertIsDisplayed()
            .assert(hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        assertEquals("open the ring screen", banner.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick)?.label)
        banner.onChildren().assertCountEquals(0)
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()

        banner.performClick()
        val started = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        assertEquals(RingActivity::class.java.name, started.component?.className)
        assertEquals("ring-7", started.getStringExtra(RingScreens.EXTRA_RING_ID))
    }

    @Test
    fun itGoesAwayWhenTheRingIsSnoozedOrEnds() {
        ring.value = ring()
        showShell()
        compose.onNodeWithContentDescription("Alarm ringing: Work").assertIsDisplayed()

        ring.value = ring(state = RingState.SNOOZED)
        compose.waitForIdle()
        compose.onAllNodesWithContentDescription("Alarm ringing: Work").assertCountEquals(0)

        ring.value = ring(state = RingState.MISSION)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Alarm ringing: Work").assertIsDisplayed()

        ring.value = null
        compose.waitForIdle()
        compose.onAllNodesWithContentDescription("Alarm ringing: Work").assertCountEquals(0)
    }

    @Test
    fun timersTheAwakePromptAndAlarmsWithoutAName() {
        ring.value = ring(kind = RingKind.TIMER, label = "Pasta")
        showShell()
        compose.onNodeWithContentDescription("Timer is up: Pasta").assertIsDisplayed()

        ring.value = ring(label = "  ")
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Alarm ringing: 06:30").assertIsDisplayed()

        ring.value = ring(state = RingState.AWAKE_CHECK, prompt = true)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Awake check: Work").assertIsDisplayed()

        // An awake check that is not due yet has nothing on the ring screen.
        ring.value = ring(state = RingState.AWAKE_CHECK, prompt = false)
        compose.waitForIdle()
        compose.onAllNodesWithContentDescription("Awake check: Work").assertCountEquals(0)
    }

    @Test
    fun anEngineThatCannotBeReadShowsNoBanner() {
        // Only the banner's source fails; the screens' own engine calls work as usual.
        val broken = object : AlarmEngine by NoOpAlarmEngine(ring = MutableStateFlow(ring())) {
            override val activeRing: StateFlow<ActiveRing?> get() = throw IllegalStateException("engine unavailable")
        }
        showShell(engine = broken)
        compose.onNodeWithTag(AlarmsTestTags.LIST).assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Alarm ringing", substring = true).assertCountEquals(0)
    }
}
