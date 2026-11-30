package io.github.tweeter042.alarmclock.core.ui.picker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.forText
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.ui.R
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/**
 * The date picker's calendar, drawn with the design system on a Material [DatePickerState]
 * (selection, shown month, year range and selectable days stay there). Every label goes through
 * [UiFormatters]: the month title and the year list show the user's year style (Buddhist years),
 * day numbers their numerals, the week starts on their first day. Material's own calendar labels
 * its year list with Gregorian years and offers no way to change that.
 *
 * Tapping the month title switches to the year list; choosing a year goes back to its month (the
 * nearest month of that year with a day that can be chosen).
 *
 * Only months with a day that can be chosen are shown ([DateBounds.clampMonth]): the state's own
 * month is brought into range, so neither a passed initial date nor a year pick can leave the user
 * on a month of disabled days with both arrows off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppCalendar(state: DatePickerState, formatters: UiFormatters, modifier: Modifier = Modifier) {
    var choosingYear by rememberSaveable { mutableStateOf(false) }
    val bounds = remember(state.selectableDates, state.yearRange) {
        (state.selectableDates as? BoundedSelectableDates)?.bounds ?: DateBounds(min = null, max = null, years = state.yearRange)
    }
    val shown = remember(state.displayedMonthMillis, bounds) { bounds.clampMonth(YearMonth.from(utcMillisToDate(state.displayedMonthMillis))) }
    val zone = rememberZone()
    val clock = LocalUiClock.current
    val today = remember(zone, clock) { Instant.ofEpochMilli(clock.now()).atZone(zone).toLocalDate() }
    val years = remember(state.yearRange, state.selectableDates) { state.yearRange.filter(state.selectableDates::isSelectableYear) }
    fun show(month: YearMonth) {
        state.displayedMonthMillis = bounds.clampMonth(month).atDay(1).toUtcMillis()
    }

    Column(modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.md)) {
        CalendarHeader(
            title = formatters.time.monthYear(shown.atDay(1)),
            choosingYear = choosingYear,
            onTitle = { choosingYear = !choosingYear },
            // A neighbouring month is offered when it has a day that can be chosen.
            previous = bounds.previousMonth(shown),
            next = bounds.nextMonth(shown),
            onShow = ::show,
        )
        if (choosingYear) {
            YearList(
                years = years,
                shownYear = shown.year,
                thisYear = today.year,
                label = formatters.time::year,
                onYear = { year ->
                    show(YearMonth.of(year, shown.month))
                    choosingYear = false
                },
            )
        } else {
            MonthGrid(state, shown, today, formatters)
        }
    }
}

@Composable
private fun CalendarHeader(
    title: String,
    choosingYear: Boolean,
    onTitle: () -> Unit,
    previous: YearMonth?,
    next: YearMonth?,
    onShow: (YearMonth) -> Unit,
) {
    val tokens = AppTheme.tokens
    val chooseYear = stringResource(R.string.ui_date_picker_choose_year)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = chooseYear, onClick = onTitle)
                .padding(horizontal = tokens.spacing.sm)
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = tokens.typography.titleMedium.forText(title), color = tokens.colors.onSurface)
            Icon(
                if (choosingYear) AppIcons.ExpandLess else AppIcons.ExpandMore,
                contentDescription = null,
                tint = tokens.colors.onSurfaceVariant,
                modifier = Modifier.padding(start = tokens.spacing.xs),
            )
        }
        if (!choosingYear) {
            AppIconButton(
                AppIcons.ChevronLeft,
                stringResource(R.string.ui_date_picker_previous_month),
                onClick = { previous?.let(onShow) },
                enabled = previous != null,
            )
            AppIconButton(
                AppIcons.ChevronRight,
                stringResource(R.string.ui_date_picker_next_month),
                onClick = { next?.let(onShow) },
                enabled = next != null,
            )
        }
    }
}

/** Weekday initials in the user's week order, then the days of [month] in 7 columns. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonthGrid(state: DatePickerState, month: YearMonth, today: LocalDate, formatters: UiFormatters) {
    val tokens = AppTheme.tokens
    val week = formatters.days.week
    val first = month.atDay(1)
    val offset = week.indexOf(first.dayOfWeek.value).coerceAtLeast(0)
    val cells = offset + month.lengthOfMonth()
    val selected = state.selectedDateMillis?.let(::utcMillisToDate)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = tokens.spacing.xs)) {
            week.forEach { iso ->
                val long = formatters.days.long(iso)
                val narrow = formatters.days.narrow(iso)
                Text(
                    narrow,
                    style = tokens.typography.labelMedium.forText(narrow),
                    color = tokens.colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = long },
                )
            }
        }
        for (row in 0 until (cells + 6) / 7) {
            Row(Modifier.fillMaxWidth()) {
                for (column in 0 until 7) {
                    val day = row * 7 + column - offset + 1
                    if (day < 1 || day > month.lengthOfMonth()) {
                        Box(Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val date = month.atDay(day)
                        DayCell(
                            label = formatters.time.number(day),
                            description = formatters.time.dateLong(date),
                            selected = date == selected,
                            today = date == today,
                            enabled = state.selectableDates.isSelectableDate(date.toUtcMillis()),
                            onClick = { state.selectedDateMillis = date.toUtcMillis() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/** One day: the selection uses the theme's fill (or outline), today is ringed. */
@Composable
private fun DayCell(
    label: String,
    description: String,
    selected: Boolean,
    today: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val outlined = tokens.traits.outlinedPrimary
    val (fill, content) = when {
        selected && outlined -> c.surfaceVariant to c.primary
        selected -> c.primary to c.onPrimary
        !enabled -> Color.Transparent to c.disabledContent
        today -> Color.Transparent to c.primary
        else -> Color.Transparent to c.onSurface
    }
    val border = when {
        selected && outlined -> ContainerBorder(1.5.dp, c.primary)
        today && !selected -> ContainerBorder(1.dp, c.primary)
        else -> null
    }
    Box(
        modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .themedContainer(tokens.shapes.indicator, fill, border, ShadowSpec.None)
            .then(if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = description
                this.selected = selected
                role = Role.Button
                if (enabled) onClick { onClick(); true } else disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = tokens.typography.bodyLarge.forText(label), color = content, textAlign = TextAlign.Center)
    }
}

/** The selectable years, labelled the user's way (Buddhist years), the shown one first in view. */
@Composable
private fun YearList(years: List<Int>, shownYear: Int, thisYear: Int, label: (Int) -> String, onYear: (Int) -> Unit) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val grid = rememberLazyGridState()
    LaunchedEffect(Unit) {
        val index = years.indexOf(shownYear)
        if (index >= 0) grid.scrollToItem((index - 6).coerceAtLeast(0))
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        state = grid,
        modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
    ) {
        items(years, key = { it }) { year ->
            val selected = year == shownYear
            val (fill, content) = when {
                selected && tokens.traits.outlinedPrimary -> c.surfaceVariant to c.primary
                selected -> c.primary to c.onPrimary
                year == thisYear -> Color.Transparent to c.primary
                else -> Color.Transparent to c.onSurface
            }
            val text = label(year)
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .themedContainer(
                        tokens.shapes.chip,
                        fill,
                        if (year == thisYear && !selected) ContainerBorder(1.dp, c.primary) else null,
                        ShadowSpec.None,
                    )
                    .clickable(role = Role.Button, onClick = { onYear(year) })
                    .semantics { this.selected = selected },
                contentAlignment = Alignment.Center,
            ) {
                Text(text, style = tokens.typography.bodyLarge.forText(text), color = content)
            }
        }
    }
}
