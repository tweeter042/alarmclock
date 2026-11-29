package io.github.tweeter042.alarmclock.feature.integrations.ui.location

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.feature.integrations.R
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File
import kotlin.math.min

/** What the location alarm editor shows on its map. */
internal data class MapTarget(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    /** Changes whenever the camera should move to the target (not on taps). */
    val cameraVersion: Int,
)

/** The map of the location alarm editor; screenshot tests pass [MapPlaceholder] instead. */
internal typealias LocationMapContent = @Composable (target: MapTarget, onTap: (Double, Double) -> Unit, modifier: Modifier) -> Unit

/** osmdroid configuration: our package as user agent (OSM tile policy), tile cache in the cache dir. */
internal object OsmSetup {
    @Volatile
    private var configured = false

    fun ensure(context: Context) {
        if (configured) return
        val app = context.applicationContext ?: context
        val config = Configuration.getInstance()
        config.load(app, app.getSharedPreferences("integ_osmdroid", Context.MODE_PRIVATE))
        config.userAgentValue = app.packageName
        val base = File(app.cacheDir, "osmdroid")
        config.osmdroidBasePath = base
        config.osmdroidTileCache = File(base, "tiles")
        configured = true
    }

    /** A zoom level that shows the whole circle with some room around it. */
    fun zoomFor(radiusMeters: Int): Double = when {
        radiusMeters <= 150 -> 17.0
        radiusMeters <= 350 -> 16.0
        radiusMeters <= 700 -> 15.0
        radiusMeters <= 1_500 -> 14.0
        radiusMeters <= 3_000 -> 13.0
        else -> 12.0
    }
}

/**
 * OpenStreetMap (osmdroid) with the alarm's marker and radius circle; tap to move the place.
 * Tiles are inverted on dark themes; "© OpenStreetMap contributors" is always visible.
 */
@Composable
internal fun OsmLocationMap(target: MapTarget, onTap: (Double, Double) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val accent = colors.primary.toArgb()
    val fill = colors.primary.copy(alpha = 0.16f).toArgb()
    val dark = colors.background.luminance() < 0.4f
    val currentTap by rememberUpdatedState(onTap)
    @SuppressLint("ClickableViewAccessibility") // The listener only stops the form from stealing drags; it handles no clicks.
    val mapView = remember {
        OsmSetup.ensure(context)
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 4.0
            maxZoomLevel = 19.0
            controller.setZoom(OsmSetup.zoomFor(target.radiusMeters))
            controller.setCenter(GeoPoint(target.latitude, target.longitude))
            // Drags pan the map instead of scrolling the form around it.
            setOnTouchListener { view, event ->
                if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) view.parent?.requestDisallowInterceptTouchEvent(true)
                false
            }
        }
    }
    val circle = remember(mapView) { Polygon(mapView).apply { infoWindow = null } }
    val pin = remember(accent) {
        ContextCompat.getDrawable(context, org.osmdroid.library.R.drawable.marker_default)?.mutate()?.apply { setTint(accent) }
    }
    val marker = remember(mapView) {
        Marker(mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            infoWindow = null
            setOnMarkerClickListener { _, _ -> true }
        }
    }
    DisposableEffect(mapView) {
        val events = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                currentTap(p.latitude, p.longitude)
                return true
            }

            override fun longPressHelper(p: GeoPoint): Boolean = false
        })
        mapView.overlays.add(0, events)
        mapView.overlays.add(circle)
        mapView.overlays.add(marker)
        onDispose { mapView.onDetach() }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(target.cameraVersion) {
        mapView.controller.setZoom(OsmSetup.zoomFor(target.radiusMeters))
        mapView.controller.animateTo(GeoPoint(target.latitude, target.longitude))
    }
    val description = stringResource(R.string.integ_map_description)
    Box(modifier.semantics { contentDescription = description }) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                val center = GeoPoint(target.latitude, target.longitude)
                marker.position = center
                if (pin != null) marker.icon = pin
                circle.points = Polygon.pointsAsCircle(center, target.radiusMeters.toDouble())
                circle.fillPaint.color = fill
                circle.outlinePaint.apply {
                    color = accent
                    strokeWidth = 3f * view.resources.displayMetrics.density
                    style = Paint.Style.STROKE
                    isAntiAlias = true
                }
                view.overlayManager.tilesOverlay.setColorFilter(if (dark) TilesOverlay.INVERT_COLORS else null)
                view.invalidate()
            },
        )
        MapAttribution()
    }
}

/** "© OpenStreetMap contributors" on a themed chip at the bottom of the map. */
@Composable
internal fun BoxScope.MapAttribution() {
    val tokens = AppTheme.tokens
    val text = stringResource(R.string.integ_map_attribution)
    Text(
        text = text,
        style = tokens.typography.labelSmall,
        color = tokens.colors.onSurface,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(tokens.spacing.sm)
            .themedContainer(tokens.shapes.badge, tokens.colors.surface.copy(alpha = 0.85f), null, ShadowSpec.None)
            .padding(horizontal = tokens.spacing.sm, vertical = 2.dp),
    )
}

/**
 * A drawn stand-in for the map (screenshot tests, which have no network): a faint street grid,
 * the radius circle and the pin, in the theme's colours.
 */
@Composable
internal fun MapPlaceholder(target: MapTarget, @Suppress("UNUSED_PARAMETER") onTap: (Double, Double) -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val description = stringResource(R.string.integ_map_description)
    Box(
        modifier
            .themedContainer(AppTheme.shapes.small, colors.surfaceVariant, null, ShadowSpec.None)
            .semantics { contentDescription = description },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val grid = colors.outlineVariant.copy(alpha = 0.6f)
            val step = 36.dp.toPx()
            var x = step / 2
            while (x < size.width) {
                drawLine(grid, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                x += step
            }
            var y = step / 2
            while (y < size.height) {
                drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                y += step
            }
            drawLine(grid.copy(alpha = 1f), Offset(0f, size.height * 0.7f), Offset(size.width, size.height * 0.35f), strokeWidth = 6.dp.toPx())
            val radius = min(size.width, size.height) * (0.18f + 0.22f * (target.radiusMeters / 5_000f))
            val center = Offset(size.width / 2, size.height / 2)
            drawCircle(colors.primary.copy(alpha = 0.16f), radius, center)
            drawCircle(colors.primary, radius, center, style = Stroke(width = 3.dp.toPx()))
        }
        Icon(
            AppIcons.Location,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.align(Alignment.Center).padding(bottom = 32.dp).size(36.dp),
        )
        MapAttribution()
    }
}
