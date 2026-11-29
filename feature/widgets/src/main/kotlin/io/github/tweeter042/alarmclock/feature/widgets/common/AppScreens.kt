package io.github.tweeter042.alarmclock.feature.widgets.common

import android.content.Context
import android.content.Intent
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents

/**
 * The app on its alarm list (the Alarms tab, whatever screen was open before), for every "open
 * the alarms" entry point of this module: widgets, tiles, the skip sheet and SHOW_ALARMS.
 */
internal fun alarmListIntent(context: Context): Intent = MainIntents.openRoute(context, MainIntents.ROUTE_ALARMS)
