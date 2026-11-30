package io.github.tweeter042.alarmclock.feature.settings.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsNavRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.preview.localizedName
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.reliability.HealthLevel
import io.github.tweeter042.alarmclock.feature.settings.reliability.HealthSummary
import io.github.tweeter042.alarmclock.feature.settings.reliability.tone
import io.github.tweeter042.alarmclock.feature.settings.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.settings.ui.InfoCard
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsGroup
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusPill
import io.github.tweeter042.alarmclock.feature.settings.ui.labelRes
import io.github.tweeter042.alarmclock.feature.settings.ui.nativeNameRes
import io.github.tweeter042.alarmclock.feature.settings.ui.soundName

/** Where the hub's rows lead. */
enum class HubDestination {
    APPEARANCE, LANGUAGE_REGION, ALARM_DEFAULTS, RELIABILITY, SAMSUNG_SETUP, HANDWRITING, INTEGRATIONS,
    SLEEP, MORNING_ROUTINE, BACKUP, ACCESSIBILITY, ABOUT,
}

/** Settings: one row per area, each showing its current state. */
@Composable
internal fun SettingsHubScreen(
    state: SettingsHubUiState,
    versionName: String,
    onBack: (() -> Unit)?,
    onOpen: (HubDestination) -> Unit,
) {
    val settings = state.settings ?: AppSettings()
    SettingsScaffold(
        title = stringResource(R.string.settings_title),
        onBack = onBack,
        testTag = SettingsTestTags.HUB,
    ) {
        if (state.health.level == HealthLevel.CRITICAL) {
            item(key = "warning") {
                InfoCard(
                    title = stringResource(R.string.settings_health_level_critical),
                    body = stringResource(R.string.settings_hub_critical_body),
                    icon = AppIcons.Warning,
                    variant = AppCardVariant.Emphasis,
                ) {
                    AppButton(
                        text = stringResource(R.string.settings_hub_open_health),
                        onClick = { onOpen(HubDestination.RELIABILITY) },
                        size = AppButtonSize.Small,
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
        }
        item(key = "look") {
            SettingsGroup(title = null) {
                SettingsNavRow(
                    title = stringResource(R.string.settings_appearance_title),
                    summary = appearanceSummary(settings),
                    icon = AppIcons.Palette,
                    onClick = { onOpen(HubDestination.APPEARANCE) },
                )
                GroupDivider()
                SettingsNavRow(
                    title = stringResource(R.string.settings_region_title),
                    summary = stringResource(
                        R.string.settings_hub_region_summary,
                        stringResource(settings.region.language.nativeNameRes()),
                        stringResource(settings.region.timeFormat.labelRes()),
                    ),
                    icon = AppIcons.Language,
                    onClick = { onOpen(HubDestination.LANGUAGE_REGION) },
                )
            }
        }
        item(key = "alarms") {
            SettingsGroup(title = stringResource(R.string.settings_hub_section_alarms)) {
                SettingsNavRow(
                    title = stringResource(R.string.settings_defaults_title),
                    summary = defaultsSummary(settings),
                    icon = AppIcons.AlarmAdd,
                    onClick = { onOpen(HubDestination.ALARM_DEFAULTS) },
                )
                GroupDivider()
                ReliabilityRow(state.health, state.healthLoading, onClick = { onOpen(HubDestination.RELIABILITY) })
                if (state.isSamsung) {
                    GroupDivider()
                    SettingsNavRow(
                        title = stringResource(R.string.settings_samsung_title),
                        summary = stringResource(R.string.settings_hub_samsung_summary),
                        icon = AppIcons.Shield,
                        onClick = { onOpen(HubDestination.SAMSUNG_SETUP) },
                    )
                }
                GroupDivider()
                // feature:missions' screen: the only place to delete the models or fetch the other
                // language's (the missions editor offers the app language's download only).
                SettingsNavRow(
                    title = stringResource(R.string.settings_hub_handwriting),
                    summary = stringResource(R.string.settings_hub_handwriting_summary),
                    icon = AppIcons.Handwriting,
                    onClick = { onOpen(HubDestination.HANDWRITING) },
                )
            }
        }
        item(key = "features") {
            SettingsGroup(title = stringResource(R.string.settings_hub_section_features)) {
                SettingsNavRow(
                    title = stringResource(R.string.settings_integrations_title),
                    summary = stringResource(R.string.settings_hub_integrations_summary),
                    icon = AppIcons.Devices,
                    onClick = { onOpen(HubDestination.INTEGRATIONS) },
                )
                GroupDivider()
                SettingsNavRow(
                    title = stringResource(R.string.settings_hub_sleep),
                    summary = sleepSummary(settings),
                    icon = AppIcons.Bedtime,
                    onClick = { onOpen(HubDestination.SLEEP) },
                )
                GroupDivider()
                SettingsNavRow(
                    title = stringResource(R.string.settings_morning_title),
                    summary = morningSummary(settings, state.routineItems),
                    icon = AppIcons.Coffee,
                    onClick = { onOpen(HubDestination.MORNING_ROUTINE) },
                )
            }
        }
        item(key = "general") {
            SettingsGroup(title = stringResource(R.string.settings_hub_section_general)) {
                SettingsNavRow(
                    title = stringResource(R.string.settings_backup_title),
                    summary = backupSummary(settings),
                    icon = AppIcons.Backup,
                    onClick = { onOpen(HubDestination.BACKUP) },
                )
                GroupDivider()
                SettingsNavRow(
                    title = stringResource(R.string.settings_accessibility_title),
                    summary = accessibilitySummary(settings),
                    icon = AppIcons.Accessibility,
                    onClick = { onOpen(HubDestination.ACCESSIBILITY) },
                )
                GroupDivider()
                SettingsNavRow(
                    title = stringResource(R.string.settings_about_title),
                    summary = stringResource(R.string.settings_hub_about_summary, versionName),
                    icon = AppIcons.Info,
                    onClick = { onOpen(HubDestination.ABOUT) },
                )
            }
        }
    }
}

@Composable
private fun ReliabilityRow(health: HealthSummary, loading: Boolean, onClick: () -> Unit) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val summary = when {
        health.level == HealthLevel.UNKNOWN -> stringResource(R.string.settings_health_checking_short)
        health.criticalProblems > 0 -> stringResource(R.string.settings_health_level_critical)
        health.problems > 0 -> pluralStringResource(R.plurals.settings_hub_health_problems, health.problems, formatters.time.number(health.problems))
        else -> stringResource(R.string.settings_health_level_good)
    }
    AppListItem(
        headline = stringResource(R.string.settings_reliability_title),
        supporting = summary,
        leadingIcon = AppIcons.Health,
        onClick = onClick,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                if (health.level == HealthLevel.UNKNOWN && loading) {
                    AppLinearProgress(progress = null, modifier = Modifier.width(40.dp))
                } else if (health.level != HealthLevel.UNKNOWN) {
                    StatusPill(stringResource(R.string.settings_percent, formatters.time.number(health.score)), health.level.tone())
                }
                Icon(AppIcons.ChevronRight, contentDescription = null, tint = tokens.colors.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun appearanceSummary(settings: AppSettings): String {
    val appearance = settings.appearance
    val theme = ThemeCatalog.theme(appearance.themeId)
    val palette = ThemeCatalog.palette(appearance.themeId, appearance.paletteIdFor(appearance.themeId))
    val mode = if (theme.supportsLight) stringResource(appearance.darkMode.labelRes()) else stringResource(R.string.settings_dark_mode_always_dark)
    return stringResource(R.string.settings_hub_appearance_summary, theme.localizedName(), palette.localizedName(), mode)
}

@Composable
private fun defaultsSummary(settings: AppSettings): String {
    val defaults = settings.alarmDefaults
    val formatters = rememberUiFormatters()
    val snooze = if (defaults.snooze.enabled) {
        stringResource(R.string.settings_hub_snooze_summary, formatters.duration.duration(defaults.snooze.durationMinutes * 60_000L))
    } else {
        stringResource(R.string.settings_snooze_off)
    }
    return stringResource(R.string.settings_hub_defaults_summary, soundName(defaults.sound), snooze)
}

@Composable
private fun sleepSummary(settings: AppSettings): String {
    val bedtime = settings.bedtime
    if (!bedtime.enabled) return stringResource(R.string.settings_hub_sleep_off)
    val formatters = rememberUiFormatters()
    return stringResource(R.string.settings_hub_sleep_on, formatters.time.time(bedtime.time))
}

@Composable
private fun morningSummary(settings: AppSettings, items: Int): String {
    val formatters = rememberUiFormatters()
    if (!settings.morning.routineEnabled) return stringResource(R.string.settings_hub_morning_off)
    return pluralStringResource(R.plurals.settings_hub_morning_items, items, formatters.time.number(items))
}

@Composable
private fun backupSummary(settings: AppSettings): String {
    val backup = settings.backup
    val formatters = rememberUiFormatters()
    if (!backup.autoBackupEnabled || backup.treeUri.isNullOrBlank()) return stringResource(R.string.settings_hub_backup_off)
    val last = backup.lastBackupAt
    if (last == null) return stringResource(R.string.settings_hub_backup_on_never)
    val now = rememberNow(60_000L)
    val zone = rememberZone()
    return stringResource(R.string.settings_hub_backup_on, formatters.time.dayAndTime(last, zone, now))
}

@Composable
private fun accessibilitySummary(settings: AppSettings): String {
    val a = settings.accessibility
    val on = buildList {
        if (a.largeButtons) add(stringResource(R.string.settings_accessibility_large_buttons))
        if (a.highContrast) add(stringResource(R.string.settings_accessibility_high_contrast))
        if (a.reduceMotion) add(stringResource(R.string.settings_accessibility_reduce_motion))
    }
    return if (on.isEmpty()) stringResource(R.string.settings_hub_accessibility_default) else on.joinToString(stringResource(R.string.settings_list_separator))
}
