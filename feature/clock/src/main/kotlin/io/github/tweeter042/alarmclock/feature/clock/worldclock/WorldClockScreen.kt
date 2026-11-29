package io.github.tweeter042.alarmclock.feature.clock.worldclock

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockDisplay
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFab
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.EmptyState
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.preview.isThaiLocale
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.clock.ClockTestTags
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.feature.clock.ui.DragReorderState
import io.github.tweeter042.alarmclock.feature.clock.ui.dragHandle
import io.github.tweeter042.alarmclock.feature.clock.ui.draggedItem
import io.github.tweeter042.alarmclock.feature.clock.ui.rememberDragReorderState
import java.time.Instant
import java.time.ZoneId

/** Callbacks of [WorldClockScreen]. */
@Immutable
internal class WorldClockActions(
    val onAdd: () -> Unit = {},
    val onOpen: (ResolvedCity) -> Unit = {},
    val onRemove: (ResolvedCity) -> Unit = {},
    val onMove: (ResolvedCity, Int) -> Unit = { _, _ -> },
    val onReorder: (List<Long>) -> Unit = {},
)

/**
 * The World clock tab: the local time large in the theme's clock face with today's date, then
 * the saved cities (local time, relative day, hour difference, day or night). Swipe a city away
 * (with undo), tap it for a big clock; in [reordering] mode cities move by drag handle or buttons.
 */
@Composable
internal fun WorldClockScreen(
    state: WorldClockUiState,
    actions: WorldClockActions,
    reordering: Boolean,
    snackbarHostState: SnackbarHostState,
    topActions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    AppScaffold(
        title = stringResource(R.string.clock_world_title),
        subtitle = if (reordering) stringResource(R.string.clock_world_drag) else null,
        modifier = modifier.testTag(ClockTestTags.WORLD_CLOCK),
        actions = topActions,
        floatingActionButton = {
            if (state.loaded && !reordering) {
                AppFab(icon = AppIcons.Add, contentDescription = stringResource(R.string.clock_world_add), onClick = actions.onAdd)
            }
        },
        snackbarHostState = snackbarHostState,
    ) { padding ->
        if (!state.loaded) {
            Box(Modifier.fillMaxSize().padding(padding)) { LoadingState() }
        } else {
            CityList(state, actions, reordering, padding)
        }
    }
}

@Composable
private fun CityList(state: WorldClockUiState, actions: WorldClockActions, reordering: Boolean, padding: PaddingValues) {
    val spacing = AppTheme.spacing
    val now = rememberNow(MINUTE)
    val zone = rememberZone()
    val listState = rememberLazyListState()

    // While dragging (and until the saved order comes back) the list shows the dragged order.
    var pendingOrder by remember { mutableStateOf<List<Long>?>(null) }
    val byId = remember(state.cities) { state.cities.associateBy { it.clock.id } }
    val shown = remember(state.cities, pendingOrder) {
        val order = pendingOrder ?: return@remember state.cities
        order.mapNotNull(byId::get) + state.cities.filter { it.clock.id !in order }
    }
    val reorder = rememberDragReorderState(
        listState = listState,
        onMove = { from, to ->
            val ids = (pendingOrder ?: shown.map { it.clock.id }).toMutableList()
            val a = ids.indexOf(from as Long)
            val b = ids.indexOf(to as Long)
            if (a >= 0 && b >= 0) pendingOrder = WorldClockOrder.moveTo(ids, a, b)
        },
        canMove = { it is Long },
    )
    // Once no drag is in progress, every new list from the repository is the truth again.
    LaunchedEffect(state.cities) {
        if (reorder.draggingKey == null) pendingOrder = null
    }
    // The drag handle keeps the first lambda it gets: it reads the saved order through state.
    val savedIds by rememberUpdatedState(state.cities.map { it.clock.id })
    val onDragEnd: () -> Unit = {
        val order = pendingOrder
        when {
            order == null -> Unit
            // Dropped where it started: nothing to save, nothing will come back.
            order == savedIds -> pendingOrder = null
            else -> actions.onReorder(order)
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + FAB_CLEARANCE),
        verticalArrangement = Arrangement.spacedBy(spacing.gutter),
        modifier = Modifier.fillMaxSize().testTag(ClockTestTags.WORLD_LIST),
    ) {
        // Reordering is about the list: the hero makes room for it.
        if (!reordering) item(key = "hero", contentType = "hero") { LocalTimeHero(now, zone) }
        if (state.cities.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                EmptyState(
                    icon = AppIcons.WorldClock,
                    title = stringResource(R.string.clock_world_empty_title),
                    body = stringResource(R.string.clock_world_empty_body),
                    actionLabel = stringResource(R.string.clock_world_add),
                    onAction = actions.onAdd,
                )
            }
        }
        itemsIndexed(shown, key = { _, city -> city.clock.id }, contentType = { _, _ -> "city" }) { index, city ->
            val id = city.clock.id
            val rowModifier = Modifier
                .padding(horizontal = spacing.screen)
                .testTag(ClockTestTags.city(id))
            if (reordering) {
                ReorderCityRow(
                    city = city,
                    now = now,
                    local = zone,
                    canMoveUp = index > 0,
                    canMoveDown = index < shown.lastIndex,
                    onMove = { delta -> actions.onMove(city, delta) },
                    reorder = reorder,
                    onDragEnd = onDragEnd,
                    modifier = rowModifier.then(if (reorder.draggingKey == id) Modifier.draggedItem(reorder, id) else Modifier.animateItem()),
                )
            } else {
                SwipeToRemove(onRemove = { actions.onRemove(city) }, modifier = Modifier.animateItem().then(rowModifier)) {
                    CityRow(city, now, zone, onOpen = { actions.onOpen(city) }, onRemove = { actions.onRemove(city) })
                }
            }
        }
    }
}

