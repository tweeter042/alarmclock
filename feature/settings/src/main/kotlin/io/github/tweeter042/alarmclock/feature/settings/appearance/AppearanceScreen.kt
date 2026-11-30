package io.github.tweeter042.alarmclock.feature.settings.appearance

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppChip
import io.github.tweeter042.alarmclock.core.designsystem.component.AppConfirmDialog
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSegmentedButtons
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSlider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSwitch
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockDisplay
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.font.FontFamilies
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.preview.PaletteSwatches
import io.github.tweeter042.alarmclock.core.designsystem.preview.ThemePreviewCard
import io.github.tweeter042.alarmclock.core.designsystem.preview.localizedDescription
import io.github.tweeter042.alarmclock.core.designsystem.preview.localizedName
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.font.FontCatalog
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.DarkModePref
import io.github.tweeter042.alarmclock.core.model.theme.AppIconVariant
import io.github.tweeter042.alarmclock.core.model.theme.ClockFace
import io.github.tweeter042.alarmclock.core.model.theme.CustomPalettes
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.ui.Choice
import io.github.tweeter042.alarmclock.feature.settings.ui.ChoiceSheet
import io.github.tweeter042.alarmclock.feature.settings.ui.FieldLabel
import io.github.tweeter042.alarmclock.feature.settings.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.settings.ui.HelpText
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsGroup
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold
import io.github.tweeter042.alarmclock.feature.settings.ui.bleed
import io.github.tweeter042.alarmclock.feature.settings.ui.labelRes
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe
import java.time.LocalTime
import kotlin.math.roundToInt
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

data class AppearanceActions(
    val onBack: () -> Unit = {},
    val onAction: (AppearanceAction) -> Unit = {},
    val onImportFont: () -> Unit = {},
    val onDeleteFont: (ImportedFont) -> Unit = {},
    val onSetIcon: (AppIconVariant) -> Unit = {},
    /** Opens the palette editor: a user palette id to edit, or "" for a new palette. */
    val onEditPalette: (String) -> Unit = {},
)

internal fun ClockFace.labelRes(): Int = when (this) {
    ClockFace.PLAIN -> DsR.string.ds_face_plain
    ClockFace.SEVEN_SEGMENT -> DsR.string.ds_face_seven_segment
    ClockFace.FLIP -> DsR.string.ds_face_flip
    ClockFace.ANALOG -> DsR.string.ds_face_analog
    ClockFace.PIXEL -> DsR.string.ds_face_pixel
    ClockFace.TERMINAL -> DsR.string.ds_face_terminal
    ClockFace.NEON_GLOW -> DsR.string.ds_face_neon
    ClockFace.SERIF -> DsR.string.ds_face_serif
}

/** Whether previews should be dark for the user's dark-mode choice. */
internal fun DarkModePref.isDark(systemDark: Boolean): Boolean = when (this) {
    DarkModePref.SYSTEM -> systemDark
    DarkModePref.LIGHT -> false
    DarkModePref.DARK -> true
}

private enum class AppearanceSheet { BODY_FONT, CLOCK_FONT, RING_THEME }

