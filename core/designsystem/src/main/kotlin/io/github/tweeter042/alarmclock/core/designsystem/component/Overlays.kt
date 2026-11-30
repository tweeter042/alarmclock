package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.R
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.CardFill
import io.github.tweeter042.alarmclock.core.designsystem.theme.HeaderDecor
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import kotlinx.coroutines.launch

/**
 * A themed dialog. Buttons are laid out end-aligned; for long Thai labels they wrap to two rows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    text: String? = null,
    dismissButton: (@Composable () -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    BasicAlertDialog(onDismissRequest = onDismissRequest, modifier = modifier) {
        DialogContainer(title, confirmButton, icon = icon, text = text, dismissButton = dismissButton, content = content)
    }
}

/** The themed dialog panel (without the window), shared by [AppDialog] and previews. */
@Composable
internal fun DialogContainer(
    title: String,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    text: String? = null,
    dismissButton: (@Composable () -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val fill = if (tokens.traits.cardFill == CardFill.Frosted) c.surface.copy(alpha = 0.94f) else if (tokens.traits.cardFill == CardFill.Outline) c.background else c.surface
    Column(
        modifier = modifier
            .widthIn(min = 280.dp, max = 560.dp)
            .themedContainer(
                tokens.shapes.dialog,
                SolidColor(fill),
                cardBorder() ?: if (tokens.traits.cardFill == CardFill.Outline) ContainerBorder(1.dp, c.outline) else null,
                tokens.shadow,
            )
            .padding(24.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides c.onSurface) {
            if (icon != null) {
                Icon(icon, null, tint = c.primary, modifier = Modifier.size(28.dp).align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(16.dp))
            }
            Text(
                text = if (tokens.traits.bracketedLabels) "> $title" else title,
                style = tokens.typography.headlineSmall.forText(title),
                color = c.onSurface,
                textAlign = if (icon != null) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
            if (tokens.traits.headerDecor == HeaderDecor.Masthead) {
                Spacer(Modifier.height(10.dp))
                AppDivider()
            }
            if (text != null) {
                Spacer(Modifier.height(12.dp))
                Text(text, style = tokens.typography.bodyMedium.forText(text), color = c.onSurfaceVariant)
            }
            if (content != null) {
                Spacer(Modifier.height(16.dp))
                content()
            }
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dismissButton != null) dismissButton()
                confirmButton()
            }
        }
    }
}

/** "Are you sure?" dialog. [destructive] styles the confirm button as Danger. */
@Composable
fun AppConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissLabel: String = stringResource(R.string.ds_cancel),
    destructive: Boolean = false,
    icon: ImageVector? = null,
) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = title,
        text = message,
        icon = icon,
        modifier = modifier,
        confirmButton = {
            AppButton(
                text = confirmLabel,
                onClick = onConfirm,
                variant = if (destructive) AppButtonVariant.Danger else AppButtonVariant.Primary,
                size = AppButtonSize.Small,
            )
        },
        dismissButton = {
            AppButton(text = dismissLabel, onClick = onDismiss, variant = AppButtonVariant.Text, size = AppButtonSize.Small)
        },
    )
}

/** An informational dialog with a single button. */
@Composable
fun AppAlertDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    buttonLabel: String = stringResource(R.string.ds_ok),
    icon: ImageVector? = null,
) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = title,
        text = message,
        icon = icon,
        modifier = modifier,
        confirmButton = { AppButton(text = buttonLabel, onClick = onDismiss, size = AppButtonSize.Small) },
    )
}

/**
 * A themed modal bottom sheet (pickers live here, in the reachable lower half of the screen).
 *
 * The sheet's body is [AppSheetSurface]; the modal window adds the scrim, dragging, the open and
 * close animation, predictive back, and the drag handle's tap and TalkBack actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("DEPRECATION")
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = AppTheme.colors
    val scope = rememberCoroutineScope()
    val hide: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion { if (!sheetState.isVisible) onDismissRequest() }
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        // The window only clips to the sheet shape; AppSheetSurface draws the fill, border and
        // handle and applies the system-bar insets beneath its own fill.
        shape = AppTheme.shapes.sheet,
        containerColor = Color.Transparent,
        contentColor = c.onSurface,
        tonalElevation = 0.dp,
        scrimColor = c.scrim,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        // Read here so the handle's actions follow the sheet state.
        val current = sheetState.currentValue
        val canCollapse = sheetState.hasPartiallyExpandedState
        val dismissLabel = stringResource(R.string.ds_sheet_dismiss)
        val expandLabel = stringResource(R.string.ds_sheet_expand)
        val collapseLabel = stringResource(R.string.ds_sheet_collapse)
        // The same behaviour as Material's drag handle: tap expands a partly open sheet or
        // closes an open one; TalkBack offers close / expand / collapse.
        val handleActions = Modifier
            .clickable {
                when (current) {
                    SheetValue.Expanded -> hide()
                    SheetValue.PartiallyExpanded -> scope.launch { sheetState.expand() }
                    SheetValue.Hidden -> scope.launch { sheetState.show() }
                }
            }
            .semantics(mergeDescendants = true) {
                dismiss(dismissLabel) {
                    hide()
                    true
                }
                if (current == SheetValue.PartiallyExpanded) {
                    expand(expandLabel) {
                        scope.launch { sheetState.expand() }
                        true
                    }
                } else if (canCollapse) {
                    collapse(collapseLabel) {
                        scope.launch { sheetState.partialExpand() }
                        true
                    }
                }
            }
        SheetSurface(title = title, modifier = Modifier, inModal = true, handleModifier = handleActions, content = content)
    }
}

/**
 * The body of an [AppBottomSheet], exactly as the sheet draws it: the theme's sheet shape, fill
 * and border, the drag handle, the optional [title] (a heading), the content padding and the
 * bottom system-bar inset.
 *
 * [AppBottomSheet] uses this inside its modal window. Use it directly to show a sheet body
 * without the window, e.g. in screenshot tests (Robolectric draws wrap-content dialog windows
 * blank): put it at the bottom of a `ThemedBackground` dimmed with `AppTheme.colors.scrim`.
 * Content starts at the sheet's edges; rows bring their own horizontal padding.
 */
