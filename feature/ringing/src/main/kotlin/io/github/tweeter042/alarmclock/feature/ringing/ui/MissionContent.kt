package io.github.tweeter042.alarmclock.feature.ringing.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.missions.MissionRunner
import io.github.tweeter042.alarmclock.feature.ringing.R
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingUiState

/**
 * One mission of the ringing alarm: "Mission 1 of 2" with the progress, a "snooze" banner when
 * the missions unlock a snooze, and the mission itself (feature:missions) below. Back (the arrow
 * or the system gesture) returns to the ring view.
 */
@Composable
internal fun MissionContent(state: RingUiState.Mission, actions: RingActions, modifier: Modifier = Modifier) {
    val f = rememberUiFormatters()
    val c = AppTheme.colors
    val spacing = AppTheme.spacing
    val ringId = state.header.ringId
    val progress = stringResource(R.string.ring_mission_progress, f.time.number(state.index + 1), f.time.number(state.count))
    val now = rememberNow(60_000L)
    val zone = rememberZone()

    ThemedBackground(modifier.fillMaxSize().semantics { paneTitle = progress }) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().displayCutoutPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = spacing.xs, end = spacing.screen, top = spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIconButton(AppIcons.Back, stringResource(R.string.ring_mission_back), onClick = { actions.abandonMission(ringId) })
                Spacer(Modifier.width(spacing.xs))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = progress,
                        style = AppTheme.typography.titleMedium.forScript(progress),
                        color = c.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    val name = missionName(state.mission.type)
                    Text(name, style = AppTheme.typography.bodyMedium.forScript(name), color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(f.time.time(now, zone), style = AppTheme.typography.titleMedium, color = c.onSurfaceVariant)
            }
            if (state.count > 1) {
                MissionSteps(state.index, state.count, Modifier.fillMaxWidth().padding(horizontal = spacing.screen, vertical = spacing.sm))
            }
            if (state.forSnooze) {
                AppCard(
                    variant = AppCardVariant.Emphasis,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.screen, vertical = spacing.xs),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                        Icon(AppIcons.Snooze, contentDescription = null, modifier = Modifier.size(24.dp))
                        val text = stringResource(R.string.ring_mission_for_snooze, f.duration.duration(state.snoozeMinutes * 60_000L))
                        Text(text, style = AppTheme.typography.titleSmall.forScript(text))
                    }
                }
            }
            key(ringId, state.index) {
                MissionRunner(
                    mission = state.mission,
                    difficulty = state.difficulty,
                    onInteraction = { actions.missionInteraction(ringId) },
                    onSolved = { actions.missionSolved(ringId, state.index) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }
}

/** One segment per mission: done and current ones in the accent colour (decorative: the title says "Mission 1 of 2"). */
@Composable
private fun MissionSteps(index: Int, count: Int, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Row(modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        repeat(count) { step ->
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .themedContainer(AppTheme.shapes.track, if (step <= index) c.primary else c.outlineVariant, null, ShadowSpec.None),
            )
        }
    }
}
