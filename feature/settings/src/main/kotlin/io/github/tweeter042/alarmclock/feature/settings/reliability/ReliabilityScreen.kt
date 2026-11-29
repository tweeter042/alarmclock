package io.github.tweeter042.alarmclock.feature.settings.reliability

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.ProgressRing
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.IntegrityReport
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.ui.Choice
import io.github.tweeter042.alarmclock.feature.settings.ui.ChoiceSheet
import io.github.tweeter042.alarmclock.feature.settings.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.settings.ui.InfoCard
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsGroup
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe
import io.github.tweeter042.alarmclock.feature.settings.ui.toneColor

/** Everything the health check screen can do (no-ops by default, for previews and screenshots). */
data class ReliabilityActions(
    val onBack: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val item: HealthItemActions = HealthItemActions(),
    val onStartTest: () -> Unit = {},
    val onCancelTest: () -> Unit = {},
    val onRepair: () -> Unit = {},
    val onOpenSamsungSetup: () -> Unit = {},
    val onGuardChange: (Boolean) -> Unit = {},
    val onUpcomingNotice: (Int) -> Unit = {},
    val onMissedNotice: (Boolean) -> Unit = {},
    val onRebootGrace: (Int) -> Unit = {},
)

internal val UPCOMING_NOTICE_OPTIONS = listOf(0, 15, 30, 60, 120)
internal val REBOOT_GRACE_OPTIONS = listOf(0, 5, 15, 30, 60)

internal fun HealthLevel.tone(): StatusTone = when (this) {
    HealthLevel.GOOD -> StatusTone.GOOD
    HealthLevel.ATTENTION -> StatusTone.WARNING
    HealthLevel.CRITICAL -> StatusTone.ERROR
    HealthLevel.UNKNOWN -> StatusTone.NEUTRAL
}

