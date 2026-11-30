package io.github.tweeter042.alarmclock.feature.settings.appearance

import io.github.tweeter042.alarmclock.core.designsystem.theme.PaletteRules
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingAppearance
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.entity.LocationAlarm
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.CustomPalettes
import io.github.tweeter042.alarmclock.core.model.theme.PaletteKey
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeCalendarRuleRepository
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeLocationAlarmRepository
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Users make their own palettes (SPEC §12): the editor's rules, saving, editing and deleting. */
@OptIn(ExperimentalCoroutinesApi::class)
class CustomPalettesTest {

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun reset() = Dispatchers.resetMain()

    private val brutal = AppearanceSettings(themeId = ThemeId.BRUTAL)

    @Test
    fun aNewPaletteStartsFromTheCurrentPaletteAndSavesSelected() {
        val settings = FakeSettingsRepository(AppSettings(appearance = brutal.copy(paletteByTheme = mapOf(ThemeId.BRUTAL to "pink_black"))))
        val vm = PaletteEditorViewModel(settings, paletteId = "", newName = "My palette")
        val state = vm.state.value
        assertTrue(state.loaded && state.isNew)
        val draft = state.draft!!
        assertEquals(ThemeId.BRUTAL, draft.themeId)
        assertEquals("My palette", draft.name)
        assertEquals(CustomPalettes.keysOf(ThemeCatalog.palette(ThemeId.BRUTAL, "pink_black").light), draft.light)
        assertTrue("a built-in palette's colours are readable", state.canSave)

        vm.setColor(dark = false, key = PaletteKey.PRIMARY, argb = 0xFF0066FF)
        vm.save()

        val saved = settings.state.value.appearance
        val palette = saved.customPalettes.single()
        assertEquals(0xFF0066FF, palette.light.primary)
        assertEquals("saved and selected for its theme", palette.id, saved.paletteIdFor(ThemeId.BRUTAL))
        assertEquals(0xFF0066FF, ThemeCatalog.palette(ThemeId.BRUTAL, saved.paletteIdFor(ThemeId.BRUTAL)).light.primary)
    }

    @Test
    fun unreadableColoursCannotBeSaved() {
        val settings = FakeSettingsRepository(AppSettings(appearance = brutal))
        val vm = PaletteEditorViewModel(settings, paletteId = "", newName = "Mine")
        val background = vm.state.value.draft!!.light.background
        vm.setColor(dark = false, key = PaletteKey.TEXT, argb = background)
        assertFalse(vm.state.value.canSave)
        assertTrue(PaletteRules.Area.TEXT in vm.state.value.problemAreas)
        vm.save()
        assertTrue("nothing saved", settings.state.value.appearance.customPalettes.isEmpty())

        vm.setColor(dark = false, key = PaletteKey.TEXT, argb = 0xFF101010)
        vm.setName("  ")
        assertFalse("a name is needed", vm.state.value.canSave)
        vm.setName("Mine")
        assertTrue(vm.state.value.canSave)
    }

    @Test
    fun editingMovesEverySettingThatUsedTheOldVersion() {
        val old = CustomPalettes.startFrom(ThemeId.BRUTAL, null, "Old")
        val settings = FakeSettingsRepository(
            AppSettings(
                appearance = brutal.copy(
                    customPalettes = listOf(old),
                    paletteByTheme = mapOf(ThemeId.BRUTAL to old.id),
                    ringThemeId = ThemeId.BRUTAL,
                    ringPaletteId = old.id,
                ),
            ),
        )
        val vm = PaletteEditorViewModel(settings, paletteId = old.id, newName = "unused")
        assertFalse(vm.state.value.isNew)
        vm.setName("New name")
        vm.setColor(dark = true, key = PaletteKey.ACCENT, argb = 0xFFFFC400)
        vm.save()

        val appearance = settings.state.value.appearance
        val edited = appearance.customPalettes.single()
        assertEquals("New name", edited.name)
        assertEquals(edited.id, appearance.paletteIdFor(ThemeId.BRUTAL))
        assertEquals("the ring screen follows", edited.id, appearance.ringPaletteId)
    }

