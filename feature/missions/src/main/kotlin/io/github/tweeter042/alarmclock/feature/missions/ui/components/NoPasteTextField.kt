package io.github.tweeter042.alarmclock.feature.missions.ui.components

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.modifier.filterTextContextMenuComponents
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField

/**
 * The platform text toolbar without "Paste" (copy, cut and select all stay), so a typing
 * mission cannot be solved by pasting the sentence.
 */
internal class NoPasteTextToolbar(private val delegate: TextToolbar) : TextToolbar {
    override val status: TextToolbarStatus get() = delegate.status

    override fun hide() = delegate.hide()

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) = delegate.showMenu(rect, onCopyRequested, null, onCutRequested, onSelectAllRequested)

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
        onAutofillRequested: (() -> Unit)?,
    ) = delegate.showMenu(rect, onCopyRequested, null, onCutRequested, onSelectAllRequested, null)
}

/** Pure check used by the typing mission: a single edit that inserts this much text is a paste. */
internal object PasteGuard {
    /** Longer than any word of the sentences, shorter than any sentence. */
    const val MAX_INSERT = 14

    fun looksPasted(previous: String, next: String): Boolean = next.length - previous.length > MAX_INSERT
}

/**
 * A themed text field for missions: no paste (old and new context menus), no autocorrect or
 * suggestions, and edits that insert a whole chunk of text at once are refused.
 */
@Composable
internal fun NoPasteTextField(
    value: String,
    onValueChange: (String) -> Unit,
    onPasteBlocked: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    errorText: String? = null,
    supportingText: String? = null,
    onDone: (() -> Unit)? = null,
) {
    val platformToolbar = LocalTextToolbar.current
    val toolbar = remember(platformToolbar) { NoPasteTextToolbar(platformToolbar) }
    CompositionLocalProvider(LocalTextToolbar provides toolbar) {
        AppTextField(
            value = value,
            onValueChange = { next ->
                if (PasteGuard.looksPasted(value, next)) onPasteBlocked() else onValueChange(next)
            },
            modifier = modifier.filterTextContextMenuComponents { component -> component.key != TextContextMenuKeys.PasteKey },
            label = label,
            placeholder = placeholder,
            errorText = errorText,
            supportingText = supportingText,
            singleLine = false,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        )
    }
}
