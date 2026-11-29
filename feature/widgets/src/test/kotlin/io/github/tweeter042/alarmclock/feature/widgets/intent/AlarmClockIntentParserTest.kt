package io.github.tweeter042.alarmclock.feature.widgets.intent

import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.widgets.common.MapExtras
import io.github.tweeter042.alarmclock.feature.widgets.intent.AlarmClockApi as Api
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmClockIntentParserTest {

    private fun parse(action: String?, vararg extras: Pair<String, Any?>) = AlarmClockIntentParser.parse(action, MapExtras(*extras))

    private fun setAlarm(vararg extras: Pair<String, Any?>) = parse(Api.ACTION_SET_ALARM, *extras) as AlarmClockCommand.SetAlarm

    // --- SET_ALARM ------------------------------------------------------------------------------

    @Test
    fun `set alarm with hour and minutes`() {
        val command = setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_MINUTES to 30)
        assertEquals(AlarmTime(7, 30), command.time)
        assertEquals("", command.label)
        assertTrue(command.days.isEmpty())
        assertEquals(RingtoneRequest.Default, command.ringtone)
        assertNull(command.vibrate)
        assertFalse(command.skipUi)
    }

    @Test
    fun `minutes default to zero when only the hour is given`() {
        assertEquals(AlarmTime(6, 0), setAlarm(Api.EXTRA_HOUR to 6).time)
    }

    @Test
    fun `no hour means open the editor`() {
        val command = setAlarm(Api.EXTRA_MESSAGE to "Gym", Api.EXTRA_SKIP_UI to true)
        assertNull(command.time)
        assertEquals("Gym", command.label)
    }

    @Test
    fun `out of range times are invalid`() {
        assertEquals(AlarmClockCommand.Invalid(InvalidReason.INVALID_TIME), parse(Api.ACTION_SET_ALARM, Api.EXTRA_HOUR to 24))
        assertEquals(AlarmClockCommand.Invalid(InvalidReason.INVALID_TIME), parse(Api.ACTION_SET_ALARM, Api.EXTRA_HOUR to -1))
        assertEquals(AlarmClockCommand.Invalid(InvalidReason.INVALID_TIME), parse(Api.ACTION_SET_ALARM, Api.EXTRA_HOUR to 7, Api.EXTRA_MINUTES to 60))
        assertEquals(AlarmClockCommand.Invalid(InvalidReason.INVALID_TIME), parse(Api.ACTION_SET_ALARM, Api.EXTRA_HOUR to "seven"))
    }

    @Test
    fun `numbers sent as text or long are accepted`() {
        assertEquals(AlarmTime(23, 5), setAlarm(Api.EXTRA_HOUR to "23", Api.EXTRA_MINUTES to 5L).time)
    }

    @Test
    fun `calendar days become ISO days`() {
        // Calendar.SUNDAY = 1, MONDAY = 2 … SATURDAY = 7
        val command = setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_DAYS to arrayListOf(2, 3, 4, 5, 6))
        assertEquals(IsoDays.WEEKDAYS, command.days)
        assertEquals(setOf(IsoDays.SATURDAY, IsoDays.SUNDAY), setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_DAYS to intArrayOf(7, 1)).days)
    }

    @Test
    fun `invalid days are dropped`() {
        assertEquals(setOf(IsoDays.MONDAY), setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_DAYS to arrayListOf(0, 2, 8, 99)).days)
        assertTrue(setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_DAYS to "nonsense").days.isEmpty())
    }

    @Test
    fun `label is trimmed, single-spaced and limited`() {
        assertEquals("Wake up now", setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_MESSAGE to "  Wake   up\nnow ").label)
        val long = "x".repeat(200)
        assertEquals(AlarmClockIntentParser.MAX_LABEL_LENGTH, setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_MESSAGE to long).label.length)
    }

    @Test
    fun `ringtone silent, content uri and ignored values`() {
        assertEquals(RingtoneRequest.Silent, setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_RINGTONE to "silent").ringtone)
        assertEquals(RingtoneRequest.Silent, setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_RINGTONE to "SILENT").ringtone)
        assertEquals(
            RingtoneRequest.Uri("content://media/internal/audio/media/23"),
            setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_RINGTONE to "content://media/internal/audio/media/23").ringtone,
        )
        assertEquals(RingtoneRequest.Default, setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_RINGTONE to "file:///sdcard/a.mp3").ringtone)
        assertEquals(RingtoneRequest.Default, setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_RINGTONE to "https://example.com/a.mp3").ringtone)
        assertEquals(RingtoneRequest.Default, setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_RINGTONE to "  ").ringtone)
    }

    @Test
    fun `vibrate and skip ui flags`() {
        val command = setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_VIBRATE to false, Api.EXTRA_SKIP_UI to "true")
        assertEquals(false, command.vibrate)
        assertTrue(command.skipUi)
        assertNull(setAlarm(Api.EXTRA_HOUR to 7, Api.EXTRA_VIBRATE to "maybe").vibrate)
    }

    // --- SET_TIMER ------------------------------------------------------------------------------

    @Test
    fun `set timer`() {
        assertEquals(
            AlarmClockCommand.SetTimer(lengthSeconds = 300, label = "Tea", skipUi = true),
            parse(Api.ACTION_SET_TIMER, Api.EXTRA_LENGTH to 300, Api.EXTRA_MESSAGE to "Tea", Api.EXTRA_SKIP_UI to true),
        )
    }

    @Test
    fun `timer without a length opens the timer screen`() {
        assertEquals(AlarmClockCommand.SetTimer(null, "", false), parse(Api.ACTION_SET_TIMER))
    }

    @Test
    fun `timer length must be one second to a day`() {
        assertEquals(AlarmClockCommand.Invalid(InvalidReason.INVALID_LENGTH), parse(Api.ACTION_SET_TIMER, Api.EXTRA_LENGTH to 0))
        assertEquals(AlarmClockCommand.Invalid(InvalidReason.INVALID_LENGTH), parse(Api.ACTION_SET_TIMER, Api.EXTRA_LENGTH to 86_401))
        assertEquals(AlarmClockCommand.Invalid(InvalidReason.INVALID_LENGTH), parse(Api.ACTION_SET_TIMER, Api.EXTRA_LENGTH to "abc"))
        assertEquals(86_400, (parse(Api.ACTION_SET_TIMER, Api.EXTRA_LENGTH to 86_400) as AlarmClockCommand.SetTimer).lengthSeconds)
    }

    // --- SHOW -----------------------------------------------------------------------------------

    @Test
    fun `show alarms and timers`() {
        assertEquals(AlarmClockCommand.ShowAlarms, parse(Api.ACTION_SHOW_ALARMS))
        assertEquals(AlarmClockCommand.ShowTimers, parse(Api.ACTION_SHOW_TIMERS))
    }

    // --- DISMISS_ALARM --------------------------------------------------------------------------

    @Test
    fun `dismiss without a search mode`() {
        assertEquals(AlarmClockCommand.DismissAlarm(AlarmSearch.Unspecified), parse(Api.ACTION_DISMISS_ALARM))
    }

    @Test
    fun `dismiss search modes next, all and label`() {
        assertEquals(AlarmClockCommand.DismissAlarm(AlarmSearch.Next), parse(Api.ACTION_DISMISS_ALARM, Api.EXTRA_ALARM_SEARCH_MODE to Api.ALARM_SEARCH_MODE_NEXT))
        assertEquals(AlarmClockCommand.DismissAlarm(AlarmSearch.All), parse(Api.ACTION_DISMISS_ALARM, Api.EXTRA_ALARM_SEARCH_MODE to Api.ALARM_SEARCH_MODE_ALL))
        assertEquals(
            AlarmClockCommand.DismissAlarm(AlarmSearch.Label("gym")),
            parse(Api.ACTION_DISMISS_ALARM, Api.EXTRA_ALARM_SEARCH_MODE to Api.ALARM_SEARCH_MODE_LABEL, Api.EXTRA_MESSAGE to " gym "),
        )
    }

    @Test
    fun `label search needs a label`() {
        assertEquals(
            AlarmClockCommand.Invalid(InvalidReason.INVALID_SEARCH),
            parse(Api.ACTION_DISMISS_ALARM, Api.EXTRA_ALARM_SEARCH_MODE to Api.ALARM_SEARCH_MODE_LABEL),
        )
    }

    @Test
    fun `time search with hour, minutes and am pm`() {
        val command = parse(
            Api.ACTION_DISMISS_ALARM,
            Api.EXTRA_ALARM_SEARCH_MODE to Api.ALARM_SEARCH_MODE_TIME,
            Api.EXTRA_HOUR to 7,
            Api.EXTRA_MINUTES to 30,
            Api.EXTRA_IS_PM to true,
        )
        assertEquals(AlarmClockCommand.DismissAlarm(AlarmSearch.Time(7, 30, true)), command)
    }

    @Test
    fun `time search needs at least one of its extras and valid values`() {
        assertEquals(AlarmClockCommand.Invalid(InvalidReason.INVALID_SEARCH), parse(Api.ACTION_DISMISS_ALARM, Api.EXTRA_ALARM_SEARCH_MODE to Api.ALARM_SEARCH_MODE_TIME))
        assertEquals(
            AlarmClockCommand.Invalid(InvalidReason.INVALID_SEARCH),
            parse(Api.ACTION_DISMISS_ALARM, Api.EXTRA_ALARM_SEARCH_MODE to Api.ALARM_SEARCH_MODE_TIME, Api.EXTRA_HOUR to 31),
        )
        assertEquals(
            AlarmClockCommand.DismissAlarm(AlarmSearch.Time(null, null, false)),
            parse(Api.ACTION_DISMISS_ALARM, Api.EXTRA_ALARM_SEARCH_MODE to Api.ALARM_SEARCH_MODE_TIME, Api.EXTRA_IS_PM to false),
        )
    }

    @Test
    fun `unknown search mode is invalid`() {
        assertEquals(
            AlarmClockCommand.Invalid(InvalidReason.INVALID_SEARCH),
            parse(Api.ACTION_DISMISS_ALARM, Api.EXTRA_ALARM_SEARCH_MODE to "android.tomorrow"),
        )
    }

    @Test
    fun `time search matching follows am and pm`() {
        val sevenPm = AlarmSearch.Time(7, 0, isPm = true)
        assertTrue(sevenPm.matches(AlarmTime(19, 0)))
        assertFalse(sevenPm.matches(AlarmTime(7, 0)))
        val noon = AlarmSearch.Time(12, 0, isPm = true)
        assertTrue(noon.matches(AlarmTime(12, 0)))
        val midnight = AlarmSearch.Time(12, 0, isPm = false)
        assertTrue(midnight.matches(AlarmTime(0, 0)))
        // Without AM/PM a 12-hour hour is ambiguous: both match.
        val seven = AlarmSearch.Time(7, null, isPm = null)
        assertTrue(seven.matches(AlarmTime(7, 15)))
        assertTrue(seven.matches(AlarmTime(19, 45)))
        // A 24-hour hour is exact.
        assertTrue(AlarmSearch.Time(19, 0, null).matches(AlarmTime(19, 0)))
        assertFalse(AlarmSearch.Time(19, 0, null).matches(AlarmTime(7, 0)))
        // Only AM/PM: every morning alarm.
        assertTrue(AlarmSearch.Time(null, null, false).matches(AlarmTime(6, 30)))
        assertFalse(AlarmSearch.Time(null, null, false).matches(AlarmTime(18, 30)))
    }

    // --- SNOOZE / DISMISS_TIMER / unknown -------------------------------------------------------

    @Test
    fun `snooze with and without a duration`() {
        assertEquals(AlarmClockCommand.SnoozeAlarm(null), parse(Api.ACTION_SNOOZE_ALARM))
        assertEquals(AlarmClockCommand.SnoozeAlarm(10), parse(Api.ACTION_SNOOZE_ALARM, Api.EXTRA_ALARM_SNOOZE_DURATION to 10))
        assertEquals(AlarmClockCommand.Invalid(InvalidReason.INVALID_SNOOZE), parse(Api.ACTION_SNOOZE_ALARM, Api.EXTRA_ALARM_SNOOZE_DURATION to 0))
        assertEquals(AlarmClockCommand.Invalid(InvalidReason.INVALID_SNOOZE), parse(Api.ACTION_SNOOZE_ALARM, Api.EXTRA_ALARM_SNOOZE_DURATION to 61))
    }

    @Test
    fun `dismiss timer and unknown actions`() {
        assertEquals(AlarmClockCommand.DismissTimers, parse(Api.ACTION_DISMISS_TIMER))
        assertEquals(AlarmClockCommand.Invalid(InvalidReason.UNKNOWN_ACTION), parse("android.intent.action.VIEW"))
        assertEquals(AlarmClockCommand.Invalid(InvalidReason.UNKNOWN_ACTION), parse(null))
    }

    @Test
    fun `wrong extra types never crash`() {
        val command = parse(
            Api.ACTION_SET_ALARM,
            Api.EXTRA_HOUR to 7.0,
            Api.EXTRA_MESSAGE to 42,
            Api.EXTRA_DAYS to listOf("2", 3L, null, Any()),
            Api.EXTRA_VIBRATE to Any(),
            Api.EXTRA_RINGTONE to 5,
        ) as AlarmClockCommand.SetAlarm
        assertEquals(AlarmTime(7, 0), command.time)
        assertEquals("42", command.label)
        assertEquals(setOf(IsoDays.MONDAY, IsoDays.TUESDAY), command.days)
        assertNull(command.vibrate)
    }
}
