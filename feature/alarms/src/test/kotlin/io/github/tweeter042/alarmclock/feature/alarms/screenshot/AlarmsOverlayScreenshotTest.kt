package io.github.tweeter042.alarmclock.feature.alarms.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.tweeter042.alarmclock.core.model.alarm.PlaylistItem
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.groups.GroupEditContent
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmActionsContent
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmListMenuContent
import io.github.tweeter042.alarmclock.feature.alarms.list.NapContent
import io.github.tweeter042.alarmclock.feature.alarms.list.alarmActionsTitle
import io.github.tweeter042.alarmclock.feature.alarms.sound.SoundGrants
import io.github.tweeter042.alarmclock.feature.alarms.sound.SoundPickerSheet
import io.github.tweeter042.alarmclock.feature.alarms.testing.SampleData
import io.github.tweeter042.alarmclock.feature.alarms.testing.ScreenshotHost
import io.github.tweeter042.alarmclock.feature.alarms.testing.SheetFrame
import io.github.tweeter042.alarmclock.feature.alarms.testing.TestTime
import io.github.tweeter042.alarmclock.feature.alarms.ui.GroupChooserContent
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.TimeZone

/**
 * Bottom sheets in Minimal, Brutal and Neon. The sound picker is a full-height sheet and is
 * captured as the real sheet window; the shorter sheets are captured as their bodies in a
 * [SheetFrame] (Robolectric cannot composite wrap-content sheet windows).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AlarmsOverlayScreenshotTest(private val themeId: ThemeId, private val dark: Boolean) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} dark={1}")
        fun variants(): List<Array<Any>> = listOf(
            arrayOf(ThemeId.MINIMAL, false),
            arrayOf(ThemeId.BRUTAL, false),
            arrayOf(ThemeId.NEON, true),
        )
    }

    @get:Rule
    val compose = createComposeRule()

    private val slug = themeId.name.lowercase(Locale.ROOT) + if (dark) "_dark" else "_light"
    private val settings: AppSettings get() = SampleData.settings(themeId, use24h = true)

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(TestTime.ZONE))
    }

    /** A sheet body in a [SheetFrame], captured from the compose root. */
    private fun frame(name: String, title: @Composable () -> String?, content: @Composable () -> Unit) {
        compose.setContent { ScreenshotHost(settings, dark) { SheetFrame(title()) { content() } } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$OUT/alarms_${name}_$slug.png")
    }

    /** Lets the sheet's slide-in finish (sheets live in their own window). */
    private fun settle() {
        repeat(3) {
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
        }
    }

    @Test
    fun soundPicker() {
        compose.setContent {
            ScreenshotHost(settings, dark) {
                SoundPickerSheet(sound = SoundConfig(source = SoundSource.BuiltIn("marimba"), volumePercent = 70), onSoundChange = {}, onDismiss = {})
            }
        }
        settle()
        captureScreenRoboImage("$OUT/alarms_sheet_sound_$slug.png")
    }

    @Test
    fun soundPickerPlaylist() {
        val sound = SoundConfig(
            source = SoundSource.Playlist(listOf(PlaylistItem("content://a/1", "Morning Song"), PlaylistItem("content://a/2", "Rain on the Roof")), shuffle = true),
        )
        compose.setContent { ScreenshotHost(settings, dark) { SoundPickerSheet(sound = sound, onSoundChange = {}, onDismiss = {}) } }
        settle()
        compose.onNodeWithText("Playlist", useUnmergedTree = true).performScrollTo().performClick()
        settle()
        captureScreenRoboImage("$OUT/alarms_sheet_playlist_$slug.png")
    }

    @Test
    fun soundPickerPlaylistFull() {
        val songs = (1..SoundGrants.PLAYLIST_MAX).map { PlaylistItem("content://a/$it", "Song $it") }
        val sound = SoundConfig(source = SoundSource.Playlist(songs, shuffle = true))
        compose.setContent { ScreenshotHost(settings, dark) { SoundPickerSheet(sound = sound, onSoundChange = {}, onDismiss = {}) } }
        settle()
        compose.onNodeWithText("Playlist", useUnmergedTree = true).performScrollTo().performClick()
        settle()
        // A full playlist says so and takes no more songs.
        compose.onNodeWithText("A playlist holds up to 100 songs.").assertExists()
        compose.onNodeWithText("Add songs", ignoreCase = true).performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        settle()
        captureScreenRoboImage("$OUT/alarms_sheet_playlist_full_$slug.png")
    }

    @Test
    fun soundPickerSpotify() {
        val sound = SoundConfig(source = SoundSource.Spotify("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", "Morning Acoustic"))
        compose.setContent { ScreenshotHost(settings, dark) { SoundPickerSheet(sound = sound, onSoundChange = {}, onDismiss = {}) } }
        settle()
        compose.onNodeWithText("Spotify", useUnmergedTree = true).performScrollTo().performClick()
        settle()
        captureScreenRoboImage("$OUT/alarms_sheet_spotify_$slug.png")
    }

    @Test
    fun napSheet() = frame("sheet_nap", { stringResource(R.string.alarms_nap_title) }) { NapContent(onStart = {}) }

    @Test
    fun napSheetCustom() = frame("sheet_nap_custom", { stringResource(R.string.alarms_nap_title) }) {
        NapContent(onStart = {}, initialCustom = true)
    }

    @Test
    fun actionsSheet() = frame("sheet_actions", { alarmActionsTitle(SampleData.medicine) }) {
        AlarmActionsContent(
            alarm = SampleData.medicine,
            // The 13:00 alarm's next ring: tomorrow at 13:00.
            nextOccurrence = TestTime.NOW.plusDays(1).withHour(13).withMinute(0).toInstant().toEpochMilli(),
            onEdit = {},
            onSkip = {},
            onUnskip = {},
            onDuplicate = {},
            onTest = {},
            onDelete = {},
        )
    }

    @Test
    fun menuSheet() = frame("sheet_menu", { stringResource(R.string.alarms_menu_title) }) {
        AlarmListMenuContent(onEnableAll = {}, onDisableAll = {}, onSelect = {}, onGroups = {})
    }

    @Test
    fun moveSheet() = frame("sheet_move", { stringResource(R.string.alarms_move_title) }) {
        GroupChooserContent(
            groups = SampleData.groups,
            alarmCounts = mapOf(1L to 2, 2L to 1),
            selectedId = null,
            showSelection = false,
            noneLabel = stringResource(R.string.alarms_move_none),
            newGroupLabel = stringResource(R.string.alarms_move_new),
            createLabel = stringResource(R.string.alarms_move_create),
            onPick = {},
            onCreate = {},
        )
    }

    @Test
    fun groupSheet() = frame("sheet_group", { stringResource(R.string.alarms_groups_new) }) {
        GroupEditContent(name = "Night shift", colorIndex = 1, onNameChange = {}, onColorChange = {}, onSave = {}, onCancel = {})
    }
}
