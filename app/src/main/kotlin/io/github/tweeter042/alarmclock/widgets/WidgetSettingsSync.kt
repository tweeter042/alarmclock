package io.github.tweeter042.alarmclock.widgets

import android.util.Log
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Refreshes the widgets, Quick Settings tiles, shortcut labels and widget picker previews
 * (`WidgetsApi.refreshAll`) when a setting they are drawn from changes: appearance (theme, palette,
 * dark mode, fonts), region (language, 12/24 h, numerals) and accessibility (high contrast).
 * Widget sessions that are running follow the settings by themselves; idle ones and the rest do not.
 *
 * The value at start is skipped: the engine refreshes after every reschedule (WidgetRefreshHooks).
 */
internal object WidgetSettingsSync {
    private const val TAG = "AlarmClock/Widgets"

    /** The settings the widgets, tiles and shortcuts are drawn from. */
    internal data class Shown(
        val appearance: AppearanceSettings,
        val region: RegionSettings,
        val accessibility: AccessibilitySettings,
    )

    internal fun shownBy(settings: AppSettings): Shown = Shown(settings.appearance, settings.region, settings.accessibility)

    /** Follows [settings] on [scope]; [refresh] is `WidgetsApi.refreshAll` in the app. */
    fun start(scope: CoroutineScope, settings: SettingsRepository, refresh: suspend () -> Unit): Job = scope.launch {
        settings.settings
            .map(::shownBy)
            .distinctUntilChanged()
            .drop(1)
            .catch { e -> Log.w(TAG, "Settings unreadable (${e.javaClass.simpleName})") }
            // A burst of changes (trying several palettes) gives one more refresh, not one each.
            .conflate()
            .collect { refresh() }
    }
}
