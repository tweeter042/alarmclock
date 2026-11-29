package io.github.tweeter042.alarmclock

import android.content.Context
import android.content.res.XmlResourceParser
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.data.DeviceStorage
import io.github.tweeter042.alarmclock.core.designsystem.font.CustomFonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/**
 * The Android backup rules (`res/xml/data_extraction_rules.xml` for Android 12 and later,
 * `res/xml/backup_rules.xml` before): the user's data and settings are backed up, secrets and the
 * runtime state of the phone are not. The file names are the ones the modules write.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestApplication::class)
class BackupRulesTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** One rule set (a section of a rules file): Android backs up whatever it does not exclude. */
    private data class Rules(val name: String, val includes: List<Rule>, val excludes: List<Rule>) {
        fun backsUp(domain: String, path: String): Boolean {
            val included = includes.isEmpty() || includes.any { it.covers(domain, path) }
            return included && excludes.none { it.covers(domain, path) }
        }
    }

    private data class Rule(val domain: String, val path: String) {
        /** A path names a file or a directory (everything below it). */
        fun covers(domain: String, path: String): Boolean {
            if (domain != this.domain) return false
            val own = this.path.trimEnd('/')
            return path == own || path.startsWith("$own/")
        }
    }

    private fun parse(resId: Int, sections: Set<String>): List<Rules> {
        val parser: XmlResourceParser = context.resources.getXml(resId)
        val found = mutableListOf<Rules>()
        var section: String? = null
        val includes = mutableListOf<Rule>()
        val excludes = mutableListOf<Rule>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    in sections -> {
                        section = parser.name
                        includes.clear()
                        excludes.clear()
                    }
                    "include", "exclude" -> {
                        val rule = Rule(parser.getAttributeValue(null, "domain"), parser.getAttributeValue(null, "path"))
                        if (parser.name == "include") includes += rule else excludes += rule
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == section) {
                    found += Rules(parser.name, includes.toList(), excludes.toList())
                    section = null
                }
            }
        }
        parser.close()
        return found
    }

    private val modern by lazy { parse(R.xml.data_extraction_rules, setOf("cloud-backup", "device-transfer")) }
    private val cloud get() = modern.single { it.name == "cloud-backup" }
    private val transfer get() = modern.single { it.name == "device-transfer" }
    private val legacy by lazy { parse(R.xml.backup_rules, setOf("full-backup-content")).single() }
    private val all get() = listOf(cloud, transfer, legacy)

    @Test
    fun bothFilesHaveTheirSections() {
        assertEquals(listOf("cloud-backup", "device-transfer"), modern.map { it.name })
        assertEquals("full-backup-content", legacy.name)
    }

    @Test
    fun theUsersDataAndSettingsAreBackedUp() {
        val userData = listOf(
            // core:data: alarms, groups, timers, world clocks, holidays, history, routine, mission
            // assets, calendar and location alarm rules (Room, with its journal files).
            "device_database" to DeviceStorage.DATABASE_FILE,
            "device_database" to "${DeviceStorage.DATABASE_FILE}-wal",
            "device_database" to "${DeviceStorage.DATABASE_FILE}-shm",
            // core:data: settings and stopwatch (DataStore).
            "device_file" to "datastore/${DeviceStorage.SETTINGS_FILE}",
            "device_file" to "datastore/${DeviceStorage.STOPWATCH_FILE}",
            // feature:missions: the photo mission's reference photos.
            "device_file" to "mission_photos/object_1.jpg",
            // feature:widgets: the alarms "turn off all alarms" switched off (alarm ids).
            "sharedpref" to "widget_automation.xml",
            // feature:sleep: the old calculator preference the settings take over after a restore.
            "sharedpref" to "sleep_calculator.xml",
        )
        all.forEach { rules ->
            userData.forEach { (domain, path) -> assertTrue("${rules.name} must back up $domain/$path", rules.backsUp(domain, path)) }
        }
    }

    @Test
    fun secretsAndRuntimeStateOfThePhoneAreNotBackedUp() {
        val excluded = listOf(
            "sharedpref" to "secrets.xml", // core:data SecretStore (Keystore-bound)
            "device_sharedpref" to "alarmclock_engine_state.xml", // core:alarm
            "device_file" to "engine_ring_journal.json", // core:alarm
            "device_sharedpref" to "sleep_bedtime_state.xml", // feature:sleep: Do Not Disturb ownership
            "device_sharedpref" to "clock_bedside.xml", // feature:clock: bedside device settings
            "device_sharedpref" to "integ_location_alarms.xml", // feature:integrations: registered geofences
            "sharedpref" to "integ_osmdroid.xml", // feature:integrations: map library set-up
            "device_sharedpref" to "ui_permission_requests.xml", // core:ui
            "sharedpref" to "conn_smartthings.xml", // feature:connected
            "sharedpref" to "conn_wear.xml", // feature:connected: watch sync state
            "sharedpref" to "widget_previews.xml", // feature:widgets: published previews
            // Glance's state of this phone's widgets (layouts per widget id, known receivers).
            "file" to "datastore/appWidgetLayout-42",
            "file" to "datastore/androidx.glance.appwidget.GlanceAppWidgetManager.preferences_pb",
        )
        all.forEach { rules ->
            excluded.forEach { (domain, path) -> assertFalse("${rules.name} must not back up $domain/$path", rules.backsUp(domain, path)) }
        }
    }

    @Test
    fun importedFontsAreCopiedToANewPhoneButKeptOutOfTheCloudQuota() {
        val font = "${CustomFonts.DIRECTORY}/Sarabun.ttf"
        assertTrue(transfer.backsUp("file", font))
        assertFalse(cloud.backsUp("file", font))
        assertFalse(legacy.backsUp("file", font))
    }

    @Test
    fun theDeviceProtectedDataStoresAreNotCaughtByTheWidgetStateRule() {
        // Glance keeps its files in the credential-encrypted datastore/ folder; the settings live
        // in the device-protected one, which must stay in every backup.
        all.forEach { rules ->
            assertFalse(rules.backsUp("file", "datastore/x.preferences_pb"))
            assertTrue(rules.backsUp("device_file", "datastore/${DeviceStorage.SETTINGS_FILE}"))
        }
    }

    @Test
    fun rulesAreWellFormed() {
        val domains = setOf(
            "root", "file", "database", "sharedpref", "external",
            "device_root", "device_file", "device_database", "device_sharedpref",
        )
        all.forEach { rules ->
            // Includes would turn the rules into an allow-list and silently drop the user's data.
            assertTrue("${rules.name} has no include rules", rules.includes.isEmpty())
            rules.excludes.forEach { rule ->
                assertTrue("${rules.name}: unknown domain ${rule.domain}", rule.domain in domains)
                assertFalse("${rules.name}: ${rule.path} must be relative", rule.path.startsWith("/") || ".." in rule.path)
                if (rule.domain.endsWith("sharedpref")) assertTrue("${rules.name}: ${rule.path} needs .xml", rule.path.endsWith(".xml"))
            }
            assertEquals("${rules.name} has duplicate rules", rules.excludes.size, rules.excludes.toSet().size)
        }
    }

    @Test
    fun theLegacyRulesAreTheCloudRules() {
        assertEquals(cloud.excludes.toSet(), legacy.excludes.toSet())
        // Device transfer differs only by copying the imported fonts.
        assertEquals(cloud.excludes.toSet() - Rule("file", CustomFonts.DIRECTORY), transfer.excludes.toSet())
    }
}
