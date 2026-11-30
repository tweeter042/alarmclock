package io.github.tweeter042.alarmclock.feature.integrations.ui.calendar

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFab
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSwitch
import io.github.tweeter042.alarmclock.core.designsystem.component.EmptyState
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.readableAccent
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.CalendarRuleEditRoute
import io.github.tweeter042.alarmclock.core.ui.permission.PermissionPrompts
import io.github.tweeter042.alarmclock.core.ui.permission.rememberPermissionRequester
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.feature.integrations.R
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarChoices
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarOccurrence
import io.github.tweeter042.alarmclock.feature.integrations.calendar.calendarChoice
import io.github.tweeter042.alarmclock.feature.integrations.ui.IntegScaffold
import io.github.tweeter042.alarmclock.feature.integrations.ui.InfoCard
import io.github.tweeter042.alarmclock.feature.integrations.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.integrations.ui.rememberFabExpanded
import io.github.tweeter042.alarmclock.feature.integrations.ui.thaiSafe
import io.github.tweeter042.alarmclock.feature.integrations.ui.toneColor

internal object CalendarTestTags {
    const val RULES = "integ_calendar_rules"
    const val EDIT = "integ_calendar_rule_edit"
}

internal class CalendarRulesActions(
    val onBack: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onOpen: (CalendarAlarmRule) -> Unit = {},
    val onToggle: (CalendarAlarmRule, Boolean) -> Unit = { _, _ -> },
    val onAllowCalendar: () -> Unit = {},
)

@Composable
internal fun CalendarRulesRoute(navController: NavHostController) {
    val clock = LocalUiClock.current
    val vm = appViewModel { graph -> CalendarRulesViewModel(graph.calendarRules, graph.calendar, clock, graph.settings) }
    val state by vm.state.collectAsStateWithLifecycle()
    val requester = rememberPermissionRequester(listOf(Manifest.permission.READ_CALENDAR)) { vm.refresh() }
    PermissionPrompts(
        requester,
        rationaleTitle = stringResource(R.string.integ_calendar_permission_title),
        rationaleMessage = stringResource(R.string.integ_calendar_rules_permission_body),
        icon = AppIcons.Calendar,
    )
    LifecycleResumeEffect(vm) {
        vm.refresh()
        onPauseOrDispose { }
    }
    CalendarRulesScreen(
        state = state,
        actions = CalendarRulesActions(
            onBack = { navController.popBackStack() },
            onAdd = { navController.navigate(CalendarRuleEditRoute(0L)) },
            onOpen = { navController.navigate(CalendarRuleEditRoute(it.id)) },
            onToggle = vm::setEnabled,
            onAllowCalendar = requester::request,
        ),
    )
}

@Composable
internal fun CalendarRulesScreen(state: CalendarRulesUiState, actions: CalendarRulesActions) {
    val f = rememberUiFormatters()
    val listState = rememberLazyListState()
    IntegScaffold(
        title = stringResource(R.string.integ_calendar_rules_title),
        onBack = actions.onBack,
        testTag = CalendarTestTags.RULES,
        listState = listState,
        floatingActionButton = {
            if (state.rules.isNotEmpty()) {
                AppFab(
                    icon = AppIcons.Add,
                    contentDescription = stringResource(R.string.integ_calendar_add),
                    onClick = actions.onAdd,
                    text = stringResource(R.string.integ_calendar_add),
                    expanded = rememberFabExpanded(listState),
                )
            }
        },
    ) {
        if (state.loaded && !state.permission) {
            item(key = "permission") {
                InfoCard(
                    title = stringResource(R.string.integ_calendar_permission_title),
                    body = stringResource(R.string.integ_calendar_rules_permission_body),
                    icon = AppIcons.Calendar,
                ) {
                    AppButton(
                        text = stringResource(R.string.integ_calendar_allow),
                        onClick = actions.onAllowCalendar,
                        variant = AppButtonVariant.Tonal,
                        size = AppButtonSize.Small,
                        leadingIcon = AppIcons.Lock,
                    )
                }
            }
        }
        if (state.loaded && state.rules.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = AppIcons.Event,
                    title = stringResource(R.string.integ_calendar_rules_empty_title),
                    body = stringResource(R.string.integ_calendar_rules_empty_body),
                    actionLabel = stringResource(R.string.integ_calendar_add),
                    onAction = actions.onAdd,
                )
            }
        }
        items(state.rules, key = { it.id }) { rule ->
            val chooseAgain = CalendarChoices.chooseAgain(rule.calendarChoice, state.calendars, readable = state.permission) != null
            RuleCard(rule, state.next[rule.id], chooseAgain, f, actions)
        }
    }
}

