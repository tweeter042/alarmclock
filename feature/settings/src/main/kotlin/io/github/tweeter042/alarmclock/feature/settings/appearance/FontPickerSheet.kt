package io.github.tweeter042.alarmclock.feature.settings.appearance

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFilterChip
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.readableAccent
import io.github.tweeter042.alarmclock.core.designsystem.font.FontFamilies
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.font.FontCatalog
import io.github.tweeter042.alarmclock.core.model.font.FontCategory
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusPill
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.settings.ui.labelRes
import io.github.tweeter042.alarmclock.feature.settings.ui.rememberSheetCloser
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/** The theme's own font for [purpose]. */
internal fun themeDefaultFontId(themeId: ThemeId, purpose: FontPurpose): String {
    val theme = ThemeCatalog.theme(themeId)
    return if (purpose == FontPurpose.CLOCK) theme.defaultClockFontId else theme.defaultBodyFontId
}

/**
 * The font that sets Thai text next to [option] when it has no Thai letters: a bundled Latin
 * font's partner, or for an imported font the theme's Thai font ([themeDefault] is the theme's
 * own font for the picker's purpose). Null when the font has Thai letters or needs no partner.
 */
internal fun thaiFontNameFor(option: FontOption, themeDefault: String): String? {
    if (option.supportsThai) return null
    val thaiId = when (option.kind) {
        FontOptionKind.IMPORTED -> FontFamilies.importedThaiFontId(themeDefault)
        FontOptionKind.BUNDLED -> FontFamilies.thaiPartners[option.id]
        else -> null
    }
    return thaiId?.let { FontCatalog.byId(it)?.displayName }
}

/** The display name of a font setting ("Theme font", "System font", "Kanit", an imported font). */
@Composable
internal fun fontName(fontId: String, imported: List<ImportedFont>): String = when (FontOptions.kindOf(fontId)) {
    FontOptionKind.THEME_DEFAULT -> stringResource(DsR.string.ds_font_theme_default)
    FontOptionKind.SYSTEM -> stringResource(DsR.string.ds_font_system)
    FontOptionKind.IMPORTED -> imported.firstOrNull { it.id == fontId }?.displayName ?: stringResource(DsR.string.ds_font_theme_default)
    FontOptionKind.BUNDLED -> FontCatalog.byId(fontId)?.displayName ?: fontId
}

/**
 * Picks the text or clock font: theme font, system font, every bundled font for that use and the
 * imported fonts, each previewed in English and Thai, filterable by category and Thai support.
 * Choosing closes the sheet, then [onSelect] and [onDismiss] run.
 */
@Composable
internal fun FontPickerSheet(
    purpose: FontPurpose,
    themeId: ThemeId,
    selectedId: String,
    imported: List<ImportedFont>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheetState)
    var categoryName by rememberSaveable { mutableStateOf<String?>(null) }
    var thaiOnly by rememberSaveable { mutableStateOf(false) }
    val category = FontCategory.entries.firstOrNull { it.name == categoryName }
    val options = remember(purpose, imported, category, thaiOnly) { FontOptions.options(purpose, imported, category, thaiOnly) }
    val title = stringResource(if (purpose == FontPurpose.CLOCK) R.string.settings_font_clock else R.string.settings_font_body)
    AppBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, title = title) {
        val tokens = AppTheme.tokens
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = tokens.spacing.xl, vertical = tokens.spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        ) {
            AppFilterChip(text = stringResource(R.string.settings_font_all), selected = category == null, onClick = { categoryName = null })
            FontOptions.categories(purpose).forEach { c ->
                AppFilterChip(text = stringResource(c.labelRes()), selected = category == c, onClick = { categoryName = if (category == c) null else c.name })
            }
            AppFilterChip(text = stringResource(R.string.settings_font_thai_filter), selected = thaiOnly, onClick = { thaiOnly = !thaiOnly })
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).selectableGroup()) {
            items(options, key = { it.id }) { option ->
                FontOptionRow(
                    option = option,
                    purpose = purpose,
                    themeId = themeId,
                    selected = option.id == selectedId,
                    onClick = {
                        close {
                            onSelect(option.id)
                            onDismiss()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun FontOptionRow(option: FontOption, purpose: FontPurpose, themeId: ThemeId, selected: Boolean, onClick: () -> Unit) {
    val tokens = AppTheme.tokens
    val context = LocalContext.current
    val themeDefault = themeDefaultFontId(themeId, purpose)
    val family: FontFamily = remember(option.id, themeDefault) { FontFamilies.resolve(context, option.id, themeDefault) }
    val name = when (option.kind) {
        FontOptionKind.THEME_DEFAULT -> stringResource(DsR.string.ds_font_theme_default)
        FontOptionKind.SYSTEM -> stringResource(DsR.string.ds_font_system)
        else -> option.name.orEmpty()
    }
    val kind = when (option.kind) {
        FontOptionKind.THEME_DEFAULT -> FontCatalog.byId(themeDefault)?.displayName
        FontOptionKind.IMPORTED -> stringResource(R.string.settings_font_imported)
        FontOptionKind.BUNDLED -> option.category?.let { stringResource(it.labelRes()) }
        FontOptionKind.SYSTEM -> null
    }
    // Fonts without Thai letters say which font sets their Thai text.
    val thai = thaiFontNameFor(option, themeDefault)?.let { stringResource(R.string.settings_font_thai_partner, it) }
    val detail = when {
        kind != null && thai != null -> stringResource(R.string.settings_font_detail, kind, thai)
        else -> kind ?: thai
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = tokens.spacing.xl, vertical = tokens.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppRadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(tokens.spacing.lg))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    style = tokens.typography.titleMedium,
                    color = if (selected) readableAccent() else tokens.colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if ((option.kind == FontOptionKind.BUNDLED || option.kind == FontOptionKind.IMPORTED) && option.supportsThai) {
                    Spacer(Modifier.width(tokens.spacing.sm))
                    StatusPill(stringResource(R.string.settings_font_thai_supported), StatusTone.NEUTRAL)
                }
            }
            if (detail != null) {
                Text(detail, style = tokens.typography.bodySmall.thaiSafe(detail), color = tokens.colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FontSample(purpose, family)
        }
    }
}

/** Live preview text in the font: English and Thai (the clock picker shows digits). */
@Composable
internal fun FontSample(purpose: FontPurpose, family: FontFamily, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    Column(modifier.padding(top = tokens.spacing.xs)) {
        if (purpose == FontPurpose.CLOCK) {
            Text(
                text = stringResource(R.string.settings_font_sample_clock),
                style = tokens.typography.headlineMedium.copy(fontFamily = family),
                color = c.onSurface,
                maxLines = 1,
            )
        } else {
            Text(
                text = stringResource(R.string.settings_font_sample_en),
                style = tokens.typography.bodyLarge.copy(fontFamily = family),
                color = c.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.settings_font_sample_th),
                style = tokens.typography.bodyLarge.copy(fontFamily = family).thaiSafe("ก"),
                color = c.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