/** Settings › Appearance. Every change applies to the whole app at once (live preview). */
@Composable
internal fun AppearanceScreen(
    state: AppearanceUiState,
    actions: AppearanceActions,
    snackbarHostState: SnackbarHostState? = null,
) {
    val appearance = state.appearance
    val theme = ThemeCatalog.theme(appearance.themeId)
    val previewDark = appearance.darkMode.isDark(isSystemInDarkTheme())
    var sheet by rememberSaveable { mutableStateOf<AppearanceSheet?>(null) }
    var confirmIcon by rememberSaveable { mutableStateOf<AppIconVariant?>(null) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<ImportedFont?>(null) }

    SettingsScaffold(
        title = stringResource(R.string.settings_appearance_title),
        onBack = actions.onBack,
        snackbarHostState = snackbarHostState,
        testTag = SettingsTestTags.APPEARANCE,
    ) {
        item(key = "preview") { LivePreview(appearance, state.imported) }
        item(key = "themes") {
            ThemeGallery(appearance, previewDark, onSelect = { actions.onAction(AppearanceAction.SelectTheme(it)) })
        }
        item(key = "theme_info") {
            SettingsGroup(title = null) {
                Column(Modifier.padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.md)) {
                    val name = theme.localizedName()
                    Text(name, style = AppTheme.typography.titleLarge.thaiSafe(name), color = AppTheme.colors.onSurface)
                    val description = theme.localizedDescription()
                    Text(description, style = AppTheme.typography.bodyMedium.thaiSafe(description), color = AppTheme.colors.onSurfaceVariant)
                    val face = stringResource(R.string.settings_appearance_clock_face, stringResource(theme.clockFace.labelRes()))
                    Text(face, style = AppTheme.typography.bodySmall.thaiSafe(face), color = AppTheme.colors.onSurfaceVariant, modifier = Modifier.padding(top = AppTheme.spacing.xs))
                }
                GroupDivider()
                FieldLabel(stringResource(R.string.settings_appearance_palette))
                val selectedPalette = appearance.paletteIdFor(appearance.themeId)
                PaletteSwatches(
                    themeId = appearance.themeId,
                    selectedPaletteId = selectedPalette,
                    dark = previewDark,
                    onSelect = { actions.onAction(AppearanceAction.SelectPalette(it)) },
                    modifier = Modifier.padding(horizontal = AppTheme.spacing.md),
                )
                // Your own palettes: a new one starts from the selected palette; a selected one can be edited.
                // The buttons wrap onto a second line when both do not fit (large text, all-caps labels).
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm),
                ) {
                    if (CustomPalettes.parse(selectedPalette)?.themeId == appearance.themeId) {
                        AppButton(
                            text = stringResource(R.string.settings_palette_edit),
                            onClick = { actions.onEditPalette(selectedPalette) },
                            variant = AppButtonVariant.Secondary,
                            size = AppButtonSize.Small,
                            leadingIcon = AppIcons.Edit,
                        )
                    }
                    AppButton(
                        text = stringResource(R.string.settings_palette_create),
                        onClick = { actions.onEditPalette("") },
                        variant = AppButtonVariant.Tonal,
                        size = AppButtonSize.Small,
                        leadingIcon = AppIcons.Add,
                    )
                }
                GroupDivider()
                FieldLabel(stringResource(R.string.settings_appearance_dark_mode))
                val modes = DarkModePref.entries
                AppSegmentedButtons(
                    options = modes.map { stringResource(it.labelRes()) },
                    selectedIndex = if (theme.supportsLight) modes.indexOf(appearance.darkMode) else modes.indexOf(DarkModePref.DARK),
                    onSelect = { actions.onAction(AppearanceAction.SetDarkMode(modes[it])) },
                    enabled = theme.supportsLight,
                    icons = listOf(AppIcons.Contrast, AppIcons.LightMode, AppIcons.DarkMode),
                    modifier = Modifier.padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.xs),
                )
                if (!theme.supportsLight) {
                    HelpText(stringResource(R.string.settings_appearance_dark_only, theme.localizedName()))
                }
                Spacer(Modifier.height(AppTheme.spacing.sm))
            }
        }
        item(key = "fonts") {
            SettingsGroup(title = stringResource(R.string.settings_appearance_fonts)) {
                SettingsValueRow(
                    title = stringResource(R.string.settings_font_body),
                    value = fontName(appearance.bodyFontId, state.imported),
                    onClick = { sheet = AppearanceSheet.BODY_FONT },
                    icon = AppIcons.Font,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_font_clock),
                    value = fontName(appearance.clockFontId, state.imported),
                    onClick = { sheet = AppearanceSheet.CLOCK_FONT },
                    icon = AppIcons.Schedule,
                )
                GroupDivider()
                FontScaleSlider(appearance.fontScale, onCommit = { actions.onAction(AppearanceAction.SetFontScale(it)) })
            }
        }
        item(key = "imported") {
            ImportedFonts(state, actions.onImportFont, onDelete = { confirmDelete = it })
        }
        item(key = "ring") {
            RingScreenTheme(appearance, previewDark, onPickTheme = { sheet = AppearanceSheet.RING_THEME }, onPalette = { actions.onAction(AppearanceAction.SetRingPalette(it)) })
        }
        item(key = "icon") {
            SettingsGroup(title = stringResource(R.string.settings_icon_title), footer = stringResource(R.string.settings_icon_footer)) {
                AppIconChooser(state.icons, state.currentIcon, onChoose = { confirmIcon = it })
            }
        }
        item(key = "reset") {
            Row(Modifier.fillMaxWidth().padding(top = AppTheme.spacing.sm), horizontalArrangement = Arrangement.Center) {
                AppButton(
                    text = stringResource(R.string.settings_appearance_reset),
                    onClick = { confirmReset = true },
                    variant = AppButtonVariant.Secondary,
                    enabled = AppearanceReducer.isCustomized(appearance),
                    leadingIcon = AppIcons.Restore,
                )
            }
        }
    }

    when (sheet) {
        AppearanceSheet.BODY_FONT -> FontPickerSheet(
            purpose = FontPurpose.BODY,
            themeId = appearance.themeId,
            selectedId = appearance.bodyFontId,
            imported = state.imported,
            onSelect = { actions.onAction(AppearanceAction.SetBodyFont(it)) },
            onDismiss = { sheet = null },
        )
        AppearanceSheet.CLOCK_FONT -> FontPickerSheet(
            purpose = FontPurpose.CLOCK,
            themeId = appearance.themeId,
            selectedId = appearance.clockFontId,
            imported = state.imported,
            onSelect = { actions.onAction(AppearanceAction.SetClockFont(it)) },
            onDismiss = { sheet = null },
        )
        AppearanceSheet.RING_THEME -> {
            val same = stringResource(R.string.settings_ring_theme_same)
            val choices = listOf(Choice<ThemeId?>(null, same)) + ThemeCatalog.themes.map { Choice<ThemeId?>(it.id, it.localizedName(), it.localizedDescription()) }
            ChoiceSheet(
                title = stringResource(R.string.settings_ring_theme),
                choices = choices,
                selected = appearance.ringThemeId,
                onSelect = { actions.onAction(AppearanceAction.SetRingTheme(it)) },
                onDismiss = { sheet = null },
            )
        }
        null -> Unit
    }
    confirmIcon?.let { variant ->
        AppConfirmDialog(
            title = stringResource(R.string.settings_icon_confirm_title, stringResource(variant.labelRes())),
            message = stringResource(R.string.settings_icon_confirm_message),
            confirmLabel = stringResource(R.string.settings_icon_confirm_action),
            onConfirm = {
                confirmIcon = null
                actions.onSetIcon(variant)
            },
            onDismiss = { confirmIcon = null },
            icon = AppIcons.Image,
        )
    }
    if (confirmReset) {
        AppConfirmDialog(
            title = stringResource(R.string.settings_appearance_reset_title),
            message = stringResource(R.string.settings_appearance_reset_message),
            confirmLabel = stringResource(R.string.settings_appearance_reset_action),
            onConfirm = {
                confirmReset = false
                actions.onAction(AppearanceAction.Reset)
            },
            onDismiss = { confirmReset = false },
            destructive = true,
            icon = AppIcons.Restore,
        )
    }
    confirmDelete?.let { font ->
        AppConfirmDialog(
            title = stringResource(R.string.settings_font_delete_title, font.displayName),
            message = stringResource(R.string.settings_font_delete_message),
            confirmLabel = stringResource(R.string.settings_font_delete_action),
            onConfirm = {
                confirmDelete = null
                actions.onDeleteFont(font)
            },
            onDismiss = { confirmDelete = null },
            destructive = true,
            icon = AppIcons.Delete,
        )
    }
}

