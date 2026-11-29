package io.github.tweeter042.alarmclock.feature.widgets.shortcut

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationActivity
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationContract
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog
import io.github.tweeter042.alarmclock.feature.widgets.glance.firstOr

/**
 * Dynamic app shortcuts: one per alarm group (long-press the app icon, or pin it to the home
 * screen), which switches the group on or off through [AutomationActivity]. The label says what a
 * tap does ("Turn off Workdays"), so it is refreshed whenever a group changes.
 *
 * The static shortcuts (new alarm, nap, timer, stopwatch, bedside clock) are in
 * res/xml/widget_shortcuts.xml.
 */
object AppShortcuts {
    const val GROUP_PREFIX = "group_"

    /** Static shortcuts in widget_shortcuts.xml (they count towards the launcher's limit). */
    const val STATIC_COUNT = 5

    /** No more than this many groups: launchers show only the first few shortcuts anyway. */
    const val MAX_GROUP_SHORTCUTS = 6

    /** Shortcut id of a group. */
    fun idOf(groupId: Long): String = GROUP_PREFIX + groupId

    /** The group shortcuts for [groups] (in the user's order), at most [max]. */
    fun groupShortcuts(context: Context, groups: List<AlarmGroup>, launcher: ComponentName?, max: Int = MAX_GROUP_SHORTCUTS): List<ShortcutInfoCompat> =
        groups.filter { it.name.isNotBlank() }
            .sortedWith(compareBy<AlarmGroup>({ it.sortOrder }, { it.id }))
            .take(max.coerceAtLeast(0))
            .mapIndexed { rank, group -> groupShortcut(context, group, rank, launcher) }

    private fun groupShortcut(context: Context, group: AlarmGroup, rank: Int, launcher: ComponentName?): ShortcutInfoCompat {
        val name = group.name.trim()
        // A tap switches the group to the other state.
        val turnOff = group.enabled
        val intent = Intent(if (turnOff) AutomationContract.ACTION_DISABLE_GROUP else AutomationContract.ACTION_ENABLE_GROUP)
            .setClass(context, AutomationActivity::class.java)
            .putExtra(AutomationContract.EXTRA_GROUP_ID, group.id)
            .putExtra(AutomationContract.EXTRA_GROUP_NAME, name)
        return ShortcutInfoCompat.Builder(context, idOf(group.id))
            .setShortLabel(context.getString(if (turnOff) R.string.widget_shortcut_group_off_short else R.string.widget_shortcut_group_on_short, name))
            .setLongLabel(context.getString(if (turnOff) R.string.widget_shortcut_group_off_long else R.string.widget_shortcut_group_on_long, name))
            .setDisabledMessage(context.getString(R.string.widget_shortcut_group_deleted))
            .setIcon(IconCompat.createWithResource(context, if (turnOff) R.drawable.widget_shortcut_group_off else R.drawable.widget_shortcut_group_on))
            .setIntent(intent)
            .setRank(rank)
            .apply { if (launcher != null) setActivity(launcher) }
            .build()
    }

    /**
     * Publishes the group shortcuts if they differ from what the launcher has (shortcut calls from
     * the background are rate-limited). Shortcuts of deleted groups are disabled, so a copy pinned
     * to the home screen explains itself instead of doing nothing.
     */
    suspend fun refresh(context: Context, graph: AppGraph) {
        val groups = firstOr(graph.alarms.observeGroups(), emptyList<AlarmGroup>(), timeoutMillis = 1_500L)
        // Launcher entries are activity-aliases (one per app icon); shortcuts belong to the enabled one.
        val launcher = runCatching { context.packageManager.getLaunchIntentForPackage(context.packageName)?.component }.getOrNull()
        val max = (ShortcutManagerCompat.getMaxShortcutCountPerActivity(context) - STATIC_COUNT).coerceIn(0, MAX_GROUP_SHORTCUTS)
        val wanted = groupShortcuts(context, groups, launcher, max)
        val current = ShortcutManagerCompat.getDynamicShortcuts(context).filter { it.id.startsWith(GROUP_PREFIX) }
        if (sameShortcuts(current, wanted)) return
        val removed = current.map { it.id }.toSet() - wanted.map { it.id }.toSet()
        val deletedGroups = removed.filter { id -> groups.none { idOf(it.id) == id } }
        if (deletedGroups.isNotEmpty()) {
            ShortcutManagerCompat.disableShortcuts(context, deletedGroups, context.getString(R.string.widget_shortcut_group_deleted))
        }
        // Other dynamic shortcuts (none today) are kept.
        val others = ShortcutManagerCompat.getDynamicShortcuts(context).filterNot { it.id.startsWith(GROUP_PREFIX) }
        if (!ShortcutManagerCompat.setDynamicShortcuts(context, others + wanted)) {
            WidgetLog.w("Group shortcuts rate-limited; updated next time")
        }
    }

    /** True if the launcher already shows exactly [wanted] (same ids, labels, action, rank and activity). */
    internal fun sameShortcuts(current: List<ShortcutInfoCompat>, wanted: List<ShortcutInfoCompat>): Boolean {
        if (current.size != wanted.size) return false
        val byId = current.associateBy { it.id }
        return wanted.all { w ->
            val c = byId[w.id] ?: return@all false
            c.shortLabel.toString() == w.shortLabel.toString() &&
                c.longLabel?.toString() == w.longLabel?.toString() &&
                c.intent.action == w.intent.action &&
                c.rank == w.rank &&
                (w.activity == null || c.activity == w.activity)
        }
    }
}
