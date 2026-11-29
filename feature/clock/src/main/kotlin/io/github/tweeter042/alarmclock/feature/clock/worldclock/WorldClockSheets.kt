package io.github.tweeter042.alarmclock.feature.clock.worldclock

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockDisplay
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSegmentedButtons
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.preview.isThaiLocale
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.theme.ClockFace
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.clock.ClockTestTags
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.feature.clock.ui.ClockSheet
import java.time.Instant

/** "Add city": search by city, country or zone; cities already in the list are marked "Added". */
@Composable
internal fun AddCitySheet(existing: List<ResolvedCity>, onDismiss: () -> Unit, onAdd: (CityChoice) -> Unit) {
    ClockSheet(onDismiss = onDismiss, title = stringResource(R.string.clock_world_add)) { close ->
        AddCityContent(existing, onAdd = {
            onAdd(it)
            close {}
        })
    }
}

@Composable
internal fun AddCityContent(existing: List<ResolvedCity>, onAdd: (CityChoice) -> Unit, initialQuery: String = "") {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val thai = isThaiLocale()
    val now = rememberNow(MINUTE)
    val minute = now / MINUTE
    val results = remember(query, thai, minute) { CitySearch.search(query, thai, Instant.ofEpochMilli(now)) }
    val spacing = AppTheme.spacing
    // A share of the window's height (before the window is measured: a phone-sized default).
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val maxListHeight = if (windowHeight > 0) with(LocalDensity.current) { (windowHeight * LIST_HEIGHT_FRACTION).toDp() } else DEFAULT_LIST_HEIGHT
    Column(Modifier.fillMaxWidth().imePadding()) {
        AppTextField(
            value = query,
            onValueChange = { query = it.take(MAX_QUERY_LENGTH) },
            placeholder = stringResource(R.string.clock_world_search),
            leadingIcon = AppIcons.Search,
            trailing = if (query.isNotEmpty()) {
                { AppIconButton(AppIcons.Close, stringResource(R.string.clock_world_search_clear), onClick = { query = "" }) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xl)
                .testTag(ClockTestTags.CITY_SEARCH),
        )
        Spacer(Modifier.height(spacing.sm))
        if (results.isEmpty()) {
            Text(
                text = stringResource(R.string.clock_world_no_results, query.trim()),
                style = AppTheme.typography.bodyMedium,
                color = AppTheme.colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(spacing.xl),
            )
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = maxListHeight)) {
            items(results, key = { it.city?.id ?: "zone:${it.zoneId}" }) { choice ->
                SearchResultRow(choice, added = existing.any(choice::isShownBy), now = now, thai = thai, onAdd = { onAdd(choice) })
            }
        }
    }
}

@Composable
private fun SearchResultRow(choice: CityChoice, added: Boolean, now: Long, thai: Boolean, onAdd: () -> Unit) {
    val formatters = rememberUiFormatters()
    val zone = WorldTime.zone(choice.zoneId)
    val place = choice.city?.country?.name(thai) ?: choice.zoneId
    AppListItem(
        headline = choice.name(thai),
        supporting = stringResource(R.string.clock_world_zone_line, place, gmtText(zone, now)),
        trailing = {
            if (added) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Check, contentDescription = null, tint = AppTheme.colors.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(AppTheme.spacing.xs))
                    Text(stringResource(R.string.clock_world_added), style = AppTheme.typography.labelMedium, color = AppTheme.colors.primary)
                }
            } else {
                Text(formatters.time.time(now, zone), style = AppTheme.typography.bodyMedium, color = AppTheme.colors.onSurfaceVariant)
            }
        },
        onClick = if (added) null else onAdd,
    )
}

/** A city's big clock: analog dial or the theme's digital face, its date and how far ahead it is. */
@Composable
internal fun CityDetailSheet(city: ResolvedCity, onDismiss: () -> Unit, onRemove: () -> Unit) {
    ClockSheet(onDismiss = onDismiss) { close ->
        // Removed once the sheet is gone (the snackbar then offers Undo).
        CityDetailContent(city, onRemove = { close(onRemove) })
    }
}

@Composable
internal fun CityDetailContent(city: ResolvedCity, onRemove: () -> Unit) {
    val spacing = AppTheme.spacing
    val formatters = rememberUiFormatters()
    val region = LocalRegionSettings.current
    val thai = isThaiLocale()
    val themeFace = AppTheme.clockFace
    var analog by rememberSaveable(city.clock.id) { mutableStateOf(themeFace == ClockFace.ANALOG) }
    val now = rememberNow(SECOND)
    val local = rememberZone()
    val zone = WorldTime.zone(city.zoneId)
    val at = Instant.ofEpochMilli(now).atZone(zone)
    val digitalFace = themeFace.takeIf { it != ClockFace.ANALOG } ?: ClockFace.PLAIN
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = city.name(thai),
            style = AppTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = listOfNotNull(city.country(thai), gmtText(zone, now)).let { parts ->
                if (parts.size == 2) stringResource(R.string.clock_world_zone_line, parts[0], parts[1]) else parts[0]
            },
            style = AppTheme.typography.bodyMedium,
            color = AppTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(spacing.lg))
        ClockDisplay(
            time = at.toLocalTime(),
            use24h = formatters.time.use24h,
            showSeconds = true,
            numerals = region.numerals,
            size = ClockSize.Hero,
            faceOverride = if (analog) ClockFace.ANALOG else digitalFace,
        )
        Spacer(Modifier.height(spacing.md))
        Text(formatters.time.dateLong(at.toLocalDate()), style = AppTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            text = differenceSentence(zone, local, now),
            style = AppTheme.typography.bodyMedium,
            color = AppTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(spacing.lg))
        AppSegmentedButtons(
            options = listOf(stringResource(R.string.clock_world_analog), stringResource(R.string.clock_world_digital)),
            selectedIndex = if (analog) 0 else 1,
            onSelect = { analog = it == 0 },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(spacing.md))
        AppButton(
            text = stringResource(R.string.clock_world_remove),
            onClick = onRemove,
            variant = AppButtonVariant.Text,
            leadingIcon = AppIcons.Delete,
        )
    }
}

private const val MINUTE = 60_000L
private const val SECOND = 1_000L
private const val MAX_QUERY_LENGTH = 60
private const val LIST_HEIGHT_FRACTION = 0.62f
private val DEFAULT_LIST_HEIGHT = 520.dp
