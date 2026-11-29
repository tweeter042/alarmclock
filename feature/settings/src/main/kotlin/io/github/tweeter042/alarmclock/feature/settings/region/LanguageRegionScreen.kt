package io.github.tweeter042.alarmclock.feature.settings.region

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.component.readableAccent
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.settings.YearStyle
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.ui.Choice
import io.github.tweeter042.alarmclock.feature.settings.ui.ChoiceSheet
import io.github.tweeter042.alarmclock.feature.settings.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsGroup
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold
import io.github.tweeter042.alarmclock.feature.settings.ui.labelRes
import io.github.tweeter042.alarmclock.feature.settings.ui.localNameRes
import io.github.tweeter042.alarmclock.feature.settings.ui.nativeNameRes
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

/** First-day-of-week options: 0 = the language's default, then ISO days. */
internal val FIRST_DAY_OPTIONS = listOf(0, 1, 7, 6)

/** The example temperature (31 °C, a Bangkok morning). */
private const val EXAMPLE_CELSIUS = 31.0

internal fun exampleTemperature(unit: TemperatureUnit): Int = when (unit) {
    TemperatureUnit.CELSIUS -> EXAMPLE_CELSIUS.roundToInt()
    TemperatureUnit.FAHRENHEIT -> (EXAMPLE_CELSIUS * 9.0 / 5.0 + 32.0).roundToInt()
}

private enum class RegionSheet { TIME, YEAR, NUMERALS, FIRST_DAY, TEMPERATURE }

/** Settings › Language & region. Every option shows a live example. */
@Composable
internal fun LanguageRegionScreen(
    region: RegionSettings,
    language: AppLanguage,
    onBack: () -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onRegion: (RegionSettings) -> Unit,
) {
    var sheet by rememberSaveable { mutableStateOf<RegionSheet?>(null) }
    val formatters = rememberUiFormatters(region)
    val today = rememberToday()
    SettingsScaffold(
        title = stringResource(R.string.settings_region_title),
        onBack = onBack,
        testTag = SettingsTestTags.LANGUAGE_REGION,
    ) {
        item(key = "example") { RegionExample(region, formatters, today) }
        item(key = "language") {
            SettingsGroup(title = stringResource(R.string.settings_region_language), footer = stringResource(R.string.settings_region_language_footer)) {
                Column(Modifier.selectableGroup()) {
                    AppLanguage.entries.forEach { option ->
                        LanguageRow(option, selected = option == language, onClick = { if (option != language) onLanguage(option) })
                    }
                }
            }
        }
        item(key = "formats") {
            SettingsGroup(title = stringResource(R.string.settings_region_formats)) {
                SettingsValueRow(
                    title = stringResource(R.string.settings_region_time_format),
                    value = stringResource(R.string.settings_region_value_example, stringResource(region.timeFormat.labelRes()), formatters.time.time(19, 45)),
                    onClick = { sheet = RegionSheet.TIME },
                    icon = AppIcons.Schedule,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_region_year),
                    value = stringResource(R.string.settings_region_value_example, stringResource(region.yearStyle.labelRes()), formatters.time.year(today.year)),
                    onClick = { sheet = RegionSheet.YEAR },
                    icon = AppIcons.Calendar,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_region_numerals),
                    value = stringResource(R.string.settings_region_value_example, stringResource(region.numerals.labelRes()), formatters.time.localize("0123456789")),
                    onClick = { sheet = RegionSheet.NUMERALS },
                    icon = AppIcons.Math,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_region_first_day),
                    value = firstDayLabel(region.firstDayOfWeek, formatters),
                    onClick = { sheet = RegionSheet.FIRST_DAY },
                    icon = AppIcons.Today,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_region_temperature),
                    value = temperatureExample(region.temperatureUnit, formatters),
                    onClick = { sheet = RegionSheet.TEMPERATURE },
                    icon = AppIcons.Temperature,
                )
            }
        }
    }

    when (sheet) {
        RegionSheet.TIME -> ChoiceSheet(
            title = stringResource(R.string.settings_region_time_format),
            choices = TimeFormatPref.entries.map { option ->
                Choice(option, stringResource(option.labelRes()), rememberUiFormatters(region.copy(timeFormat = option)).time.time(19, 45))
            },
            selected = region.timeFormat,
            onSelect = { onRegion(region.copy(timeFormat = it)) },
            onDismiss = { sheet = null },
        )
        RegionSheet.YEAR -> ChoiceSheet(
            title = stringResource(R.string.settings_region_year),
            choices = YearStyle.entries.map { option ->
                Choice(option, stringResource(option.labelRes()), rememberUiFormatters(region.copy(yearStyle = option)).time.dateLong(today))
            },
            selected = region.yearStyle,
            onSelect = { onRegion(region.copy(yearStyle = it)) },
            onDismiss = { sheet = null },
        )
        RegionSheet.NUMERALS -> ChoiceSheet(
            title = stringResource(R.string.settings_region_numerals),
            choices = NumeralStyle.entries.map { option ->
                val f = rememberUiFormatters(region.copy(numerals = option))
                Choice(option, stringResource(option.labelRes()), stringResource(R.string.settings_region_numerals_example, f.time.time(7, 30), f.time.dateShort(today)))
            },
            selected = region.numerals,
            onSelect = { onRegion(region.copy(numerals = it)) },
            onDismiss = { sheet = null },
            footer = stringResource(R.string.settings_region_numerals_footer),
        )
        RegionSheet.FIRST_DAY -> ChoiceSheet(
            title = stringResource(R.string.settings_region_first_day),
            choices = FIRST_DAY_OPTIONS.map { option ->
                val f = rememberUiFormatters(region.copy(firstDayOfWeek = option))
                Choice(option, firstDayLabel(option, f), f.days.week.joinToString(" ") { f.days.short(it) })
            },
            selected = region.firstDayOfWeek.takeIf { it in FIRST_DAY_OPTIONS } ?: region.firstDayOfWeek,
            onSelect = { onRegion(region.copy(firstDayOfWeek = it)) },
            onDismiss = { sheet = null },
        )
        RegionSheet.TEMPERATURE -> ChoiceSheet(
            title = stringResource(R.string.settings_region_temperature),
            choices = TemperatureUnit.entries.map { option ->
                Choice(option, stringResource(option.labelRes()), temperatureExample(option, formatters))
            },
            selected = region.temperatureUnit,
            onSelect = { onRegion(region.copy(temperatureUnit = it)) },
            onDismiss = { sheet = null },
        )
        null -> Unit
    }
}