    @Test
    fun deletingGoesBackToTheDefaultPalette() {
        val mine = CustomPalettes.startFrom(ThemeId.BRUTAL, null, "Mine")
        val settings = FakeSettingsRepository(
            AppSettings(appearance = brutal.copy(customPalettes = listOf(mine), paletteByTheme = mapOf(ThemeId.BRUTAL to mine.id), ringPaletteId = mine.id)),
        )
        val vm = PaletteEditorViewModel(settings, paletteId = mine.id, newName = "unused")
        vm.delete()
        val appearance = settings.state.value.appearance
        assertTrue(appearance.customPalettes.isEmpty())
        assertEquals(ThemeCatalog.theme(ThemeId.BRUTAL).defaultPaletteId, appearance.paletteIdFor(ThemeId.BRUTAL))
        assertNull(appearance.ringPaletteId)
    }

    /** "Night red" for Brutal, used by the app, the alarm defaults, an alarm, a calendar and a location template. */
    private inner class PaletteInUse {
        val nightRed = CustomPalettes.startFrom(ThemeId.BRUTAL, null, "Night red")
        val other = CustomPalettes.startFrom(ThemeId.BRUTAL, "pink_black", "Other")
        private val look = RingAppearance(themeId = ThemeId.BRUTAL, paletteId = nightRed.id)
        val settings = FakeSettingsRepository(
            AppSettings(
                appearance = brutal.copy(customPalettes = listOf(nightRed, other), paletteByTheme = mapOf(ThemeId.BRUTAL to nightRed.id)),
                alarmDefaults = Alarm(appearance = look),
            ),
        )
        val alarms = FakeAlarmRepository(
            listOf(
                Alarm(id = 1, label = "Work", appearance = look),
                Alarm(id = 2, label = "Gym", appearance = look.copy(paletteId = other.id)),
                Alarm(id = 3, label = "App look"),
            ),
        )
        val calendarRules = FakeCalendarRuleRepository(listOf(CalendarAlarmRule(id = 7, template = Alarm(label = "", appearance = look))))
        val locationAlarms = FakeLocationAlarmRepository(listOf(LocationAlarm(id = 9, latitude = 13.7, longitude = 100.5, template = Alarm(appearance = look))))
        val users = PaletteUsers(alarms, calendarRules, locationAlarms)

        fun alarm(id: Long) = alarms.state.value.single { it.id == id }.appearance
    }

    @Test
    fun editingMovesTheAlarmsWhoseRingLookUsesThePalette() {
        val world = PaletteInUse()
        val vm = PaletteEditorViewModel(world.settings, paletteId = world.nightRed.id, newName = "unused", users = world.users)
        vm.setName("Night crimson")
        vm.setColor(dark = true, key = PaletteKey.ACCENT, argb = 0xFFFFC400)
        assertTrue(vm.state.value.canSave)
        vm.save()

        val edited = world.settings.state.value.appearance.customPalettes.first { it.name == "Night crimson" }
        val crimson = RingAppearance(themeId = ThemeId.BRUTAL, paletteId = edited.id)
        assertEquals("the alarm rings with the new version", crimson, world.alarm(1))
        assertEquals(0xFFFFC400, ThemeCatalog.palette(ThemeId.BRUTAL, world.alarm(1).paletteId).dark.accent)
        assertEquals("another palette's alarm is left alone", world.other.id, world.alarm(2).paletteId)
        assertEquals("an alarm with the app's look is left alone", RingAppearance(), world.alarm(3))
        assertEquals(crimson, world.calendarRules.state.value.single().template.appearance)
        assertEquals(crimson, world.locationAlarms.state.value.single().template.appearance)
        assertEquals(crimson, world.settings.state.value.alarmDefaults.appearance)
        assertEquals("only the alarm that used it was written", 1, world.alarms.updates)
    }

    @Test
    fun deletingReturnsThoseAlarmsToTheThemesDefaultPalette() {
        val world = PaletteInUse()
        val vm = PaletteEditorViewModel(world.settings, paletteId = world.nightRed.id, newName = "unused", users = world.users)
        vm.delete()

        val default = RingAppearance(themeId = ThemeId.BRUTAL, paletteId = null)
        assertEquals("keeps its theme, with the theme's default palette", default, world.alarm(1))
        assertEquals(ThemeCatalog.theme(ThemeId.BRUTAL).defaultPaletteId, ThemeCatalog.palette(ThemeId.BRUTAL, world.alarm(1).paletteId).id)
        assertEquals(world.other.id, world.alarm(2).paletteId)
        assertEquals(default, world.calendarRules.state.value.single().template.appearance)
        assertEquals(default, world.locationAlarms.state.value.single().template.appearance)
        assertEquals(default, world.settings.state.value.alarmDefaults.appearance)
        assertEquals(listOf(world.other), world.settings.state.value.appearance.customPalettes)
    }

