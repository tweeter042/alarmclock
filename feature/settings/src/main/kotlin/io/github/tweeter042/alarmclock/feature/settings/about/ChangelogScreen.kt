package io.github.tweeter042.alarmclock.feature.settings.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.EmptyState
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.service.ChangelogEntry
import io.github.tweeter042.alarmclock.core.model.service.LocalizedText
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusPill
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe

/** About › Changelog. */
@Composable
internal fun ChangelogRoute(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val vm = appViewModel { g -> ChangelogViewModel(g.changelog) }
    val state by vm.state.collectAsStateWithLifecycle()
    ChangelogScreen(state.entries, state.loaded, graph.buildInfo.versionCode, onBack)
}

/** Every version, newest first, with its New / Improved / Fixed notes in the app language. */
@Composable
internal fun ChangelogScreen(entries: List<ChangelogEntry>, loaded: Boolean, currentVersionCode: Int, onBack: () -> Unit) {
    SettingsScaffold(
        title = stringResource(R.string.settings_changelog_title),
        onBack = onBack,
        testTag = SettingsTestTags.CHANGELOG,
    ) {
        when {
            !loaded -> item(key = "loading") { LoadingState() }
            entries.isEmpty() -> item(key = "empty") {
                EmptyState(icon = AppIcons.History, title = stringResource(R.string.settings_changelog_empty))
            }
            else -> items(entries, key = { it.versionCode.toString() + it.versionName }) { entry ->
                ChangelogCard(entry, current = entry.versionCode == currentVersionCode)
            }
        }
    }
}

@Composable
private fun ChangelogCard(entry: ChangelogEntry, current: Boolean) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val language = formatters.strings.language.tag
    AppCard(Modifier.fillMaxWidth(), variant = if (current) AppCardVariant.Emphasis else AppCardVariant.Default) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val title = stringResource(R.string.settings_changelog_version, entry.versionName)
                Text(title, style = tokens.typography.titleLarge.thaiSafe(title), color = LocalContentColor.current, modifier = Modifier.semantics { heading() })
                AboutLogic.releaseDate(entry)?.let { date ->
                    val released = stringResource(R.string.settings_changelog_released, formatters.time.dateLong(date))
                    Text(released, style = tokens.typography.bodyMedium.thaiSafe(released), color = LocalContentColor.current.copy(alpha = 0.8f))
                }
            }
            if (current) StatusPill(stringResource(R.string.settings_changelog_current), StatusTone.GOOD)
        }
        ChangeSection(stringResource(R.string.settings_changelog_new), AppIcons.Sparkle, entry.new, language)
        ChangeSection(stringResource(R.string.settings_changelog_improved), AppIcons.Tune, entry.improved, language)
        ChangeSection(stringResource(R.string.settings_changelog_fixed), AppIcons.Check, entry.fixed, language)
    }
}

@Composable
private fun ChangeSection(title: String, icon: ImageVector, lines: List<LocalizedText>, language: String) {
    if (lines.isEmpty()) return
    val tokens = AppTheme.tokens
    Column(Modifier.padding(top = tokens.spacing.md), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
        Text(title, style = tokens.typography.titleSmall.thaiSafe(title), color = LocalContentColor.current, modifier = Modifier.semantics { heading() })
        lines.forEach { line ->
            val text = line.get(language)
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.semantics(mergeDescendants = true) { }) {
                Icon(icon, contentDescription = null, tint = LocalContentColor.current.copy(alpha = 0.8f), modifier = Modifier.size(18.dp).padding(top = 2.dp))
                Spacer(Modifier.width(tokens.spacing.sm))
                Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = LocalContentColor.current)
            }
        }
    }
}
