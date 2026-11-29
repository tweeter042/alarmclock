package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import kotlinx.serialization.Serializable

/** The editor's sections, in screen order. */
@Serializable
enum class EditorSection {
    TIME,
    REPEAT,
    DETAILS,
    SOUND,
    VIBRATION,
    SNOOZE,
    DISMISS,
    MISSIONS,
    HELPERS,
    AFTER_DISMISS,
    WATCH,
    APPEARANCE,
    ;

    companion object {
        /** Open when the editor starts; the rest show a one-line summary until tapped. */
        val DEFAULT_EXPANDED: Set<EditorSection> = setOf(TIME, REPEAT, DETAILS, SOUND)
    }
}

/**
 * Everything the alarm editor shows, saved in the ViewModel's SavedStateHandle (as JSON) so a
 * half-edited alarm survives rotation and process death.
 *
 * @property alarm the draft being edited.
 * @property original the alarm as stored (for a new alarm: the draft it started from); the
 *   editor has unsaved changes when the two differ.
 * @property repeatMode the selected Repeat chip (not always derivable from the rule: "Custom days"
 *   may hold Monday–Friday).
 * @property memory input of repeat modes the user switched away from.
 * @property expanded the open sections (Time is always open).
 */
@Serializable
data class EditorState(
    val alarm: Alarm,
    val original: Alarm,
    val isNew: Boolean,
    val repeatMode: RepeatMode = RepeatPresets.modeOf(alarm.repeat),
    val memory: RepeatMemory = RepeatMemory(),
    val expanded: Set<EditorSection> = EditorSection.DEFAULT_EXPANDED,
) {
    /** True if saving would change something. */
    val isDirty: Boolean get() = comparable(alarm) != comparable(original)

    fun isExpanded(section: EditorSection): Boolean = section == EditorSection.TIME || section in expanded

    companion object {
        /** A fresh editor for [alarm] (normalized for editing). */
        fun start(alarm: Alarm, isNew: Boolean): EditorState {
            val normalized = AlarmRules.normalize(alarm)
            return EditorState(alarm = normalized, original = normalized, isNew = isNew)
        }

        /** Fields that do not count as an edit (timestamps; the label's surrounding spaces). */
        private fun comparable(alarm: Alarm): Alarm =
            alarm.copy(createdAt = 0L, updatedAt = 0L, label = alarm.label.trim())
    }
}
