package io.github.tweeter042.alarmclock.shell

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.R
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.forText
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.ringing.RingScreens
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** What the "Ringing" banner shows: the ring that needs its ring screen. Pure. */
@Immutable
internal data class RingingBannerState(
    val ringId: String,
    val kind: Kind,
    /** The ring's label, trimmed; blank: the banner shows [at] instead. */
    val label: String,
    /** The time the ring belongs to (epoch millis): the alarm time, or when the timer ended. */
    val at: Long,
) {
    enum class Kind { ALARM, TIMER, AWAKE_CHECK }

    companion object {
        /**
         * The banner for [ring], or null when it needs no ring screen (`RingScreens.wantsScreen`):
         * nothing rings, it is snoozed, its awake check is not due yet, or it is over.
         */
        fun of(ring: ActiveRing?): RingingBannerState? {
            if (ring == null || !RingScreens.wantsScreen(ring)) return null
            val kind = when {
                ring.state == RingState.AWAKE_CHECK -> Kind.AWAKE_CHECK
                ring.kind == RingKind.TIMER -> Kind.TIMER
                else -> Kind.ALARM
            }
            return RingingBannerState(ring.ringId, kind, ring.label.trim(), ring.occurrenceAt)
        }

        /**
         * [engine]'s ring as a banner. Never fails: an engine that cannot be read, or fails while
         * its ring is watched, shows no banner (the ring notification still leads to the ring).
         */
        fun observe(engine: () -> AlarmEngine): Flow<RingingBannerState?> =
            runCatching { engine().activeRing }
                .onFailure { Log.w(TAG, "Ringing banner: no ring state (${it.javaClass.simpleName})") }
                .getOrNull()
                ?.map(::of)
                ?.distinctUntilChanged()
                ?.catch { e ->
                    Log.w(TAG, "Ringing banner: ring state failed (${e.javaClass.simpleName})")
                    emit(null)
                }
                ?: flowOf(null)

        /** The banner of [engine]'s ring right now (the first frame), or null. */
        fun current(engine: () -> AlarmEngine): RingingBannerState? =
            runCatching { of(engine().activeRing.value) }.getOrNull()

        private const val TAG = "AlarmClock/Shell"
    }
}

/** The banner of [graph]'s engine as state, guarded like [RingingBannerState.observe]. */
@Composable
internal fun rememberRingingBanner(graph: AppGraph): RingingBannerState? {
    val flow = remember(graph) { RingingBannerState.observe { graph.engine } }
    val initial = remember(graph) { RingingBannerState.current { graph.engine } }
    val state by flow.collectAsStateWithLifecycle(initialValue = initial)
    return state
}

/**
 * "Ringing · Work — Open": one themed, tappable card for a ring that needs its screen (also a
 * timer that is up and the "Are you awake?" prompt); [onOpen] opens the ring screen. TalkBack
 * hears one button: "Alarm ringing: Work", double tap to open the ring screen.
 */
@Composable
internal fun RingingBanner(state: RingingBannerState, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val zone = rememberZone()
    val what = state.label.ifEmpty { formatters.time.time(state.at, zone) }
    val (title, spoken, icon) = when (state.kind) {
        RingingBannerState.Kind.ALARM ->
            Triple(stringResource(R.string.app_ring_banner_ringing), stringResource(R.string.app_ring_banner_spoken_alarm, what), AppIcons.Alarm)
        RingingBannerState.Kind.TIMER ->
            Triple(stringResource(R.string.app_ring_banner_times_up), stringResource(R.string.app_ring_banner_spoken_timer, what), AppIcons.Timer)
        RingingBannerState.Kind.AWAKE_CHECK ->
            Triple(stringResource(R.string.app_ring_banner_awake), stringResource(R.string.app_ring_banner_spoken_awake, what), AppIcons.Alarm)
    }
    AppCard(
        onClick = onOpen,
        onClickLabel = stringResource(R.string.app_ring_banner_open_action),
        variant = AppCardVariant.Emphasis,
        contentPadding = PaddingValues(horizontal = tokens.spacing.lg, vertical = tokens.spacing.sm),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = tokens.spacing.md, vertical = tokens.spacing.xs)
            .semantics { contentDescription = spoken },
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BannerIcon(icon)
            Spacer(Modifier.width(tokens.spacing.md))
            // Thai is never letter-spaced (forText): Paper and Analog track their labels widely.
            val text = stringResource(R.string.app_ring_banner_text, title, what)
            Text(
                text = text,
                style = tokens.typography.titleSmall.forText(text),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(tokens.spacing.sm))
            val open = stringResource(R.string.app_ring_banner_open)
            Text(open, style = tokens.typography.labelLarge.forText(open), maxLines = 1)
            BannerIcon(AppIcons.ChevronRight, Modifier.padding(start = tokens.spacing.xxs))
        }
    }
}

@Composable
private fun BannerIcon(icon: ImageVector, modifier: Modifier = Modifier) {
    Icon(icon, contentDescription = null, modifier = modifier.size(24.dp))
}

/** Opens the ring screen of [ringId]; false if it could not be started (nothing else happens). */
internal fun Context.openRingScreen(ringId: String): Boolean = try {
    startActivity(RingScreens.ringIntent(this, ringId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    Log.w("AlarmClock/Shell", "Ring screen not found")
    false
} catch (e: SecurityException) {
    Log.w("AlarmClock/Shell", "Ring screen not allowed")
    false
}
