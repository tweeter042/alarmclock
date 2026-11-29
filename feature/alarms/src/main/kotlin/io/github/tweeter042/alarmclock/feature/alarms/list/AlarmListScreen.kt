package io.github.tweeter042.alarmclock.feature.alarms.list

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDivider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFab
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSwitch
import io.github.tweeter042.alarmclock.core.designsystem.component.HoverCardBox
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.ProgressRing
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.permission.NotificationPermissionCard
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.details.AlarmListContext
import io.github.tweeter042.alarmclock.feature.alarms.details.AlarmRowHoverCard
import io.github.tweeter042.alarmclock.feature.alarms.details.NextAlarmHoverCard
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmListLogic
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmSection
import io.github.tweeter042.alarmclock.feature.alarms.ui.dayAndTimeLabel
import io.github.tweeter042.alarmclock.feature.alarms.ui.rememberDayTimeLabel
import io.github.tweeter042.alarmclock.feature.alarms.ui.GroupSwatch
import io.github.tweeter042.alarmclock.feature.alarms.ui.thaiSafe
import java.time.Instant

/** Callbacks of [AlarmListScreen]. */
@Immutable
internal class AlarmListActions(
    val onAdd: () -> Unit = {},
    val onOpen: (Alarm) -> Unit = {},
    val onToggle: (Alarm, Boolean) -> Unit = { _, _ -> },
    val onStartSelection: (Alarm) -> Unit = {},
    val onToggleSelected: (Alarm) -> Unit = {},
    val onMore: (Alarm) -> Unit = {},
    val onDelete: (Alarm) -> Unit = {},
    val onDuplicate: (Alarm) -> Unit = {},
    val onToggleGroup: (AlarmGroup, Boolean) -> Unit = { _, _ -> },
    val onToggleCollapsed: (Long) -> Unit = {},
    val onExitSelection: () -> Unit = {},
    val onToggleSelectAll: () -> Unit = {},
    val onBulkEnable: (Boolean) -> Unit = {},
    val onBulkDuplicate: () -> Unit = {},
    val onBulkMove: () -> Unit = {},
    val onBulkDelete: () -> Unit = {},
    val onNap: () -> Unit = {},
)

/** Test tags (shell tests and screenshots find the screen by these). */
object AlarmsTestTags {
    const val LIST = "alarms:list"
    const val EDITOR = "alarms:editor"
    const val EDITOR_LIST = "alarms:editor:list"
    /** The editor's "Deletes itself after it rings" row (one-time alarms set by another app). */
    const val EDITOR_DELETES_ITSELF = "alarms:editor:deletes-itself"
    const val GROUPS = "alarms:groups"
    /** The S Pen / mouse hover card (an alarm row's or the header's). */
    const val HOVER_CARD = "alarms:hover-card"
    fun alarm(id: Long) = "alarms:alarm:$id"
}

/**
 * The home screen: One UI large title "Alarms" whose subtitle tells when the next alarm rings,
 * alarms grouped by [AlarmGroup] (collapsible, with a group switch) and then the ungrouped ones.
 * Long press starts multi-select (bulk actions in a bar at the bottom); swipe deletes.
 * Hovering the S Pen (or a mouse) over an alarm, or over the "Next alarm" subtitle, shows that
 * alarm's details in a floating card without touching it.
 *
 * @param topActions the top-bar actions outside multi-select (nap, groups, menu, settings).
 */