@Composable
private fun rememberToday(): LocalDate {
    val clock = LocalUiClock.current
    return Instant.ofEpochMilli(clock.now()).atZone(clock.zone()).toLocalDate()
}

@Composable
private fun firstDayLabel(isoDay: Int, formatters: UiFormatters): String =
    if (isoDay in 1..7) {
        formatters.days.long(isoDay)
    } else {
        stringResource(R.string.settings_region_first_day_default, formatters.days.long(formatters.options.firstDayOfWeek.value))
    }

@Composable
private fun temperatureExample(unit: TemperatureUnit, formatters: UiFormatters): String = stringResource(
    if (unit == TemperatureUnit.CELSIUS) R.string.settings_temperature_example_c else R.string.settings_temperature_example_f,
    formatters.time.number(exampleTemperature(unit)),
)

/** "Sunday 29 November 2569 · 07:30 · 31 °C" in the chosen formats. */
@Composable
private fun RegionExample(region: RegionSettings, formatters: UiFormatters, today: LocalDate) {
    val tokens = AppTheme.tokens
    AppCard(Modifier.fillMaxWidth()) {
        val label = stringResource(R.string.settings_region_example)
        Text(label, style = tokens.typography.labelLarge.thaiSafe(label), color = tokens.colors.onSurfaceVariant)
        Spacer(Modifier.padding(top = tokens.spacing.xs))
        val date = formatters.time.dateLong(today)
        Text(date, style = tokens.typography.titleLarge.thaiSafe(date), color = tokens.colors.onSurface)
        val details = stringResource(
            R.string.settings_region_example_details,
            formatters.time.time(7, 30),
            formatters.time.time(19, 45),
            temperatureExample(region.temperatureUnit, formatters),
        )
        Text(details, style = tokens.typography.bodyLarge.thaiSafe(details), color = tokens.colors.onSurfaceVariant)
    }
}

@Composable
private fun LanguageRow(language: AppLanguage, selected: Boolean, onClick: () -> Unit) {
    val tokens = AppTheme.tokens
    val native = stringResource(language.nativeNameRes())
    val local = stringResource(language.localNameRes())
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        AppRadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(tokens.spacing.lg))
        Column(Modifier.weight(1f)) {
            Text(native, style = tokens.typography.titleMedium.thaiSafe(native), color = if (selected) readableAccent() else tokens.colors.onSurface)
            if (local != native) {
                Text(local, style = tokens.typography.bodyMedium.thaiSafe(local), color = tokens.colors.onSurfaceVariant)
            }
        }
    }
}
