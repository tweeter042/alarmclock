package io.github.tweeter042.alarmclock.feature.clock.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import kotlinx.coroutines.launch

/**
 * An [AppBottomSheet] whose content can close it with the sheet's slide-out animation:
 * `close { … }` hides the sheet, runs the block (e.g. a delete that would otherwise make the
 * sheet's subject vanish under it) and then calls [onDismiss]. Swiping the sheet away or tapping
 * outside calls [onDismiss] directly.
 */
@Composable
internal fun ClockSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    content: @Composable ColumnScope.(close: (after: () -> Unit) -> Unit) -> Unit,
) {
    // The same sheet state AppBottomSheet creates by default (deprecated in Material 3 1.5, kept for parity).
    @Suppress("DEPRECATION")
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: (() -> Unit) -> Unit = { after ->
        scope.launch { state.hide() }.invokeOnCompletion {
            after()
            onDismiss()
        }
    }
    AppBottomSheet(onDismissRequest = onDismiss, sheetState = state, title = title) { content(close) }
}
