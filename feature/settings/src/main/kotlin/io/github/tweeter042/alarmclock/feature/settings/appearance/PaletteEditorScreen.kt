package io.github.tweeter042.alarmclock.feature.settings.appearance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSlider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.preview.ThemePreviewCard
import io.github.tweeter042.alarmclock.core.designsystem.preview.localizedName
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.PaletteRules
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.model.theme.CustomPalettes
import io.github.tweeter042.alarmclock.core.model.theme.PaletteKey
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.get
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.ConfirmDialog
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.ui.FieldLabel
import io.github.tweeter042.alarmclock.feature.settings.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.settings.ui.HelpText
import io.github.tweeter042.alarmclock.feature.settings.ui.InfoCard
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsGroup
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold
import io.github.tweeter042.alarmclock.feature.settings.ui.rememberSheetCloser
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/**
 * Settings › Appearance › Create palette / Edit palette ([paletteId] blank = a new one).
 * [onFinished] closes the editor once the palette was saved or deleted (it must close this screen
 * only, also if called again); [onBack] is the back arrow.
 */
@Composable
internal fun PaletteEditorRoute(paletteId: String, onBack: () -> Unit, onFinished: () -> Unit = onBack) {
    val newName = stringResource(R.string.settings_palette_default_name)
    val vm = appViewModel(key = "palette:$paletteId") { g ->
        PaletteEditorViewModel(g.settings, paletteId, newName, PaletteUsers(g.alarms, g.calendarRules, g.locationAlarms))
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val finished by rememberUpdatedState(onFinished)
    LaunchedEffect(vm) { vm.events.collect { finished() } }
    if (!state.loaded) {
        LoadingState()
        return
    }
    PaletteEditorScreen(
        state = state,
        onBack = onBack,
        onName = vm::setName,
        onColor = vm::setColor,
        onSave = vm::save,
        onDelete = vm::delete,
    )
}

/** Which colour the picker edits. */
private data class Picking(val dark: Boolean, val key: PaletteKey)

/**
 * The editor: live previews of the palette in light and dark (the theme's own previews, so the
 * design language shows), its name, the theme's key colours per mode, and what keeps it from
 * being saved ([PaletteRules]). Save is the main action in the reachable lower part.
 */
@Composable
internal fun PaletteEditorScreen(
    state: PaletteEditorState,
    onBack: () -> Unit,
    onName: (String) -> Unit,
    onColor: (dark: Boolean, key: PaletteKey, argb: Long) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    val draft = state.draft ?: return
    val theme = ThemeCatalog.theme(draft.themeId)
    var pickingDark by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var pickingKey by rememberSaveable { mutableStateOf<PaletteKey?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val picking = pickingKey?.let { key -> pickingDark?.let { Picking(it, key) } }
    val modes = if (state.supportsLight) listOf(false, true) else listOf(true)

    SettingsScaffold(
        title = stringResource(if (state.isNew) R.string.settings_palette_new_title else R.string.settings_palette_edit_title),
        subtitle = stringResource(R.string.settings_palette_subtitle, theme.localizedName()),
        onBack = onBack,
        testTag = SettingsTestTags.PALETTE_EDITOR,
    ) {
        item(key = "preview") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.md, Alignment.CenterHorizontally)) {
                modes.forEach { dark ->
                    ThemePreviewCard(
                        themeId = draft.themeId,
                        paletteId = draft.id,
                        dark = dark,
                        selected = false,
                        onClick = {},
                        width = 132.dp,
                        showName = false,
                    )
                }
            }
        }
        item(key = "name") {
            SettingsGroup(title = null) {
                AppTextField(
                    value = draft.name,
                    onValueChange = onName,
                    label = stringResource(R.string.settings_palette_name),
                    errorText = if (draft.name.isBlank()) stringResource(R.string.settings_palette_name_required) else null,
                    modifier = Modifier.padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm),
                )
            }
        }
        modes.forEach { dark ->
            item(key = "colours_$dark") {
                val title = when {
                    !state.supportsLight -> stringResource(R.string.settings_palette_colours)
                    dark -> stringResource(R.string.settings_palette_dark)
                    else -> stringResource(R.string.settings_palette_light)
                }
                val keys = CustomPalettes.keysFor(draft.themeId)
                SettingsGroup(title = title, footer = if (dark) stringResource(R.string.settings_palette_footer) else null) {
                    keys.forEachIndexed { index, key ->
                        if (index > 0) GroupDivider()
                        val argb = (if (dark) draft.dark else draft.light).get(key)
                        ColorRow(
                            label = stringResource(key.labelRes()),
                            argb = argb,
                            onClick = {
                                pickingDark = dark
                                pickingKey = key
                            },
                        )
                    }
                }
            }
        }
        item(key = "check") { PaletteCheck(state) }
        item(key = "actions") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm)) {
                AppButton(
                    text = stringResource(R.string.settings_palette_save),
                    onClick = onSave,
                    enabled = state.canSave,
                    size = AppButtonSize.Large,
                    leadingIcon = AppIcons.Check,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!state.isNew) {
                    AppButton(
                        text = stringResource(R.string.settings_palette_delete),
                        onClick = { confirmDelete = true },
                        enabled = state.canDelete,
                        variant = AppButtonVariant.Danger,
                        leadingIcon = AppIcons.Delete,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    picking?.let { (dark, key) ->
        val current = (if (dark) draft.dark else draft.light).get(key)
        ColorPickerSheet(
            title = stringResource(key.labelRes()),
            initial = current,
            suggestions = remember(draft.themeId, dark, key) { suggestionsFor(draft.themeId, dark, key) },
            onPick = { onColor(dark, key, it) },
            onDismiss = {
                pickingKey = null
                pickingDark = null
            },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.settings_palette_delete_title, (state.original ?: draft).name),
            message = stringResource(R.string.settings_palette_delete_message),
            confirmLabel = stringResource(R.string.settings_palette_delete),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
            destructive = true,
            icon = AppIcons.Delete,
        )
    }
}

/** What keeps the palette from being saved, or that it reads well. */
@Composable
private fun PaletteCheck(state: PaletteEditorState) {
    val light = stringResource(R.string.settings_palette_light)
    val dark = stringResource(R.string.settings_palette_dark)
    val lines = buildList {
        state.lightProblems.map { it.area }.distinct().sorted().forEach { add(light to it) }
        state.darkProblems.map { it.area }.distinct().sorted().forEach { add((if (state.supportsLight) dark else null) to it) }
    }
    if (lines.isEmpty()) {
        HelpText(stringResource(R.string.settings_palette_ok))
        return
    }
    val messages = lines.map { (mode, area) ->
        val message = stringResource(area.messageRes())
        if (mode == null) message.replaceFirstChar { it.titlecase() } else stringResource(R.string.settings_palette_problem_in, mode, message)
    }
    InfoCard(
        title = stringResource(R.string.settings_palette_problems_title),
        body = messages.joinToString("\n"),
        icon = AppIcons.Warning,
        variant = AppCardVariant.Outlined,
    )
}

/** A key colour: its swatch, name and code; opens the colour picker. */
@Composable
private fun ColorRow(label: String, argb: Long, onClick: () -> Unit) {
    val hex = hexOf(argb)
    val description = stringResource(R.string.settings_color_row_description, label, hex)
    AppListItem(
        headline = label,
        supporting = hex,
        leading = { Swatch(argb, 40.dp) },
        trailing = { androidx.compose.material3.Icon(AppIcons.ChevronRight, contentDescription = null, tint = AppTheme.colors.onSurfaceVariant) },
        onClick = onClick,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
    )
}

/** A user colour (data, not a theme colour), outlined so it shows on any page. */
@Composable
private fun Swatch(argb: Long, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clearAndSetSemantics { }
            .themedContainer(AppTheme.shapes.chip, Color(argb), ContainerBorder(1.dp, AppTheme.colors.outline), ShadowSpec.None),
    )
}

