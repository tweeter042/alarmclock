package io.github.tweeter042.alarmclock.feature.widgets.refresh

import android.content.Context
import androidx.core.content.edit
import android.os.Build
import androidx.glance.appwidget.GlanceAppWidgetManager
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog
import io.github.tweeter042.alarmclock.feature.widgets.glance.firstOr
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetThemeSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Generated widget previews (Android 15+): the widget picker shows each widget in the user's
 * theme, palette and language. The system rate-limits these calls, so they are only made when
 * something the previews show has changed (a fingerprint is kept in the app's preferences).
 * Older pickers use the static `previewLayout` of each widget.
 */
internal object WidgetPreviews {
    private const val PREFS = "widget_previews"
    private const val KEY_FINGERPRINT = "fingerprint"

    suspend fun publishIfChanged(context: Context, graph: AppGraph) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val settings = firstOr(graph.settings.settings, AppSettings(), timeoutMillis = 1_500L)
        val fingerprint = fingerprint(context, settings, graph.buildInfo.versionCode)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (withContext(Dispatchers.IO) { prefs.getString(KEY_FINGERPRINT, null) } == fingerprint) return
        val manager = GlanceAppWidgetManager(context)
        var published = true
        for (kind in WidgetKind.entries) {
            val result = manager.setWidgetPreviews(kind.receiver)
            if (result != GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS) {
                WidgetLog.i("Widget preview ${kind.name} not published (result $result); retried later")
                published = false
            }
        }
        if (published) withContext(Dispatchers.IO) { prefs.edit(commit = true) { putString(KEY_FINGERPRINT, fingerprint) } }
    }

    /** Everything the previews depend on: theme, palette, dark mode, fonts, language, formats, app version. */
    fun fingerprint(context: Context, settings: AppSettings, versionCode: Int): String {
        val spec = WidgetThemeSpec.from(settings.appearance, settings.accessibility)
        val language = context.resources.configuration.locales[0]?.toLanguageTag().orEmpty()
        val region = settings.region
        return listOf(
            spec.themeId.name, spec.paletteId, spec.mode.name, spec.clockFont.name, spec.highContrast,
            language, region.timeFormat.name, region.numerals.name, region.yearStyle.name, versionCode,
        ).joinToString("|")
    }
}
