package io.github.tweeter042.alarmclock.core.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry

/**
 * Unsaved work of a screen (the alarm editor), kept in its back stack entry so the app shell can
 * see it while another screen is on top. When the app is opened on a screen from outside — a
 * notification, widget or shortcut (`MainIntents`) — and that would close a screen with unsaved
 * work, the shell brings that screen back and asks it ([requestLeave]); the screen shows its own
 * "discard changes?" dialog and answers through [LocalLeaveRequests]: discarding opens the
 * requested screen, keeping the work drops the request.
 *
 * Screens use [rememberUnsavedWork]; the shell uses the rest.
 */
object UnsavedWork {
    private const val KEY_UNSAVED = "core.ui.unsaved_work"
    private const val KEY_LEAVE_REQUEST = "core.ui.unsaved_work.leave_request"

    /** True if the screen of [entry] reported unsaved work (and it was not discarded since). */
    fun has(entry: NavBackStackEntry): Boolean = entry.savedStateHandle.get<Boolean>(KEY_UNSAVED) == true

    internal fun report(entry: NavBackStackEntry, unsaved: Boolean) {
        entry.savedStateHandle[KEY_UNSAVED] = unsaved
    }

    /** Asks the screen of [entry] to confirm leaving (it shows its discard dialog once it is shown). */
    fun requestLeave(entry: NavBackStackEntry) {
        entry.savedStateHandle[KEY_LEAVE_REQUEST] = true
    }

    /** The request was answered: discarded work is gone ([discarded]), the request is over. */
    fun settle(entry: NavBackStackEntry, discarded: Boolean) {
        entry.savedStateHandle[KEY_LEAVE_REQUEST] = false
        if (discarded) entry.savedStateHandle[KEY_UNSAVED] = false
    }

    internal fun leaveRequests(entry: NavBackStackEntry) = entry.savedStateHandle.getStateFlow(KEY_LEAVE_REQUEST, false)
}

/** The app shell's side of [UnsavedWork]: carries out or drops the navigation that asked. */
interface LeaveRequests {
    /**
     * The user discarded the unsaved work of [entry]'s screen: open the screen that was asked for.
     * Returns false if no navigation waits (e.g. after the process was restarted); the screen then
     * closes itself.
     */
    fun discardAndLeave(entry: NavBackStackEntry): Boolean

    /** The user kept the work: the navigation that asked is dropped. */
    fun stay(entry: NavBackStackEntry)
}

/** Provided by the app shell; null where no shell asks (screens alone, tests). */
val LocalLeaveRequests = staticCompositionLocalOf<LeaveRequests?> { null }

/** A screen's handle on [UnsavedWork] (see [rememberUnsavedWork]). */
@Stable
class UnsavedWorkState internal constructor(
    private val entry: NavBackStackEntry,
    private val host: LeaveRequests?,
    /** The shell asks to leave: show the discard dialog and [answer]. */
    val leaveRequested: Boolean,
) {
    /**
     * Answers [leaveRequested]: [discard] true opens what was asked for (returns false if nothing
     * waits any more: close the screen yourself), false keeps the screen and its work.
     */
    fun answer(discard: Boolean): Boolean {
        if (host == null) {
            UnsavedWork.settle(entry, discarded = discard)
            return false
        }
        return if (discard) {
            host.discardAndLeave(entry)
        } else {
            host.stay(entry)
            false
        }
    }
}

/**
 * Reports whether the screen of [entry] (its back stack entry) has [unsaved] work, and whether the
 * app shell asks to leave it. Call it in the screen's destination; show the screen's discard
 * dialog while [UnsavedWorkState.leaveRequested] and pass the user's choice to
 * [UnsavedWorkState.answer].
 */
@Composable
fun rememberUnsavedWork(entry: NavBackStackEntry, unsaved: Boolean): UnsavedWorkState {
    LaunchedEffect(entry, unsaved) { UnsavedWork.report(entry, unsaved) }
    val requested by remember(entry) { UnsavedWork.leaveRequests(entry) }.collectAsStateWithLifecycle()
    val host = LocalLeaveRequests.current
    return remember(entry, host, requested) { UnsavedWorkState(entry, host, requested) }
}
