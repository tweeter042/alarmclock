package io.github.tweeter042.alarmclock.feature.widgets.screenshot

import android.app.Activity
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.glance.state.GlanceStateDefinition
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.feature.widgets.glance.ProvideWidgetTheme
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetTheme
import kotlinx.coroutines.runBlocking

internal const val OUT = "build/screenshots-out"

/** One widget of a screenshot board: its size on the home screen and its content. */
internal class WidgetShot(val caption: String, val size: DpSize, val content: @Composable () -> Unit)

/**
 * Renders Glance content the way a launcher does: the real Glance composition is translated to
 * RemoteViews ([GlanceAppWidget.compose]) and those are inflated ([android.widget.RemoteViews.apply]),
 * then laid out on a wallpaper-like backdrop and captured.
 */
internal object WidgetShots {

    fun render(context: Context, settings: AppSettings, shot: WidgetShot): View {
        val theme = WidgetTheme.from(settings.appearance, settings.accessibility)
        val widget = object : GlanceAppWidget() {
            override val sizeMode: SizeMode = SizeMode.Exact
            override val stateDefinition: GlanceStateDefinition<*>? = null
            override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
                ProvideWidgetTheme(theme) { shot.content() }
            }
        }
        val views = runBlocking { widget.compose(context, size = shot.size) }
        return views.apply(context, FrameLayout(context))
    }

    /** Lays out [shots] in a column on a backdrop in [activity] and captures it as [name].png. */
    fun board(activity: Activity, settings: AppSettings, name: String, shots: List<WidgetShot>, dark: Boolean) {
        val density = activity.resources.displayMetrics.density
        fun px(dp: Float) = (dp * density + 0.5f).toInt()
        val column = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16f), px(20f), px(16f), px(20f))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                if (dark) intArrayOf(0xFF1B2433.toInt(), 0xFF3A2C4A.toInt()) else intArrayOf(0xFF8FA6C4.toInt(), 0xFFD6B9A8.toInt()),
            )
        }
        for (shot in shots) {
            column.addView(
                TextView(activity).apply {
                    text = shot.caption
                    textSize = 11f
                    setTextColor(if (dark) 0xCCFFFFFF.toInt() else 0xDD1A1A1A.toInt())
                    setPadding(0, px(6f), 0, px(4f))
                },
            )
            column.addView(
                render(activity, settings, shot),
                LinearLayout.LayoutParams(px(shot.size.width.value), px(shot.size.height.value)).apply { gravity = Gravity.START },
            )
        }
        // A scroll view measures the column at its full height, however tall the board is.
        val root = android.widget.ScrollView(activity)
        root.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        activity.setContentView(root)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        column.captureRoboImage("$OUT/$name.png")
    }

    val TwoByOne = DpSize(150.dp, 64.dp)
    val FourByOne = DpSize(330.dp, 72.dp)
    val ThreeByTwo = DpSize(250.dp, 150.dp)
    val FourByTwo = DpSize(330.dp, 160.dp)
    val TwoByTwo = DpSize(160.dp, 160.dp)
    val FourByThree = DpSize(330.dp, 230.dp)
}
