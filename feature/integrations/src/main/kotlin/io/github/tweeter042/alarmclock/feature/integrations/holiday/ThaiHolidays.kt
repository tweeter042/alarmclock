package io.github.tweeter042.alarmclock.feature.integrations.holiday

import android.content.Context
import androidx.annotation.StringRes
import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.entity.HolidaySource
import io.github.tweeter042.alarmclock.feature.integrations.R
import io.github.tweeter042.alarmclock.feature.integrations.common.localizedContext
import java.time.LocalDate

/** The fixed-date Thai public holidays (names in `integ_holiday_*` strings). */
enum class ThaiHoliday(val month: Int, val day: Int, @StringRes val nameRes: Int, val sinceYear: Int = 0) {
    NEW_YEARS_DAY(1, 1, R.string.integ_holiday_new_year),
    CHAKRI_DAY(4, 6, R.string.integ_holiday_chakri),
    SONGKRAN_1(4, 13, R.string.integ_holiday_songkran),
    SONGKRAN_2(4, 14, R.string.integ_holiday_songkran),
    SONGKRAN_3(4, 15, R.string.integ_holiday_songkran),
    LABOUR_DAY(5, 1, R.string.integ_holiday_labour),
    CORONATION_DAY(5, 4, R.string.integ_holiday_coronation, sinceYear = 2020),
    QUEEN_SUTHIDA_BIRTHDAY(6, 3, R.string.integ_holiday_queen_suthida, sinceYear = 2019),
    KING_VAJIRALONGKORN_BIRTHDAY(7, 28, R.string.integ_holiday_king_vajiralongkorn, sinceYear = 2017),
    MOTHERS_DAY(8, 12, R.string.integ_holiday_mothers_day),
    KING_BHUMIBOL_MEMORIAL_DAY(10, 13, R.string.integ_holiday_bhumibol_memorial, sinceYear = 2017),
    CHULALONGKORN_DAY(10, 23, R.string.integ_holiday_chulalongkorn),
    FATHERS_DAY(12, 5, R.string.integ_holiday_fathers_day),
    CONSTITUTION_DAY(12, 10, R.string.integ_holiday_constitution),
    NEW_YEARS_EVE(12, 31, R.string.integ_holiday_new_years_eve),
}

/** English and Thai name of a built-in holiday (both are stored in the [Holiday] entity). */
fun interface HolidayNames {
    fun names(holiday: ThaiHoliday): Pair<String, String>
}

/** [HolidayNames] from the app's English and Thai resources. */
class ResourceHolidayNames(context: Context) : HolidayNames {
    private val english by lazy { context.localizedContext("en").resources }
    private val thai by lazy { context.localizedContext("th").resources }

    override fun names(holiday: ThaiHoliday): Pair<String, String> =
        english.getString(holiday.nameRes) to thai.getString(holiday.nameRes)
}

/**
 * Generates the fixed-date Thai public holidays for any year: New Year's Day, Chakri Memorial
 * Day, Songkran (13–15 April), National Labour Day, Coronation Day, Queen Suthida's Birthday,
 * King Vajiralongkorn's Birthday, the Queen Mother's Birthday / Mother's Day, King Bhumibol
 * Memorial Day, Chulalongkorn Day, King Bhumibol's Birthday / Father's Day, Constitution Day and
 * New Year's Eve.
 *
 * Lunar holidays (Makha Bucha, Visakha Bucha, Asanha Bucha, the start of Buddhist Lent) and
 * substitution days move every year; they come from a calendar import (e.g. Google's "Holidays in
 * Thailand"), and the holidays screen says so.
 */
class ThaiHolidayGenerator(private val names: HolidayNames) {

    /** The built-in holidays of [year], by date (each date at most once). */
    fun forYear(year: Int): List<Holiday> = ThaiHoliday.entries
        .filter { year >= it.sinceYear }
        .map { holiday ->
            val (en, th) = names.names(holiday)
            Holiday(
                id = 0L,
                date = LocalDate.of(year, holiday.month, holiday.day),
                nameEn = en,
                nameTh = th,
                source = HolidaySource.BUILT_IN,
                enabled = true,
            )
        }

    /** The built-in holidays in [from]..[to] (inclusive). */
    fun between(from: LocalDate, to: LocalDate): List<Holiday> {
        if (to.isBefore(from)) return emptyList()
        return (from.year..to.year).flatMap(::forYear).filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
    }
}
