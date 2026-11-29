package io.github.tweeter042.alarmclock.feature.clock.worldclock

import java.text.Collator
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * The add-city search (pure, unit tested). Finds built-in cities by English or Thai name, old
 * names and abbreviations ("Saigon", "NYC"), country (English or Thai) and zone id
 * ("Asia/Tokyo", "new_york"), and every other region zone of the device by its id. Offsets work
 * too: "UTC+7", "gmt-3:30", "+9".
 *
 * Matching ignores case, Latin accents ("Sao Paulo" finds São Paulo) and punctuation; Thai is
 * matched as a substring (Thai has no spaces between words).
 */
object CitySearch {

    /** At most this many results are returned for a non-blank query. */
    const val MAX_RESULTS = 80

    /** Region zones of the device that no built-in city covers (searchable by zone id). */
    val extraZones: List<String> by lazy {
        val covered = CityCatalog.zoneIds
        // Old names of covered zones ("Asia/Saigon", "Asia/Calcutta") have the very same rules.
        val coveredRules = covered.mapNotNull { WorldTime.zoneOrNull(it)?.rules }.toSet()
        ZoneId.getAvailableZoneIds()
            .filter { id -> REGIONS.any { id.startsWith(it) } && id !in covered && !id.contains("GMT") }
            .filter { id -> WorldTime.zoneOrNull(id)?.rules?.let { it !in coveredRules } == true }
            .sorted()
    }

    /**
     * Builds the search index (normalized names, the device's other zones and their rules) so the
     * first keystroke does not pay for it. Call off the main thread; safe to call more than once.
     */
    fun warmUp() {
        catalogIndex.size
        extraZoneIndex.size
    }

    /**
     * Results for [query]: every city (sorted by name in the current language) when the query is
     * blank, else the matches ranked best first.
     */
    fun search(
        query: String,
        thai: Boolean,
        instant: Instant,
        cities: List<City> = CityCatalog.all,
        zones: List<String> = extraZones,
    ): List<CityChoice> {
        val collator = collator(thai)
        val q = normalize(query)
        if (q.isEmpty()) {
            return cities.sortedWith { a, b -> collator.compare(a.name(thai), b.name(thai)) }.map(CityChoice::of)
        }
        val offset = parseOffset(q)
        val index = if (cities === CityCatalog.all) catalogIndex else cities.map(::indexed)
        val zoneIndex = if (zones === extraZones) extraZoneIndex else zones.map(::indexedZone)
        val ranked = index.mapNotNull { entry ->
            val score = cityScore(entry, q) ?: offset?.let { if (matchesOffset(entry.city.zoneId, it, instant)) OFFSET_SCORE else null }
            // A zone id finds the zone's own city first ("Asia/Tokyo" → Tokyo, then Osaka, …).
            val primary = score != null && score >= ZONE_SCORE && CityCatalog.primaryFor(entry.city.zoneId) == entry.city
            score?.let { Ranked(CityChoice.of(entry.city), it * 3 + if (primary) 0 else 1) }
        } + zoneIndex.mapNotNull { entry ->
            val score = zoneScore(entry, q) ?: offset?.let { if (matchesOffset(entry.zoneId, it, instant)) OFFSET_SCORE else null }
            // Bare zones rank just after cities with the same score.
            score?.let { Ranked(CityChoice(entry.zoneId, null), it * 3 + 2) }
        }
        return ranked
            .sortedWith(compareBy<Ranked> { it.rank }.thenComparator { a, b -> collator.compare(a.choice.name(thai), b.choice.name(thai)) })
            .take(MAX_RESULTS)
            .map { it.choice }
    }

