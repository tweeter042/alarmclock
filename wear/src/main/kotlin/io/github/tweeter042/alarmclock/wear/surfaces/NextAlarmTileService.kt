package io.github.tweeter042.alarmclock.wear.surfaces

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.layout.column
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.compactButton
import androidx.wear.protolayout.material3.icon
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.types.LayoutColor
import androidx.wear.protolayout.types.LayoutString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ui.WearMainActivity
import io.github.tweeter042.alarmclock.wear.ui.theme.PaletteMapper
import io.github.tweeter042.alarmclock.wear.ui.theme.WatchLocale
import io.github.tweeter042.alarmclock.wear.watchGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * The "Next alarm" tile: the next alarm's time and label, a button that switches it off (or back
 * on) and "Nap 20 min". Buttons are LoadActions: the press comes back here as a tile request and is
 * handled once (see WatchEngine.claimTileClick); the phone is asked in the background while the
 * tile already shows the result.
 */
class NextAlarmTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> = scope.future {
        val graph = watchGraph()
        var napRequestedAt: Long? = null
        val clicked = requestParams.currentState.lastClickableId
        if (clicked.isNotEmpty() && graph.engine.claimTileClick(clicked)) {
            napRequestedAt = handleClick(clicked)
        }
        val state = graph.store.current()
        val now = graph.clock.now()
        val context = WatchLocale.localized(this@NextAlarmTileService, state.language)
        val content = TileContent.build(state, now, ZoneId.systemDefault(), ResourceSurfaceTexts(context, state.language), napRequestedAt)
        val layout = tileLayout(context, requestParams.deviceConfiguration, state, content, now)
        TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setFreshnessIntervalMillis(FRESHNESS_MILLIS)
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout))
            .build()
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(
            ResourceBuilders.Resources.Builder()
                .setVersion(RESOURCES_VERSION)
                .addIdToImageMapping(ICON_ALARM, image(R.drawable.wear_ic_alarm))
                .addIdToImageMapping(ICON_ALARM_OFF, image(R.drawable.wear_ic_alarm_off))
                .addIdToImageMapping(ICON_NAP, image(R.drawable.wear_ic_nap))
                .build(),
        )

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** Runs a tile button. Returns when a nap was requested (the tile shows it right away). */
    private suspend fun handleClick(id: String): Long? {
        val graph = watchGraph()
        val parts = id.split('/')
        return when (parts.firstOrNull()) {
            CLICK_TOGGLE -> {
                val alarmId = parts.getOrNull(1)?.toLongOrNull() ?: return null
                val enable = parts.getOrNull(2) == "1"
                // Shown switched at once; the phone is asked in the background (snaps back if unreachable).
                graph.engine.setPendingToggle(alarmId, enable, fromTile = true)
                graph.scope.launch { graph.commands.toggleAlarm(alarmId, enable, fromTile = true) }
                null
            }
            CLICK_NAP -> {
                graph.scope.launch { graph.commands.nap(TileContent.NAP_MINUTES) }
                graph.clock.now()
            }
            else -> {
                WatchLog.tile.w("Unknown tile button")
                null
            }
        }
    }

    private fun image(resId: Int) = ResourceBuilders.ImageResource.Builder()
        .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(resId).build())
        .build()

    companion object {
        // icon(id): classic resource ids from onTileResourcesRequest work on every tile renderer.
        @Suppress("DEPRECATION")
        internal fun tileLayout(
            context: Context,
            device: DeviceParametersBuilders.DeviceParameters,
            state: WatchState,
            content: TileContent,
            now: Long,
        ): LayoutElementBuilders.LayoutElement {
            val palette = state.appearance?.colors ?: PaletteMapper.defaultPalette()
            val openApp = ModifiersBuilders.Clickable.Builder().setId(CLICK_OPEN).setOnClick(launchApp(context)).build()
            return materialScope(context, device, allowDynamicTheme = false, defaultColorScheme = colorScheme(palette)) {
                primaryLayout(
                    titleSlot = { text(LayoutString(content.title)) },
                    mainSlot = {
                        val elements = buildList {
                            content.time?.let { time ->
                                add(text(LayoutString(time.full), typography = Typography.DISPLAY_SMALL, color = colorScheme.primary, maxLines = 1))
                            }
                            add(text(LayoutString(content.label), typography = Typography.TITLE_SMALL, color = colorScheme.onSurface, maxLines = 1))
                            content.detail?.let { add(text(LayoutString(it), typography = Typography.BODY_SMALL, color = colorScheme.onSurfaceVariant, maxLines = 1)) }
                            content.toggle?.let { toggle ->
                                val clickId = "$CLICK_TOGGLE/${toggle.alarmId}/${if (toggle.enable) 1 else 0}/$now"
                                add(
                                    compactButton(
                                        onClick = clickable(ActionBuilders.LoadAction.Builder().build(), clickId),
                                        labelContent = { text(LayoutString(toggle.label)) },
                                        iconContent = { icon(if (toggle.enable) ICON_ALARM else ICON_ALARM_OFF) },
                                    ),
                                )
                            }
                        }
                        column(*elements.toTypedArray())
                    },
                    bottomSlot = {
                        val onClick = if (content.napActive) openApp else clickable(ActionBuilders.LoadAction.Builder().build(), "$CLICK_NAP/$now")
                        textEdgeButton(onClick = onClick, labelContent = { text(LayoutString(content.napLabel)) })
                    },
                    onClick = openApp,
                )
            }
        }

        private fun launchApp(context: Context): ActionBuilders.LaunchAction = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(context.packageName)
                    .setClassName(WearMainActivity::class.java.name)
                    .build(),
            )
            .build()

        private const val RESOURCES_VERSION = "1"
        private const val FRESHNESS_MILLIS = 60_000L
        private const val CLICK_TOGGLE = "toggle"
        private const val CLICK_NAP = "nap"
        private const val CLICK_OPEN = "open"
        private const val ICON_ALARM = "alarm"
        private const val ICON_ALARM_OFF = "alarm_off"
        private const val ICON_NAP = "nap"

        /** The tile's colours from the synced palette (same mapping as the app). */
        fun colorScheme(palette: PaletteColors): ColorScheme {
            val c = PaletteMapper.map(palette)
            fun l(argb: Long) = LayoutColor(argb.toInt())
            return ColorScheme(
                primary = l(c.primary),
                primaryDim = l(c.primaryDim),
                primaryContainer = l(c.primaryContainer),
                onPrimary = l(c.onPrimary),
                onPrimaryContainer = l(c.onPrimaryContainer),
                secondary = l(c.secondary),
                secondaryDim = l(c.secondaryDim),
                secondaryContainer = l(c.secondaryContainer),
                onSecondary = l(c.onSecondary),
                onSecondaryContainer = l(c.onSecondaryContainer),
                tertiary = l(c.tertiary),
                tertiaryDim = l(c.tertiaryDim),
                tertiaryContainer = l(c.tertiaryContainer),
                onTertiary = l(c.onTertiary),
                onTertiaryContainer = l(c.onTertiaryContainer),
                surfaceContainerLow = l(c.surfaceContainerLow),
                surfaceContainer = l(c.surfaceContainer),
                surfaceContainerHigh = l(c.surfaceContainerHigh),
                onSurface = l(c.onSurface),
                onSurfaceVariant = l(c.onSurfaceVariant),
                outline = l(c.outline),
                outlineVariant = l(c.outlineVariant),
                background = l(c.background),
                onBackground = l(c.onBackground),
                error = l(c.error),
                errorDim = l(c.errorDim),
                errorContainer = l(c.errorContainer),
                onError = l(c.onError),
                onErrorContainer = l(c.onErrorContainer),
            )
        }
    }
}