@Composable
fun AppSheetSurface(
    title: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    SheetSurface(title = title, modifier = modifier, inModal = false, handleModifier = Modifier, content = content)
}

/** Fill, shape and border of the sheet in the current theme. */
@Immutable
internal data class SheetStyle(val shape: Shape, val fill: Color, val border: ContainerBorder?) {
    /** Solid colour behind the content, for [LocalContainerColor]. */
    fun containerColor(surface: Color): Color = if (fill.alpha < 1f) surface else fill
}

@Composable
internal fun sheetStyle(): SheetStyle {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val fill = when (tokens.traits.cardFill) {
        CardFill.Frosted -> c.surface.copy(alpha = 0.96f)
        CardFill.Outline -> c.background
        CardFill.Solid -> c.surface
    }
    return SheetStyle(tokens.shapes.sheet, fill, cardBorder())
}

/**
 * [AppSheetSurface]'s implementation. In the modal ([inModal]) the window clips to the sheet
 * shape and the top inset applies once the sheet reaches the status bar; on its own the surface
 * clips itself and only the bottom inset applies.
 *
 * The container is drawn reaching below the bottom edge: the sheet sits on the screen's bottom
 * edge, so its bottom border never shows, and while predictive back or the opening bounce
 * scales the content inside the window, the fill still reaches the window's bottom.
 */
@Composable
internal fun SheetSurface(
    title: String?,
    modifier: Modifier,
    inModal: Boolean,
    handleModifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = AppTheme.colors
    val style = sheetStyle()
    val insets = if (inModal) {
        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom)
    } else {
        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    }
    Layout(
        modifier = modifier
            .widthIn(max = BottomSheetDefaults.SheetMaxWidth)
            .fillMaxWidth()
            .then(if (inModal) Modifier else Modifier.clip(style.shape)),
        content = {
            Box(Modifier.themedContainer(style.shape, SolidColor(style.fill), style.border, ShadowSpec.None))
            CompositionLocalProvider(
                LocalContentColor provides c.onSurface,
                LocalContainerColor provides style.containerColor(c.surface),
            ) {
                Column(Modifier.fillMaxWidth().windowInsetsPadding(insets)) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        SheetDragHandle(handleModifier)
                    }
                    SheetBody(title, content = content)
                }
            }
        },
    ) { measurables, constraints ->
        val body = measurables[1].measure(constraints)
        val overhang = if (inModal) body.height else style.border?.width?.roundToPx()?.plus(1) ?: 0
        val container = measurables[0].measure(Constraints.fixed(body.width, body.height + overhang))
        layout(body.width, body.height) {
            container.place(0, 0)
            body.place(0, 0)
        }
    }
}

/** The themed drag handle of [AppBottomSheet]. */
@Composable
internal fun SheetDragHandle(modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val description = stringResource(R.string.ds_drag_handle)
    Box(
        modifier
            .semantics { contentDescription = description }
            .padding(horizontal = 6.dp)
            .padding(top = 12.dp, bottom = 8.dp),
    ) {
        Box(
            Modifier
                .size(width = 36.dp, height = 4.dp)
                .themedContainer(tokens.shapes.track, SolidColor(tokens.colors.onSurfaceVariant.copy(alpha = 0.5f)), null, ShadowSpec.None),
        )
    }
}

/** Title + content column of [AppSheetSurface]. */
@Composable
internal fun SheetBody(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val tokens = AppTheme.tokens
    Column(modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        if (title != null) {
            Text(
                text = if (tokens.traits.bracketedLabels) "> $title" else title,
                style = tokens.typography.titleLarge.forText(title),
                color = tokens.colors.onSurface,
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .semantics { heading() },
            )
        }
        content()
    }
}