@Composable
internal fun AlarmListScreen(
    state: AlarmListUiState,
    actions: AlarmListActions,
    snackbarHostState: SnackbarHostState,
    topActions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val selecting = state.selectionMode
    BackHandler(enabled = selecting, onBack = actions.onExitSelection)
    val nowMillis = rememberNow(MINUTE)
    val title = when {
        !selecting -> stringResource(R.string.alarms_title)
        state.selection.isEmpty() -> stringResource(R.string.alarms_selection_none)
        else -> rememberUiFormatters().time.localize(pluralStringResource(R.plurals.alarms_selection_title, state.selection.size, state.selection.size))
    }
    AppScaffold(
        title = title,
        subtitle = if (selecting || !state.loaded) null else nextAlarmSubtitle(state, nowMillis),
        subtitleHoverCard = if (selecting || !state.loaded) null else nextAlarmHoverCard(state, nowMillis),
        modifier = modifier.testTag(AlarmsTestTags.LIST),
        navigationIcon = if (selecting) {
            { AppIconButton(AppIcons.Close, stringResource(R.string.alarms_selection_close), actions.onExitSelection) }
        } else {
            null
        },
        actions = {
            if (selecting) {
                AppIconButton(
                    icon = AppIcons.Checklist,
                    contentDescription = stringResource(if (state.allSelected) R.string.alarms_selection_clear else R.string.alarms_selection_all),
                    onClick = actions.onToggleSelectAll,
                )
            } else {
                topActions()
            }
        },
        bottomBar = {
            if (selecting) SelectionBar(enabled = state.selection.isNotEmpty(), actions = actions)
        },
        floatingActionButton = {
            if (!selecting && state.loaded && !state.isEmpty) {
                AppFab(icon = AppIcons.Add, contentDescription = stringResource(R.string.alarms_add), onClick = actions.onAdd)
            }
        },
        snackbarHostState = snackbarHostState,
    ) { padding ->
        when {
            !state.loaded -> Box(Modifier.fillMaxSize().padding(padding)) { LoadingState() }
            state.isEmpty -> EmptyAlarms(padding, onAdd = actions.onAdd, onNap = actions.onNap)
            else -> AlarmList(state, actions, padding, nowMillis)
        }
    }
}

