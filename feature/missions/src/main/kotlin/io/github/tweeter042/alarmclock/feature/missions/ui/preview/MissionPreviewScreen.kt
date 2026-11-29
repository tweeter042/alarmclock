package io.github.tweeter042.alarmclock.feature.missions.ui.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBackButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.EmptyState
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import io.github.tweeter042.alarmclock.core.ui.component.ErrorState
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionListReducer
import io.github.tweeter042.alarmclock.feature.missions.ui.components.FitOrScrollColumn
import io.github.tweeter042.alarmclock.feature.missions.ui.nameRes
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MissionRunnerHost

/** Decodes the route argument (a ModelJson MissionConfig); null if it cannot be read. */
internal fun decodeMission(json: String): MissionConfig? =
    runCatching { ModelJson.decodeFromString(MissionConfig.serializer(), json) }.getOrNull()?.let(MissionListReducer::sanitize)

/**
 * MissionPreviewRoute: try a mission in practice mode (no alarm involved), with a banner and a
 * success screen ("Try again" / "Done").
 */
@Composable
internal fun MissionPreviewScreen(missionJson: String, onBack: () -> Unit) {
    val mission = remember(missionJson) { decodeMission(missionJson) }
    var attempt by rememberSaveable { mutableIntStateOf(0) }
    var done by rememberSaveable { mutableStateOf(false) }
    MissionPreviewContent(
        mission = mission,
        done = done,
        onBack = onBack,
        onAgain = {
            done = false
            attempt++
        },
    ) {
        if (mission != null) {
            key(attempt) {
                MissionRunnerHost(mission = mission, difficulty = mission.difficulty, onInteraction = {}, onSolved = { done = true })
            }
        }
    }
}

@Composable
internal fun MissionPreviewContent(
    mission: MissionConfig?,
    done: Boolean,
    onBack: () -> Unit,
    onAgain: () -> Unit,
    modifier: Modifier = Modifier,
    runner: @Composable () -> Unit,
) {
    val tokens = AppTheme.tokens
    val title = if (mission != null) {
        stringResource(R.string.mission_preview_title, stringResource(mission.type.nameRes))
    } else {
        stringResource(R.string.mission_preview_title_generic)
    }
    AppScaffold(
        title = title,
        largeTitle = false,
        navigationIcon = { AppBackButton(onBack) },
        modifier = modifier,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (mission == null) {
                ErrorState(
                    title = stringResource(R.string.mission_preview_error_title),
                    message = stringResource(R.string.mission_preview_error_message),
                )
                return@Column
            }
            AppCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.xs),
                variant = AppCardVariant.Outlined,
                contentPadding = PaddingValues(horizontal = tokens.spacing.md, vertical = tokens.spacing.sm),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Info, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(tokens.spacing.sm))
                    Text(stringResource(R.string.mission_preview_banner), style = tokens.typography.bodyMedium)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (done) PracticeSuccess(onAgain = onAgain, onDone = onBack) else runner()
            }
        }
    }
}

@Composable
private fun PracticeSuccess(onAgain: () -> Unit, onDone: () -> Unit) {
    val tokens = AppTheme.tokens
    FitOrScrollColumn(
        Modifier
            .fillMaxSize()
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentPadding = PaddingValues(horizontal = tokens.spacing.screen, vertical = tokens.spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        EmptyState(
            icon = AppIcons.Celebration,
            title = stringResource(R.string.mission_preview_success_title),
            body = stringResource(R.string.mission_preview_success_body),
        )
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
            AppButton(
                text = stringResource(R.string.mission_preview_again),
                onClick = onAgain,
                variant = AppButtonVariant.Secondary,
                leadingIcon = AppIcons.Refresh,
                size = AppButtonSize.Large,
                modifier = Modifier.weight(1f),
            )
            AppButton(
                text = stringResource(R.string.mission_preview_done),
                onClick = onDone,
                leadingIcon = AppIcons.Check,
                size = AppButtonSize.Large,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(tokens.spacing.sm))
        Text(
            stringResource(R.string.mission_preview_success_note),
            style = tokens.typography.bodySmall,
            color = tokens.colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
