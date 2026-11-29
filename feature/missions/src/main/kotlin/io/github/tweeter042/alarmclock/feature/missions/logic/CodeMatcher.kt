package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode

/** Decides whether a scanned code solves a BARCODE mission. */
object CodeMatcher {
    /**
     * True if [scanned] is one of [targets] (raw values compared exactly, ignoring surrounding
     * whitespace). With no targets — none chosen, or all of them deleted since — any code works.
     */
    fun accepts(scanned: String, targets: List<RegisteredCode>): Boolean {
        if (targets.isEmpty()) return scanned.isNotBlank()
        val value = scanned.trim()
        return targets.any { it.value.trim() == value }
    }

    /** The registered code with this value, if any (duplicate check when registering). */
    fun find(value: String, codes: List<RegisteredCode>): RegisteredCode? = codes.firstOrNull { it.value.trim() == value.trim() }
}
