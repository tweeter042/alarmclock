package io.github.tweeter042.alarmclock.feature.settings.samsung

import io.github.tweeter042.alarmclock.core.model.engine.HealthItem
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus

/** How a wizard step is completed. */
enum class StepKind {
    /** The app can read the setting: done when every health item of the step is fine. */
    AUTOMATIC,

    /** Samsung settings apps cannot read: the user confirms with "I've done this". */
    MANUAL,

    /** Something to know (Auto Blocker): done once read. */
    INFO,

    /** The final test alarm. */
    TEST,
}

/**
 * The steps of the Samsung setup wizard, in order. Each step is backed by the health items it
 * fixes ([items]); the first item that is not fine is the one its "Open setting" button opens.
 */
enum class SamsungStep(val items: List<HealthItemId>, val kind: StepKind, val optional: Boolean = false) {
    NOTIFICATIONS(listOf(HealthItemId.NOTIFICATIONS, HealthItemId.ALARM_CHANNEL, HealthItemId.FULL_SCREEN_INTENT), StepKind.AUTOMATIC),
    BATTERY(listOf(HealthItemId.BATTERY_UNRESTRICTED, HealthItemId.BACKGROUND_RESTRICTION), StepKind.AUTOMATIC),
    NEVER_SLEEPING(listOf(HealthItemId.SAMSUNG_NEVER_SLEEPING), StepKind.MANUAL),
    UNUSED_APPS_SLEEP(listOf(HealthItemId.SAMSUNG_UNUSED_APPS_SLEEP), StepKind.MANUAL),
    PAUSE_WHEN_UNUSED(listOf(HealthItemId.APP_HIBERNATION), StepKind.AUTOMATIC),
    RECENTS_LOCK(listOf(HealthItemId.SAMSUNG_RECENTS_LOCK), StepKind.MANUAL),
    WATCH(listOf(HealthItemId.WATCH_APP), StepKind.AUTOMATIC, optional = true),
    AUTO_BLOCKER(emptyList(), StepKind.INFO),
    TEST_ALARM(listOf(HealthItemId.TEST_ALARM), StepKind.TEST),
}

/** Pure rules of the wizard. */
object SamsungSetup {

    val steps: List<SamsungStep> = SamsungStep.entries

    private fun fine(status: HealthStatus?): Boolean =
        status == HealthStatus.OK || status == HealthStatus.MANUAL_CONFIRMED || status == HealthStatus.NOT_APPLICABLE

    /**
     * True when [step] is done. Items missing from [items] (not checked yet) count as not done;
     * [infoRead] holds the INFO steps the user has read.
     */
    fun isDone(step: SamsungStep, items: Map<HealthItemId, HealthItem>, infoRead: Set<SamsungStep>): Boolean = when (step.kind) {
        StepKind.INFO -> step in infoRead
        else -> step.items.isNotEmpty() && step.items.all { fine(items[it]?.status) }
    }

    /** The first item of [step] that still needs fixing (what "Open setting" opens), or null. */
    fun pendingItem(step: SamsungStep, items: Map<HealthItemId, HealthItem>): HealthItemId? =
        step.items.firstOrNull { !fine(items[it]?.status) && items[it] != null }

    /** Done steps / all steps, for the progress bar. */
    fun progress(items: Map<HealthItemId, HealthItem>, infoRead: Set<SamsungStep>): Float =
        steps.count { isDone(it, items, infoRead) }.toFloat() / steps.size

    /** Where the wizard opens: the first step that is not done (the last step when all are done). */
    fun firstOpenStep(items: Map<HealthItemId, HealthItem>, infoRead: Set<SamsungStep>): Int =
        steps.indexOfFirst { !isDone(it, items, infoRead) }.let { if (it < 0) steps.lastIndex else it }

    /** True when every required step is done (optional steps may be skipped). */
    fun allRequiredDone(items: Map<HealthItemId, HealthItem>, infoRead: Set<SamsungStep>): Boolean =
        steps.filterNot { it.optional }.all { isDone(it, items, infoRead) }
}
