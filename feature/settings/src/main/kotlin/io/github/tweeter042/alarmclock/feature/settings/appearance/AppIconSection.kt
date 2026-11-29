package io.github.tweeter042.alarmclock.feature.settings.appearance

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.readableAccent
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.theme.AppIconVariant
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe

@StringRes
internal fun AppIconVariant.labelRes(): Int = when (this) {
    AppIconVariant.DEFAULT -> R.string.settings_icon_default
    AppIconVariant.MIDNIGHT -> R.string.settings_icon_midnight
    AppIconVariant.DAYLIGHT -> R.string.settings_icon_daylight
    AppIconVariant.NEON -> R.string.settings_icon_neon
}

/**
 * Every launcher icon variant as it looks on the One UI home screen; the current one is ringed
 * and labelled. Choosing another one calls [onChoose] (the screen asks for confirmation).
 */
@Composable
internal fun AppIconChooser(
    variants: List<AppIconVariant>,
    current: AppIconVariant,
    onChoose: (AppIconVariant) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = AppTheme.tokens
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = tokens.spacing.sm, vertical = tokens.spacing.md)
            .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        variants.forEach { variant ->
            val selected = variant == current
            val name = stringResource(variant.labelRes())
            val description = if (selected) stringResource(R.string.settings_icon_current_description, name) else name
            Column(
                modifier = Modifier
                    .width(84.dp)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { if (!selected) onChoose(variant) })
                    .semantics { contentDescription = description }
                    .padding(vertical = tokens.spacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val ring = if (selected) {
                    Modifier.border(3.dp, readableAccent(), SuperellipseShape()).padding(5.dp)
                } else {
                    Modifier.padding(5.dp)
                }
                LauncherIcon(variant, size = 60.dp, modifier = ring)
                Spacer(Modifier.height(tokens.spacing.sm))
                Text(
                    text = name,
                    style = tokens.typography.labelLarge.thaiSafe(name),
                    color = if (selected) readableAccent() else tokens.colors.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
                if (selected) {
                    val currentLabel = stringResource(R.string.settings_icon_current)
                    Text(
                        text = currentLabel,
                        style = tokens.typography.labelSmall.thaiSafe(currentLabel),
                        color = tokens.colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
