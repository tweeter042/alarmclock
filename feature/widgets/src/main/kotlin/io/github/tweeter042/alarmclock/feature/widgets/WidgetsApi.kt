package io.github.tweeter042.alarmclock.feature.widgets

import android.content.Context
import io.github.tweeter042.alarmclock.feature.widgets.refresh.WidgetRefresher

/* PUBLIC API of :feature:widgets. Signatures are FROZEN. */
object WidgetsApi {
    /**
     * Refreshes every home-screen widget and Quick Settings tile (call after schedule/theme changes).
     *
     * Also refreshes the alarm-group app shortcuts, re-arms the widgets' redraw tick and, on
     * Android 15+, the widget picker previews. Safe to call often and from any thread; returns
     * within a few seconds even if the launcher is slow, never throws, and does nothing before the
     * first unlock after a reboot (the engine calls it again after unlock).
     */
    suspend fun refreshAll(context: Context) {
        WidgetRefresher.refreshAll(context)
    }
}
