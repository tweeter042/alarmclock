package io.github.tweeter042.alarmclock.feature.integrations.ui.holidays

import android.Manifest
import android.content.res.Resources
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.feature.integrations.ui.Pill
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppConfirmDialog
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFab
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSwitch
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.EmptyState
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.entity.HolidaySource
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.permission.PermissionPrompts
import io.github.tweeter042.alarmclock.core.ui.permission.rememberPermissionRequester
import io.github.tweeter042.alarmclock.core.ui.picker.DatePickerSheet
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.feature.integrations.R
import io.github.tweeter042.alarmclock.feature.integrations.ui.CalendarChooserSheet
import io.github.tweeter042.alarmclock.feature.integrations.ui.Group
import io.github.tweeter042.alarmclock.feature.integrations.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.integrations.ui.IntegScaffold
import io.github.tweeter042.alarmclock.feature.integrations.ui.StatusLine
import io.github.tweeter042.alarmclock.feature.integrations.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.integrations.ui.groupContentPadding
import io.github.tweeter042.alarmclock.feature.integrations.ui.rememberFabExpanded
import io.github.tweeter042.alarmclock.feature.integrations.ui.thaiSafe
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

internal object HolidaysTestTags {
    const val LIST = "integ_holidays_list"
}

/** The callbacks of [HolidaysScreen]. */
internal class HolidaysActions(
    val onBack: () -> Unit = {},
    val onPreviousYear: () -> Unit = {},
    val onNextYear: () -> Unit = {},
    val onBuiltIn: (Boolean) -> Unit = {},
    val onToggle: (Holiday, Boolean) -> Unit = { _, _ -> },
    val onChooseCalendars: () -> Unit = {},
    val onImport: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onEdit: (Holiday) -> Unit = {},
)

@Composable
internal fun HolidaysRoute(navController: NavHostController) {
    val clock = LocalUiClock.current
    val vm = appViewModel { graph -> HolidaysViewModel(graph.settings, graph.holidays, graph.holidayProvider, graph.calendar, clock, graph.calendarRules) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources by rememberUpdatedState(LocalResources.current)
    val formatters by rememberUpdatedState(rememberUiFormatters())
    var choosing by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<HolidayDraft?>(null) }

    val requester = rememberPermissionRequester(listOf(Manifest.permission.READ_CALENDAR)) { granted ->
        vm.refreshCalendars()
        if (granted) choosing = true
    }
    PermissionPrompts(
        requester,
        rationaleTitle = stringResource(R.string.integ_calendar_permission_title),
        rationaleMessage = stringResource(R.string.integ_holidays_permission_body),
        icon = AppIcons.Calendar,
    )
    LifecycleResumeEffect(vm) {
        vm.refreshCalendars()
        onPauseOrDispose { }
    }
    LaunchedEffect(vm) {
        vm.events.collect { event -> snackbar.showSnackbar(holidaysEventMessage(event, resources, formatters)) }
    }

    HolidaysScreen(
        state = state,
        snackbar = snackbar,
        actions = HolidaysActions(
            onBack = { navController.popBackStack() },
            onPreviousYear = vm::previousYear,
            onNextYear = vm::nextYear,
            onBuiltIn = vm::setBuiltIn,
            onToggle = vm::setEnabled,
            onChooseCalendars = { if (requester.isGranted) choosing = true else requester.request() },
            onImport = vm::importNow,
            onAdd = {
                val today = Instant.ofEpochMilli(clock.now()).atZone(clock.zone()).toLocalDate()
                val date = if (state.year == today.year) today else LocalDate.of(state.year, 1, 1)
                editing = HolidayDraft(existing = null, date = date, name = "", otherName = "")
            },
            onEdit = { holiday -> editing = HolidayDraft.of(holiday, state.language) },
        ),
    )

    if (choosing) {
        CalendarChooserSheet(
            title = stringResource(R.string.integ_holidays_choose_title),
            hint = stringResource(R.string.integ_holidays_choose_hint),
            calendars = state.calendars,
            selected = state.calendarIds.toSet(),
            allOption = false,
            highlightHolidays = true,
            onConfirm = { ids ->
                choosing = false
                vm.chooseCalendars(ids)
            },
            onDismiss = { choosing = false },
        )
    }
    editing?.let { draft ->
        HolidayEditorSheet(
            draft = draft,
            onSave = { date, name, other ->
                vm.saveCustom(draft.existing, date, name, other)
                editing = null
            },
            onDelete = draft.existing?.let { existing -> { vm.deleteCustom(existing); editing = null } },
            onDismiss = { editing = null },
        )
    }
}

/** The snackbar text for [event]: "Imported 12 holidays" with the count in the user's numerals. */
internal fun holidaysEventMessage(event: HolidaysEvent, resources: Resources, formatters: UiFormatters): String = when (event) {
    is HolidaysEvent.Imported -> formatters.time.localize(resources.getQuantityString(R.plurals.integ_holidays_imported, event.count, event.count))
    is HolidaysEvent.Failed -> (event.error as? LocalizedError)?.let { resources.getString(it.messageRes) }
        ?: resources.getString(R.string.integ_error_parse)
}

