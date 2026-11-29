package io.github.tweeter042.alarmclock.wear.ui.theme

import android.annotation.SuppressLint
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ui.format.WatchFormats

/**
 * The watch follows the phone app's language (English until the first sync). It is set as the
 * per-app language (LocaleManager, Android 13+), so activities, services, the tile and the
 * complication all switch; [localized] also gives a context in that language explicitly for code
 * that may run before the system applied it (Direct Boot, the first moments after a change).
 */
object WatchLocale {

    fun apply(context: Context, language: String) {
        runCatching {
            val manager = context.getSystemService(LocaleManager::class.java) ?: return
            val wanted = LocaleList.forLanguageTags(normalized(language))
            if (manager.applicationLocales.toLanguageTags() != wanted.toLanguageTags()) {
                WatchLog.ui.i("App language set to ${normalized(language)}")
                manager.applicationLocales = wanted
            }
        }.onFailure { WatchLog.ui.w("Could not set the app language", it) }
    }

    /** [context] with its resources in [language] (the same context if it already is). */
    // Both languages are always in the APK (sideloaded, no language splits).
    @SuppressLint("AppBundleLocaleChanges")
    fun localized(context: Context, language: String): Context {
        val locale = WatchFormats.locale(normalized(language))
        val current = context.resources.configuration.locales[0]
        if (current.language == locale.language) return context
        val configuration = Configuration(context.resources.configuration).apply { setLocale(locale) }
        val resources = context.createConfigurationContext(configuration).resources
        // A wrapper (not the configuration context itself) keeps the activity reachable for callers.
        return object : ContextWrapper(context) {
            override fun getResources(): Resources = resources
        }
    }

    fun normalized(language: String): String = if (language == WatchState.LANGUAGE_THAI) WatchState.LANGUAGE_THAI else WatchState.LANGUAGE_ENGLISH
}
