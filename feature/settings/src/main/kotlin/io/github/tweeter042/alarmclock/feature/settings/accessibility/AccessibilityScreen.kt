package io.github.tweeter042.alarmclock.feature.settings.accessibility

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSlider
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.appearance.AppearanceReducer
import io.github.tweeter042.alarmclock.feature.settings.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.settings.ui.HelpText
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsFormViewModel
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsGroup
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold
import io.github.tweeter042.alarmclock.feature.settings.ui.rememberSystemScreens
import kotlin.math.roundToInt

/** Settings › Accessibility. */
@Composable
internal fun AccessibilityRoute(onBack: () -> Unit) {
    val vm = appViewModel { g -> SettingsFormViewModel(g.settings) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val screens = rememberSystemScreens()
    val current = settings
    if (current == null) {
        LoadingState()
        return
    }
    AccessibilityScreen(
        settings = current,
        onBack = onBack,
        onChange = { transform -> vm.update { it.copy(accessibility = transform(it.accessibility)) } },
        onFontScale = { scale -> vm.update { it.copy(appearance = it.appearance.copy(fontScale = AppearanceReducer.snapFontScale(scale))) } },
        onSystemFontSize = { screens.open(listOf(Intent(Settings.ACTION_DISPLAY_SETTINGS), Intent(Settings.ACTION_SETTINGS))) },
    )
}

@Composable
internal fun AccessibilityScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onChange: ((AccessibilitySettings) -> AccessibilitySettings) -> Unit,
    onFontScale: (Float) -> Unit,
    onSystemFontSize: () -> Unit,
) {
    val a = settings.accessibility
    val formatters = rememberUiFormatters()
    val resources = LocalResources.current
    SettingsScaffold(
        title = stringResource(R.string.settings_accessibility_title),
        onBack = onBack,
        testTag = SettingsTestTags.ACCESSIBILITY,
    ) {
        item(key = "display") {
            SettingsGroup(title = stringResource(R.string.settings_accessibility_display)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_accessibility_large_buttons),
                    summary = stringResource(R.string.settings_accessibility_large_buttons_summary),
                    checked = a.largeButtons,
                    onCheckedChange = { on -> onChange { it.copy(largeButtons = on) } },
                    icon = AppIcons.Grid,
                )
                GroupDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_accessibility_high_contrast),
                    summary = stringResource(R.string.settings_accessibility_high_contrast_summary),
                    checked = a.highContrast,
                    onCheckedChange = { on -> onChange { it.copy(highContrast = on) } },
                    icon = AppIcons.Contrast,
                )
                GroupDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_accessibility_reduce_motion),
                    summary = stringResource(R.string.settings_accessibility_reduce_motion_summary),
                    checked = a.reduceMotion,
                    onCheckedChange = { on -> onChange { it.copy(reduceMotion = on) } },
                    icon = AppIcons.Pause,
                )
                GroupDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_accessibility_haptics),
                    summary = stringResource(R.string.settings_accessibility_haptics_summary),
                    checked = a.hapticFeedback,
                    onCheckedChange = { on -> onChange { it.copy(hapticFeedback = on) } },
                    icon = AppIcons.Vibration,
                )
            }
        }
        item(key = "text") {
            SettingsGroup(title = stringResource(R.string.settings_accessibility_text), footer = stringResource(R.string.settings_accessibility_text_footer)) {
                val min = AppearanceReducer.MIN_FONT_SCALE
                val max = AppearanceReducer.MAX_FONT_SCALE
                AppSlider(
                    value = settings.appearance.fontScale.coerceIn(min, max),
                    onValueChange = { onFontScale(it) },
                    valueRange = min..max,
                    steps = ((max - min) / AppearanceReducer.FONT_SCALE_STEP).roundToInt() - 1,
                    label = stringResource(R.string.settings_font_scale),
                    valueLabel = { v -> resources.getString(R.string.settings_percent, formatters.time.number((v * 100f).roundToInt())) },
                    modifier = Modifier.padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm),
                )
                HelpText(stringResource(R.string.settings_font_scale_help))
                Row(Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm), horizontalArrangement = Arrangement.End) {
                    AppButton(
                        text = stringResource(R.string.settings_accessibility_system_font),
                        onClick = onSystemFontSize,
                        variant = AppButtonVariant.Tonal,
                        size = AppButtonSize.Small,
                        leadingIcon = AppIcons.Font,
                    )
                }
            }
        }
    }
}
