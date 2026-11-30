package io.github.tweeter042.alarmclock.feature.missions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.navigation.MissionPreviewRoute
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionRules
import io.github.tweeter042.alarmclock.feature.missions.platform.InkLanguage
import io.github.tweeter042.alarmclock.feature.missions.platform.rememberMissionPlatform
import io.github.tweeter042.alarmclock.feature.missions.ui.currentMissionLanguage
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.MissionsEditorScreenContent
import io.github.tweeter042.alarmclock.feature.missions.ui.editor.MissionsEditorViewModel
import io.github.tweeter042.alarmclock.feature.missions.ui.handwriting.InkModelStatus
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MissionRunnerHost

/*
 * PUBLIC API of :feature:missions used by other modules. Signatures are FROZEN
 * (other agents code against them in parallel). Implementations may change freely.
 */

/**
 * Editor for an alarm's mission list (add / remove / reorder / configure / "try it").
 * Used inside the alarm editor (:feature:alarms).
 *
 * A plain column (no lazy list), so it can sit inside the editor's scrolling content. Settings
 * open in bottom sheets; at most five missions. Adding a camera or steps mission asks for the
 * permission it needs (see [requiredPermissions]).
 *
 * @param onManageAssets open the screen to register QR codes / photo objects (MissionAssetsRoute).
 * @param onTryMission open MissionPreviewRoute for one mission (see [missionPreviewRoute]).
 * @param onManageHandwriting open the handwriting models screen (HandwritingModelsRoute), offered as
 *   "Manage" on the S Pen mission's model row once the model is downloaded; null: not offered
 *   (added after the first release, optional so existing callers keep compiling).
 */
@Composable
fun MissionsEditor(
    missions: List<MissionConfig>,
    onChange: (List<MissionConfig>) -> Unit,
    onManageAssets: () -> Unit,
    onTryMission: (MissionConfig) -> Unit,
    modifier: Modifier = Modifier,
    onManageHandwriting: (() -> Unit)? = null,
) {
    val platform = rememberMissionPlatform()
    val viewModel = appViewModel(key = EDITOR_VIEW_MODEL_KEY) { graph -> MissionsEditorViewModel(graph.missionAssets, platform.handwriting) }
    val codes by viewModel.codes.collectAsStateWithLifecycle()
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val inkStatuses by viewModel.ink.statuses.collectAsStateWithLifecycle()
    val inkLanguage = InkLanguage.of(currentMissionLanguage())
    val usesHandwriting = missions.any { it.type == MissionType.HANDWRITING }
    // Also when the editor comes back, e.g. from the handwriting models screen, where the model may
    // have been deleted (the row keeps what it showed while it looks again).
    LifecycleResumeEffect(usesHandwriting, inkLanguage) {
        if (usesHandwriting) viewModel.ink.refresh(inkLanguage, quietly = true)
        onPauseOrDispose {}
    }
    MissionsEditorScreenContent(
        missions = missions,
        codes = codes,
        photos = photos,
        inkStatus = inkStatuses[inkLanguage] ?: InkModelStatus.CHECKING,
        onChange = onChange,
        onManageAssets = onManageAssets,
        onTryMission = onTryMission,
        onDownloadInk = { viewModel.ink.download(inkLanguage) },
        onManageInk = onManageHandwriting,
        modifier = modifier,
    )
}

/**
 * Runs ONE mission full-screen-ish inside the ring screen (:feature:ringing) or the preview.
 *
 * The runner fills the space it is given, keeps its primary controls in the lower half and does
 * not add system-bar insets (the host does; it does pad for the keyboard). Progress survives
 * configuration changes. When the user is stuck for five minutes, or the mission cannot run here
 * (no camera, permission denied, sensor missing, phone not unlocked since a restart), it offers
 * to switch to an EXPERT math mission, so an alarm can always be stopped.
 *
 * Show several missions in a row with `key(index) { MissionRunner(...) }`.
 *
 * @param difficulty effective difficulty (may be raised by snoozes).
 * @param onInteraction call on every user interaction / sensor progress (resets the engine idle timer).
 * @param onSolved call exactly once when the mission is completed.
 */
@Composable
fun MissionRunner(
    mission: MissionConfig,
    difficulty: MissionDifficulty,
    onInteraction: () -> Unit,
    onSolved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MissionRunnerHost(
        mission = mission,
        difficulty = difficulty,
        onInteraction = onInteraction,
        onSolved = onSolved,
        modifier = modifier,
    )
}

/** Runtime permissions a mission needs (e.g. CAMERA for BARCODE/PHOTO, ACTIVITY_RECOGNITION for STEPS). */
fun requiredPermissions(mission: MissionConfig): List<String> = MissionRules.permissionsFor(mission.type)

/** The route that lets the user try [mission] (for `onTryMission` of [MissionsEditor]). */
fun missionPreviewRoute(mission: MissionConfig): MissionPreviewRoute =
    MissionPreviewRoute(ModelJson.encodeToString(MissionConfig.serializer(), mission))

private const val EDITOR_VIEW_MODEL_KEY = "io.github.tweeter042.alarmclock.feature.missions.MissionsEditor"
