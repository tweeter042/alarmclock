package io.github.tweeter042.alarmclock.feature.missions.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBackButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDivider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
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
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.BarcodeMissionLayout
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.HandwritingMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.HandwritingMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MathMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MathMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MemoryMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MemoryMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MissionBody
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.ShakeMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.TypingMissionContent
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.TypingMissionState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random
import androidx.test.ext.junit.runners.AndroidJUnit4

/** Thai UI (Minimal and Brutal light, Neon dark), with Thai numerals where numbers matter. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi")
class ThaiScreenshotTest {

    private val thaiNumerals = RegionSettings(language = AppLanguage.THAI, numerals = NumeralStyle.THAI)
    private val thai = RegionSettings(language = AppLanguage.THAI)

    @Test
    fun missions() {
        capture("th_mission_math_minimal_light", ThemeId.MINIMAL, false, region = thaiNumerals) {
            val state = remember { MathMissionState(MissionDifficulty.MEDIUM, 3, MathProblemGenerator(Random(12)), solved = 2).apply { "56".forEach(::type) } }
            MathMissionContent(state, NoEvents)
        }
        capture("th_mission_typing_brutal_light", ThemeId.BRUTAL, false, region = thai) {
            val state = remember {
                TypingMissionState(MissionLanguage.THAI, MissionDifficulty.MEDIUM, total = 2, sentence = "เช้านี้ฉันตื่นมาพร้อมรอยยิ้ม", typed = "เช้านี้ฉันตื่น")
            }
            TypingMissionContent(state, NoEvents, autoFocus = false, notice = "ยังไม่ได้ดาวน์โหลดระบบอ่านลายมือในเครื่องนี้ พิมพ์แทนนะ")
        }
        capture("th_mission_handwriting_neon_dark", ThemeId.NEON, true, region = thai) {
            val state = remember {
                HandwritingMissionState(MissionLanguage.THAI, MissionDifficulty.MEDIUM, total = 3, word = "กาแฟ").apply { scribble() }
            }
            HandwritingMissionContent(state, stylusOnly = false, onInteraction = {}, onCheck = {})
        }
        capture("th_mission_memory_minimal_light", ThemeId.MINIMAL, false, region = thai) {
            val state = remember {
                MemoryMissionState(MemorySpec.of(MissionDifficulty.EASY), total = 3, generator = MemorySequenceGenerator(Random(1))).apply { litCell = attempt.sequence[0] }
            }
            MemoryMissionContent(state, onTap = {}, onReplay = {})
        }
        capture("th_mission_shake_neon_dark", ThemeId.NEON, true, region = thaiNumerals) {
            ShakeMissionContent(count = 18, total = 40, difficulty = MissionDifficulty.HARD)
        }
        capture("th_mission_barcode_brutal_light", ThemeId.BRUTAL, false, region = thai) {
            BarcodeMissionLayout(targets = sampleCodesThai.take(1), wrongCode = false, torchAvailable = true, torchOn = false, onTorch = {}) { CameraPlaceholder() }
        }
        capture("th_mission_escape_minimal_light", ThemeId.MINIMAL, false, region = thai) {
            MissionBody(MissionConfig(MissionType.PHOTO), MissionDifficulty.MEDIUM, NoEvents)
        }
    }

    @Test
    fun editorAndScreens() {
        capture("th_mission_editor_minimal_light", ThemeId.MINIMAL, false, region = thai, insets = false) {
            AppScaffold(title = "ภารกิจ", navigationIcon = { AppBackButton({}) }) { padding ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = AppTheme.spacing.screen)) {
                    MissionsEditorContent(
                        missions = sampleMissions,
                        codes = sampleCodesThai,
                        photos = samplePhotosThai,
                        environment = EditorEnvironment(cameraGranted = false, inkStatus = InkModelStatus.NOT_DOWNLOADED),
                        fixes = EditorFixes(),
                        onChange = {}, onManageAssets = {}, onTryMission = {}, onAdded = {},
                    )
                }
            }
        }
        captureSheet("th_mission_add_sheet_brutal_light", ThemeId.BRUTAL, false, { stringResource(R.string.mission_add_title) }, region = thai) {
            AddMissionSheetContent(onPick = {})
        }
        captureSheet("th_mission_settings_handwriting_ready_brutal_light", ThemeId.BRUTAL, false, { stringResource(MissionType.HANDWRITING.nameRes) }, region = thai) {
            MissionSettingsContent(
                mission = MissionConfig(MissionType.HANDWRITING, MissionDifficulty.HARD, count = 3),
                codes = emptyList(), photos = emptyList(), environment = EditorEnvironment(inkStatus = InkModelStatus.DOWNLOADED), fixes = EditorFixes(),
                onUpdate = {}, onRemove = {}, onTry = {}, onManageAssets = {}, onDone = {}, onManageInk = {},
            )
        }
        captureSheet("th_mission_settings_photo_neon_dark", ThemeId.NEON, true, { stringResource(MissionType.PHOTO.nameRes) }, region = thai) {
            MissionSettingsContent(
                mission = MissionConfig(MissionType.PHOTO, MissionDifficulty.HARD, targetIds = listOf(11)),
                codes = emptyList(), photos = samplePhotosThai, environment = EditorEnvironment(), fixes = EditorFixes(),
                onUpdate = {}, onRemove = {}, onTry = {}, onManageAssets = {}, onDone = {},
            )
        }
        capture("th_mission_assets_minimal_light", ThemeId.MINIMAL, false, region = thai, insets = false) {
            MissionAssetsContent(sampleCodesThai, samplePhotosThai, mapOf(11L to samplePhoto()), null, {}, {}, {}, {}, {})
        }
        capture("th_mission_ink_models_brutal_light", ThemeId.BRUTAL, false, region = thai, insets = false) {
            HandwritingModelsContent(mapOf(InkLanguage.ENGLISH to InkModelStatus.NOT_DOWNLOADED, InkLanguage.THAI to InkModelStatus.DOWNLOADED), {}, {}, {})
        }
    }
}

/** Font size 200 %: the keypad, the typing mission and the editor must stay usable. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2.0f)
class LargeFontScreenshotTest {

    @Test
    fun largeFont() {
        capture("large_mission_math_minimal_light", ThemeId.MINIMAL, false) {
            val state = remember { MathMissionState(MissionDifficulty.EXPERT, 3, MathProblemGenerator(Random(8))).apply { "4821".forEach(::type) } }
            MathMissionContent(state, NoEvents)
        }
        capture("large_mission_typing_brutal_light", ThemeId.BRUTAL, false) {
            val state = remember { TypingMissionState(MissionLanguage.ENGLISH, MissionDifficulty.HARD, 2, sentence = "I am grateful for a new day and a fresh chance", typed = "I am grateful") }
            TypingMissionContent(state, NoEvents, autoFocus = false)
        }
        capture("large_mission_memory_neon_dark", ThemeId.NEON, true) {
            val state = remember { MemoryMissionState(MemorySpec.of(MissionDifficulty.HARD), 3, MemorySequenceGenerator(Random(5))) }
            MemoryMissionContent(state, onTap = {}, onReplay = {})
        }
        capture("large_mission_editor_minimal_light", ThemeId.MINIMAL, false) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(AppTheme.spacing.screen)) {
                MissionsEditorContent(sampleMissions.take(2), sampleCodes, samplePhotos, EditorEnvironment(cameraGranted = false), EditorFixes(), {}, {}, {}, {})
            }
        }
        capture("large_mission_handwriting_brutal_light", ThemeId.BRUTAL, false) {
            val state = remember { HandwritingMissionState(MissionLanguage.ENGLISH, MissionDifficulty.HARD, 2, word = "sunshine") }
            HandwritingMissionContent(state, stylusOnly = false, onInteraction = {}, onCheck = {})
        }
    }

    /**
     * 200 % text in a short window (below the line; a ring screen header could take the rest):
     * the keys shrink, the board shrinks, and what does not fit scrolls with OK and the escape
     * button in view.
     */
    @Test
    fun largeFontShortWindow() {
        capture("large_short_mission_math_minimal_light", ThemeId.MINIMAL, false) {
            ShortWindow {
                val state = remember { MathMissionState(MissionDifficulty.EXPERT, 3, MathProblemGenerator(Random(8))).apply { "4821".forEach(::type) } }
                MathMissionContent(state, NoEvents)
            }
        }
        capture("large_short_mission_memory_neon_dark", ThemeId.NEON, true) {
            ShortWindow {
                val state = remember { MemoryMissionState(MemorySpec.of(MissionDifficulty.EXPERT), 3, MemorySequenceGenerator(Random(5))) }
                MemoryMissionContent(state, onTap = {}, onReplay = {})
            }
        }
        capture("large_short_mission_escape_brutal_light", ThemeId.BRUTAL, false) {
            ShortWindow { MissionBody(MissionConfig(MissionType.BARCODE), MissionDifficulty.MEDIUM, NoEvents) }
        }
    }

    @Composable
    private fun ShortWindow(content: @Composable () -> Unit) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
            AppDivider()
            Box(Modifier.fillMaxWidth().height(560.dp)) { content() }
        }
    }
}
