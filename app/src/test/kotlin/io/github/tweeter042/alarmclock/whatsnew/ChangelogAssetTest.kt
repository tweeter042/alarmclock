package io.github.tweeter042.alarmclock.whatsnew

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.BuildConfig
import io.github.tweeter042.alarmclock.TestApplication
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The bundled changelog (`assets/changelog.json`) describes the version being built (SPEC §19, §22:
 * What's new appears once after an update and lists what it brought), in English and Thai.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestApplication::class)
class ChangelogAssetTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun entries(): List<JSONObject> {
        val json = context.assets.open("changelog.json").bufferedReader().use { it.readText() }
        val array = JSONArray(json)
        return (0 until array.length()).map(array::getJSONObject)
    }

    private fun JSONObject.lines(section: String): List<JSONObject> =
        optJSONArray(section)?.let { array -> (0 until array.length()).map(array::getJSONObject) }.orEmpty()

    @Test
    fun theBuiltVersionHasItsEntryFirst() {
        val newest = entries().first()
        assertEquals(BuildConfig.VERSION_CODE, newest.getInt("versionCode"))
        assertEquals(BuildConfig.VERSION_NAME, newest.getString("versionName"))
    }

    @Test
    fun whatIsNewInThisVersionIsListedInBothLanguages() {
        val current = entries().firstOrNull { it.getInt("versionCode") == BuildConfig.VERSION_CODE }
        assertNotNull(current)
        val lines = listOf("highlights", "new", "improved", "fixed").flatMap { current!!.lines(it) }
        lines.forEach { line ->
            assertTrue(line.toString(), line.getString("en").isNotBlank())
            assertTrue("Thai for ${line.getString("en")}", line.getString("th").any { it in '฀'..'๿' })
        }
        val highlights = current!!.lines("highlights").joinToString("\n") { it.getString("en") }.lowercase()
        // 1.1.1: the shell's way back to the ring screen, calendar choices after a move, palettes.
        assertTrue(highlights, "“ringing” banner" in highlights)
        assertTrue(highlights, "calendar alarms and holiday calendars find their calendars again" in highlights)
        assertTrue(highlights, "palette you made" in highlights)
    }

    @Test
    fun earlierReleasesKeepTheirEntries() {
        val byCode = entries().associateBy { it.getInt("versionCode") }
        assertEquals("1.0.0", byCode.getValue(1).getString("versionName"))
        val previous = byCode.getValue(2)
        assertEquals("1.1.0", previous.getString("versionName"))
        val highlights = previous.lines("highlights").joinToString("\n") { it.getString("en") }.lowercase()
        // Merged after the first release candidate: the S Pen hover card and the phone ⇄ watch sync.
        assertTrue(highlights, "hover the s pen" in highlights)
        assertTrue(highlights, "timers and the stopwatch are shared between phone and watch" in highlights)
    }
}