/** The current look: the big clock in the clock font, text in English and Thai, and controls. */
@Composable
private fun LivePreview(appearance: AppearanceSettings, imported: List<ImportedFont>) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val region = LocalRegionSettings.current
    val context = LocalContext.current
    val theme = ThemeCatalog.theme(appearance.themeId)
    val bodyFamily = remember(appearance.bodyFontId, theme.defaultBodyFontId) { FontFamilies.resolve(context, appearance.bodyFontId, theme.defaultBodyFontId) }
    AppCard(Modifier.fillMaxWidth()) {
        val label = stringResource(R.string.settings_appearance_preview)
        Text(label, style = tokens.typography.labelLarge.thaiSafe(label), color = tokens.colors.onSurfaceVariant)
        Spacer(Modifier.height(tokens.spacing.sm))
        ClockDisplay(
            time = LocalTime.of(7, 30),
            use24h = formatters.time.use24h,
            numerals = region.numerals,
            size = ClockSize.Large,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(tokens.spacing.sm))
        Text(
            text = stringResource(R.string.settings_font_sample_en),
            style = tokens.typography.bodyLarge.copy(fontFamily = bodyFamily),
            color = tokens.colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(R.string.settings_font_sample_th),
            style = tokens.typography.bodyLarge.copy(fontFamily = bodyFamily).thaiSafe("ก"),
            color = tokens.colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(tokens.spacing.md))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
            AppButton(text = stringResource(R.string.settings_appearance_preview_button), onClick = {}, size = AppButtonSize.Small)
            AppChip(text = stringResource(R.string.settings_appearance_preview_chip), onClick = {})
            Spacer(Modifier.weight(1f))
            AppSwitch(checked = true, onCheckedChange = null)
        }
        // The name of the chosen fonts keeps the preview honest when a font looks similar.
        val fonts = stringResource(R.string.settings_appearance_preview_fonts, fontName(appearance.bodyFontId, imported), fontName(appearance.clockFontId, imported))
        Text(fonts, style = tokens.typography.bodySmall.thaiSafe(fonts), color = tokens.colors.onSurfaceVariant, modifier = Modifier.padding(top = tokens.spacing.sm))
    }
}