/** The health check (Settings › Reliability). */
@Composable
internal fun ReliabilityScreen(
    state: ReliabilityUiState,
    actions: ReliabilityActions,
    snackbarHostState: SnackbarHostState? = null,
) {
    var picker by rememberSaveable { mutableStateOf<ReliabilityPicker?>(null) }
    SettingsScaffold(
        title = stringResource(R.string.settings_reliability_title),
        onBack = actions.onBack,
        snackbarHostState = snackbarHostState,
        testTag = SettingsTestTags.RELIABILITY,
    ) {
        item(key = "score") {
            HealthScoreCard(state.summary, state.loading, state.checkedAt, actions.onRefresh)
        }
        if (state.isSamsung && (state.summary.unconfirmed > 0 || state.summary.level == HealthLevel.CRITICAL)) {
            item(key = "samsung") {
                InfoCard(
                    title = stringResource(R.string.settings_reliability_samsung_title),
                    body = stringResource(R.string.settings_reliability_samsung_body),
                    icon = AppIcons.Shield,
                    variant = AppCardVariant.Emphasis,
                ) {
                    AppButton(
                        text = stringResource(R.string.settings_reliability_samsung_action),
                        onClick = actions.onOpenSamsungSetup,
                        size = AppButtonSize.Small,
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
        }
        item(key = "test") {
            TestAlarmCard(
                test = state.test,
                lastTestOk = state.reliability.lastTestOk,
                lastTestAt = state.reliability.lastTestAt,
                onStart = actions.onStartTest,
                onCancel = actions.onCancelTest,
            )
        }
        item(key = "checks_header") { SectionHeader(stringResource(R.string.settings_reliability_checks)) }
        if (state.items.isEmpty() && state.loading) {
            item(key = "checks_loading") { AppLinearProgress(progress = null, modifier = Modifier.fillMaxWidth().padding(vertical = AppTheme.spacing.lg)) }
        }
        items(state.ordered, key = { it.id.name }) { item ->
            HealthItemCard(
                item = item,
                actions = actions.item,
                lastTestAt = state.reliability.lastTestAt,
                busy = (item.id == HealthItemId.ALARMS_REGISTERED && state.repairing),
            )
        }
        item(key = "integrity") {
            IntegrityCard(state.integrity, state.repairing, actions.onRepair)
        }
        item(key = "protection") {
            ProtectionSettings(state, actions, onPick = { picker = it })
        }
    }
    when (picker) {
        ReliabilityPicker.UPCOMING -> MinutesSheet(
            title = stringResource(R.string.settings_reliability_upcoming),
            options = UPCOMING_NOTICE_OPTIONS,
            selected = state.reliability.upcomingNoticeMinutes,
            offLabel = stringResource(R.string.settings_off),
            footer = stringResource(R.string.settings_reliability_upcoming_footer),
            onSelect = actions.onUpcomingNotice,
            onDismiss = { picker = null },
        )
        ReliabilityPicker.REBOOT_GRACE -> MinutesSheet(
            title = stringResource(R.string.settings_reliability_grace),
            options = REBOOT_GRACE_OPTIONS,
            selected = state.reliability.rebootGraceMinutes,
            offLabel = stringResource(R.string.settings_reliability_grace_never),
            footer = stringResource(R.string.settings_reliability_grace_footer),
            onSelect = actions.onRebootGrace,
            onDismiss = { picker = null },
        )
        null -> Unit
    }
}

internal enum class ReliabilityPicker { UPCOMING, REBOOT_GRACE }

/** The score ring, what it means and when it was checked. */
@Composable
internal fun HealthScoreCard(summary: HealthSummary, loading: Boolean, checkedAt: Long?, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val percent = stringResource(R.string.settings_percent, formatters.time.number(summary.score))
    val headline = stringResource(
        when (summary.level) {
            HealthLevel.GOOD -> R.string.settings_health_level_good
            HealthLevel.ATTENTION -> R.string.settings_health_level_attention
            HealthLevel.CRITICAL -> R.string.settings_health_level_critical
            HealthLevel.UNKNOWN -> R.string.settings_health_level_unknown
        },
    )
    val body = when {
        summary.level == HealthLevel.UNKNOWN -> stringResource(R.string.settings_health_checking)
        summary.criticalProblems > 0 -> pluralStringResource(R.plurals.settings_health_critical_count, summary.criticalProblems, formatters.time.number(summary.criticalProblems))
        summary.problems > 0 -> pluralStringResource(R.plurals.settings_health_problem_count, summary.problems, formatters.time.number(summary.problems))
        else -> stringResource(R.string.settings_health_all_good)
    }
    val scoreDescription = stringResource(R.string.settings_health_score_description, percent)
    AppCard(modifier.fillMaxWidth().testTag(SettingsTestTags.HEALTH_SCORE), variant = AppCardVariant.Emphasis) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(
                progress = summary.score / 100f,
                size = 104.dp,
                strokeWidth = 10.dp,
                color = toneColor(summary.level.tone()),
                modifier = Modifier.semantics { contentDescription = scoreDescription },
            ) {
                Text(
                    text = if (summary.level == HealthLevel.UNKNOWN) "–" else percent,
                    style = tokens.typography.titleLarge,
                    color = androidx.compose.material3.LocalContentColor.current,
                )
            }
            Spacer(Modifier.width(tokens.spacing.lg))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                Text(headline, style = tokens.typography.titleLarge.thaiSafe(headline), color = androidx.compose.material3.LocalContentColor.current, modifier = Modifier.semantics { heading() })
                Text(body, style = tokens.typography.bodyMedium.thaiSafe(body), color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.85f))
                CheckedLine(loading, checkedAt)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            AppButton(
                text = stringResource(R.string.settings_health_check_again),
                onClick = onRefresh,
                enabled = !loading,
                variant = AppButtonVariant.Text,
                size = AppButtonSize.Small,
                leadingIcon = AppIcons.Refresh,
            )
        }
    }
}

@Composable
private fun CheckedLine(loading: Boolean, checkedAt: Long?) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val now = rememberNow(30_000L)
    val text = when {
        loading -> stringResource(R.string.settings_health_checking_short)
        checkedAt != null -> stringResource(R.string.settings_health_checked, formatters.duration.since((now - checkedAt).coerceAtLeast(0)))
        else -> null
    } ?: return
    Text(text, style = tokens.typography.bodySmall.thaiSafe(text), color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.75f))
}