@Composable
private fun AlarmList(state: AlarmListUiState, actions: AlarmListActions, padding: PaddingValues, nowMillis: Long) {
    val spacing = AppTheme.spacing
    val listState = rememberLazyListState()
    val context = remember(state.alarms, state.groups, state.holidays) { state.hoverContext() }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            start = spacing.screen,
            end = spacing.screen,
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding() + FAB_CLEARANCE,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.gutter),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "notifications", contentType = "notifications") { NotificationPermissionCard() }
        state.sections.forEach { section ->
            when (section) {
                is AlarmSection.Group -> {
                    item(key = section.key, contentType = "group") {
                        GroupHeader(
                            section = section,
                            selectionMode = state.selectionMode,
                            onToggleCollapsed = { actions.onToggleCollapsed(section.group.id) },
                            onToggleEnabled = { actions.onToggleGroup(section.group, it) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                    if (!section.collapsed) alarmItems(section.alarms, state, actions, nowMillis, context)
                }
                is AlarmSection.Ungrouped -> {
                    if (section.showHeader) {
                        item(key = section.key, contentType = "header") {
                            SectionHeader(stringResource(R.string.alarms_section_other), Modifier.animateItem())
                        }
                    }
                    alarmItems(section.alarms, state, actions, nowMillis, context)
                }
            }
        }
    }
}

private fun LazyListScope.alarmItems(
    alarms: List<Alarm>,
    state: AlarmListUiState,
    actions: AlarmListActions,
    nowMillis: Long,
    context: AlarmListContext,
) {
    items(alarms, key = { it.id }, contentType = { "alarm" }) { alarm ->
        val groupOff = AlarmListLogic.groupOffName(alarm, state.groups)
        val selected = alarm.id in state.selection
        val zone = rememberZone()
        val snooze = state.snoozes[alarm.id]
        val nextRingAt = remember(alarm, state.groups, state.holidays, snooze, nowMillis, zone) {
            AlarmListLogic.nextRing(alarm, state.groups, state.holidays, Instant.ofEpochMilli(nowMillis).atZone(zone), snooze)
        }
        // Its snoozed ring, when that is what rings next.
        val snoozedUntil = snooze?.until?.takeIf { it == nextRingAt }
        SwipeToDelete(
            enabled = !state.selectionMode,
            onDelete = { actions.onDelete(alarm) },
            modifier = Modifier.animateItem().testTag(AlarmsTestTags.alarm(alarm.id)),
        ) {
            // The S Pen / mouse hover card: watches the pointer only, the row keeps every gesture.
            HoverCardBox(card = { AlarmRowHoverCard(alarm, nextRingAt, snoozedUntil, context, nowMillis) }) {
                AlarmCard(
                    alarm = alarm,
                    groupOffName = groupOff,
                    selectionMode = state.selectionMode,
                    selected = selected,
                    nowMillis = nowMillis,
                    nextRingAt = nextRingAt,
                    snoozed = snoozedUntil != null,
                    onClick = { if (state.selectionMode) actions.onToggleSelected(alarm) else actions.onOpen(alarm) },
                    onLongClick = { if (state.selectionMode) actions.onToggleSelected(alarm) else actions.onStartSelection(alarm) },
                    onToggle = { actions.onToggle(alarm, it) },
                    onMore = { actions.onMore(alarm) },
                    onDelete = { actions.onDelete(alarm) },
                    onDuplicate = { actions.onDuplicate(alarm) },
                )
            }
        }
    }
}

/**
 * The hover card of the ring the "Next alarm …" subtitle names (an alarm of the list, a calendar
 * rule's alarm or a nap), or null when nothing is about to ring.
 */
private fun nextAlarmHoverCard(state: AlarmListUiState, nowMillis: Long): (@Composable () -> Unit)? {
    val next = state.nextAlarm?.takeIf { it.triggerAt > nowMillis } ?: return null
    // The end of a snooze: the engine's next alarm is then that alarm's snoozed ring.
    val snoozedUntil = state.snoozes[next.sourceId]?.until?.takeIf { next.kind == RingKind.ALARM && it == next.triggerAt }
    return { NextAlarmHoverCard(next, state.hoverContext(), state.calendarRules, snoozedUntil, nowMillis) }
}

/** What the hover cards need to know about the whole list. */
private fun AlarmListUiState.hoverContext() = AlarmListContext(alarms, groups, holidays)

/** "Next alarm in 7 h 23 min · Fri 06:30", "All alarms are off" or "No alarms set". */
@Composable
internal fun nextAlarmSubtitle(state: AlarmListUiState, nowMillis: Long): String {
    val next = state.nextAlarm
    if (next == null || next.triggerAt <= nowMillis) {
        return stringResource(if (state.alarms.isEmpty()) R.string.alarms_header_no_alarms else R.string.alarms_header_all_off)
    }
    val formatters = rememberUiFormatters()
    val zone = rememberZone()
    val dayTime = rememberDayTimeLabel()
    return stringResource(
        R.string.alarms_header_next,
        formatters.duration.until(next.triggerAt - nowMillis),
        dayAndTimeLabel(formatters, next.triggerAt, zone, nowMillis, dayTime),
    )
}

@Composable
private fun GroupHeader(
    section: AlarmSection.Group,
    selectionMode: Boolean,
    onToggleCollapsed: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val group = section.group
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val toggleLabel = stringResource(if (section.collapsed) R.string.alarms_group_expand else R.string.alarms_group_collapse, group.name)
    val stateText = stringResource(if (section.collapsed) R.string.alarms_state_collapsed else R.string.alarms_state_expanded)
    val switchLabel = stringResource(R.string.alarms_group_switch, group.name)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .weight(1f)
                .clip(tokens.shapes.button)
                .clickable(onClickLabel = toggleLabel, role = Role.Button, onClick = onToggleCollapsed)
                .semantics { stateDescription = stateText },
        ) {
            val status = if (group.enabled) {
                formatters.time.localize(pluralStringResource(R.plurals.alarms_group_count, section.alarms.size, section.alarms.size))
            } else {
                stringResource(R.string.alarms_group_off)
            }
            // SectionHeader keeps the name readable: with large text or a long name it wraps the
            // name and moves the colour, status and chevron below it.
            SectionHeader(
                text = group.name,
                action = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GroupSwatch(group.colorIndex, dotSize = 10.dp)
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = status,
                            style = tokens.typography.labelMedium.thaiSafe(status),
                            color = tokens.colors.onSurfaceVariant,
                        )
                        Icon(
                            imageVector = if (section.collapsed) AppIcons.ExpandMore else AppIcons.ExpandLess,
                            contentDescription = null,
                            tint = tokens.colors.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                },
            )
        }
        if (!selectionMode) {
            AppSwitch(
                checked = group.enabled,
                onCheckedChange = onToggleEnabled,
                modifier = Modifier
                    .padding(start = 4.dp, end = AppTheme.spacing.xs, top = AppTheme.spacing.sm)
                    .semantics { contentDescription = switchLabel },
            )
        }
    }
}