/** All 12 themes as live miniatures; the selected one scrolls into view. */
@Composable
private fun ThemeGallery(appearance: AppearanceSettings, dark: Boolean, onSelect: (ThemeId) -> Unit) {
    val tokens = AppTheme.tokens
    val themes = ThemeCatalog.themes
    val selectedIndex = themes.indexOfFirst { it.id == appearance.themeId }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 1).coerceAtLeast(0))
    LaunchedEffect(selectedIndex) {
        val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }
        if (selectedIndex !in visible) listState.animateScrollToItem((selectedIndex - 1).coerceAtLeast(0))
    }
    Column {
        io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader(stringResource(R.string.settings_appearance_theme))
        LazyRow(
            state = listState,
            modifier = Modifier.bleed(tokens.spacing.screen),
            contentPadding = PaddingValues(horizontal = tokens.spacing.screen + tokens.spacing.xs, vertical = tokens.spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        ) {
            items(themes, key = { it.id.name }) { info ->
                ThemePreviewCard(
                    themeId = info.id,
                    paletteId = appearance.paletteIdFor(info.id),
                    dark = dark,
                    selected = info.id == appearance.themeId,
                    onClick = { onSelect(info.id) },
                    width = 128.dp,
                )
            }
        }
    }
}

/**
 * The extra text size. The value follows the finger while dragging and is stored when the drag
 * ends, so the whole app does not re-layout (and the settings file is not rewritten) every frame.
 */
@Composable
internal fun FontScaleSlider(scale: Float, onCommit: (Float) -> Unit) {
    val formatters = rememberUiFormatters()
    val resources = LocalResources.current
    val min = AppearanceReducer.MIN_FONT_SCALE
    val max = AppearanceReducer.MAX_FONT_SCALE
    val steps = ((max - min) / AppearanceReducer.FONT_SCALE_STEP).roundToInt() - 1
    var draft by remember(scale) { mutableFloatStateOf(scale.coerceIn(min, max)) }
    AppSlider(
        value = draft,
        onValueChange = { draft = AppearanceReducer.snapFontScale(it) },
        onValueChangeFinished = { if (draft != scale) onCommit(draft) },
        valueRange = min..max,
        steps = steps,
        label = stringResource(R.string.settings_font_scale),
        valueLabel = { value -> resources.getString(R.string.settings_percent, formatters.time.number((value * 100f).roundToInt())) },
        modifier = Modifier.padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm),
    )
    HelpText(stringResource(R.string.settings_font_scale_help))
}

