package io.github.tweeter042.alarmclock.feature.integrations.ui.calendar

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppConfirmDialog
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSlider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.DayOfWeekSelector
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.CalendarRuleEditRoute
import io.github.tweeter042.alarmclock.core.ui.permission.PermissionPrompts
import io.github.tweeter042.alarmclock.core.ui.permission.rememberPermissionRequester
import io.github.tweeter042.alarmclock.core.ui.picker.TimePickerSheet
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.core.ui.time.UiClock
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.feature.integrations.R
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarChoices
import io.github.tweeter042.alarmclock.feature.integrations.calendar.DayPlan
import io.github.tweeter042.alarmclock.feature.integrations.calendar.calendarChoice
import io.github.tweeter042.alarmclock.feature.integrations.ui.BottomActionBar
import io.github.tweeter042.alarmclock.feature.integrations.ui.CalendarChooserSheet
import io.github.tweeter042.alarmclock.feature.integrations.ui.FieldLabel
import io.github.tweeter042.alarmclock.feature.integrations.ui.Group
import io.github.tweeter042.alarmclock.feature.integrations.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.integrations.ui.IntegScaffold
import io.github.tweeter042.alarmclock.feature.integrations.ui.OptionalTimeRow
import io.github.tweeter042.alarmclock.feature.integrations.ui.StatusLine
import io.github.tweeter042.alarmclock.feature.integrations.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.integrations.ui.TemplatePickerSheet
import io.github.tweeter042.alarmclock.feature.integrations.ui.groupContentPadding
import io.github.tweeter042.alarmclock.feature.integrations.ui.templateSummary
import io.github.tweeter042.alarmclock.feature.integrations.ui.thaiSafe
import kotlin.math.roundToInt

internal class RuleEditActions(
    val onBack: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onUpdate: ((CalendarAlarmRule) -> CalendarAlarmRule) -> Unit = {},
    val onCopyTemplate: (io.github.tweeter042.alarmclock.core.model.alarm.Alarm) -> Unit = {},
    val onUseDefaults: () -> Unit = {},
    val onAllowCalendar: () -> Unit = {},
    /** The calendars ticked in the chooser (empty = all). */
    val onChooseCalendars: (Set<Long>) -> Unit = {},
)

