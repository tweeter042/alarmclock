package io.github.tweeter042.alarmclock.feature.missions.screenshot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.missions.logic.MathProblemGenerator
import io.github.tweeter042.alarmclock.feature.missions.logic.MemorySequenceGenerator
import io.github.tweeter042.alarmclock.feature.missions.logic.MemorySpec
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.EditorEnvironment
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.EditorFixes
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.MissionsEditorContent
import io.github.tweeter042.alarmclock.feature.missions.ui.handwriting.InkModelStatus
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MathMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MathMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MemoryMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MemoryMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MissionBody
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.random.Random

/** The math keypad, the memory board, the safety escape and the editor in every design language. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AllThemesScreenshotTest(private val themeId: ThemeId) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes(): List<Array<Any>> = ThemeId.entries.map { arrayOf(it) }
    }

    private val dark = !ThemeCatalog.theme(themeId).supportsLight
    private val slug = themeId.name.lowercase(Locale.ROOT)

    @Test
    fun keyScreens() {
        capture("theme_${slug}_math", themeId, dark) {
            val state = remember { MathMissionState(MissionDifficulty.HARD, 3, MathProblemGenerator(Random(31)), solved = 1).apply { "37".forEach(::type) } }
            MathMissionContent(state, NoEvents)
        }
        capture("theme_${slug}_memory", themeId, dark) {
            val state = remember {
                MemoryMissionState(MemorySpec.of(MissionDifficulty.MEDIUM), 3, MemorySequenceGenerator(Random(6))).apply { litCell = attempt.sequence[0] }
            }
            MemoryMissionContent(state, onTap = {}, onReplay = {})
        }
        // The safety escape (camera permission off): its label must fit in every theme.
        capture("theme_${slug}_escape", themeId, dark) {
            MissionBody(MissionConfig(MissionType.BARCODE), MissionDifficulty.MEDIUM, NoEvents)
        }
        capture("theme_${slug}_editor", themeId, dark) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(AppTheme.spacing.screen)) {
                MissionsEditorContent(
                    sampleMissions, sampleCodes, samplePhotos,
                    EditorEnvironment(cameraGranted = false, inkStatus = InkModelStatus.NOT_DOWNLOADED), EditorFixes(),
                    {}, {}, {}, {},
                )
            }
        }
    }
}
