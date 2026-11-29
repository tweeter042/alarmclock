package io.github.tweeter042.alarmclock.feature.settings.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.service.ChangelogEntry
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.ui.rememberSheetCloser
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe

/** "What's new" for this version, opened from About. Exactly one callback runs, after the sheet closed. */
@Composable
internal fun WhatsNewSheet(entry: ChangelogEntry, aiModelName: String, onDismiss: () -> Unit, onSeeAll: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheetState)
    AppBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        WhatsNewContent(entry, aiModelName, onGotIt = { close(onDismiss) }, onSeeAll = { close(onSeeAll) })
    }
}

@Composable
internal fun WhatsNewContent(entry: ChangelogEntry, aiModelName: String, onGotIt: () -> Unit, onSeeAll: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val language = formatters.strings.language.tag
    val released = remember(entry.date, formatters) { AboutLogic.releaseDate(entry)?.let { formatters.time.dateLong(it) } }
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = tokens.spacing.xl),
    ) {
        val title = stringResource(R.string.settings_whats_new_title, entry.versionName)
        Text(title, style = tokens.typography.headlineSmall.thaiSafe(title), color = tokens.colors.onSurface, modifier = Modifier.semantics { heading() })
        if (released != null) {
            val text = stringResource(R.string.settings_changelog_released, released)
            Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = tokens.colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(tokens.spacing.lg))
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
            AboutLogic.whatsNewLines(entry).forEach { line ->
                val text = line.get(language)
                Row(verticalAlignment = Alignment.Top, modifier = Modifier.semantics(mergeDescendants = true) { }) {
                    LeadingIcon(AppIcons.Sparkle)
                    Spacer(Modifier.width(tokens.spacing.lg))
                    Text(
                        text = text,
                        style = tokens.typography.bodyLarge.thaiSafe(text),
                        color = tokens.colors.onSurface,
                        modifier = Modifier.weight(1f).padding(top = tokens.spacing.sm),
                    )
                }
            }
        }
        Spacer(Modifier.height(tokens.spacing.xl))
        val note = stringResource(R.string.settings_whats_new_ai_note, aiModelName.ifBlank { stringResource(R.string.settings_about_model_not_specified) })
        Text(note, style = tokens.typography.bodySmall.thaiSafe(note), color = tokens.colors.onSurfaceVariant)
        Spacer(Modifier.height(tokens.spacing.xl))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
            AppButton(text = stringResource(R.string.settings_whats_new_see_all), onClick = onSeeAll, variant = AppButtonVariant.Secondary, modifier = Modifier.weight(1f))
            AppButton(text = stringResource(R.string.settings_whats_new_got_it), onClick = onGotIt, modifier = Modifier.weight(1f))
        }
    }
}
