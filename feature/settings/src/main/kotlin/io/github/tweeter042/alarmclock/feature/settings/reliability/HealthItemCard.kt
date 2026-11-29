package io.github.tweeter042.alarmclock.feature.settings.reliability

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.engine.HealthItem
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.ui.NumberedSteps
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusIcon
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe

/** The colour family of a health status. */
internal fun HealthItem.tone(): StatusTone = when (status) {
    HealthStatus.OK, HealthStatus.MANUAL_CONFIRMED -> StatusTone.GOOD
    HealthStatus.WARNING -> StatusTone.WARNING
    HealthStatus.ERROR -> if (required) StatusTone.ERROR else StatusTone.WARNING
    HealthStatus.MANUAL_UNCONFIRMED -> if (required) StatusTone.WARNING else StatusTone.NEUTRAL
    HealthStatus.NOT_APPLICABLE -> StatusTone.NEUTRAL
}

/** What TalkBack says about a status. */
@Composable
internal fun statusLabel(item: HealthItem): String = stringResource(
    when (item.status) {
        HealthStatus.OK -> R.string.settings_health_state_ok
        HealthStatus.MANUAL_CONFIRMED -> R.string.settings_health_state_confirmed
        HealthStatus.WARNING -> R.string.settings_health_state_warning
        HealthStatus.ERROR -> R.string.settings_health_state_error
        HealthStatus.MANUAL_UNCONFIRMED -> R.string.settings_health_state_unconfirmed
        HealthStatus.NOT_APPLICABLE -> R.string.settings_health_state_not_applicable
    },
)

private val STATUS_ICON_SIZE = 24.dp

/** What a health item card can do. */
data class HealthItemActions(
    val onAction: (HealthItem) -> Unit = {},
    val onConfirm: (HealthItemId, Boolean) -> Unit = { _, _ -> },
)

/**
 * One health item: status icon, title and what its state means; expanded, why it matters,
 * step-by-step instructions for Samsung settings and the fix / "I've done this" buttons.
 * Items that need attention start expanded.
 */
@Composable
internal fun HealthItemCard(
    item: HealthItem,
    actions: HealthItemActions,
    modifier: Modifier = Modifier,
    lastTestAt: Long? = null,
    busy: Boolean = false,
) {
    val tokens = AppTheme.tokens
    val copy = HealthCopy.of(item.id)
    val problem = HealthScore.isProblem(item.status)
    var expanded by rememberSaveable(item.id, problem) { mutableStateOf(problem) }
    val title = stringResource(copy.title)
    val summary = stringResource(copy.summaryFor(item.status))
    val state = statusLabel(item)
    val chevron by androidx.compose.animation.core.animateFloatAsState(if (expanded) 180f else 0f, tokens.motion.spec(), label = "chevron")
    AppCard(modifier = modifier.fillMaxWidth().testTag(SettingsTestTags.healthItem(item.id))) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = stringResource(if (expanded) R.string.settings_collapse else R.string.settings_expand)) { expanded = !expanded }
                .semantics(mergeDescendants = true) { stateDescription = state },
        ) {
            StatusIcon(item.tone(), contentDescription = null, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.width(tokens.spacing.md))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
                Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = tokens.colors.onSurface)
                Text(summary, style = tokens.typography.bodyMedium.thaiSafe(summary), color = tokens.colors.onSurfaceVariant)
                if (item.id == HealthItemId.TEST_ALARM && lastTestAt != null) {
                    val formatters = rememberUiFormatters()
                    val now = rememberNow(60_000L)
                    val zone = rememberZone()
                    val tested = stringResource(R.string.settings_health_test_last, formatters.time.dayAndTime(lastTestAt, zone, now))
                    Text(tested, style = tokens.typography.bodySmall.thaiSafe(tested), color = tokens.colors.onSurfaceVariant)
                }
            }
            Icon(AppIcons.ExpandMore, contentDescription = null, tint = tokens.colors.onSurfaceVariant, modifier = Modifier.rotate(chevron))
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tokens.motion.spec()) + fadeIn(tokens.motion.fade()),
            exit = shrinkVertically(tokens.motion.spec()) + fadeOut(tokens.motion.fade()),
        ) {
            // Aligned with the title, after the status icon.
            Column(
                Modifier.fillMaxWidth().padding(start = STATUS_ICON_SIZE + tokens.spacing.md, top = tokens.spacing.md),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
            ) {
                val whyLabel = stringResource(R.string.settings_health_why)
                Text(whyLabel, style = tokens.typography.labelLarge.thaiSafe(whyLabel), color = tokens.colors.onSurface)
                val why = stringResource(copy.why)
                Text(why, style = tokens.typography.bodyMedium.thaiSafe(why), color = tokens.colors.onSurfaceVariant)
                val steps = copy.steps
                if (steps != null && (problem || item.status == HealthStatus.MANUAL_CONFIRMED)) {
                    Spacer(Modifier.height(tokens.spacing.xs))
                    val howLabel = stringResource(R.string.settings_health_how)
                    Text(howLabel, style = tokens.typography.labelLarge.thaiSafe(howLabel), color = tokens.colors.onSurface)
                    NumberedSteps(stringArrayResource(steps).toList())
                    if (copy.action == HealthAction.CONFIRM_MANUAL) {
                        val note = stringResource(R.string.settings_samsung_menu_note)
                        Text(note, style = tokens.typography.bodySmall.thaiSafe(note), color = tokens.colors.onSurfaceVariant)
                    }
                }
                HealthButtons(item, copy, actions, busy)
            }
        }
    }
}

@Composable
private fun HealthButtons(item: HealthItem, copy: HealthCopy, actions: HealthItemActions, busy: Boolean) {
    val tokens = AppTheme.tokens
    val problem = HealthScore.isProblem(item.status)
    val showAction = when (copy.action) {
        HealthAction.NONE -> false
        HealthAction.CONFIRM_MANUAL -> item.fixable
        HealthAction.TEST_ALARM, HealthAction.REPAIR -> true
        HealthAction.OPEN_WATCH, HealthAction.OPEN_SMARTTHINGS -> problem
        HealthAction.OPEN_SETTINGS, HealthAction.REQUEST_NOTIFICATIONS -> item.fixable && problem
    }
    val manual = copy.action == HealthAction.CONFIRM_MANUAL &&
        (item.status == HealthStatus.MANUAL_UNCONFIRMED || item.status == HealthStatus.MANUAL_CONFIRMED)
    if (!showAction && !manual) return
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = tokens.spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
    ) {
        if (showAction) {
            AppButton(
                text = stringResource(copy.actionLabel),
                onClick = { actions.onAction(item) },
                variant = if (manual) AppButtonVariant.Secondary else AppButtonVariant.Primary,
                size = AppButtonSize.Small,
                enabled = !busy,
            )
        }
        if (manual) {
            if (item.status == HealthStatus.MANUAL_CONFIRMED) {
                AppButton(
                    text = stringResource(R.string.settings_health_undo_confirm),
                    onClick = { actions.onConfirm(item.id, false) },
                    variant = AppButtonVariant.Text,
                    size = AppButtonSize.Small,
                )
            } else {
                AppButton(
                    text = stringResource(copy.confirmLabel),
                    onClick = { actions.onConfirm(item.id, true) },
                    size = AppButtonSize.Small,
                    leadingIcon = AppIcons.Check,
                )
            }
        }
    }
}
