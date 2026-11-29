package io.github.tweeter042.alarmclock.feature.missions.ui.handwriting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBackButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppConfirmDialog
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.platform.HandwritingRecognition
import io.github.tweeter042.alarmclock.feature.missions.platform.InkLanguage
import io.github.tweeter042.alarmclock.feature.missions.platform.rememberMissionPlatform

/** Status, download and delete of the handwriting models. */
internal class HandwritingModelsViewModel(handwriting: HandwritingRecognition) : ViewModel() {
    val tracker = InkModelTracker(handwriting, viewModelScope)

    init {
        tracker.refreshAll()
    }
}

/** HandwritingModelsRoute: the "en-US" and "th" recognition models for the S Pen mission. */
@Composable
internal fun HandwritingModelsScreen(onBack: () -> Unit) {
    val platform = rememberMissionPlatform()
    val viewModel = appViewModel { HandwritingModelsViewModel(platform.handwriting) }
    val statuses by viewModel.tracker.statuses.collectAsStateWithLifecycle()
    HandwritingModelsContent(
        statuses = statuses,
        onDownload = viewModel.tracker::download,
        onDelete = viewModel.tracker::delete,
        onBack = onBack,
    )
}

@Composable
internal fun HandwritingModelsContent(
    statuses: Map<InkLanguage, InkModelStatus>,
    onDownload: (InkLanguage) -> Unit,
    onDelete: (InkLanguage) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = AppTheme.tokens
    var confirmDelete by remember { mutableStateOf<InkLanguage?>(null) }
    AppScaffold(
        title = stringResource(R.string.mission_ink_models_title),
        subtitle = stringResource(R.string.mission_ink_models_subtitle),
        navigationIcon = { AppBackButton(onBack) },
        modifier = modifier,
    ) { padding ->
        val direction = LocalLayoutDirection.current
        LazyColumn(
            contentPadding = PaddingValues(
                start = padding.calculateStartPadding(direction) + tokens.spacing.screen,
                end = padding.calculateEndPadding(direction) + tokens.spacing.screen,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + tokens.spacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.spacing.gutter),
        ) {
            item(key = "about") {
                AppCard(Modifier.fillMaxWidth(), variant = AppCardVariant.Emphasis) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(AppIcons.Handwriting, contentDescription = null, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(tokens.spacing.md))
                        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                            Text(stringResource(R.string.mission_ink_models_about), style = tokens.typography.bodyMedium)
                            Text(stringResource(R.string.mission_ink_models_wifi), style = tokens.typography.bodyMedium)
                        }
                    }
                }
            }
            items(InkLanguage.entries, key = { it.tag }) { language ->
                ModelCard(
                    language = language,
                    status = statuses[language] ?: InkModelStatus.CHECKING,
                    onDownload = { onDownload(language) },
                    onDelete = { confirmDelete = language },
                )
            }
            item(key = "fallback") {
                AppCard(Modifier.fillMaxWidth(), variant = AppCardVariant.Outlined) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(AppIcons.Shield, contentDescription = null, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(tokens.spacing.md))
                        Text(stringResource(R.string.mission_ink_models_fallback), style = tokens.typography.bodyMedium)
                    }
                }
            }
        }
    }
    confirmDelete?.let { language ->
        AppConfirmDialog(
            title = stringResource(R.string.mission_ink_models_delete_title, stringResource(language.nameRes)),
            message = stringResource(R.string.mission_ink_models_delete_message),
            confirmLabel = stringResource(R.string.mission_ink_models_delete),
            destructive = true,
            icon = AppIcons.Delete,
            onConfirm = {
                confirmDelete = null
                onDelete(language)
            },
            onDismiss = { confirmDelete = null },
        )
    }
}

@Composable
private fun ModelCard(language: InkLanguage, status: InkModelStatus, onDownload: () -> Unit, onDelete: () -> Unit) {
    val tokens = AppTheme.tokens
    val statusText = stringResource(
        when (status) {
            InkModelStatus.CHECKING -> R.string.mission_ink_status_checking
            InkModelStatus.DOWNLOADED -> R.string.mission_ink_status_downloaded
            InkModelStatus.NOT_DOWNLOADED -> R.string.mission_ink_status_missing
            InkModelStatus.DOWNLOADING -> R.string.mission_ink_status_downloading
            InkModelStatus.DELETING -> R.string.mission_ink_status_deleting
            InkModelStatus.FAILED -> R.string.mission_ink_status_failed
        },
    )
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LeadingIcon(AppIcons.Translate)
            Spacer(Modifier.width(tokens.spacing.md))
            Column(Modifier.weight(1f)) {
                Text(stringResource(language.nameRes), style = tokens.typography.titleMedium)
                Text(
                    text = statusText,
                    style = tokens.typography.bodyMedium,
                    color = if (status == InkModelStatus.FAILED) tokens.colors.error else tokens.colors.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (status == InkModelStatus.DOWNLOADED) {
                Icon(AppIcons.CheckCircle, contentDescription = null, tint = tokens.colors.primary)
            }
        }
        Spacer(Modifier.height(tokens.spacing.md))
        when (status) {
            InkModelStatus.DOWNLOADING, InkModelStatus.CHECKING, InkModelStatus.DELETING -> AppLinearProgress(progress = null)
            InkModelStatus.DOWNLOADED -> AppButton(
                text = stringResource(R.string.mission_ink_models_delete),
                onClick = onDelete,
                variant = AppButtonVariant.Secondary,
                leadingIcon = AppIcons.Delete,
                size = AppButtonSize.Medium,
                modifier = Modifier.fillMaxWidth(),
            )
            InkModelStatus.NOT_DOWNLOADED, InkModelStatus.FAILED -> AppButton(
                text = stringResource(if (status == InkModelStatus.FAILED) R.string.mission_ink_models_retry else R.string.mission_ink_models_download),
                onClick = onDownload,
                leadingIcon = AppIcons.Update,
                size = AppButtonSize.Medium,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Display name of a handwriting language. */
internal val InkLanguage.nameRes: Int
    get() = when (this) {
        InkLanguage.ENGLISH -> R.string.mission_ink_language_en
        InkLanguage.THAI -> R.string.mission_ink_language_th
    }
