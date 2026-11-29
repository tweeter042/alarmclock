package io.github.tweeter042.alarmclock.feature.alarms.testing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.BorderStyle
import io.github.tweeter042.alarmclock.core.designsystem.theme.CardFill
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec

/**
 * A still picture of an `AppBottomSheet` over the dimmed screen, for screenshots.
 *
 * A real `ModalBottomSheet` lives in its own dialog window, and Robolectric composites a
 * wrap-content dialog window at the wrong size (the sheet comes out clipped or blank), so sheet
 * bodies are captured in this frame instead, as core:ui and core:designsystem do. It copies the
 * sheet's surface: the theme's sheet shape, fill and border, the drag handle and the title row.
 */
@Composable
fun SheetFrame(title: String?, content: @Composable ColumnScope.() -> Unit) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val container = when (tokens.traits.cardFill) {
        CardFill.Frosted -> c.surface.copy(alpha = 0.96f)
        CardFill.Outline -> c.background
        CardFill.Solid -> c.surface
    }
    val b = AppTheme.border
    val border = if (b.isVisible) ContainerBorder(b.width, b.color, b.style == BorderStyle.Dashed) else null
    ThemedBackground(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(c.scrim)) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .themedContainer(tokens.shapes.sheet, SolidColor(container), border, ShadowSpec.None)
                    .navigationBarsPadding(),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 12.dp, bottom = 8.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .themedContainer(tokens.shapes.track, SolidColor(c.onSurfaceVariant.copy(alpha = 0.5f)), null, ShadowSpec.None),
                )
                CompositionLocalProvider(LocalContentColor provides c.onSurface) {
                    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                        if (title != null) {
                            Text(
                                text = if (tokens.traits.bracketedLabels) "> $title" else title,
                                style = tokens.typography.titleLarge,
                                color = c.onSurface,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                            )
                        }
                        content()
                    }
                }
            }
        }
    }
}
