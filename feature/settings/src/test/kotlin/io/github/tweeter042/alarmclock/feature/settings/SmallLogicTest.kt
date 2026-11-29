package io.github.tweeter042.alarmclock.feature.settings

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.settings.about.AboutLogic
import io.github.tweeter042.alarmclock.feature.settings.about.LibraryLicense
import io.github.tweeter042.alarmclock.feature.settings.about.LicenseCatalog
import io.github.tweeter042.alarmclock.feature.settings.defaults.DefaultsOptions
import io.github.tweeter042.alarmclock.feature.settings.defaults.PreviewVolume
import io.github.tweeter042.alarmclock.feature.settings.defaults.PreviewWaveforms
import io.github.tweeter042.alarmclock.feature.settings.morning.RoutineLogic
import io.github.tweeter042.alarmclock.feature.settings.region.FIRST_DAY_OPTIONS
import io.github.tweeter042.alarmclock.feature.settings.region.exampleTemperature
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleChangelog
import io.github.tweeter042.alarmclock.feature.settings.testing.TestTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SmallLogicTest {

    @Test
    fun buildTimeIsShownInTheLocalZone() {
        val built = AboutLogic.buildTime("2026-11-28T21:40:00+07:00", ZoneId.of("UTC"))!!
        assertEquals(LocalDate.of(2026, 11, 28), built.toLocalDate())
        assertEquals(14, built.hour)
        assertEquals(LocalDate.of(2026, 11, 29), AboutLogic.buildTime("2026-11-28T21:40:00-07:00", TestTime.ZONE)!!.toLocalDate())
        // A bare date still works; nonsense does not crash.
        assertEquals(LocalDate.of(2026, 11, 28), AboutLogic.buildTime("2026-11-28", TestTime.ZONE)!!.toLocalDate())
        assertNull(AboutLogic.buildTime("yesterday", TestTime.ZONE))
    }

    @Test
    fun whatsNewShowsHighlightsOrTheFirstNotes() {
        val entry = SampleChangelog.entries.first()
        assertEquals(entry.highlights, AboutLogic.whatsNewLines(entry))
        val plain = entry.copy(highlights = emptyList())
        assertEquals((plain.new + plain.improved + plain.fixed).take(5), AboutLogic.whatsNewLines(plain))
        assertEquals(2, AboutLogic.whatsNewLines(plain, max = 2).size)
    }

    @Test
    fun changelogIsNewestFirst() {
        val sorted = AboutLogic.sorted(SampleChangelog.entries.reversed())
        assertEquals(listOf(1, 0), sorted.map { it.versionCode })
        assertEquals(LocalDate.of(2026, 11, 27), AboutLogic.releaseDate(sorted.first()))
        assertNull(AboutLogic.releaseDate(sorted.first().copy(date = "soon")))
    }

    @Test
    fun fontLicencesComeFromTheAssetFiles() {
        val fonts = LicenseCatalog.fonts(listOf("kanit.txt", "my_odd_font.txt", "README.md")) { path -> "Copyright of $path" }
        assertEquals(listOf("Kanit", "My Odd Font"), fonts.map { it.familyName })
        assertEquals("licenses/fonts/kanit.txt", fonts.first().assetPath)
        assertEquals("OFL-1.1", fonts.first().license)
        assertEquals("Copyright of licenses/fonts/kanit.txt", fonts.first().copyright)
    }

    @Test
    fun librariesHaveALicenceToShow() {
        assertTrue(LicenseCatalog.libraries.size >= 11)
        LibraryLicense.entries.forEach { assertTrue(it.name, it.assetPath != null || it.notice != null) }
    }

    @Test
    fun routineReorderAndText() {
        assertEquals(listOf(2L, 1L, 3L), RoutineLogic.move(listOf(1L, 2L, 3L), 2L, -1))
        assertEquals(listOf(1L, 3L, 2L), RoutineLogic.move(listOf(1L, 2L, 3L), 2L, 1))
        assertEquals(listOf(1L, 2L, 3L), RoutineLogic.move(listOf(1L, 2L, 3L), 1L, -1))
        assertEquals(listOf(1L, 2L, 3L), RoutineLogic.move(listOf(1L, 2L, 3L), 9L, 1))
        assertEquals("Drink water", RoutineLogic.cleanText("  Drink   water "))
        assertNull(RoutineLogic.cleanText("   "))
        assertEquals(RoutineLogic.MAX_TEXT_LENGTH, RoutineLogic.cleanText("x".repeat(500))!!.length)
    }

    @Test
    fun feedAddresses() {
        assertTrue(RoutineLogic.isValidFeedUrl(""))
        assertTrue(RoutineLogic.isValidFeedUrl("https://www.thairath.co.th/rss/news"))
        assertTrue(RoutineLogic.isValidFeedUrl(" http://example.com/feed.xml "))
        assertFalse(RoutineLogic.isValidFeedUrl("ftp://example.com/feed"))
        assertFalse(RoutineLogic.isValidFeedUrl("example.com/feed"))
        assertFalse(RoutineLogic.isValidFeedUrl("https://"))
        assertFalse(RoutineLogic.isValidFeedUrl("not a url"))
    }

    @Test
    fun defaultsAreATemplateWithoutIdentity() {
        val alarm = Alarm(id = 42, label = "Gym", time = AlarmTime(6, 0), createdAt = 5, updatedAt = 6, skippedOccurrenceAt = 7, deleteAfterDismiss = true)
        val template = DefaultsOptions.template(alarm)
        assertEquals(0L, template.id)
        assertEquals("", template.label)
        assertNull(template.skippedOccurrenceAt)
        assertEquals(0L, template.createdAt)
        assertFalse(template.deleteAfterDismiss)
        assertEquals(DefaultsOptions.SNOOZE_MINUTES.first(), DefaultsOptions.nearest(DefaultsOptions.SNOOZE_MINUTES, 0))
        assertEquals(5, DefaultsOptions.nearest(DefaultsOptions.SNOOZE_MINUTES, 6))
        assertEquals(30, DefaultsOptions.nearest(DefaultsOptions.RING_MINUTES, 45))
    }

    @Test
    fun previewVolumeAndWaveforms() {
        assertEquals(15, PreviewVolume.streamIndexFor(100, 1, 15))
        assertEquals(1, PreviewVolume.streamIndexFor(0, 0, 15))
        assertEquals(8, PreviewVolume.streamIndexFor(50, 1, 15))
        assertEquals(0, PreviewVolume.streamIndexFor(50, 0, 0))
        VibrationPattern.entries.forEach { pattern ->
            val waveform = PreviewWaveforms.of(pattern)
            assertEquals(pattern.name, waveform.timings.size, waveform.amplitudes.size)
            assertTrue(pattern.name, waveform.totalMillis in 1_000L..8_000L)
            assertTrue(pattern.name, waveform.amplitudes.last() > 0)
            assertTrue(pattern.name, waveform.amplitudes.all { it in 0..255 })
        }
    }

    @Test
    fun regionExamples() {
        assertEquals(31, exampleTemperature(TemperatureUnit.CELSIUS))
        assertEquals(88, exampleTemperature(TemperatureUnit.FAHRENHEIT))
        assertEquals(0, FIRST_DAY_OPTIONS.first())
        assertTrue(FIRST_DAY_OPTIONS.drop(1).all { it in 1..7 })
    }
}