@Composable
internal fun HolidaysScreen(state: HolidaysUiState, actions: HolidaysActions, snackbar: SnackbarHostState? = null) {
    val f = rememberUiFormatters()
    val thai = state.language == AppLanguage.THAI
    val listState = rememberLazyListState()
    IntegScaffold(
        title = stringResource(R.string.integ_holidays_title),
        onBack = actions.onBack,
        snackbarHostState = snackbar,
        testTag = HolidaysTestTags.LIST,
        listState = listState,
        floatingActionButton = {
            AppFab(
                icon = AppIcons.Add,
                contentDescription = stringResource(R.string.integ_holidays_add),
                onClick = actions.onAdd,
                text = stringResource(R.string.integ_holidays_add),
                expanded = rememberFabExpanded(listState),
            )
        },
    ) {
        item(key = "sources") { Sources(state, f, actions) }
        item(key = "year") { YearSwitcher(state, f, actions) }
        if (state.loaded && state.holidays.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = AppIcons.Flag,
                    title = stringResource(R.string.integ_holidays_empty_title),
                    body = stringResource(R.string.integ_holidays_empty_body),
                )
            }
        }
        state.holidays.groupBy { it.date.monthValue }.toSortedMap().forEach { (month, holidays) ->
            item(key = "month-$month") {
                Group(title = f.time.monthYear(LocalDate.of(state.year, month, 1))) {
                    holidays.forEachIndexed { index, holiday ->
                        if (index > 0) GroupDivider()
                        HolidayRow(holiday, thai, f, actions)
                    }
                }
            }
        }
    }
}

@Composable
private fun Sources(state: HolidaysUiState, f: UiFormatters, actions: HolidaysActions) {
    Group(
        title = stringResource(R.string.integ_holidays_section_sources),
        footer = stringResource(R.string.integ_holidays_lunar_note),
    ) {
        SettingsSwitchRow(
            title = stringResource(R.string.integ_holidays_builtin),
            summary = stringResource(R.string.integ_holidays_builtin_summary),
            checked = state.builtInThai,
            onCheckedChange = actions.onBuiltIn,
            icon = AppIcons.Flag,
        )
        GroupDivider()
        val names = state.chosenCalendarNames
        SettingsValueRow(
            title = stringResource(R.string.integ_holidays_calendars),
            value = when {
                state.chooseCalendarsAgain -> stringResource(R.string.integ_calendars_choose_again)
                names.isNotEmpty() -> names.joinToString(stringResource(R.string.integ_list_separator))
                state.calendarIds.isEmpty() -> stringResource(R.string.integ_holidays_calendars_none)
                else -> pluralStringResource(R.plurals.integ_holidays_calendars_count, state.calendarIds.size, f.time.number(state.calendarIds.size))
            },
            onClick = actions.onChooseCalendars,
            icon = AppIcons.Calendar,
        )
        if (state.chooseCalendarsAgain) {
            StatusLine(stringResource(R.string.integ_holidays_calendars_not_found), StatusTone.WARNING)
        }
        if (state.calendarIds.isNotEmpty()) {
            GroupDivider()
            val now = rememberNow(60_000L)
            val last = state.lastImportAt?.let { stringResource(R.string.integ_holidays_last_import, f.duration.since((now - it).coerceAtLeast(0L))) }
                ?: stringResource(R.string.integ_holidays_never_imported)
            AppListItem(
                headline = if (state.importing) stringResource(R.string.integ_holidays_importing) else last,
                leadingIcon = AppIcons.Refresh,
                trailing = {
                    AppButton(
                        text = stringResource(R.string.integ_holidays_import_now),
                        onClick = actions.onImport,
                        size = AppButtonSize.Small,
                        variant = AppButtonVariant.Tonal,
                        enabled = !state.importing,
                    )
                },
            )
        }
    }
}