    @Test
    fun savingWithoutChangesMovesNothing() {
        val world = PaletteInUse()
        val vm = PaletteEditorViewModel(world.settings, paletteId = world.nightRed.id, newName = "unused", users = world.users)
        vm.save()
        assertEquals(world.nightRed.id, world.alarm(1).paletteId)
        assertEquals(0, world.alarms.updates)
    }

    @Test
    fun saveAndDeleteHappenOnce() = runTest {
        val world = PaletteInUse()
        val vm = PaletteEditorViewModel(world.settings, paletteId = world.nightRed.id, newName = "unused", users = world.users)
        val events = mutableListOf<PaletteEditorEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        vm.setName("Night crimson")
        vm.save()
        vm.save()
        assertEquals("one write", 1, world.settings.updates)
        assertEquals(listOf(PaletteEditorEvent.SAVED), events)
        assertTrue(vm.state.value.finishing)
        assertFalse(vm.state.value.canSave)
        assertFalse(vm.state.value.canDelete)

        // A stray Delete after Save (or Save after Delete) changes nothing either.
        vm.delete()
        assertEquals(1, world.settings.updates)
        assertEquals(listOf(PaletteEditorEvent.SAVED), events)

        val other = PaletteInUse()
        val deleting = PaletteEditorViewModel(other.settings, paletteId = other.nightRed.id, newName = "unused", users = other.users)
        deleting.delete()
        deleting.save()
        assertFalse("the deleted palette is not added back", other.settings.state.value.appearance.customPalettes.any { it.name == "Night red" })
        assertEquals(1, other.settings.updates)
    }

    @Test
    fun darkOnlyThemesHaveOneSetOfColours() {
        val settings = FakeSettingsRepository(AppSettings(appearance = AppearanceSettings(themeId = ThemeId.TERMINAL)))
        val vm = PaletteEditorViewModel(settings, paletteId = "", newName = "Amber")
        assertFalse(vm.state.value.supportsLight)
        vm.setColor(dark = true, key = PaletteKey.PRIMARY, argb = 0xFFFFB000)
        val draft = vm.state.value.draft!!
        assertEquals(draft.dark, draft.light)
        assertEquals(listOf(PaletteKey.BACKGROUND, PaletteKey.PRIMARY, PaletteKey.ACCENT), CustomPalettes.keysFor(ThemeId.TERMINAL))
    }

    @Test
    fun theReducerKeepsPalettesOnResetAndAcceptsThemAsSelection() {
        val mine = CustomPalettes.startFrom(ThemeId.MINIMAL, null, "Mine")
        val withPalette = AppearanceSettings(customPalettes = listOf(mine))
        assertTrue(AppearanceReducer.paletteBelongs(ThemeId.MINIMAL, mine.id))
        assertFalse("another theme's palette", AppearanceReducer.paletteBelongs(ThemeId.BRUTAL, mine.id))
        val selected = AppearanceReducer.reduce(withPalette, AppearanceAction.SelectPalette(mine.id))
        assertEquals(mine.id, selected.paletteIdFor(ThemeId.MINIMAL))
        assertTrue(AppearanceReducer.isCustomized(selected))
        val reset = AppearanceReducer.reduce(selected, AppearanceAction.Reset)
        assertEquals(listOf(mine), reset.customPalettes)
        assertFalse(AppearanceReducer.isCustomized(reset))
    }

    @Test
    fun coloursConvertBetweenHsvAndCodes() {
        listOf(0xFF000000, 0xFFFFFFFF, 0xFF1A73E8, 0xFFE5512D, 0xFF46F27A, 0xFF808080).forEach { argb ->
            assertEquals(argb, Hsv.of(argb).toArgb())
        }
        assertEquals("#1A73E8", hexOf(0xFF1A73E8))
        assertEquals(0xFF1A73E8, parseHex("#1a73e8"))
        assertEquals(0xFF1A73E8, parseHex(" 1A73E8 "))
        assertNull(parseHex("#12345"))
        assertNull(parseHex("#GG0000"))
        assertEquals(0xFFFF0000, Hsv(0f, 1f, 1f).toArgb())
        assertEquals(0xFF00FF00, Hsv(120f, 1f, 1f).toArgb())
    }
}
