package io.github.tweeter042.alarmclock.feature.connected.ui.health

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageType
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.health.HealthConnectSleepSource
import io.github.tweeter042.alarmclock.feature.connected.ui.common.BodyText
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ButtonRow
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ConnectedScaffold
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Group
import io.github.tweeter042.alarmclock.feature.connected.ui.common.InfoCard
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Load
import io.github.tweeter042.alarmclock.feature.connected.ui.common.StatusHeader
import io.github.tweeter042.alarmclock.feature.connected.ui.common.StatusTone
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Steps
import java.time.Instant

internal class HealthConnectActions(
    val onGrant: () -> Unit = {},
    val onOpenHealthConnect: () -> Unit = {},
    val onInstall: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onOpenSamsungHealth: () -> Unit = {},
)

internal object HealthTags {
    const val LIST = "conn_health_list"
}

@Composable
internal fun HealthConnectScreen(state: HealthConnectUiState, actions: HealthConnectActions, onBack: () -> Unit) {
    ConnectedScaffold(title = stringResource(R.string.conn_health_title), onBack = onBack, testTag = HealthTags.LIST) {
        item(key = "intro") {
            InfoCard(
                title = stringResource(R.string.conn_health_intro_title),
                body = stringResource(R.string.conn_health_intro_body),
                icon = AppIcons.Health,
            )
        }
        item(key = "status") { StatusGroup(state, actions) }
        if (state.permitted) item(key = "latest") { LatestSleepGroup(state, actions) }
        item(key = "samsung") {
            Group(title = stringResource(R.string.conn_health_section_samsung), footer = stringResource(R.string.conn_health_samsung_footer)) {
                Steps(
                    listOf(
                        stringResource(R.string.conn_health_samsung_step_open),
                        stringResource(R.string.conn_health_samsung_step_connect),
                        stringResource(R.string.conn_health_samsung_step_allow),
                        stringResource(R.string.conn_health_samsung_step_wear),
                    ),
                )
                if (state.samsungHealthInstalled) {
                    ButtonRow {
                        AppButton(
                            text = stringResource(R.string.conn_health_open_samsung),
                            onClick = actions.onOpenSamsungHealth,
                            variant = AppButtonVariant.Secondary,
                            leadingIcon = AppIcons.Favorite,
                        )
                    }
                }
            }
        }
        item(key = "privacy") {
            InfoCard(
                title = stringResource(R.string.conn_health_privacy_title),
                body = stringResource(R.string.conn_health_privacy_body),
                icon = AppIcons.Shield,
                variant = AppCardVariant.Outlined,
            )
        }
    }
}

@Composable
private fun StatusGroup(state: HealthConnectUiState, actions: HealthConnectActions) {
    val (pill, tone, detail) = when (state.availability) {
        null -> Triple(stringResource(R.string.conn_health_checking), StatusTone.NEUTRAL, null)
        HealthAvailability.AVAILABLE -> if (state.permitted) {
            Triple(stringResource(R.string.conn_health_status_ready), StatusTone.GOOD, stringResource(R.string.conn_health_ready_detail))
        } else {
            Triple(stringResource(R.string.conn_health_status_permission), StatusTone.WARNING, stringResource(R.string.conn_health_permission_detail))
        }
        HealthAvailability.UPDATE_REQUIRED ->
            Triple(stringResource(R.string.conn_health_status_update), StatusTone.WARNING, stringResource(R.string.conn_health_update_detail))
        HealthAvailability.NOT_INSTALLED ->
            Triple(stringResource(R.string.conn_health_status_not_installed), StatusTone.WARNING, stringResource(R.string.conn_health_not_installed_detail))
        HealthAvailability.NOT_SUPPORTED ->
            Triple(stringResource(R.string.conn_health_status_unsupported), StatusTone.ERROR, stringResource(R.string.conn_health_unsupported_detail))
    }
    Group(title = stringResource(R.string.conn_health_section_status)) {
        StatusHeader(
            title = stringResource(R.string.conn_health_title),
            pill = pill,
            tone = tone,
            details = listOfNotNull(detail),
            icon = AppIcons.Health,
        )
        when (state.availability) {
            HealthAvailability.AVAILABLE -> ButtonRow {
                if (!state.permitted) {
                    AppButton(text = stringResource(R.string.conn_health_grant), onClick = actions.onGrant, leadingIcon = AppIcons.Check)
                }
                AppButton(
                    text = stringResource(R.string.conn_health_open),
                    onClick = actions.onOpenHealthConnect,
                    variant = if (state.permitted) AppButtonVariant.Tonal else AppButtonVariant.Secondary,
                    leadingIcon = AppIcons.Settings,
                )
            }
            HealthAvailability.UPDATE_REQUIRED, HealthAvailability.NOT_INSTALLED -> ButtonRow {
                AppButton(text = stringResource(R.string.conn_health_install), onClick = actions.onInstall, leadingIcon = AppIcons.Update)
            }
            else -> Unit
        }
    }
}

