package io.github.tweeter042.alarmclock.feature.missions.screenshot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBackButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.MathProblemGenerator
import io.github.tweeter042.alarmclock.feature.missions.logic.MemorySequenceGenerator
import io.github.tweeter042.alarmclock.feature.missions.logic.MemorySpec
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionLanguage
import io.github.tweeter042.alarmclock.feature.missions.platform.InkLanguage
import io.github.tweeter042.alarmclock.feature.missions.support.CameraPlaceholder
import io.github.tweeter042.alarmclock.feature.missions.ui.assets.MissionAssetsContent
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.AddMissionSheetContent
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.EditorEnvironment
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.EditorFixes
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.MissionSettingsContent
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.MissionsEditorContent
import io.github.tweeter042.alarmclock.feature.missions.ui.handwriting.HandwritingModelsContent
import io.github.tweeter042.alarmclock.feature.missions.ui.handwriting.InkModelStatus
import io.github.tweeter042.alarmclock.feature.missions.ui.nameRes
import io.github.tweeter042.alarmclock.feature.missions.ui.preview.MissionPreviewContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.BarcodeMissionLayout
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.HandwritingMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.HandwritingMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MathMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MathMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MemoryMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MemoryMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MemoryPhase
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MissionBody
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.PhotoCheck
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.PhotoMissionLayout
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.ShakeMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.StepsMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.TypingMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.TypingMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.components.StuckBanner
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.random.Random