/** Local time in the theme's clock face, today's date and where "here" is. */
@Composable
private fun LocalTimeHero(nowMillis: Long, zone: ZoneId) {
    val spacing = AppTheme.spacing
    val formatters = rememberUiFormatters()
    val region = LocalRegionSettings.current
    val thai = isThaiLocale()
    val at = Instant.ofEpochMilli(nowMillis).atZone(zone)
    val here = CityCatalog.primaryFor(zone.id)?.name(thai) ?: WorldTime.fallbackName(zone.id)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.screen, vertical = spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ClockDisplay(time = at.toLocalTime(), use24h = formatters.time.use24h, numerals = region.numerals, size = ClockSize.Hero)
        Spacer(Modifier.height(spacing.sm))
        Text(
            text = formatters.time.dateLong(at.toLocalDate()),
            style = AppTheme.typography.titleMedium,
            color = AppTheme.colors.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.clock_world_zone_line, here, gmtText(zone, nowMillis)),
            style = AppTheme.typography.bodyMedium,
            color = AppTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CityRow(city: ResolvedCity, now: Long, local: ZoneId, onOpen: () -> Unit, onRemove: () -> Unit) {
    val formatters = rememberUiFormatters()
    val region = LocalRegionSettings.current
    val thai = isThaiLocale()
    val zone = WorldTime.zone(city.zoneId)
    val at = Instant.ofEpochMilli(now).atZone(zone)
    val name = city.name(thai)
    val offsets = offsetTexts(zone, local, now)
    val day = WorldTime.isDaytime(at.toLocalTime())
    val spoken = listOfNotNull(
        name,
        city.country(thai),
        formatters.time.time(at.toLocalTime()),
        offsets.spoken,
        stringResource(if (day) R.string.clock_world_daytime else R.string.clock_world_night),
    ).joinToString(", ")
    val removeLabel = stringResource(R.string.clock_world_remove_city, name)
    AppCard(
        onClick = onOpen,
        onClickLabel = stringResource(R.string.clock_world_open_cd, name),
        modifier = Modifier.semantics { customActions = listOf(CustomAccessibilityAction(removeLabel) { onRemove(); true }) },
    ) {
        Row(Modifier.clearAndSetSemantics { contentDescription = spoken }, verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (day) AppIcons.Sun else AppIcons.Night,
                contentDescription = null,
                tint = AppTheme.colors.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(AppTheme.spacing.md))
            Column(Modifier.weight(1f)) {
                Text(name, style = AppTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(offsets.visible, style = AppTheme.typography.bodySmall, color = AppTheme.colors.onSurfaceVariant, maxLines = 2)
            }
            Spacer(Modifier.width(AppTheme.spacing.sm))
            ClockDisplay(time = at.toLocalTime(), use24h = formatters.time.use24h, numerals = region.numerals, size = ClockSize.Compact)
        }
    }
}

@Composable
private fun ReorderCityRow(
    city: ResolvedCity,
    now: Long,
    local: ZoneId,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    reorder: DragReorderState,
    onDragEnd: () -> Unit,
    modifier: Modifier,
) {
    val thai = isThaiLocale()
    val zone = WorldTime.zone(city.zoneId)
    val name = city.name(thai)
    val upLabel = stringResource(R.string.clock_world_move_up)
    val downLabel = stringResource(R.string.clock_world_move_down)
    AppCard(
        modifier = modifier.semantics {
            customActions = buildList {
                if (canMoveUp) add(CustomAccessibilityAction(upLabel) { onMove(-1); true })
                if (canMoveDown) add(CustomAccessibilityAction(downLabel) { onMove(1); true })
            }
        },
        contentPadding = PaddingValues(horizontal = AppTheme.spacing.xs, vertical = AppTheme.spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).dragHandle(reorder, city.clock.id, onDragEnd), contentAlignment = Alignment.Center) {
                Icon(AppIcons.DragHandle, contentDescription = stringResource(R.string.clock_world_drag), tint = AppTheme.colors.onSurfaceVariant)
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = AppTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(offsetTexts(zone, local, now).visible, style = AppTheme.typography.bodySmall, color = AppTheme.colors.onSurfaceVariant, maxLines = 2)
            }
            AppIconButton(AppIcons.ExpandLess, upLabel, onClick = { onMove(-1) }, enabled = canMoveUp)
            AppIconButton(AppIcons.ExpandMore, downLabel, onClick = { onMove(1) }, enabled = canMoveDown)
        }
    }
}

/** Swipe either way to remove, over a themed "Remove" background. */
@Composable
private fun SwipeToRemove(onRemove: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        onDismiss = { value -> if (value != SwipeToDismissBoxValue.Settled) onRemove() },
        backgroundContent = {
            val direction = state.dismissDirection
            if (direction != SwipeToDismissBoxValue.Settled) {
                val tokens = AppTheme.tokens
                Box(
                    Modifier
                        .fillMaxSize()
                        .themedContainer(tokens.shapes.card, SolidColor(tokens.colors.error), null, ShadowSpec.None)
                        .padding(horizontal = AppTheme.spacing.xl),
                    contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Delete, contentDescription = null, tint = tokens.colors.onError)
                        Spacer(Modifier.width(AppTheme.spacing.sm))
                        Text(stringResource(R.string.clock_world_swipe_remove), style = AppTheme.typography.labelLarge, color = tokens.colors.onError)
                    }
                }
            }
        },
    ) { content() }
}

private const val MINUTE = 60_000L
private val FAB_CLEARANCE = 88.dp
