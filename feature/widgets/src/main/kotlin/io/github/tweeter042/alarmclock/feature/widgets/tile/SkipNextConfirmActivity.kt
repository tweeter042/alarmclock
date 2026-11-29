package io.github.tweeter042.alarmclock.feature.widgets.tile

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockDisplay
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.ui.AlarmClockAppRoot
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.common.Feedback
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog
import io.github.tweeter042.alarmclock.feature.widgets.common.alarmListIntent
import io.github.tweeter042.alarmclock.feature.widgets.glance.skipNextRing
import io.github.tweeter042.alarmclock.feature.widgets.model.NextAlarmDisplay
import io.github.tweeter042.alarmclock.feature.widgets.model.NextAlarmMapper
import io.github.tweeter042.alarmclock.feature.widgets.model.SkipAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * Confirmation sheet of the "Next alarm" tile: "Skip the next alarm?" (repeating alarms) or "Turn
 * off this alarm?" (one-time alarms), with a way into the app. Shown over the home screen; it
 * closes itself when the alarm changes meanwhile.
 */
class SkipNextConfirmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val graph = appGraph()
        setContent {
            AlarmClockAppRoot(graph, themedWindowBackground = false) {
                // The engine reschedules after the skip and its hook refreshes widgets and tiles.
                val vm = appViewModel { g -> SkipNextViewModel(g.alarms, g.engine) }
                val state by vm.state.collectAsStateWithLifecycle()
                val done by vm.done.collectAsStateWithLifecycle()
                LaunchedEffect(done) {
                    val result = done ?: return@LaunchedEffect
                    Feedback.toast(this@SkipNextConfirmActivity, result.text ?: getString(R.string.widget_msg_failed))
                    finish()
                }
                when (val s = state) {
                    SkipNextUiState.Loading -> Unit
                    SkipNextUiState.Nothing -> LaunchedEffect(Unit) { finish() }
                    is SkipNextUiState.Ready -> {
                        val confirmText = skipDoneText(s.display)
                        AppBottomSheet(onDismissRequest = ::finish) {
                            SkipNextSheetContent(
                                display = s.display,
                                onConfirm = { vm.confirm(s.display, confirmText) },
                                onOpenApp = {
                                    Feedback.start(this@SkipNextConfirmActivity, alarmListIntent(this@SkipNextConfirmActivity))
                                    finish()
                                },
                                onCancel = ::finish,
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, SkipNextConfirmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

/** The toast after confirming ("Alarm skipped: Tomorrow at 7:00 AM"). */
@Composable
private fun skipDoneText(display: NextAlarmDisplay.Upcoming): String {
    val f = rememberUiFormatters()
    val clock = LocalUiClock.current
    val at = f.time.dayAndTime(display.triggerAt, clock.zone(), clock.now())
    return stringResource(if (display.skip == SkipAction.TURN_OFF) R.string.widget_msg_one_time_off else R.string.widget_msg_skipped, at)
}

sealed interface SkipNextUiState {
    data object Loading : SkipNextUiState
    /** Nothing that could be skipped (the sheet closes). */
    data object Nothing : SkipNextUiState
    data class Ready(val display: NextAlarmDisplay.Upcoming) : SkipNextUiState
}

data class SkipNextDone(val skipped: Boolean, val text: String?)

class SkipNextViewModel(
    private val alarms: AlarmRepository,
    private val engine: AlarmEngine,
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {

    private val confirmed = MutableStateFlow<NextAlarmDisplay.Upcoming?>(null)
    private val doneState = MutableStateFlow<SkipNextDone?>(null)

    /** Set once the action is done (or failed): the screen closes. */
    val done: StateFlow<SkipNextDone?> = doneState

    val state: StateFlow<SkipNextUiState> = combine(engine.nextAlarm, alarms.observeAlarms(), engine.activeRing, confirmed) { next: NextAlarm?, list: List<Alarm>, ring: ActiveRing?, chosen ->
        // Once confirmed, keep showing that alarm while the change is saved.
        chosen?.let { return@combine SkipNextUiState.Ready(it) }
        val display = NextAlarmMapper.map(next, list, ring, now(), zone())
        if (display is NextAlarmDisplay.Upcoming && display.skip != SkipAction.NONE) SkipNextUiState.Ready(display) else SkipNextUiState.Nothing
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), SkipNextUiState.Loading)

    fun confirm(display: NextAlarmDisplay.Upcoming, doneText: String?) {
        if (confirmed.value != null) return
        confirmed.value = display
        viewModelScope.launch {
            val ok = try {
                skipNextRing(alarms, engine, display.sourceId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                WidgetLog.e("Skip from the tile failed", e)
                false
            }
            doneState.value = SkipNextDone(ok, if (ok) doneText else null)
        }
    }
}

/** The sheet's body: the alarm in the theme's clock face, what will happen, and the actions (lower half). */
@Composable
fun SkipNextSheetContent(
    display: NextAlarmDisplay.Upcoming,
    onConfirm: () -> Unit,
    onOpenApp: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val f = rememberUiFormatters()
    val region = LocalRegionSettings.current
    val clock = LocalUiClock.current
    val zone = clock.zone()
    val now = clock.now()
    val turnOff = display.skip == SkipAction.TURN_OFF
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val day = f.time.relativeDay(Instant.ofEpochMilli(display.triggerAt).atZone(zone).toLocalDate(), today)
    val whenText = f.time.dayAndTime(display.triggerAt, zone, now)
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Text(
            text = stringResource(if (turnOff) R.string.widget_turn_off_title else R.string.widget_skip_title),
            style = AppTheme.typography.headlineSmall,
            color = AppTheme.colors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(16.dp))
        ClockDisplay(
            time = LocalTime.of(display.time.hour, display.time.minute),
            use24h = f.time.use24h,
            numerals = region.numerals,
            size = ClockSize.Medium,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = listOf(day, display.label).filter { it.isNotBlank() }.joinToString(" · "),
            style = AppTheme.typography.titleMedium,
            color = AppTheme.colors.onSurface,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(if (turnOff) R.string.widget_turn_off_message else R.string.widget_skip_message, whenText),
            style = AppTheme.typography.bodyLarge,
            color = AppTheme.colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        AppButton(
            text = stringResource(if (turnOff) R.string.widget_turn_off_confirm else R.string.widget_skip_confirm),
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth(),
            variant = AppButtonVariant.Primary,
            leadingIcon = AppIcons.AlarmOff,
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppButton(
                text = stringResource(R.string.widget_open_alarms),
                onClick = onOpenApp,
                modifier = Modifier.weight(1f),
                variant = AppButtonVariant.Secondary,
            )
            AppButton(
                text = stringResource(io.github.tweeter042.alarmclock.core.designsystem.R.string.ds_cancel),
                onClick = onCancel,
                modifier = Modifier.weight(1f),
                variant = AppButtonVariant.Text,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}