@Composable
private fun YearSwitcher(state: HolidaysUiState, f: UiFormatters, actions: HolidaysActions) {
    val tokens = AppTheme.tokens
    val on = state.holidays.count { it.enabled }
    Row(Modifier.fillMaxWidth().padding(top = tokens.spacing.md), verticalAlignment = Alignment.CenterVertically) {
        AppIconButton(
            icon = AppIcons.ChevronLeft,
            contentDescription = stringResource(R.string.integ_holidays_year_previous),
            onClick = actions.onPreviousYear,
            enabled = state.canGoBack,
        )
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = f.time.year(state.year),
                style = tokens.typography.headlineSmall,
                color = tokens.colors.onBackground,
                textAlign = TextAlign.Center,
            )
            if (state.holidays.isNotEmpty()) {
                val count = stringResource(R.string.integ_holidays_count_on, f.time.number(on), f.time.number(state.holidays.size))
                Text(count, style = tokens.typography.labelMedium.thaiSafe(count), color = tokens.colors.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        AppIconButton(
            icon = AppIcons.ChevronRight,
            contentDescription = stringResource(R.string.integ_holidays_year_next),
            onClick = actions.onNextYear,
            enabled = state.canGoForward,
        )
    }
}

@Composable
private fun HolidayRow(holiday: Holiday, thai: Boolean, f: UiFormatters, actions: HolidaysActions) {
    val tokens = AppTheme.tokens
    val name = (if (thai) holiday.nameTh else holiday.nameEn).ifBlank { holiday.nameEn }
    val source = stringResource(
        when (holiday.source) {
            HolidaySource.BUILT_IN -> R.string.integ_holiday_source_builtin
            HolidaySource.CALENDAR -> R.string.integ_holiday_source_calendar
            HolidaySource.CUSTOM -> R.string.integ_holiday_source_custom
        },
    )
    val custom = holiday.source == HolidaySource.CUSTOM
    val date = f.time.dateShort(holiday.date, today = holiday.date)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(
                if (custom) {
                    Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.integ_holiday_edit_title)) { actions.onEdit(holiday) }
                } else {
                    Modifier.toggleable(value = holiday.enabled, role = Role.Switch) { actions.onToggle(holiday, it) }
                },
            )
            .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.listItem),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LeadingIcon(
            when (holiday.source) {
                HolidaySource.BUILT_IN -> AppIcons.Flag
                HolidaySource.CALENDAR -> AppIcons.Calendar
                HolidaySource.CUSTOM -> AppIcons.Star
            },
            enabled = holiday.enabled,
        )
        Spacer(Modifier.width(tokens.spacing.lg))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
            Text(name, style = tokens.typography.titleMedium.thaiSafe(name), color = tokens.colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(date, style = tokens.typography.bodyMedium.thaiSafe(date), color = tokens.colors.onSurfaceVariant)
                Pill(source, emphasized = custom)
            }
        }
        Spacer(Modifier.width(tokens.spacing.md))
        // The whole row toggles (custom rows: the switch alone; the row opens the editor).
        AppSwitch(checked = holiday.enabled, onCheckedChange = if (custom) ({ actions.onToggle(holiday, it) }) else null)
    }
}

/** The form of a holiday of the user's own. Names: [name] in the UI language, [otherName] in the other. */
internal data class HolidayDraft(val existing: Holiday?, val date: LocalDate, val name: String, val otherName: String) {
    companion object {
        fun of(holiday: Holiday, language: AppLanguage): HolidayDraft {
            val thai = language == AppLanguage.THAI
            val primary = if (thai) holiday.nameTh else holiday.nameEn
            val other = if (thai) holiday.nameEn else holiday.nameTh
            return HolidayDraft(holiday, holiday.date, primary, other.takeIf { it != primary }.orEmpty())
        }
    }
}

@Composable
private fun HolidayEditorSheet(
    draft: HolidayDraft,
    onSave: (LocalDate, String, String) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val tokens = AppTheme.tokens
    val f = rememberUiFormatters()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var date by remember(draft) { mutableStateOf(draft.date) }
    var name by remember(draft) { mutableStateOf(draft.name) }
    var other by remember(draft) { mutableStateOf(draft.otherName) }
    var showError by remember(draft) { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    fun close(then: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { then() }
    }
    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        title = stringResource(if (draft.existing == null) R.string.integ_holiday_new_title else R.string.integ_holiday_edit_title),
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            SettingsValueRow(
                title = stringResource(R.string.integ_holiday_date),
                value = f.time.dateLong(date),
                onClick = { pickingDate = true },
                icon = AppIcons.Today,
            )
            AppTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (it.isNotBlank()) showError = false
                },
                label = stringResource(R.string.integ_holiday_name),
                errorText = if (showError) stringResource(R.string.integ_holiday_name_required) else null,
                modifier = Modifier.fillMaxWidth().padding(groupContentPadding()),
            )
            AppTextField(
                value = other,
                onValueChange = { other = it },
                label = stringResource(R.string.integ_holiday_name_other),
                modifier = Modifier.fillMaxWidth().padding(groupContentPadding()),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.md),
                horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onDelete != null) {
                    AppButton(
                        text = stringResource(R.string.integ_delete),
                        onClick = { confirmDelete = true },
                        variant = AppButtonVariant.Danger,
                        leadingIcon = AppIcons.Delete,
                    )
                    Spacer(Modifier.weight(1f))
                }
                AppButton(
                    text = stringResource(R.string.integ_save),
                    onClick = {
                        if (name.isBlank()) {
                            showError = true
                        } else {
                            close { onSave(date, name, other) }
                        }
                    },
                    leadingIcon = AppIcons.Check,
                )
            }
            Spacer(Modifier.size(tokens.spacing.sm))
        }
    }
    if (pickingDate) {
        DatePickerSheet(
            initialDate = date,
            onConfirm = {
                date = it
                pickingDate = false
            },
            onDismiss = { pickingDate = false },
        )
    }
    if (confirmDelete && onDelete != null) {
        AppConfirmDialog(
            title = stringResource(R.string.integ_holiday_delete_title),
            message = stringResource(R.string.integ_holiday_delete_message, f.time.dateLong(draft.date)),
            confirmLabel = stringResource(R.string.integ_delete),
            onConfirm = {
                confirmDelete = false
                close(onDelete)
            },
            onDismiss = { confirmDelete = false },
            destructive = true,
            icon = AppIcons.Delete,
        )
    }
}
