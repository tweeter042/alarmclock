package io.github.tweeter042.alarmclock.feature.integrations.quote

import android.content.Context
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.service.QuoteProvider
import io.github.tweeter042.alarmclock.feature.integrations.R
import io.github.tweeter042.alarmclock.feature.integrations.common.isThai
import io.github.tweeter042.alarmclock.feature.integrations.common.localizedContext
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/**
 * Short motivational lines written for this app (`integ_quotes` in English and Thai, aligned by
 * index so both languages show the same thought on the same day). One per day, the same all day,
 * a different one the next day; every line comes round once per cycle.
 */
class ResourceQuoteProvider(context: Context) : QuoteProvider {
    private val appContext = context.applicationContext ?: context
    private val lines = ConcurrentHashMap<String, List<String>>()

    override fun quoteOfTheDay(date: LocalDate, languageTag: String): Quote {
        val language = if (isThai(languageTag)) "th" else "en"
        val all = lines.getOrPut(language) {
            appContext.localizedContext(language).resources.getStringArray(R.array.integ_quotes).map { it.trim() }.filter { it.isNotEmpty() }
        }
        if (all.isEmpty()) return Quote(text = "")
        return Quote(text = all[QuoteRotation.index(date, all.size)])
    }
}

/** Which line a date gets (pure). */
object QuoteRotation {
    /** Prime step: consecutive days land far apart, and the cycle visits every line. */
    private const val STEP = 37L
    private const val OFFSET = 11L

    fun index(date: LocalDate, size: Int): Int {
        require(size > 0) { "no quotes" }
        return Math.floorMod(date.toEpochDay() * STEP + OFFSET, size.toLong()).toInt()
    }
}
