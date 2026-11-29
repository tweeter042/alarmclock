package io.github.tweeter042.alarmclock.feature.alarms.testing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSheetSurface
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme

/**
 * A still picture of an `AppBottomSheet` over the dimmed screen, for screenshots. A real
 * `ModalBottomSheet` lives in its own window, which Robolectric draws blank at wrap-content
 * size, so the sheet's body is drawn by [AppSheetSurface], exactly as `AppBottomSheet` draws it
 * in its window ([title] included).
 */
@Composable
fun SheetFrame(title: String?, content: @Composable ColumnScope.() -> Unit) {
    ThemedBackground(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(AppTheme.colors.scrim), contentAlignment = Alignment.BottomCenter) {
            AppSheetSurface(title = title, content = content)
        }
    }
}