/** Expected vs registered triggers and "Repair now". */
@Composable
private fun IntegrityCard(report: IntegrityReport?, repairing: Boolean, onRepair: () -> Unit) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val now = rememberNow(30_000L)
    val title = stringResource(R.string.settings_integrity_title)
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon(AppIcons.Schedule)
            Spacer(Modifier.width(tokens.spacing.lg))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = tokens.colors.onSurface)
                if (report == null) {
                    val text = stringResource(R.string.settings_integrity_unknown)
                    Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = tokens.colors.onSurfaceVariant)
                } else {
                    val counts = stringResource(
                        R.string.settings_integrity_counts,
                        formatters.time.number(report.expected),
                        formatters.time.number(report.registered),
                    )
                    Text(counts, style = tokens.typography.bodyMedium.thaiSafe(counts), color = tokens.colors.onSurface)
                    val match = stringResource(if (report.systemNextAlarmMatches) R.string.settings_integrity_next_matches else R.string.settings_integrity_next_differs)
                    Text(match, style = tokens.typography.bodySmall.thaiSafe(match), color = tokens.colors.onSurfaceVariant)
                    if (report.missingSourceIds.isNotEmpty()) {
                        val missing = pluralStringResource(R.plurals.settings_integrity_missing, report.missingSourceIds.size, formatters.time.number(report.missingSourceIds.size))
                        Text(missing, style = tokens.typography.bodySmall.thaiSafe(missing), color = toneColor(StatusTone.ERROR, 4.5f))
                    }
                    val checked = stringResource(R.string.settings_integrity_checked, formatters.duration.since((now - report.checkedAt).coerceAtLeast(0)))
                    Text(checked, style = tokens.typography.bodySmall.thaiSafe(checked), color = tokens.colors.onSurfaceVariant)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = tokens.spacing.sm), horizontalArrangement = Arrangement.End) {
            AppButton(
                text = stringResource(if (repairing) R.string.settings_integrity_repairing else R.string.settings_health_action_repair),
                onClick = onRepair,
                enabled = !repairing,
                size = AppButtonSize.Small,
                variant = AppButtonVariant.Secondary,
                leadingIcon = AppIcons.Restart,
            )
        }
    }
}

@Composable
private fun ProtectionSettings(state: ReliabilityUiState, actions: ReliabilityActions, onPick: (ReliabilityPicker) -> Unit) {
    val reliability = state.reliability
    val formatters = rememberUiFormatters()
    SettingsGroup(title = stringResource(R.string.settings_reliability_protection)) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings_reliability_guard),
            summary = stringResource(R.string.settings_reliability_guard_summary),
            checked = reliability.guardServiceEnabled,
            onCheckedChange = actions.onGuardChange,
            icon = AppIcons.Shield,
        )
        GroupDivider()
        SettingsValueRow(
            title = stringResource(R.string.settings_reliability_upcoming),
            value = minutesLabel(reliability.upcomingNoticeMinutes, stringResource(R.string.settings_off), formatters, before = true),
            onClick = { onPick(ReliabilityPicker.UPCOMING) },
            icon = AppIcons.Notifications,
        )
        GroupDivider()
        SettingsSwitchRow(
            title = stringResource(R.string.settings_reliability_missed),
            summary = stringResource(R.string.settings_reliability_missed_summary),
            checked = reliability.missedAlarmNotice,
            onCheckedChange = actions.onMissedNotice,
            icon = AppIcons.AlarmOff,
        )
        GroupDivider()
        SettingsValueRow(
            title = stringResource(R.string.settings_reliability_grace),
            value = minutesLabel(reliability.rebootGraceMinutes, stringResource(R.string.settings_reliability_grace_never), formatters, before = false),
            onClick = { onPick(ReliabilityPicker.REBOOT_GRACE) },
            icon = AppIcons.Restart,
        )
    }
}

@Composable
private fun minutesLabel(minutes: Int, offLabel: String, formatters: io.github.tweeter042.alarmclock.core.ui.format.UiFormatters, before: Boolean): String =
    when {
        minutes <= 0 -> offLabel
        before -> stringResource(R.string.settings_minutes_before, formatters.duration.duration(minutes * 60_000L))
        else -> stringResource(R.string.settings_within_minutes, formatters.duration.duration(minutes * 60_000L))
    }

@Composable
private fun MinutesSheet(
    title: String,
    options: List<Int>,
    selected: Int,
    offLabel: String,
    footer: String,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val formatters = rememberUiFormatters()
    val choices = remember(options, formatters, offLabel) {
        options.map { minutes ->
            Choice(minutes, if (minutes == 0) offLabel else formatters.duration.duration(minutes * 60_000L))
        }
    }
    ChoiceSheet(
        title = title,
        choices = choices,
        selected = options.minByOrNull { kotlin.math.abs(it - selected) },
        onSelect = onSelect,
        onDismiss = onDismiss,
        footer = footer,
    )
}