@Composable
private fun SelectionBar(enabled: Boolean, actions: AlarmListActions) {
    val tokens = AppTheme.tokens
    Column(Modifier.fillMaxWidth().background(tokens.colors.bar)) {
        AppDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
            BarAction(AppIcons.AlarmOn, stringResource(R.string.alarms_bulk_on), enabled) { actions.onBulkEnable(true) }
            BarAction(AppIcons.AlarmOff, stringResource(R.string.alarms_bulk_off), enabled) { actions.onBulkEnable(false) }
            BarAction(AppIcons.Copy, stringResource(R.string.alarms_bulk_duplicate), enabled, actions.onBulkDuplicate)
            BarAction(AppIcons.Folder, stringResource(R.string.alarms_bulk_move), enabled, actions.onBulkMove)
            BarAction(AppIcons.Delete, stringResource(R.string.alarms_bulk_delete), enabled, actions.onBulkDelete)
        }
    }
}

@Composable
private fun RowScope.BarAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val tokens = AppTheme.tokens
    val color = if (enabled) tokens.colors.onBackground else tokens.colors.disabledContent
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = 56.dp)
            .clip(tokens.shapes.button)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color)
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = tokens.typography.labelMedium,
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The empty list: a small themed "night to morning" dial, a friendly line and the main actions. */
@Composable
private fun EmptyAlarms(padding: PaddingValues, onAdd: () -> Unit, onNap: () -> Unit) {
    val tokens = AppTheme.tokens
    LazyColumn(
        contentPadding = PaddingValues(
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding() + FAB_CLEARANCE,
            start = tokens.spacing.xl,
            end = tokens.spacing.xl,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize(),
    ) {
        item { NotificationPermissionCard(Modifier.padding(bottom = tokens.spacing.lg)) }
        item { EmptyIllustration(Modifier.padding(top = tokens.spacing.lg)) }
        item {
            Text(
                text = stringResource(R.string.alarms_empty_title),
                style = tokens.typography.headlineSmall,
                color = tokens.colors.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = tokens.spacing.xl),
            )
        }
        item {
            Text(
                text = stringResource(R.string.alarms_empty_body),
                style = tokens.typography.bodyLarge,
                color = tokens.colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 360.dp).padding(top = tokens.spacing.sm),
            )
        }
        item {
            AppButton(
                text = stringResource(R.string.alarms_add),
                onClick = onAdd,
                size = AppButtonSize.Large,
                leadingIcon = AppIcons.AlarmAdd,
                modifier = Modifier.padding(top = tokens.spacing.xl),
            )
        }
        item {
            AppButton(
                text = stringResource(R.string.alarms_empty_nap),
                onClick = onNap,
                variant = AppButtonVariant.Text,
                leadingIcon = AppIcons.Nap,
                modifier = Modifier.padding(top = tokens.spacing.sm),
            )
        }
    }
}

/** A dial from night to morning: the theme's progress ring around an alarm clock, moon and sun beside it. */
@Composable
private fun EmptyIllustration(modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    // Decorative: hidden from screen readers (the title below says it all).
    Box(modifier.size(220.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        ProgressRing(progress = 0.72f, size = 176.dp, strokeWidth = 12.dp) {
            Icon(AppIcons.Alarm, contentDescription = null, tint = c.primary, modifier = Modifier.size(72.dp))
        }
        Box(Modifier.align(Alignment.TopStart).offset(x = 6.dp, y = 10.dp)) { LeadingIcon(AppIcons.Night) }
        Box(Modifier.align(Alignment.TopEnd).offset(x = (-6).dp, y = 10.dp)) { LeadingIcon(AppIcons.Sun) }
        Box(Modifier.align(Alignment.BottomEnd).offset(x = (-14).dp, y = (-8).dp)) { LeadingIcon(AppIcons.Snooze) }
    }
}

/** A ring time label for sheets and snackbars, e.g. "Mon 06:30". */
@Composable
internal fun ringTimeLabel(epochMillis: Long, nowMillis: Long): String {
    val formatters = rememberUiFormatters()
    val zone = rememberZone()
    val dayTime = rememberDayTimeLabel()
    return dayAndTimeLabel(formatters, epochMillis, zone, nowMillis, dayTime)
}

private const val MINUTE = 60_000L

private val FAB_CLEARANCE = 96.dp
