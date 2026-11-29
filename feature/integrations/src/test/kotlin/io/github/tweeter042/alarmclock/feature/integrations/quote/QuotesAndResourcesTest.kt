package io.github.tweeter042.alarmclock.feature.integrations.quote

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.feature.integrations.R
import io.github.tweeter042.alarmclock.feature.integrations.common.localizedContext
import io.github.tweeter042.alarmclock.feature.integrations.holiday.ResourceHolidayNames
import io.github.tweeter042.alarmclock.feature.integrations.holiday.ThaiHoliday
import io.github.tweeter042.alarmclock.feature.integrations.holiday.ThaiHolidayGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.w3c.dom.Element
import java.io.File
import java.time.LocalDate
import javax.xml.parsers.DocumentBuilderFactory

class QuoteRotationTest {
    @Test
    fun `the same date always gets the same line and consecutive days differ`() {
        val day = LocalDate.of(2026, 11, 29)
        assertEquals(QuoteRotation.index(day, 64), QuoteRotation.index(day, 64))
        assertNotEquals(QuoteRotation.index(day, 64), QuoteRotation.index(day.plusDays(1), 64))
    }

    @Test
    fun `a cycle visits every line once`() {
        val start = LocalDate.of(2026, 1, 1)
        val seen = (0 until 64).map { QuoteRotation.index(start.plusDays(it.toLong()), 64) }.toSet()
        assertEquals(64, seen.size)
        assertTrue((0 until 1000).all { QuoteRotation.index(start.minusDays(it.toLong()), 64) in 0 until 64 })
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class QuotesAndResourcesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `at least 60 original lines per language, aligned`() {
        val en = context.localizedContext("en").resources.getStringArray(R.array.integ_quotes)
        val th = context.localizedContext("th").resources.getStringArray(R.array.integ_quotes)
        assertTrue(en.size >= 60)
        assertEquals(en.size, th.size)
        assertEquals(en.size, en.toSet().size)
        assertEquals(th.size, th.toSet().size)
        assertTrue(th.all { line -> line.any { it in '฀'..'๿' } })
    }

    @Test
    fun `quote of the day in both languages`() {
        val quotes = ResourceQuoteProvider(context)
        val day = LocalDate.of(2026, 11, 29)
        val en = quotes.quoteOfTheDay(day, "en")
        val th = quotes.quoteOfTheDay(day, "th-TH")
        assertEquals(en, quotes.quoteOfTheDay(day, "en"))
        assertTrue(en.text.isNotBlank())
        assertTrue(th.text.any { it in '฀'..'๿' })
        assertNotEquals(en, quotes.quoteOfTheDay(day.plusDays(1), "en"))
    }

    @Test
    fun `built-in holidays have english and thai names from resources`() {
        val names = ResourceHolidayNames(context)
        assertEquals("Chakri Memorial Day" to "วันจักรี", names.names(ThaiHoliday.CHAKRI_DAY))
        assertEquals("วันแม่แห่งชาติ", names.names(ThaiHoliday.MOTHERS_DAY).second.substringAfter("และ"))
        val year = ThaiHolidayGenerator(names).forYear(2027)
        assertTrue(year.all { it.nameEn.isNotBlank() && it.nameTh.any { c -> c in '฀'..'๿' } })
    }

    /** MissingTranslation is a lint error; this keeps the two files in step in every test run. */
    @Test
    fun `english and thai resources have the same names and placeholders`() {
        fun read(path: String): Map<String, String> {
            val file = listOf(File("src/main/res/$path"), File("feature/integrations/src/main/res/$path")).first { it.exists() }
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val root = doc.documentElement
            val out = mutableMapOf<String, String>()
            for (i in 0 until root.childNodes.length) {
                val node = root.childNodes.item(i) as? Element ?: continue
                out["${node.tagName}:${node.getAttribute("name")}"] = node.textContent
            }
            return out
        }
        val en = read("values/strings.xml")
        val th = read("values-th/strings.xml")
        assertEquals(en.keys, th.keys)
        val placeholder = Regex("%\\d\\$[sd]")
        en.forEach { (key, value) ->
            if (key.startsWith("string:")) {
                assertEquals(key, placeholder.findAll(value).map { it.value }.toSet(), placeholder.findAll(th.getValue(key)).map { it.value }.toSet())
            }
        }
        assertTrue(en.keys.all { it.substringAfter(':').startsWith("integ_") })
    }
}
