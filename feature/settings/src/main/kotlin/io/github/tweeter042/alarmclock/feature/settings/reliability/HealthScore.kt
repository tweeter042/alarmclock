package io.github.tweeter042.alarmclock.feature.settings.reliability

import io.github.tweeter042.alarmclock.core.model.engine.HealthItem
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import kotlin.math.roundToInt

/** How healthy the alarm setup is overall. */
enum class HealthLevel {
    /** Nothing has been checked yet. */
    UNKNOWN,

    /** Every applicable item is fine. */
    GOOD,

    /** Something could be better (warnings, Samsung settings not confirmed yet). */
    ATTENTION,

    /** A required item failed: alarms may not ring. */
    CRITICAL,
}

/** The result of a health check, summarized for the score ring and the hub badge. */
data class HealthSummary(
    /** 0..100. */
    val score: Int,
    val level: HealthLevel,
    /** Items that are not fine (error, warning or not confirmed). */
    val problems: Int,
    /** Required items that failed (alarms may not ring). */
    val criticalProblems: Int,
    /** Samsung items the user still has to confirm. */
    val unconfirmed: Int,
    /** Items that apply to this phone. */
    val applicable: Int,
) {
    companion object {
        val Unknown = HealthSummary(score = 0, level = HealthLevel.UNKNOWN, problems = 0, criticalProblems = 0, unconfirmed = 0, applicable = 0)
    }
}

/**
 * The health score: every applicable item contributes its weight (required items count three
 * times) times its points (fine = 1, warning = ½, failed or unconfirmed = 0).
 */
object HealthScore {
    const val REQUIRED_WEIGHT = 3
    const val OPTIONAL_WEIGHT = 1

    fun points(status: HealthStatus): Float? = when (status) {
        HealthStatus.OK, HealthStatus.MANUAL_CONFIRMED -> 1f
        HealthStatus.WARNING -> 0.5f
        HealthStatus.ERROR, HealthStatus.MANUAL_UNCONFIRMED -> 0f
        HealthStatus.NOT_APPLICABLE -> null
    }

    fun isProblem(status: HealthStatus): Boolean =
        status == HealthStatus.ERROR || status == HealthStatus.WARNING || status == HealthStatus.MANUAL_UNCONFIRMED

    /** A required item whose failure can stop alarms from ringing. */
    fun isCritical(item: HealthItem): Boolean = item.required && item.status == HealthStatus.ERROR

    fun of(items: List<HealthItem>): HealthSummary {
        val applicable = items.filter { points(it.status) != null }
        if (applicable.isEmpty()) return HealthSummary.Unknown
        var earned = 0f
        var total = 0
        applicable.forEach { item ->
            val weight = if (item.required) REQUIRED_WEIGHT else OPTIONAL_WEIGHT
            earned += weight * (points(item.status) ?: 0f)
            total += weight
        }
        val problems = applicable.count { isProblem(it.status) }
        val critical = applicable.count(::isCritical)
        val level = when {
            critical > 0 -> HealthLevel.CRITICAL
            problems > 0 -> HealthLevel.ATTENTION
            else -> HealthLevel.GOOD
        }
        return HealthSummary(
            score = (100f * earned / total).roundToInt().coerceIn(0, 100),
            level = level,
            problems = problems,
            criticalProblems = critical,
            unconfirmed = applicable.count { it.status == HealthStatus.MANUAL_UNCONFIRMED },
            applicable = applicable.size,
        )
    }

    /**
     * The order of the health-check list: what needs attention first (failed required items,
     * then other problems), then the fine items; items that do not apply are left out.
     */
    fun ordered(items: List<HealthItem>): List<HealthItem> =
        items.filter { it.status != HealthStatus.NOT_APPLICABLE }
            .sortedWith(compareBy<HealthItem> { rank(it) }.thenBy { it.id.ordinal })

    private fun rank(item: HealthItem): Int = when {
        isCritical(item) -> 0
        item.status == HealthStatus.ERROR -> 1
        item.status == HealthStatus.MANUAL_UNCONFIRMED -> 2
        item.status == HealthStatus.WARNING -> 3
        else -> 4
    }

    /** The items the onboarding permission page shows. */
    val ONBOARDING_ITEMS: List<HealthItemId> = listOf(
        HealthItemId.NOTIFICATIONS,
        HealthItemId.FULL_SCREEN_INTENT,
        HealthItemId.EXACT_ALARMS,
        HealthItemId.BATTERY_UNRESTRICTED,
    )
}
