package io.github.tweeter042.alarmclock.feature.alarms.testing

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.YearStyle
import io.github.tweeter042.alarmclock.core.ui.format.FormatOptions
import io.github.tweeter042.alarmclock.core.ui.format.ResourceFormatStrings
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import java.time.DayOfWeek
import java.util.Locale

/** Formatters on the app's real string resources in [languageTag] (Robolectric). */
fun formattersFor(
    languageTag: String = "en",
    use24h: Boolean = true,
    numerals: NumeralStyle = NumeralStyle.ARABIC,
): UiFormatters {
    val base = ApplicationProvider.getApplicationContext<Context>()
    val config = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(languageTag)) }
    return UiFormatters(
        strings = ResourceFormatStrings(base.createConfigurationContext(config).resources),
        options = FormatOptions(use24h = use24h, numerals = numerals, yearStyle = YearStyle.GREGORIAN, firstDayOfWeek = DayOfWeek.MONDAY),
    )
}
