package io.github.tweeter042.alarmclock.feature.connected.ui.pickers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.feature.connected.internal.catching
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Load
import io.github.tweeter042.alarmclock.feature.connected.ui.common.thaiSafe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The closed state of a picker: an outlined, themed box (like a drop-down field) with an icon,
 * the current choice and a hint; tapping it opens the picker's bottom sheet.
 */
@Composable
internal fun PickerField(
    icon: ImageVector,
    value: String,
    hint: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onClickLabel: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val tokens = AppTheme.tokens
    AppCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        variant = AppCardVariant.Outlined,
        onClickLabel = onClickLabel,
        contentPadding = PaddingValues(horizontal = tokens.spacing.md, vertical = tokens.spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) leading() else Icon(icon, contentDescription = null, tint = tokens.colors.primary)
            Spacer(Modifier.width(tokens.spacing.md))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
                Text(
                    value,
                    style = tokens.typography.titleMedium.thaiSafe(value),
                    color = LocalContentColor.current,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (hint != null) {
                    Text(
                        hint,
                        style = tokens.typography.bodySmall.thaiSafe(hint),
                        color = tokens.colors.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(tokens.spacing.sm))
            if (trailing != null) {
                trailing()
            } else if (tokens.traits.bracketedLabels) {
                Text(">", style = tokens.typography.titleMedium, color = tokens.colors.onSurfaceVariant)
            } else {
                Icon(AppIcons.ChevronRight, contentDescription = null, tint = tokens.colors.onSurfaceVariant)
            }
        }
    }
}

/** A list the pickers load (SmartThings scenes or devices), kept while the picker is on screen. */
@Stable
internal class CatalogState<T>(
    private val scope: CoroutineScope,
    initial: List<T>?,
    private val loader: suspend (force: Boolean) -> Result<List<T>>,
) {
    var state: Load<List<T>> by mutableStateOf(initial?.let { Load.Ready(it) } ?: Load.Idle)
        private set

    private var job: Job? = null

    /** Loads (the controller caches lists for a few minutes); [force] always asks SmartThings. */
    fun load(force: Boolean = false) {
        if (job?.isActive == true) return
        if (!force && state is Load.Ready && fresh) return
        if (state !is Load.Ready) state = Load.Loading
        job = scope.launch {
            val result = catching { loader(force) }.getOrElse { Result.failure(it) }
            val previous = state
            state = result.fold(
                { Load.Ready(it) },
                { error -> if (previous is Load.Ready && !force) previous else Load.Failed(error) },
            )
            fresh = result.isSuccess
        }
    }

    private var fresh = false
}

@Composable
internal fun <T> rememberCatalog(
    key: Any?,
    initial: () -> List<T>?,
    loader: suspend (force: Boolean) -> Result<List<T>>,
): CatalogState<T> {
    val scope = rememberCoroutineScope()
    return remember(key) { CatalogState(scope, initial(), loader) }
}