@Composable
internal fun CalendarRuleEditRoute(route: CalendarRuleEditRoute, navController: NavHostController) {
    val graph = LocalAppGraph.current
    val clock = LocalUiClock.current
    val vm: CalendarRuleEditViewModel = viewModel {
        CalendarRuleEditViewModel(route.ruleId, createSavedStateHandle(), graph.calendarRules, graph.alarms, graph.settings, graph.calendar, clock)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val requester = rememberPermissionRequester(listOf(Manifest.permission.READ_CALENDAR)) { vm.refreshCalendar() }
    PermissionPrompts(
        requester,
        rationaleTitle = stringResource(R.string.integ_calendar_permission_title),
        rationaleMessage = stringResource(R.string.integ_calendar_rules_permission_body),
        icon = AppIcons.Calendar,
    )
    LifecycleResumeEffect(vm) {
        vm.refreshCalendar()
        onPauseOrDispose { }
    }
    LaunchedEffect(vm) {
        vm.events.collect { navController.popBackStack() }
    }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val leave = { if (state.dirty) confirmDiscard = true else navController.popBackStack() }
    BackHandler(enabled = state.dirty) { confirmDiscard = true }
    CalendarRuleEditScreen(
        state = state,
        clock = clock,
        actions = RuleEditActions(
            onBack = { leave() },
            onSave = vm::save,
            onDelete = vm::delete,
            onUpdate = vm::update,
            onCopyTemplate = vm::copyTemplateFrom,
            onUseDefaults = vm::useDefaults,
            onAllowCalendar = requester::request,
            onChooseCalendars = vm::chooseCalendars,
        ),
    )
    if (confirmDiscard) {
        AppConfirmDialog(
            title = stringResource(R.string.integ_discard_title),
            message = stringResource(R.string.integ_discard_message),
            confirmLabel = stringResource(R.string.integ_discard),
            dismissLabel = stringResource(R.string.integ_keep_editing),
            onConfirm = {
                confirmDiscard = false
                navController.popBackStack()
            },
            onDismiss = { confirmDiscard = false },
            destructive = true,
        )
    }
}

@Composable
internal fun CalendarRuleEditScreen(state: RuleEditUiState, clock: UiClock, actions: RuleEditActions) {
    val f = rememberUiFormatters()
    val tokens = AppTheme.tokens
    val rule = state.rule
    var pickEarliest by rememberSaveable { mutableStateOf(false) }
    var pickLatest by rememberSaveable { mutableStateOf(false) }
    var pickCalendars by rememberSaveable { mutableStateOf(false) }
    var pickTemplate by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    IntegScaffold(
        title = stringResource(if (state.isNew) R.string.integ_calendar_rule_new_title else R.string.integ_calendar_rule_edit_title),
        onBack = actions.onBack,
        testTag = CalendarTestTags.EDIT,
        actions = {
            if (!state.isNew) {
                AppIconButton(icon = AppIcons.Delete, contentDescription = stringResource(R.string.integ_delete), onClick = { confirmDelete = true })
            }
        },
        bottomBar = {
            BottomActionBar {
                AppButton(
                    text = stringResource(R.string.integ_save),
                    onClick = actions.onSave,
                    size = AppButtonSize.Large,
                    leadingIcon = AppIcons.Check,
                    enabled = state.loaded && !state.saving,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) {
        item(key = "preview") { PreviewCard(state, clock, f, actions) }
        item(key = "basics") {
            Group(title = null) {
                SettingsSwitchRow(
                    title = stringResource(R.string.integ_calendar_rule_enabled),
                    checked = rule.enabled,
                    onCheckedChange = { on -> actions.onUpdate { it.copy(enabled = on) } },
                    icon = AppIcons.AlarmOn,
                )
                GroupDivider()
                AppTextField(
                    value = rule.name,
                    onValueChange = { name -> actions.onUpdate { it.copy(name = name) } },
                    label = stringResource(R.string.integ_calendar_rule_name),
                    placeholder = stringResource(R.string.integ_calendar_rule_name_placeholder),
                    leadingIcon = AppIcons.Label,
                    modifier = Modifier.fillMaxWidth().padding(groupContentPadding()),
                )
            }
        }
        item(key = "when") {
            Group(title = stringResource(R.string.integ_calendar_rule_section_when), footer = stringResource(R.string.integ_calendar_rule_latest_help)) {
                AppSlider(
                    value = rule.minutesBefore.coerceIn(0, CalendarRuleEditViewModel.MAX_MINUTES_BEFORE).toFloat(),
                    onValueChange = { v -> actions.onUpdate { it.copy(minutesBefore = (v / MINUTE_STEP).roundToInt() * MINUTE_STEP) } },
                    valueRange = 0f..CalendarRuleEditViewModel.MAX_MINUTES_BEFORE.toFloat(),
                    steps = CalendarRuleEditViewModel.MAX_MINUTES_BEFORE / MINUTE_STEP - 1,
                    label = stringResource(R.string.integ_calendar_rule_minutes_before),
                    valueLabel = { v -> f.duration.duration((v / MINUTE_STEP).roundToInt() * MINUTE_STEP * 60_000L) },
                    modifier = Modifier.fillMaxWidth().padding(groupContentPadding()),
                )
                GroupDivider()
                FieldLabel(stringResource(R.string.integ_calendar_rule_days))
                DayOfWeekSelector(
                    selectedDays = rule.days,
                    onSelectedDaysChange = { days -> actions.onUpdate { it.copy(days = days) } },
                    firstDayOfWeek = LocalRegionSettings.current.firstDayOfWeek,
                    modifier = Modifier.padding(start = tokens.spacing.lg, end = tokens.spacing.lg, bottom = tokens.spacing.md),
                )
                GroupDivider()
                OptionalTimeRow(
                    title = stringResource(R.string.integ_calendar_rule_earliest),
                    time = rule.earliest,
                    emptyText = stringResource(R.string.integ_any_time),
                    formatters = f,
                    onPick = { pickEarliest = true },
                    onClear = { actions.onUpdate { it.copy(earliest = null) } },
                    icon = AppIcons.Sunrise,
                )
                GroupDivider()
                OptionalTimeRow(
                    title = stringResource(R.string.integ_calendar_rule_latest),
                    time = rule.latest,
                    emptyText = stringResource(R.string.integ_any_time),
                    formatters = f,
                    onPick = { pickLatest = true },
                    onClear = { actions.onUpdate { it.copy(latest = null) } },
                    icon = AppIcons.Schedule,
                )
            }
        }
        item(key = "events") {
            Group(title = stringResource(R.string.integ_calendar_rule_section_events)) {
                val choice = rule.calendarChoice
                val names = CalendarChoices.names(choice, state.calendars)
                val chooseAgain = CalendarChoices.chooseAgain(choice, state.calendars, readable = state.permission)
                SettingsValueRow(
                    title = stringResource(R.string.integ_calendar_rule_calendars),
                    value = when {
                        chooseAgain != null -> stringResource(R.string.integ_calendars_choose_again)
                        names.isNotEmpty() -> names.joinToString(stringResource(R.string.integ_list_separator))
                        // Chosen, but their names are not known (no calendar access yet).
                        choice.ids.isNotEmpty() -> pluralStringResource(R.plurals.integ_holidays_calendars_count, choice.ids.size, f.time.number(choice.ids.size))
                        else -> stringResource(R.string.integ_calendar_rule_all_calendars)
                    },
                    onClick = { if (state.permission) pickCalendars = true else actions.onAllowCalendar() },
                    icon = AppIcons.Calendar,
                )
                if (chooseAgain != null) {
                    StatusLine(
                        text = stringResource(
                            if (chooseAgain == CalendarChoices.ChooseAgain.GONE) R.string.integ_calendar_rule_gone else R.string.integ_calendar_rule_not_found,
                        ),
                        tone = StatusTone.WARNING,
                    )
                }
                GroupDivider()
                AppTextField(
                    value = rule.keyword,
                    onValueChange = { keyword -> actions.onUpdate { it.copy(keyword = keyword) } },
                    label = stringResource(R.string.integ_calendar_rule_keyword),
                    placeholder = stringResource(R.string.integ_calendar_rule_keyword_placeholder),
                    supportingText = stringResource(R.string.integ_calendar_rule_keyword_help),
                    leadingIcon = AppIcons.Search,
                    modifier = Modifier.fillMaxWidth().padding(groupContentPadding()),
                )
                GroupDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.integ_calendar_rule_ignore_all_day),
                    summary = stringResource(R.string.integ_calendar_rule_ignore_all_day_summary),
                    checked = rule.ignoreAllDayEvents,
                    onCheckedChange = { on -> actions.onUpdate { it.copy(ignoreAllDayEvents = on) } },
                    icon = AppIcons.Today,
                )
            }
        }
        item(key = "sound") {
            Group(title = stringResource(R.string.integ_section_sound)) {
                SettingsValueRow(
                    title = stringResource(R.string.integ_template_label),
                    value = if (state.usesDefaults) stringResource(R.string.integ_template_defaults) else templateSummary(rule.template),
                    onClick = { pickTemplate = true },
                    icon = AppIcons.Music,
                )
            }
        }
    }

    if (pickEarliest) {
        TimePickerSheet(
            initialTime = rule.earliest ?: AlarmTime(5, 0),
            title = stringResource(R.string.integ_calendar_rule_earliest),
            onConfirm = { time ->
                pickEarliest = false
                actions.onUpdate { it.copy(earliest = time) }
            },
            onDismiss = { pickEarliest = false },
        )
    }
    if (pickLatest) {
        TimePickerSheet(
            initialTime = rule.latest ?: AlarmTime(11, 0),
            title = stringResource(R.string.integ_calendar_rule_latest),
            onConfirm = { time ->
                pickLatest = false
                actions.onUpdate { it.copy(latest = time) }
            },
            onDismiss = { pickLatest = false },
        )
    }
    if (pickCalendars) {
        CalendarChooserSheet(
            title = stringResource(R.string.integ_calendar_choose_title),
            hint = null,
            calendars = state.calendars,
            selected = rule.calendarIds.toSet(),
            allOption = true,
            highlightHolidays = false,
            onConfirm = { ids ->
                pickCalendars = false
                actions.onChooseCalendars(ids)
            },
            onDismiss = { pickCalendars = false },
        )
    }
    if (pickTemplate) {
        TemplatePickerSheet(
            alarms = state.alarms,
            onPick = { alarm ->
                pickTemplate = false
                actions.onCopyTemplate(alarm)
            },
            onUseDefaults = {
                pickTemplate = false
                actions.onUseDefaults()
            },
            onDismiss = { pickTemplate = false },
        )
    }
    if (confirmDelete) {
        AppConfirmDialog(
            title = stringResource(R.string.integ_calendar_rule_delete_title),
            message = stringResource(R.string.integ_calendar_rule_delete_message),
            confirmLabel = stringResource(R.string.integ_delete),
            onConfirm = {
                confirmDelete = false
                actions.onDelete()
            },
            onDismiss = { confirmDelete = false },
            destructive = true,
            icon = AppIcons.Delete,
        )
    }
}

private const val MINUTE_STEP = 5

@Composable
private fun PreviewCard(state: RuleEditUiState, clock: UiClock, f: UiFormatters, actions: RuleEditActions) {
    val tokens = AppTheme.tokens
    AppCard(Modifier.fillMaxWidth(), variant = AppCardVariant.Emphasis) {
        val title = stringResource(R.string.integ_preview_title)
        Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = LocalContentColor.current)
        Spacer(Modifier.size(tokens.spacing.sm))
        if (!state.permission) {
            val text = stringResource(R.string.integ_preview_no_permission)
            Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = LocalContentColor.current)
            Spacer(Modifier.size(tokens.spacing.md))
            AppButton(
                text = stringResource(R.string.integ_calendar_allow),
                onClick = actions.onAllowCalendar,
                variant = AppButtonVariant.Tonal,
                size = AppButtonSize.Small,
                leadingIcon = AppIcons.Lock,
            )
            return@AppCard
        }
        val now = rememberNow(60_000L)
        val (today, tomorrow) = state.preview(now, clock)
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
            PlanRow(stringResource(R.string.integ_preview_today), today, clock, f)
            PlanRow(stringResource(R.string.integ_preview_tomorrow), tomorrow, clock, f)
        }
    }
}

