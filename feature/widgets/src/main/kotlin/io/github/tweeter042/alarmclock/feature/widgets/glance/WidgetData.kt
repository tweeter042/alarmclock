package io.github.tweeter042.alarmclock.feature.widgets.glance

import android.content.Intent
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.Action
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog
import io.github.tweeter042.alarmclock.feature.widgets.common.alarmListIntent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.glance.LocalContext
import androidx.compose.runtime.collectAsState

/**
 * Redraw ticks for widgets whose text depends on the time (countdowns, dates): [WidgetTicker]
 * bumps it, compositions that are still running recompose, new ones read the time anyway.
 */
internal object WidgetClock {
    private val state = MutableStateFlow(0L)
    val ticks: StateFlow<Long> = state.asStateFlow()

    fun tick() {
        state.value = System.currentTimeMillis()
    }
}

/** The current time for a widget composition: refreshed by every [WidgetClock] tick and data change. */
@Composable
internal fun rememberWidgetNow(vararg keys: Any?): Long {
    val tick by WidgetClock.ticks.collectAsState()
    return remember(tick, *keys) { System.currentTimeMillis() }
}

/** Formatters in the app language and the user's region settings. */
@Composable
internal fun rememberWidgetFormatters(settings: AppSettings): UiFormatters {
    val context = LocalContext.current
    return remember(context, settings.region) { UiFormatters.from(context, settings.region) }
}

/** Repository flows that never fail (a broken store shows defaults instead of an error widget). */
internal fun <T> Flow<T>.orDefault(fallback: T, what: String): Flow<T> = catch { error ->
    if (error is CancellationException) throw error
    WidgetLog.w("$what unavailable for widgets", error)
    emit(fallback)
}

/** The first value of [flow] (bounded), so the first frame already shows real data. */
internal suspend fun <T> firstOr(flow: Flow<T>, fallback: T, timeoutMillis: Long = INITIAL_WAIT_MILLIS): T =
    try {
        withTimeoutOrNull(timeoutMillis) { flow.first() } ?: fallback
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        fallback
    }

internal const val INITIAL_WAIT_MILLIS = 3_000L

internal fun AppGraph.settingsFlow(): Flow<AppSettings> = settings.settings.orDefault(AppSettings(), "Settings")

internal fun AppGraph.alarmsFlow(): Flow<List<Alarm>> = alarms.observeAlarms().orDefault(emptyList(), "Alarms")

/** Opens the app on the alarm list. */
internal fun openAppAction(context: Context): Action = actionStartActivity(alarmListIntent(context))

internal fun openIntentAction(intent: Intent): Action = actionStartActivity(intent)