@Composable
private fun ImportedFonts(state: AppearanceUiState, onImport: () -> Unit, onDelete: (ImportedFont) -> Unit) {
    val formatters = rememberUiFormatters()
    SettingsGroup(title = stringResource(R.string.settings_font_imported_title), footer = stringResource(R.string.settings_font_import_footer)) {
        if (state.imported.isEmpty()) {
            HelpText(stringResource(R.string.settings_font_imported_none), Modifier.padding(vertical = AppTheme.spacing.sm))
        }
        // Thai text of fonts without Thai letters comes from the theme's Thai font (text font slot).
        val thaiFont = FontCatalog.byId(FontFamilies.importedThaiFontId(themeDefaultFontId(state.appearance.themeId, FontPurpose.BODY)))?.displayName
        state.imported.forEach { font ->
            val size = stringResource(
                R.string.settings_font_imported_size,
                formatters.time.localize(android.text.format.Formatter.formatShortFileSize(LocalContext.current, font.sizeBytes)),
            )
            val thai = when {
                font.supportsThai -> stringResource(R.string.settings_font_thai_supported)
                thaiFont != null -> stringResource(R.string.settings_font_thai_partner, thaiFont)
                else -> null
            }
            AppListItem(
                headline = font.displayName,
                supporting = if (thai == null) size else stringResource(R.string.settings_font_detail, size, thai),
                leadingIcon = AppIcons.Font,
                trailing = {
                    AppIconButton(
                        icon = AppIcons.Delete,
                        contentDescription = stringResource(R.string.settings_font_delete_description, font.displayName),
                        onClick = { onDelete(font) },
                    )
                },
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm), horizontalArrangement = Arrangement.End) {
            AppButton(
                text = stringResource(if (state.importing) R.string.settings_font_importing else R.string.settings_font_import),
                onClick = onImport,
                enabled = !state.importing,
                variant = AppButtonVariant.Tonal,
                size = AppButtonSize.Small,
                leadingIcon = AppIcons.Add,
            )
        }
    }
}

@Composable
private fun RingScreenTheme(appearance: AppearanceSettings, dark: Boolean, onPickTheme: () -> Unit, onPalette: (String) -> Unit) {
    val ringTheme = appearance.ringThemeId
    SettingsGroup(title = stringResource(R.string.settings_ring_section), footer = stringResource(R.string.settings_ring_footer)) {
        SettingsValueRow(
            title = stringResource(R.string.settings_ring_theme),
            value = ringTheme?.let { ThemeCatalog.theme(it).localizedName() } ?: stringResource(R.string.settings_ring_theme_same),
            onClick = onPickTheme,
            icon = AppIcons.AlarmOn,
        )
        if (ringTheme != null) {
            GroupDivider()
            Row(Modifier.fillMaxWidth().padding(AppTheme.spacing.lg), verticalAlignment = Alignment.Top) {
                ThemePreviewCard(
                    themeId = ringTheme,
                    paletteId = appearance.ringPaletteId ?: ThemeCatalog.theme(ringTheme).defaultPaletteId,
                    dark = dark,
                    selected = false,
                    onClick = onPickTheme,
                    width = 96.dp,
                    showName = false,
                )
                Spacer(Modifier.width(AppTheme.spacing.lg))
                Column(Modifier.weight(1f)) {
                    val label = stringResource(R.string.settings_ring_palette)
                    Text(label, style = AppTheme.typography.labelLarge.thaiSafe(label), color = AppTheme.colors.onSurfaceVariant)
                    Spacer(Modifier.height(AppTheme.spacing.xs))
                    PaletteSwatches(
                        themeId = ringTheme,
                        selectedPaletteId = appearance.ringPaletteId ?: ThemeCatalog.theme(ringTheme).defaultPaletteId,
                        dark = dark,
                        onSelect = onPalette,
                    )
                }
            }
        }
    }
}
