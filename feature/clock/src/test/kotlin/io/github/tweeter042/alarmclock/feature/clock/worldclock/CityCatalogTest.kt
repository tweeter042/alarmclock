package io.github.tweeter042.alarmclock.feature.clock.worldclock

import io.github.tweeter042.alarmclock.core.model.entity.WorldClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class CityCatalogTest {

    @Test
    fun hasAtLeast150CitiesOnEveryContinent() {
        assertTrue("only ${CityCatalog.all.size} cities", CityCatalog.all.size >= 150)
        val regions = CityCatalog.all.map { it.zoneId.substringBefore('/') }.toSet()
        assertTrue(regions.containsAll(listOf("Asia", "Europe", "Africa", "America", "Australia", "Pacific", "Atlantic", "Indian")))
    }

    @Test
    fun everyZoneIdIsKnownToJavaTime() {
        CityCatalog.all.forEach { city -> ZoneId.of(city.zoneId) }
    }

    @Test
    fun idsAreUniqueAndNamesAreFilledInBothLanguages() {
        assertEquals(CityCatalog.all.size, CityCatalog.all.map { it.id }.toSet().size)
        assertEquals(CityCatalog.all.size, CityCatalog.all.map { it.nameEn to it.zoneId }.toSet().size)
        CityCatalog.all.forEach { city ->
            assertTrue(city.id, city.id.matches(Regex("[a-z_]+")))
            assertTrue(city.id, city.nameEn.isNotBlank() && city.country.nameEn.isNotBlank())
            assertTrue("${city.id} Thai name", city.nameTh.any { it in '฀'..'๿' })
            assertTrue("${city.id} Thai country", city.country.nameTh.any { it in '฀'..'๿' })
        }
    }

    @Test
    fun primaryCityIsTheFirstOneListedForAZone() {
        assertEquals("tokyo", CityCatalog.primaryFor("Asia/Tokyo")?.id)
        assertEquals("bangkok", CityCatalog.primaryFor("Asia/Bangkok")?.id)
        assertEquals("kolkata", CityCatalog.primaryFor("Asia/Kolkata")?.id)
        assertNull(CityCatalog.primaryFor("America/Boise"))
    }

    @Test
    fun savedClocksResolveToTheirCity() {
        // Added from the table: the English name is the label.
        assertEquals("osaka", ResolvedCity.of(WorldClock(id = 1, zoneId = "Asia/Tokyo", label = "Osaka")).city?.id)
        assertEquals("โอซากา", ResolvedCity.of(WorldClock(id = 1, zoneId = "Asia/Tokyo", label = "Osaka")).name(thai = true))
        // No label: the zone's primary city.
        assertEquals("Tokyo", ResolvedCity.of(WorldClock(id = 2, zoneId = "Asia/Tokyo")).name(thai = false))
        // A custom label is shown as it is, in both languages.
        val custom = ResolvedCity.of(WorldClock(id = 3, zoneId = "Asia/Tokyo", label = "Mum"))
        assertNull(custom.city)
        assertEquals("Mum", custom.name(thai = true))
        // A zone the table does not know: its last segment.
        assertEquals("Boise", ResolvedCity.of(WorldClock(id = 4, zoneId = "America/Boise")).name(thai = false))
        assertEquals("Buenos Aires", WorldTime.fallbackName("America/Argentina/Buenos_Aires"))
    }

    @Test
    fun aChoiceKnowsWhenItIsAlreadyInTheList() {
        val tokyo = CityChoice.of(CityCatalog.byId("tokyo")!!)
        val osaka = CityChoice.of(CityCatalog.byId("osaka")!!)
        val saved = ResolvedCity.of(tokyo.toWorldClock().copy(id = 9))
        assertTrue(tokyo.isShownBy(saved))
        assertTrue(!osaka.isShownBy(saved))
        // A legacy clock without a label shows the zone's primary city.
        assertTrue(tokyo.isShownBy(ResolvedCity.of(WorldClock(id = 1, zoneId = "Asia/Tokyo"))))
        val boise = CityChoice("America/Boise", null)
        assertTrue(boise.isShownBy(ResolvedCity.of(boise.toWorldClock().copy(id = 5))))
        assertEquals("", boise.toWorldClock().label)
        assertEquals("Osaka", osaka.toWorldClock().label)
    }
}