/**
 * Picks one colour in a bottom sheet ([ColorPickerContent]); Done closes it.
 */
@Composable
private fun ColorPickerSheet(
    title: String,
    initial: Long,
    suggestions: List<Long>,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheetState)
    AppBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, title = title) {
        ColorPickerContent(initial = initial, suggestions = suggestions, onPick = onPick, onDone = { close(onDismiss) })
    }
}

/**
 * Hue, saturation and brightness sliders, a colour code and the colours the theme's own palettes
 * use for this role. Every change is passed on at once ([onPick]: the previews follow).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorPickerContent(initial: Long, suggestions: List<Long>, onPick: (Long) -> Unit, onDone: () -> Unit) {
    val start = remember { Hsv.of(initial) }
    var hue by remember { mutableFloatStateOf(start.hue) }
    var saturation by remember { mutableFloatStateOf(start.saturation) }
    var value by remember { mutableFloatStateOf(start.value) }
    var code by remember { mutableStateOf(hexOf(initial)) }
    fun apply(hsv: Hsv) {
        hue = hsv.hue
        saturation = hsv.saturation
        value = hsv.value
        val argb = hsv.toArgb()
        code = hexOf(argb)
        onPick(argb)
    }
    val current = Hsv(hue, saturation, value).toArgb()
    val formatters = rememberUiFormatters()
    val resources = LocalResources.current
    val percent: (Float) -> String = { resources.getString(R.string.settings_percent, formatters.time.number((it * 100).toInt())) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.lg)) {
            Swatch(current, 56.dp)
            AppTextField(
                value = code,
                onValueChange = { text ->
                    code = text
                    parseHex(text)?.let { argb ->
                        val hsv = Hsv.of(argb)
                        hue = hsv.hue
                        saturation = hsv.saturation
                        value = hsv.value
                        onPick(argb)
                    }
                },
                label = stringResource(R.string.settings_color_hex),
                errorText = if (parseHex(code) == null) stringResource(R.string.settings_color_hex_invalid) else null,
                modifier = Modifier.weight(1f),
            )
        }
        AppSlider(
            value = hue,
            onValueChange = { apply(Hsv(it, saturation, value)) },
            valueRange = 0f..360f,
            label = stringResource(R.string.settings_color_hue),
            valueLabel = { "${formatters.time.number(it.toInt())}°" },
        )
        AppSlider(
            value = saturation,
            onValueChange = { apply(Hsv(hue, it, value)) },
            label = stringResource(R.string.settings_color_saturation),
            valueLabel = percent,
        )
        AppSlider(
            value = value,
            onValueChange = { apply(Hsv(hue, saturation, it)) },
            label = stringResource(R.string.settings_color_brightness),
            valueLabel = percent,
        )
        if (suggestions.isNotEmpty()) {
            FieldLabel(stringResource(R.string.settings_color_suggestions), Modifier.padding(top = AppTheme.spacing.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm)) {
                suggestions.forEach { argb ->
                    val description = stringResource(R.string.settings_color_swatch_description, hexOf(argb))
                    Box(
                        Modifier
                            .selectable(selected = argb == current, role = Role.RadioButton, onClick = { apply(Hsv.of(argb)) })
                            .semantics { contentDescription = description }
                            .padding(2.dp),
                    ) { Swatch(argb, 40.dp) }
                }
            }
        }
        Spacer(Modifier.height(AppTheme.spacing.xs))
        AppButton(text = stringResource(DsR.string.ds_ok), onClick = onDone, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(AppTheme.spacing.md))
    }
}

/** The colours the theme's palettes use for [key] in that mode (distinct, in catalogue order). */
internal fun suggestionsFor(themeId: io.github.tweeter042.alarmclock.core.model.theme.ThemeId, dark: Boolean, key: PaletteKey): List<Long> =
    ThemeCatalog.theme(themeId).palettes
        .map { CustomPalettes.keysOf(if (dark) it.dark else it.light).get(key) }
        .distinct()

private fun PaletteKey.labelRes(): Int = when (this) {
    PaletteKey.BACKGROUND -> R.string.settings_palette_key_background
    PaletteKey.TEXT -> R.string.settings_palette_key_text
    PaletteKey.PRIMARY -> R.string.settings_palette_key_primary
    PaletteKey.ACCENT -> R.string.settings_palette_key_accent
}

private fun PaletteRules.Area.messageRes(): Int = when (this) {
    PaletteRules.Area.TEXT -> R.string.settings_palette_problem_text
    PaletteRules.Area.PRIMARY -> R.string.settings_palette_problem_primary
    PaletteRules.Area.ACCENT -> R.string.settings_palette_problem_accent
    PaletteRules.Area.CLOCK -> R.string.settings_palette_problem_clock
    PaletteRules.Area.STATUS -> R.string.settings_palette_problem_status
    PaletteRules.Area.HIGH_CONTRAST -> R.string.settings_palette_problem_high_contrast
}