/**
 * Every mission screen and the editor in Minimal (light), Brutal (light) and Neon (dark).
 * PNGs go to build/screenshots-out/.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MissionScreenshotTest(private val themeId: ThemeId, private val dark: Boolean) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}_{1}")
        fun themes(): List<Array<Any>> = listOf(
            arrayOf(ThemeId.MINIMAL, false),
            arrayOf(ThemeId.BRUTAL, false),
            arrayOf(ThemeId.NEON, true),
        )
    }

    private val slug = themeId.name.lowercase(Locale.ROOT) + if (dark || !ThemeCatalog.theme(themeId).supportsLight) "_dark" else "_light"

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) =
        capture("${name}_$slug", themeId, dark, content = content)

    /** A bottom sheet with its [title], as the editor shows it. */
    private fun sheet(name: String, title: @androidx.compose.runtime.Composable () -> String, content: @androidx.compose.runtime.Composable () -> Unit) =
        captureSheet("${name}_$slug", themeId, dark, title) { content() }

    @Test
    fun math() {
        shot("mission_math") {
            val state = remember {
                MathMissionState(MissionDifficulty.HARD, total = 3, generator = MathProblemGenerator(Random(21)), solved = 1).apply {
                    "41".forEach(::type)
                }
            }
            MathMissionContent(state, NoEvents)
        }
        shot("mission_math_wrong") {
            val state = remember {
                MathMissionState(MissionDifficulty.EXPERT, total = 3, generator = MathProblemGenerator(Random(4))).apply {
                    "1".forEach(::type)
                    submit()
                }
            }
            MathMissionContent(state, NoEvents)
        }
    }

    @Test
    fun shakeAndSteps() {
        shot("mission_shake") { ShakeMissionContent(count = 12, total = 30, difficulty = MissionDifficulty.MEDIUM) }
        shot("mission_steps") { StepsMissionContent(steps = 47, total = 100, usingStepCounter = true) }
    }

    @Test
    fun memory() {
        shot("mission_memory_watch") {
            val state = remember {
                MemoryMissionState(MemorySpec.of(MissionDifficulty.MEDIUM), total = 3, generator = MemorySequenceGenerator(Random(3)), rounds = 1).apply {
                    litCell = attempt.sequence.first()
                }
            }
            MemoryMissionContent(state, onTap = {}, onReplay = {})
        }
        shot("mission_memory_input") {
            val state = remember {
                MemoryMissionState(MemorySpec.of(MissionDifficulty.EXPERT), total = 5, generator = MemorySequenceGenerator(Random(9)), rounds = 2).apply {
                    phase = MemoryPhase.INPUT
                    tap(attempt.sequence[0])
                    tap(attempt.sequence[1])
                    litCell = attempt.sequence[1]
                }
            }
            MemoryMissionContent(state, onTap = {}, onReplay = {})
        }
    }

    @Test
    fun typing() {
        shot("mission_typing") {
            val state = remember {
                TypingMissionState(MissionLanguage.ENGLISH, MissionDifficulty.MEDIUM, total = 2, sentence = "Every morning is a brand new start", typed = "Every morning is a brn")
            }
            TypingMissionContent(state, NoEvents, autoFocus = false)
        }
    }

    @Test
    fun handwriting() {
        shot("mission_handwriting") {
            val state = remember {
                HandwritingMissionState(MissionLanguage.ENGLISH, MissionDifficulty.EASY, total = 2, word = "sun").apply {
                    scribble()
                    misread = "sum"
                }
            }
            HandwritingMissionContent(state, stylusOnly = true, onInteraction = {}, onCheck = {})
        }
    }

    @Test
    fun cameraMissions() {
        shot("mission_barcode") {
            BarcodeMissionLayout(targets = sampleCodes.take(1), wrongCode = true, torchAvailable = true, torchOn = false, onTorch = {}) { CameraPlaceholder() }
        }
        shot("mission_photo") {
            PhotoMissionLayout(
                targets = samplePhotos,
                thumbnails = mapOf(11L to samplePhoto(), 12L to samplePhoto(warm = false)),
                check = PhotoCheck.Mismatch(listOf("Cup", "Table", "Tableware")),
                canCapture = true,
                torchAvailable = true,
                torchOn = true,
                onTorch = {},
                onCapture = {},
            ) { CameraPlaceholder() }
        }
    }

    @Test
    fun safetyEscape() {
        // A camera mission without the camera permission offers to allow it or switch to math.
        shot("mission_escape_permission") { MissionBody(MissionConfig(MissionType.BARCODE), MissionDifficulty.MEDIUM, NoEvents) }
        shot("mission_escape_stuck") {
            Column {
                StuckBanner(onSwitchToMath = {}, modifier = Modifier.padding(horizontal = AppTheme.spacing.screen, vertical = AppTheme.spacing.sm))
                ShakeMissionContent(count = 4, total = 30, difficulty = MissionDifficulty.EXPERT, modifier = Modifier.weight(1f))
            }
        }
    }

    @Test
    fun editor() {
        capture("mission_editor_$slug", themeId, dark, insets = false) {
            AppScaffold(title = "Missions", navigationIcon = { AppBackButton({}) }) { padding ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = AppTheme.spacing.screen)) {
                    SectionHeader("Wake-up missions")
                    MissionsEditorContent(
                        missions = sampleMissions,
                        codes = sampleCodes,
                        photos = samplePhotos,
                        environment = EditorEnvironment(cameraGranted = true, activityGranted = false, inkStatus = InkModelStatus.NOT_DOWNLOADED),
                        fixes = EditorFixes(),
                        onChange = {},
                        onManageAssets = {},
                        onTryMission = {},
                        onAdded = {},
                    )
                }
            }
        }
        capture("mission_editor_empty_$slug", themeId, dark) {
            Column(Modifier.padding(AppTheme.spacing.screen)) {
                MissionsEditorContent(emptyList(), emptyList(), emptyList(), EditorEnvironment(), EditorFixes(), {}, {}, {}, {})
            }
        }
    }

    @Test
    fun editorSheets() {
        sheet("mission_add_sheet", { stringResource(R.string.mission_add_title) }) { AddMissionSheetContent(onPick = {}) }
        sheet("mission_settings_math", { stringResource(MissionType.MATH.nameRes) }) {
            MissionSettingsContent(
                mission = MissionConfig(MissionType.MATH, MissionDifficulty.HARD, count = 4),
                codes = emptyList(), photos = emptyList(), environment = EditorEnvironment(), fixes = EditorFixes(),
                onUpdate = {}, onRemove = {}, onTry = {}, onManageAssets = {}, onDone = {},
            )
        }
        sheet("mission_settings_barcode", { stringResource(MissionType.BARCODE.nameRes) }) {
            MissionSettingsContent(
                mission = MissionConfig(MissionType.BARCODE, targetIds = listOf(2)),
                codes = sampleCodes, photos = emptyList(), environment = EditorEnvironment(cameraGranted = false), fixes = EditorFixes(),
                onUpdate = {}, onRemove = {}, onTry = {}, onManageAssets = {}, onDone = {},
            )
        }
        sheet("mission_settings_handwriting", { stringResource(MissionType.HANDWRITING.nameRes) }) {
            MissionSettingsContent(
                mission = MissionConfig(MissionType.HANDWRITING, MissionDifficulty.EXPERT, count = 3, stylusOnly = true),
                codes = emptyList(), photos = emptyList(), environment = EditorEnvironment(inkStatus = InkModelStatus.NOT_DOWNLOADED), fixes = EditorFixes(),
                onUpdate = {}, onRemove = {}, onTry = {}, onManageAssets = {}, onDone = {},
            )
        }
        // The model is there: Manage opens the handwriting models screen.
        sheet("mission_settings_handwriting_ready", { stringResource(MissionType.HANDWRITING.nameRes) }) {
            MissionSettingsContent(
                mission = MissionConfig(MissionType.HANDWRITING, MissionDifficulty.EXPERT, count = 3, stylusOnly = true),
                codes = emptyList(), photos = emptyList(), environment = EditorEnvironment(inkStatus = InkModelStatus.DOWNLOADED), fixes = EditorFixes(),
                onUpdate = {}, onRemove = {}, onTry = {}, onManageAssets = {}, onDone = {}, onManageInk = {},
            )
        }
    }

    @Test
    fun screens() {
        capture("mission_assets_$slug", themeId, dark, insets = false) {
            MissionAssetsContent(
                codes = sampleCodes,
                objects = samplePhotos,
                thumbnails = mapOf(11L to samplePhoto(), 12L to samplePhoto(warm = false)),
                snackbar = null,
                onBack = {}, onScanCode = {}, onAddObject = {}, onDeleteCode = {}, onDeleteObject = {},
            )
        }
        capture("mission_assets_empty_$slug", themeId, dark, insets = false) {
            MissionAssetsContent(emptyList(), emptyList(), emptyMap(), null, {}, {}, {}, {}, {})
        }
        capture("mission_ink_models_$slug", themeId, dark, insets = false) {
            HandwritingModelsContent(
                statuses = mapOf(InkLanguage.ENGLISH to InkModelStatus.DOWNLOADED, InkLanguage.THAI to InkModelStatus.DOWNLOADING),
                onDownload = {}, onDelete = {}, onBack = {},
            )
        }
        capture("mission_preview_$slug", themeId, dark, insets = false) {
            val mission = MissionConfig(MissionType.MATH, MissionDifficulty.MEDIUM, count = 2)
            MissionPreviewContent(mission = mission, done = false, onBack = {}, onAgain = {}) {
                val state = remember { MathMissionState(MissionDifficulty.MEDIUM, total = 2, generator = MathProblemGenerator(Random(2))) }
                MathMissionContent(state, NoEvents)
            }
        }
        capture("mission_preview_done_$slug", themeId, dark, insets = false) {
            MissionPreviewContent(mission = MissionConfig(MissionType.SHAKE), done = true, onBack = {}, onAgain = {}) {}
        }
    }
}
