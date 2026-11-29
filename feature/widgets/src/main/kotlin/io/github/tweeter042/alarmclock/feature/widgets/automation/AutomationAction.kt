package io.github.tweeter042.alarmclock.feature.widgets.automation

import io.github.tweeter042.alarmclock.feature.widgets.common.Extras
import io.github.tweeter042.alarmclock.feature.widgets.common.int
import io.github.tweeter042.alarmclock.feature.widgets.common.long
import io.github.tweeter042.alarmclock.feature.widgets.common.string

/**
 * The automation entry points (Samsung Modes & Routines, Tasker, MacroDroid, Good Lock, adb):
 * actions and extras of [AutomationReceiver] and [AutomationActivity]. Documented for users in
 * docs/AUTOMATION.md; the values are part of the app's public surface, so never rename them.
 */
object AutomationContract {
    private const val PREFIX = "io.github.tweeter042.alarmclock.action."

    const val ACTION_ENABLE_GROUP = PREFIX + "ENABLE_GROUP"
    const val ACTION_DISABLE_GROUP = PREFIX + "DISABLE_GROUP"
    const val ACTION_DISABLE_ALL_ALARMS = PREFIX + "DISABLE_ALL_ALARMS"
    const val ACTION_ENABLE_ALL_ALARMS = PREFIX + "ENABLE_ALL_ALARMS"
    const val ACTION_START_NAP = PREFIX + "START_NAP"
    const val ACTION_SKIP_NEXT = PREFIX + "SKIP_NEXT"

    /** Group name (case-insensitive, surrounding spaces ignored). */
    const val EXTRA_GROUP_NAME = "group_name"

    /** Group id (Long or a decimal string); wins over [EXTRA_GROUP_NAME]. */
    const val EXTRA_GROUP_ID = "group_id"

    /** Nap length in minutes (Int or a decimal string), 1–720; default [DEFAULT_NAP_MINUTES]. */
    const val EXTRA_MINUTES = "minutes"

    /** Alarm id (Long or a decimal string); without it the alarm that rings next is skipped. */
    const val EXTRA_ALARM_ID = "alarm_id"

    const val DEFAULT_NAP_MINUTES = 20
    const val MIN_NAP_MINUTES = 1
    const val MAX_NAP_MINUTES = 12 * 60

    val ACTIONS: Set<String> = setOf(
        ACTION_ENABLE_GROUP, ACTION_DISABLE_GROUP, ACTION_DISABLE_ALL_ALARMS, ACTION_ENABLE_ALL_ALARMS,
        ACTION_START_NAP, ACTION_SKIP_NEXT,
    )
}

/** Which group an action means. */
sealed interface GroupRef {
    data class ById(val id: Long) : GroupRef
    data class ByName(val name: String) : GroupRef
}

/** A validated automation request. */
sealed interface AutomationAction {
    data class SetGroupEnabled(val group: GroupRef, val enabled: Boolean) : AutomationAction

    /** Off: every alarm (remembered); on: the alarms the last "all off" turned off. */
    data class SetAllAlarmsEnabled(val enabled: Boolean) : AutomationAction

    data class StartNap(val minutes: Int) : AutomationAction

    /** [alarmId] null = the alarm that rings next. */
    data class SkipNext(val alarmId: Long?) : AutomationAction
}

/** Why a request could not be parsed. */
enum class AutomationParseError { UNKNOWN_ACTION, MISSING_GROUP, INVALID_GROUP_ID, INVALID_MINUTES, INVALID_ALARM_ID }

sealed interface AutomationParse {
    data class Ok(val action: AutomationAction) : AutomationParse
    data class Error(val error: AutomationParseError) : AutomationParse
}

/** Pure parser of automation intents (unit tested). Accepts numbers as Int, Long or decimal text. */
object AutomationActionParser {

    fun parse(action: String?, extras: Extras): AutomationParse = when (action) {
        AutomationContract.ACTION_ENABLE_GROUP -> group(extras, enabled = true)
        AutomationContract.ACTION_DISABLE_GROUP -> group(extras, enabled = false)
        AutomationContract.ACTION_DISABLE_ALL_ALARMS -> ok(AutomationAction.SetAllAlarmsEnabled(false))
        AutomationContract.ACTION_ENABLE_ALL_ALARMS -> ok(AutomationAction.SetAllAlarmsEnabled(true))
        AutomationContract.ACTION_START_NAP -> nap(extras)
        AutomationContract.ACTION_SKIP_NEXT -> skip(extras)
        else -> AutomationParse.Error(AutomationParseError.UNKNOWN_ACTION)
    }

    private fun group(extras: Extras, enabled: Boolean): AutomationParse {
        if (extras.has(AutomationContract.EXTRA_GROUP_ID)) {
            val id = extras.long(AutomationContract.EXTRA_GROUP_ID)?.takeIf { it > 0 }
                ?: return AutomationParse.Error(AutomationParseError.INVALID_GROUP_ID)
            return ok(AutomationAction.SetGroupEnabled(GroupRef.ById(id), enabled))
        }
        val name = extras.string(AutomationContract.EXTRA_GROUP_NAME)?.trim()
        if (name.isNullOrEmpty()) return AutomationParse.Error(AutomationParseError.MISSING_GROUP)
        return ok(AutomationAction.SetGroupEnabled(GroupRef.ByName(name), enabled))
    }

    private fun nap(extras: Extras): AutomationParse {
        if (!extras.has(AutomationContract.EXTRA_MINUTES)) return ok(AutomationAction.StartNap(AutomationContract.DEFAULT_NAP_MINUTES))
        val minutes = extras.int(AutomationContract.EXTRA_MINUTES)
            ?.takeIf { it in AutomationContract.MIN_NAP_MINUTES..AutomationContract.MAX_NAP_MINUTES }
            ?: return AutomationParse.Error(AutomationParseError.INVALID_MINUTES)
        return ok(AutomationAction.StartNap(minutes))
    }

    private fun skip(extras: Extras): AutomationParse {
        if (!extras.has(AutomationContract.EXTRA_ALARM_ID)) return ok(AutomationAction.SkipNext(null))
        val id = extras.long(AutomationContract.EXTRA_ALARM_ID)?.takeIf { it > 0 }
            ?: return AutomationParse.Error(AutomationParseError.INVALID_ALARM_ID)
        return ok(AutomationAction.SkipNext(id))
    }

    private fun ok(action: AutomationAction) = AutomationParse.Ok(action)

    /** Present and not blank: automation apps send an empty text for an unset variable. */
    private fun Extras.has(key: String): Boolean = key in this && raw(key).let { it != null && !(it is CharSequence && it.isBlank()) }
}