/** [chooseAgain]: its calendars must be chosen again (not found on this phone after a restore, or gone). */
@Composable
private fun RuleCard(rule: CalendarAlarmRule, next: CalendarOccurrence?, chooseAgain: Boolean, f: UiFormatters, actions: CalendarRulesActions) {
    val tokens = AppTheme.tokens
    val title = rule.name.trim().ifEmpty { stringResource(R.string.integ_calendar_rule_untitled) }
    AppCard(onClick = { actions.onOpen(rule) }, modifier = Modifier.fillMaxWidth(), onClickLabel = title) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LeadingIcon(AppIcons.Event, enabled = rule.enabled)
            Spacer(Modifier.width(tokens.spacing.lg))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
                Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = tokens.colors.onSurface)
                ruleSummaryLines(rule, f).forEach { line ->
                    Text(line, style = tokens.typography.bodyMedium.thaiSafe(line), color = tokens.colors.onSurfaceVariant)
                }
                if (chooseAgain) {
                    val text = stringResource(R.string.integ_calendars_choose_again)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Warning, contentDescription = null, tint = toneColor(StatusTone.WARNING), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(tokens.spacing.xs))
                        Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = tokens.colors.onSurface)
                    }
                }
                val status = nextText(rule, next, f)
                Text(status, style = tokens.typography.bodyMedium.thaiSafe(status), color = if (rule.enabled && next != null) readableAccent() else tokens.colors.onSurfaceVariant)
            }
            Spacer(Modifier.width(tokens.spacing.md))
            AppSwitch(checked = rule.enabled, onCheckedChange = { actions.onToggle(rule, it) })
        }
    }
}

/** "1 h before the first event", "Weekdays · 05:30–10:30", "Events with “Flight”". */
@Composable
internal fun ruleSummaryLines(rule: CalendarAlarmRule, f: UiFormatters): List<String> {
    val before = if (rule.minutesBefore <= 0) {
        stringResource(R.string.integ_calendar_rule_at_start)
    } else {
        stringResource(R.string.integ_calendar_rule_before, f.duration.duration(rule.minutesBefore * 60_000L))
    }
    val days = f.repeat.weekly(rule.days)
    val window = timeWindowText(rule.earliest, rule.latest, f)
    val keyword = rule.keyword.trim().takeIf { it.isNotEmpty() }?.let { stringResource(R.string.integ_calendar_rule_keyword_summary, it) }
    return listOfNotNull(
        before,
        if (window != null) stringResource(R.string.integ_dot_join, days, window) else days,
        keyword,
    )
}

/** "05:30–10:30", "from 05:30", "until 10:30" or null. */
@Composable
internal fun timeWindowText(from: AlarmTime?, until: AlarmTime?, f: UiFormatters): String? = when {
    from != null && until != null -> stringResource(R.string.integ_time_range, f.time.time(from), f.time.time(until))
    from != null -> stringResource(R.string.integ_calendar_rule_from, f.time.time(from))
    until != null -> stringResource(R.string.integ_calendar_rule_until, f.time.time(until))
    else -> null
}

@Composable
private fun nextText(rule: CalendarAlarmRule, next: CalendarOccurrence?, f: UiFormatters): String {
    if (!rule.enabled) return stringResource(R.string.integ_calendar_rule_off)
    next ?: return stringResource(R.string.integ_calendar_rule_no_next)
    val clock = LocalUiClock.current
    val now = rememberNow(60_000L)
    val title = next.eventTitle.ifBlank { stringResource(R.string.integ_calendar_rule_untitled) }
    return stringResource(R.string.integ_calendar_rule_next, f.time.dayAndTime(next.alarmAt, clock.zone(), now), title)
}