@Composable
private fun PlanRow(dayLabel: String, plan: DayPlan, clock: UiClock, f: UiFormatters) {
    val tokens = AppTheme.tokens
    val content = LocalContentColor.current
    val zone = clock.zone()
    val (headline, detail) = when (plan) {
        is DayPlan.Alarm -> {
            val time = f.time.time(plan.alarmAt, zone)
            val event = plan.event.title.ifBlank { stringResource(R.string.integ_calendar_rule_untitled) }
            val forText = if (plan.event.allDay) {
                stringResource(R.string.integ_preview_for_all_day, event)
            } else {
                stringResource(R.string.integ_preview_for_event, event, f.time.time(plan.event.begin, zone))
            }
            val notes = listOfNotNull(
                stringResource(R.string.integ_preview_raised).takeIf { plan.raisedToEarliest },
                stringResource(R.string.integ_preview_passed).takeIf { plan.inPast },
            )
            time to (listOf(forText) + notes).joinToString("\n")
        }
        is DayPlan.TooLate -> stringResource(R.string.integ_preview_no_alarm) to stringResource(
            R.string.integ_preview_too_late,
            plan.event.title.ifBlank { stringResource(R.string.integ_calendar_rule_untitled) },
            f.time.time(plan.wouldRingAt, zone),
        )
        is DayPlan.NoEvents -> stringResource(R.string.integ_preview_no_alarm) to stringResource(R.string.integ_preview_no_events)
        is DayPlan.DayNotSelected -> stringResource(R.string.integ_preview_no_alarm) to stringResource(R.string.integ_preview_day_off)
    }
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Icon(
            if (plan is DayPlan.Alarm) AppIcons.Alarm else AppIcons.AlarmOff,
            contentDescription = null,
            tint = content,
            modifier = Modifier.padding(top = 2.dp).size(22.dp),
        )
        Spacer(Modifier.width(tokens.spacing.md))
        Column(Modifier.weight(1f)) {
            Text(dayLabel, style = tokens.typography.labelLarge.thaiSafe(dayLabel), color = content.copy(alpha = 0.85f))
            Text(headline, style = tokens.typography.titleLarge.thaiSafe(headline), color = content)
            Text(detail, style = tokens.typography.bodyMedium.thaiSafe(detail), color = content.copy(alpha = 0.85f))
        }
    }
}
