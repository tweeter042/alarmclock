package io.github.tweeter042.alarmclock.feature.clock.worldclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class CitySearchTest {

    private val january = Instant.parse("2026-01-15T12:00:00Z")
    private val july = Instant.parse("2026-07-15T12:00:00Z")

    private fun ids(query: String, thai: Boolean = false, at: Instant = january) =
        CitySearch.search(query, thai, at).map { it.city?.id ?: "zone:${it.zoneId}" }

    @Test
    fun englishNamePrefixRanksTheCityFirst() {
        assertEquals("tokyo", ids("tok").first())
        assertEquals("new_york", ids("new y").first())
        assertEquals("los_angeles", ids("Los Angeles").first())
    }

    @Test
    fun wordInsideANameMatches() {
        assertTrue("york" in ids("york").first())
        assertEquals("ho_chi_minh_city", ids("chi minh").first())
    }

    @Test
    fun thaiNamesMatchAsSubstrings() {
        assertEquals("tokyo", ids("โตเกียว", thai = true).first())
        // Thai has no spaces: a part of the name is enough.
        assertTrue("bangkok" in ids("กรุงเทพ", thai = true))
        assertTrue("ho_chi_minh_city" in ids("โฮจิมินห์", thai = true))
        // Thai names are searchable from the English UI too.
        assertEquals("seoul", ids("โซล").first())
    }

    @Test
    fun aliasesFindRenamedCities() {
        assertEquals("ho_chi_minh_city", ids("Saigon").first())
        assertEquals("mumbai", ids("bombay").first())
        assertEquals("kyiv", ids("Kiev").first())
        assertEquals("new_york", ids("NYC").first())
    }

    @Test
    fun accentsAndPunctuationAreIgnored() {
        assertEquals("sao_paulo", ids("sao paulo").first())
        assertEquals("bogota", ids("BOGOTA").first())
        assertEquals("st_johns", ids("st johns").first())
        assertEquals("reykjavik", ids("reykjavík").first())
    }

    @Test
    fun countriesMatchInBothLanguages() {
        val japan = ids("japan")
        assertTrue(japan.containsAll(listOf("tokyo", "osaka", "kyoto", "sapporo")))
        val thaiJapan = ids("ญี่ปุ่น", thai = true)
        assertTrue(thaiJapan.containsAll(listOf("tokyo", "osaka")))
        assertTrue(ids("ไทย", thai = true).containsAll(listOf("bangkok", "chiang_mai", "phuket")))
    }

    @Test
    fun zoneIdsMatchWithSlashesOrUnderscores() {
        assertEquals("tokyo", ids("Asia/Tokyo").first())
        assertEquals("new_york", ids("america/new_york").first())
        assertEquals("buenos_aires", ids("Buenos_Aires").first())
    }

    @Test
    fun zonesWithoutABuiltInCityAreSearchableByTheirId() {
        val results = CitySearch.search("boise", thai = false, instant = january)
        val boise = results.firstOrNull { it.zoneId == "America/Boise" }
        assertTrue("America/Boise should be found", boise != null)
        assertNull(boise!!.city)
        assertEquals("Boise", boise.name(thai = false))
    }

    @Test
    fun citiesRankBeforeBareZonesWithTheSameScore() {
        val results = CitySearch.search("denver", thai = false, instant = january)
        assertEquals("denver", results.first().city?.id)
    }

    @Test
    fun offsetQueriesFindZonesAtThatOffsetNow() {
        val plusSeven = ids("UTC+7")
        assertTrue(plusSeven.containsAll(listOf("bangkok", "jakarta", "ho_chi_minh_city")))
        assertTrue("tokyo" !in plusSeven)
        assertTrue(ids("gmt+5:30").contains("kolkata"))
        assertTrue(ids("+9").contains("seoul"))
        // Daylight saving: London is GMT+0 in January and GMT+1 in July.
        assertTrue(ids("gmt", at = january).contains("london"))
        assertTrue(ids("utc+1", at = july).contains("london"))
        assertTrue(!ids("utc+1", at = january).contains("london"))
        assertTrue(ids("utc-3:30", at = january).contains("st_johns"))
    }

    @Test
    fun parseOffsetUnderstandsTheUsualForms() {
        assertEquals(420, CitySearch.parseOffset(CitySearch.normalize("UTC+7")))
        assertEquals(-210, CitySearch.parseOffset(CitySearch.normalize("gmt −3:30")))
        assertEquals(330, CitySearch.parseOffset(CitySearch.normalize("+05:30")))
        assertEquals(345, CitySearch.parseOffset(CitySearch.normalize("+545")))
        assertEquals(0, CitySearch.parseOffset("utc"))
        assertNull(CitySearch.parseOffset("tokyo"))
        assertNull(CitySearch.parseOffset("+25"))
    }

    @Test
    fun blankQueryListsEveryCityAlphabeticallyInTheUiLanguage() {
        val english = CitySearch.search("  ", thai = false, instant = january)
        assertEquals(CityCatalog.all.size, english.size)
        val names = english.map { it.name(thai = false) }
        assertEquals("Abu Dhabi", names.first())
        assertTrue(names.indexOf("Bangkok") < names.indexOf("Tokyo"))
        val thai = CitySearch.search("", thai = true, instant = january).map { it.name(thai = true) }
        // Thai collation ignores leading vowels: "เกียวโต" (Kyoto) sorts under ก, before "โตเกียว" (Tokyo) under ต.
        assertTrue(thai.indexOf("เกียวโต") < thai.indexOf("โตเกียว"))
    }

    @Test
    fun nothingMatchesNonsense() {
        assertTrue(CitySearch.search("qqqxz", thai = false, instant = january).isEmpty())
    }

    @Test
    fun resultsAreCapped() {
        assertTrue(CitySearch.search("a", thai = false, instant = january).size <= CitySearch.MAX_RESULTS)
    }

    @Test
    fun extraZonesAreRealRegionZonesNotCoveredByTheTable() {
        assertTrue(CitySearch.extraZones.isNotEmpty())
        CitySearch.extraZones.forEach { id ->
            assertTrue(id, '/' in id)
            assertTrue(id, id !in CityCatalog.zoneIds)
            ZoneId.of(id)
        }
    }
}