    /**
     * Lower case, Latin accents removed, apostrophes and dots dropped, other punctuation and
     * '_' / '/' as spaces, spaces collapsed. Thai text is kept as it is.
     */
    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val sb = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            when {
                ch in '̀'..'ͯ' -> Unit // combining Latin accents
                ch == '\'' || ch == '’' || ch == 'ʼ' || ch == '.' -> Unit // "St. John's" = "st johns"
                ch == 'ø' -> sb.append('o')
                ch == 'ß' -> sb.append("ss")
                ch == '−' -> sb.append('-')
                ch == '+' || ch == '-' || ch == ':' -> sb.append(ch)
                ch.isLetterOrDigit() || ch in '฀'..'๿' -> sb.append(ch)
                else -> sb.append(' ')
            }
        }
        return sb.toString().trim().replace(SPACES, " ")
    }

    // --- Scoring (lower is better) --------------------------------------------------------------

    private data class Ranked(val choice: CityChoice, val rank: Int)

    /** A city with its search terms normalized once. */
    private class IndexedCity(val city: City, val names: List<String>, val aliases: List<String>, val countries: List<String>, val zone: String)

    private class IndexedZone(val zoneId: String, val name: String, val zone: String)

    private val catalogIndex: List<IndexedCity> by lazy { CityCatalog.all.map(::indexed) }
    private val extraZoneIndex: List<IndexedZone> by lazy { extraZones.map(::indexedZone) }

    private fun indexed(city: City) = IndexedCity(
        city = city,
        names = listOf(normalize(city.nameEn), normalize(city.nameTh)),
        aliases = city.aliases.map(::normalize),
        countries = listOf(normalize(city.country.nameEn), normalize(city.country.nameTh)),
        zone = normalize(city.zoneId),
    )

    private fun indexedZone(zoneId: String) = IndexedZone(zoneId, normalize(WorldTime.fallbackName(zoneId)), normalize(zoneId))

    private fun cityScore(c: IndexedCity, q: String): Int? = when {
        c.names.any { it == q } -> 0
        c.names.any { it.startsWith(q) } -> 1
        c.names.any { wordStarts(it, q) } -> 2
        c.aliases.any { it == q || it.startsWith(q) || wordStarts(it, q) } -> 3
        q.length >= 2 && c.names.any { it.contains(q) } -> 4
        q.length >= 2 && c.aliases.any { it.contains(q) } -> 5
        c.countries.any { it.startsWith(q) || wordStarts(it, q) } -> 6
        q.length >= 2 && c.countries.any { it.contains(q) } -> 7
        q.length >= 2 && c.zone.contains(q) -> ZONE_SCORE
        else -> null
    }

    private fun zoneScore(z: IndexedZone, q: String): Int? = when {
        z.name == q -> 0
        z.name.startsWith(q) -> 1
        wordStarts(z.name, q) -> 2
        q.length >= 2 && z.name.contains(q) -> 4
        q.length >= 2 && z.zone.contains(q) -> ZONE_SCORE
        else -> null
    }

    private fun wordStarts(text: String, q: String): Boolean = text.split(' ').any { it.startsWith(q) }

    // --- Offsets ----------------------------------------------------------------------------------

    /** "utc+7", "gmt -3:30", "+9", "utc" → minutes east of UTC; null if the query is no offset. */
    fun parseOffset(normalized: String): Int? {
        val text = normalized.replace(" ", "")
        if (text == "utc" || text == "gmt") return 0
        val match = OFFSET.matchEntire(text) ?: return null
        val hours = match.groupValues[2].toInt()
        val minutes = match.groupValues[3].takeIf { it.isNotEmpty() }?.toInt() ?: 0
        if (hours > 14 || minutes >= 60) return null
        val total = hours * 60 + minutes
        return if (match.groupValues[1] == "-") -total else total
    }

    private fun matchesOffset(zoneId: String, offsetMinutes: Int, instant: Instant): Boolean {
        val zone = WorldTime.zoneOrNull(zoneId) ?: return false
        return WorldTime.offsetMinutes(zone, instant) == offsetMinutes
    }

    private fun collator(thai: Boolean): Collator =
        Collator.getInstance(if (thai) Locale.forLanguageTag("th-TH") else Locale.ENGLISH).apply { strength = Collator.PRIMARY }

    private const val ZONE_SCORE = 8
    private const val OFFSET_SCORE = 9
    private val SPACES = Regex("\\s+")
    private val OFFSET = Regex("^(?:utc|gmt)?([+-])(\\d{1,2})(?::?(\\d{2}))?$")
    private val REGIONS = listOf(
        "Africa/", "America/", "Antarctica/", "Asia/", "Atlantic/", "Australia/", "Europe/", "Indian/", "Pacific/",
    )
}