@Composable
private fun LatestSleepGroup(state: HealthConnectUiState, actions: HealthConnectActions) {
    Group(
        title = stringResource(R.string.conn_health_section_latest),
        action = {
            AppIconButton(
                AppIcons.Refresh,
                stringResource(R.string.conn_health_reload),
                onClick = actions.onReload,
            )
        },
    ) {
        when (val latest = state.latest) {
            Load.Idle, Load.Loading -> LoadingState(message = stringResource(R.string.conn_health_reading))
            is Load.Failed -> {
                BodyText(stringResource(R.string.conn_health_read_failed))
                ButtonRow {
                    AppButton(stringResource(R.string.conn_retry), onClick = actions.onReload, variant = AppButtonVariant.Tonal, size = AppButtonSize.Small)
                }
            }
            is Load.Ready -> {
                val session = latest.value
                if (session == null) BodyText(stringResource(R.string.conn_health_no_sleep)) else SessionRow(session)
            }
        }
    }
}

@Composable
private fun SessionRow(session: SleepSessionInfo) {
    val f = rememberUiFormatters()
    val zone = rememberZone()
    val now = rememberNow(60_000L)
    val date = Instant.ofEpochMilli(session.end).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val range = stringResource(R.string.conn_health_range, f.time.time(session.start, zone), f.time.time(session.end, zone))
    val headline = stringResource(R.string.conn_health_session, range, f.duration.duration(session.end - session.start))
    // Non-breaking spaces keep "Light 4 h 5 min" on one line; lines break between stages.
    val stageParts = stageTotals(session).map { (type, millis) ->
        stringResource(R.string.conn_health_stage_value, stringResource(stageLabel(type)), f.duration.duration(millis)).replace(' ', '\u00A0')
    }
    val stages = stageParts.joinToString(stringResource(R.string.conn_dot_separator))
    val source = when (session.source) {
        HealthConnectSleepSource.SAMSUNG_HEALTH -> stringResource(R.string.conn_health_source_samsung)
        null -> null
        else -> session.source
    }
    val supporting = listOfNotNull(
        f.time.relativeDay(date, today),
        source,
    ).joinToString(stringResource(R.string.conn_dot_separator))
    AppListItem(headline = headline, supporting = if (stages.isBlank()) supporting else "$supporting\n$stages", leadingIcon = AppIcons.Bedtime)
}

private fun stageLabel(type: SleepStageType): Int = when (type) {
    SleepStageType.DEEP -> R.string.conn_health_stage_deep
    SleepStageType.REM -> R.string.conn_health_stage_rem
    SleepStageType.LIGHT -> R.string.conn_health_stage_light
    SleepStageType.AWAKE -> R.string.conn_health_stage_awake
    else -> R.string.conn_health_stage_asleep
}
