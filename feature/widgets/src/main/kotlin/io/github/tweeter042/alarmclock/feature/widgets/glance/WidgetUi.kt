package io.github.tweeter042.alarmclock.feature.widgets.glance

import android.content.Context
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.LayoutRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProviders
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.layout.wrapContentSize
import androidx.glance.layout.wrapContentWidth
import androidx.glance.layout.fillMaxWidth
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetClockFont
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetColor
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetColors
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetDarkMode
import io.github.tweeter042.alarmclock.feature.widgets.theme.DynamicRole
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetFont
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetStyle
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetTheme
import androidx.glance.color.ColorProvider as dayNight
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/** The theme of the widget being composed (set by [ProvideWidgetTheme]). */
internal val LocalWidgetTheme = staticCompositionLocalOf { WidgetTheme.Default }

@Composable
internal fun ProvideWidgetTheme(theme: WidgetTheme, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalWidgetTheme provides theme, content = content)
}

internal val widgetTheme: WidgetTheme @Composable get() = LocalWidgetTheme.current
internal val widgetColors: WidgetColors @Composable get() = LocalWidgetTheme.current.colors
internal val widgetStyle: WidgetStyle @Composable get() = LocalWidgetTheme.current.style

/**
 * The colour as a Glance [ColorProvider]. The launcher picks from light/dark pairs; Material You
 * roles that follow the system come from Glance's default theme, which the launcher looks up.
 */
internal val WidgetColor.provider: ColorProvider
    @Composable get() = when (this) {
        is WidgetColor.Fixed -> ColorProvider(Color(argb))
        is WidgetColor.DayNight -> dayNight(day = Color(day), night = Color(night))
        is WidgetColor.Dynamic ->
            if (mode == WidgetDarkMode.SYSTEM) role.of(GlanceTheme.colors) else resolved(LocalContext.current).provider
    }

/**
 * The colour with any Material You role looked up now, in this process. Glance's Switch needs
 * colours like these (it rejects resource-backed ones).
 */
internal fun WidgetColor.resolved(context: Context): WidgetColor = when (this) {
    is WidgetColor.Fixed, is WidgetColor.DayNight -> this
    is WidgetColor.Dynamic -> when (mode) {
        WidgetDarkMode.SYSTEM -> WidgetColor.DayNight(context.getColor(role.light), context.getColor(role.dark))
        WidgetDarkMode.LIGHT -> WidgetColor.Fixed(context.getColor(role.light))
        WidgetDarkMode.DARK -> WidgetColor.Fixed(context.getColor(role.dark))
    }
}

/** Glance's default theme is the dynamic Material 3 one (this module never overrides it). */
private fun DynamicRole.of(colors: ColorProviders): ColorProvider = when (this) {
    DynamicRole.WIDGET_BACKGROUND -> colors.widgetBackground
    DynamicRole.SURFACE_VARIANT -> colors.surfaceVariant
    DynamicRole.ON_SURFACE -> colors.onSurface
    DynamicRole.ON_SURFACE_VARIANT -> colors.onSurfaceVariant
    DynamicRole.PRIMARY -> colors.primary
    DynamicRole.ON_PRIMARY -> colors.onPrimary
    DynamicRole.SECONDARY_CONTAINER -> colors.secondaryContainer
    DynamicRole.ON_SECONDARY_CONTAINER -> colors.onSecondaryContainer
    DynamicRole.TERTIARY -> colors.tertiary
    DynamicRole.ON_TERTIARY -> colors.onTertiary
    DynamicRole.OUTLINE -> colors.outline
}

/** The module's light/dark colour resource of the role (values / values-night). */
@ColorRes
internal fun DynamicRole.dayNightRes(): Int = when (this) {
    DynamicRole.WIDGET_BACKGROUND -> R.color.widget_dyn_widget_background
    DynamicRole.SURFACE_VARIANT -> R.color.widget_dyn_surface_variant
    DynamicRole.ON_SURFACE -> R.color.widget_dyn_on_surface
    DynamicRole.ON_SURFACE_VARIANT -> R.color.widget_dyn_on_surface_variant
    DynamicRole.PRIMARY -> R.color.widget_dyn_primary
    DynamicRole.ON_PRIMARY -> R.color.widget_dyn_on_primary
    DynamicRole.SECONDARY_CONTAINER -> R.color.widget_dyn_secondary_container
    DynamicRole.ON_SECONDARY_CONTAINER -> R.color.widget_dyn_on_secondary_container
    DynamicRole.TERTIARY -> R.color.widget_dyn_tertiary
    DynamicRole.ON_TERTIARY -> R.color.widget_dyn_on_tertiary
    DynamicRole.OUTLINE -> R.color.widget_dyn_outline
}

/** Sets a text colour on a view inside hand-made [RemoteViews] (TextClock, Chronometer, time text). */
internal fun RemoteViews.setTextColor(viewId: Int, color: WidgetColor, context: Context) {
    when (color) {
        is WidgetColor.Fixed -> setTextColor(viewId, color.argb)
        is WidgetColor.DayNight -> setColorInt(viewId, "setTextColor", color.day, color.night)
        is WidgetColor.Dynamic ->
            if (color.mode == WidgetDarkMode.SYSTEM) {
                // Looked up by the launcher, like Glance's own dynamic colours.
                setColorStateList(viewId, "setTextColor", color.role.dayNightRes())
            } else {
                setTextColor(viewId, color.resolved(context), context)
            }
    }
}

internal val WidgetFont.glance: FontFamily
    get() = when (this) {
        WidgetFont.SANS -> FontFamily.SansSerif
        WidgetFont.MONO -> FontFamily.Monospace
        WidgetFont.SERIF -> FontFamily.Serif
        else -> FontFamily(family)
    }

// --- Text --------------------------------------------------------------------------------------

internal enum class WidgetText(val size: Float) {
    /** Widget titles ("Next alarm"). */
    Title(14f),
    /** Primary lines (labels, row times). */
    Body(14f),
    /** Secondary lines (countdowns, repeat summaries). */
    Caption(12f),
    /** Small capital labels on buttons. */
    Button(13f),
}

/** Themed text: the design language's font, weight and label case. */
@Composable
internal fun WidgetLabel(
    text: String,
    kind: WidgetText,
    color: WidgetColor,
    modifier: GlanceModifier = GlanceModifier,
    maxLines: Int = 1,
    align: TextAlign? = null,
    bold: Boolean = false,
    /** Overrides the kind's text size. */
    sizeSp: Float? = null,
) {
    val style = widgetStyle
    val isTitle = kind == WidgetText.Title
    val family = if (isTitle) style.titleFont else style.font
    Text(
        text = style.shown(text, kind),
        modifier = modifier,
        maxLines = maxLines,
        style = TextStyle(
            color = color.provider,
            fontSize = (sizeSp ?: kind.size).sp,
            fontWeight = when {
                bold -> FontWeight.Bold
                isTitle && style.boldTitles -> FontWeight.Bold
                kind == WidgetText.Button || isTitle -> FontWeight.Medium
                else -> FontWeight.Normal
            },
            fontFamily = family.glance,
            textAlign = align,
        ),
    )
}

// --- Containers --------------------------------------------------------------------------------

/**
 * The widget's frame in the theme: background, corner radius, outline and (Brutal, Pixel, Retro
 * LCD) a solid offset shadow. Tapping anywhere runs [onClick]; [description] is what TalkBack
 * reads for the whole widget.
 */
@Composable
internal fun WidgetFrame(
    onClick: Action?,
    description: String?,
    padding: Dp = 14.dp,
    content: @Composable () -> Unit,
) {
    val colors = widgetColors
    val style = widgetStyle
    val radius = style.cornerRadius.dp
    val border = style.borderWidth.dp
    // Material You takes the launcher's widget radius, for every layer (an outline in high contrast too).
    fun GlanceModifier.corners(radius: Dp): GlanceModifier =
        if (style.systemCorners) cornerRadius(android.R.dimen.system_app_widget_background_radius) else cornerRadius(radius)
    var card = GlanceModifier.fillMaxSize().background(colors.background.provider).corners(maxOf(0.dp, radius - border))
    if (onClick != null) card = card.clickable(onClick)
    if (description != null) card = card.semantics { contentDescription = description }
    card = card.padding(padding)

    Box(GlanceModifier.fillMaxSize().appWidgetBackground()) {
        if (style.hasShadow) {
            Box(GlanceModifier.fillMaxSize().padding(start = style.shadowX.dp, top = style.shadowY.dp)) {
                Box(GlanceModifier.fillMaxSize().background(colors.shadow.provider).corners(radius)) {}
            }
        }
        Box(GlanceModifier.fillMaxSize().padding(end = style.shadowX.dp, bottom = style.shadowY.dp)) {
            if (border > 0.dp) {
                Box(GlanceModifier.fillMaxSize().background(colors.outline.provider).corners(radius).padding(border)) {
                    Box(card) { content() }
                }
            } else {
                Box(card) { content() }
            }
        }
    }
}

internal enum class ButtonKind { Primary, Tonal, Accent }

/**
 * A themed button: [icon] and/or [text] on the theme's control shape. Brutal, Pixel and Retro LCD
 * outline their buttons like the app does.
 */
@Composable
internal fun WidgetButton(
    text: String?,
    onClick: Action,
    modifier: GlanceModifier = GlanceModifier,
    @DrawableRes icon: Int? = null,
    kind: ButtonKind = ButtonKind.Tonal,
    description: String? = null,
    compact: Boolean = false,
    /** The button's colour fills all the width [modifier] gives it (grids, full-width buttons). */
    fillWidth: Boolean = false,
    /** Squeezes the button into a tight space (see [WidgetMeasure.buttonFit]). */
    fit: ButtonFit? = null,
) {
    val colors = widgetColors
    val style = widgetStyle
    val (fill, content) = when (kind) {
        ButtonKind.Primary -> colors.primary to colors.onPrimary
        ButtonKind.Tonal -> colors.tonal to colors.onTonal
        ButtonKind.Accent -> colors.accent to colors.onAccent
    }
    val radius = style.controlRadius.dp
    // Themes with hard shadows (Brutal, Pixel, Retro LCD) outline their controls too.
    val outlined = style.hasShadow
    val vertical = fit?.verticalPadding?.dp ?: if (compact) 8.dp else 10.dp
    // A button that fills its cell centres its text, so it needs little side padding.
    val horizontal = when {
        text == null -> if (compact) 8.dp else 10.dp
        fillWidth -> 4.dp
        compact -> 12.dp
        else -> 16.dp
    }
    val base = if (fillWidth) GlanceModifier.fillMaxWidth() else GlanceModifier
    val inner = base.background(fill.provider).cornerRadius(radius).padding(horizontal = horizontal, vertical = vertical)
    var outer = modifier.clickable(onClick)
    if (description != null) outer = outer.semantics { contentDescription = description }
    val body: @Composable () -> Unit = {
        Row(inner, verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
            if (icon != null) {
                Image(
                    provider = ImageProvider(icon),
                    contentDescription = null,
                    modifier = GlanceModifier.size(if (compact) 18.dp else 20.dp),
                    colorFilter = ColorFilter.tint(content.provider),
                )
            }
            if (icon != null && text != null) Spacer(GlanceModifier.width(6.dp))
            if (text != null) {
                val sizeSp = fit?.textSizeSp(LocalContext.current.widgetFontScale)
                WidgetLabel(text, WidgetText.Button, content, align = TextAlign.Center, sizeSp = sizeSp)
            }
        }
    }
    if (outlined) {
        Box(outer.background(colors.outline.provider).cornerRadius(radius).padding(maxOf(1.5f, style.borderWidth.coerceAtMost(2.5f)).dp), contentAlignment = Alignment.Center) {
            body()
        }
    } else {
        Box(outer, contentAlignment = Alignment.Center) { body() }
    }
}

/** A tinted icon. */
@Composable
internal fun WidgetIcon(@DrawableRes icon: Int, tint: WidgetColor, size: Dp = 20.dp, modifier: GlanceModifier = GlanceModifier) {
    Image(
        provider = ImageProvider(icon),
        contentDescription = null,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(tint.provider),
    )
}

// --- Times -------------------------------------------------------------------------------------

/**
 * An alarm time in the theme's clock font (Glance text can only use system fonts), sized by
 * [fit] whatever the font scale. Use [TimeFit] to find the size that fits.
 */
@Composable
internal fun TimeText(
    digits: String,
    color: WidgetColor,
    fit: TimeFitResult,
    modifier: GlanceModifier = GlanceModifier,
    font: WidgetClockFont = widgetTheme.spec.clockFont,
) {
    val context = LocalContext.current
    val views = RemoteViews(context.packageName, font.timeLayout()).apply {
        setTextViewText(R.id.widget_time, digits)
        setTextColor(R.id.widget_time, color, context)
        setTextViewTextSize(R.id.widget_time, TypedValue.COMPLEX_UNIT_DIP, fit.sizeDp)
    }
    // An explicit height: an AndroidRemoteViews frame otherwise takes its row's height.
    AndroidRemoteViews(views, modifier.wrapContentWidth().height(fit.heightDp.dp))
}

/** Live clock (TextClock): the launcher keeps it current, the app does not need to redraw it. */
@Composable
internal fun LiveClock(
    color: WidgetColor,
    fit: TimeFitResult,
    use24h: Boolean?,
    modifier: GlanceModifier = GlanceModifier,
    font: WidgetClockFont = widgetTheme.spec.clockFont,
) {
    val context = LocalContext.current
    val views = RemoteViews(context.packageName, font.textClockLayout()).apply {
        setTextColor(R.id.widget_textclock, color, context)
        setTextViewTextSize(R.id.widget_textclock, TypedValue.COMPLEX_UNIT_DIP, fit.sizeDp)
        when (use24h) {
            true -> {
                setCharSequence(R.id.widget_textclock, "setFormat12Hour", "HH:mm")
                setCharSequence(R.id.widget_textclock, "setFormat24Hour", "HH:mm")
            }
            false -> {
                setCharSequence(R.id.widget_textclock, "setFormat12Hour", "h:mm")
                setCharSequence(R.id.widget_textclock, "setFormat24Hour", "h:mm")
            }
            null -> Unit
        }
    }
    AndroidRemoteViews(views, modifier.wrapContentWidth().height(fit.heightDp.dp))
}

/** AM/PM after a big time, sitting on its baseline, in the size [fit] chose. */
@Composable
internal fun AmPmLabel(text: String, fit: TimeRowFit) {
    val fontScale = LocalContext.current.widgetFontScale
    WidgetLabel(
        text,
        WidgetText.Body,
        widgetColors.muted,
        modifier = GlanceModifier.padding(start = 4.dp, bottom = amPmLift(fit).dp),
        sizeSp = fit.amPmSp(fontScale),
    )
}

/** How far AM/PM sits above the bottom of the time so both share a baseline. */
internal fun amPmLift(fit: TimeRowFit): Float =
    // A label's own baseline sits about 0.29 of its size above its bottom.
    (fit.time.descentDp - AM_PM_DESCENT * fit.amPmDp).coerceAtLeast(0f)

private const val AM_PM_DESCENT = 0.29f

/** The size of a big time: text size, line height and how far the baseline sits above the bottom (dp). */
internal data class TimeFitResult(val sizeDp: Float, val heightDp: Float, val descentDp: Float)

/**
 * Font sizes for big times: measures the text in the clock font (in this process, with the same
 * bundled font file the widget layout uses) and returns the largest size that fits a box.
 */
internal object TimeFit {
    private data class Ratio(val width: Float, val height: Float, val descent: Float)

    private val cache = java.util.concurrent.ConcurrentHashMap<Pair<WidgetClockFont, String>, Ratio>()

    /** The largest size so that [text] fits [maxWidthDp] × [maxHeightDp] (between [minDp] and [maxDp]). */
    fun fit(
        context: android.content.Context,
        font: WidgetClockFont,
        text: String,
        maxWidthDp: Float,
        maxHeightDp: Float,
        minDp: Float = 12f,
        maxDp: Float = 160f,
    ): TimeFitResult {
        val ratio = cache.getOrPut(font to text) { measure(context, font, text) }
        val byWidth = if (ratio.width > 0f) maxWidthDp / ratio.width else maxDp
        val byHeight = if (ratio.height > 0f) maxHeightDp / ratio.height else maxDp
        val size = minOf(byWidth, byHeight, maxDp).coerceAtLeast(minDp)
        return TimeFitResult(sizeDp = size, heightDp = kotlin.math.ceil(size * ratio.height + 1f), descentDp = size * ratio.descent)
    }

    private fun measure(context: android.content.Context, font: WidgetClockFont, text: String): Ratio {
        val typeface = runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, font.fontRes()) }.getOrNull()
            ?: android.graphics.Typeface.DEFAULT
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = SAMPLE_PX
        }
        val metrics = paint.fontMetrics
        return Ratio(
            width = paint.measureText(text) / SAMPLE_PX,
            height = (metrics.descent - metrics.ascent) / SAMPLE_PX,
            descent = metrics.descent / SAMPLE_PX,
        )
    }

    private const val SAMPLE_PX = 100f
}

/** AM/PM next to [LiveClock] (empty with a 24-hour clock). */
@Composable
internal fun LiveAmPm(color: WidgetColor, use24h: Boolean?, sizeSp: Float, modifier: GlanceModifier = GlanceModifier) {
    val context = LocalContext.current
    val views = RemoteViews(context.packageName, R.layout.widget_textclock_ampm).apply {
        setTextColor(R.id.widget_textclock_ampm, color, context)
        setTextViewTextSize(R.id.widget_textclock_ampm, TypedValue.COMPLEX_UNIT_SP, sizeSp)
        when (use24h) {
            true -> {
                setCharSequence(R.id.widget_textclock_ampm, "setFormat12Hour", "")
                setCharSequence(R.id.widget_textclock_ampm, "setFormat24Hour", "")
            }
            false -> {
                setCharSequence(R.id.widget_textclock_ampm, "setFormat12Hour", "a")
                setCharSequence(R.id.widget_textclock_ampm, "setFormat24Hour", "a")
            }
            null -> Unit
        }
    }
    AndroidRemoteViews(views, modifier.wrapContentSize())
}

/** A timer's time left, counting down in the launcher (Chronometer). [base] is in elapsedRealtime. */
@Composable
internal fun CountdownChronometer(base: Long, running: Boolean, color: WidgetColor, sizeSp: Float, modifier: GlanceModifier = GlanceModifier) {
    val context = LocalContext.current
    val views = RemoteViews(context.packageName, R.layout.widget_chronometer).apply {
        setChronometer(R.id.widget_chronometer, base, null, running)
        setChronometerCountDown(R.id.widget_chronometer, true)
        setTextColor(R.id.widget_chronometer, color, context)
        setTextViewTextSize(R.id.widget_chronometer, TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }
    AndroidRemoteViews(views, modifier.wrapContentSize())
}

/** The bundled font file the widget layouts use for this clock font. */
internal fun WidgetClockFont.fontRes(): Int = when (this) {
    WidgetClockFont.INTER -> DsR.font.inter_300
    WidgetClockFont.SPACE_MONO -> DsR.font.space_mono_700
    WidgetClockFont.SHARE_TECH_MONO -> DsR.font.share_tech_mono_400
    WidgetClockFont.OSWALD -> DsR.font.oswald_500
    WidgetClockFont.PROMPT -> DsR.font.prompt_300
    WidgetClockFont.ANUPHAN -> DsR.font.anuphan_400
    WidgetClockFont.JETBRAINS_MONO -> DsR.font.jetbrains_mono_400
    WidgetClockFont.ORBITRON -> DsR.font.orbitron_400
    WidgetClockFont.DM_SERIF_DISPLAY -> DsR.font.dm_serif_display_400
    WidgetClockFont.PRESS_START_2P -> DsR.font.press_start_2p_400
    WidgetClockFont.PLAYFAIR_DISPLAY -> DsR.font.playfair_display_400
}

@LayoutRes
internal fun WidgetClockFont.timeLayout(): Int = when (this) {
    WidgetClockFont.INTER -> R.layout.widget_time_inter
    WidgetClockFont.SPACE_MONO -> R.layout.widget_time_space_mono
    WidgetClockFont.SHARE_TECH_MONO -> R.layout.widget_time_share_tech_mono
    WidgetClockFont.OSWALD -> R.layout.widget_time_oswald
    WidgetClockFont.PROMPT -> R.layout.widget_time_prompt
    WidgetClockFont.ANUPHAN -> R.layout.widget_time_anuphan
    WidgetClockFont.JETBRAINS_MONO -> R.layout.widget_time_jetbrains_mono
    WidgetClockFont.ORBITRON -> R.layout.widget_time_orbitron
    WidgetClockFont.DM_SERIF_DISPLAY -> R.layout.widget_time_dm_serif_display
    WidgetClockFont.PRESS_START_2P -> R.layout.widget_time_press_start_2p
    WidgetClockFont.PLAYFAIR_DISPLAY -> R.layout.widget_time_playfair_display
}

@LayoutRes
internal fun WidgetClockFont.textClockLayout(): Int = when (this) {
    WidgetClockFont.INTER -> R.layout.widget_textclock_inter
    WidgetClockFont.SPACE_MONO -> R.layout.widget_textclock_space_mono
    WidgetClockFont.SHARE_TECH_MONO -> R.layout.widget_textclock_share_tech_mono
    WidgetClockFont.OSWALD -> R.layout.widget_textclock_oswald
    WidgetClockFont.PROMPT -> R.layout.widget_textclock_prompt
    WidgetClockFont.ANUPHAN -> R.layout.widget_textclock_anuphan
    WidgetClockFont.JETBRAINS_MONO -> R.layout.widget_textclock_jetbrains_mono
    WidgetClockFont.ORBITRON -> R.layout.widget_textclock_orbitron
    WidgetClockFont.DM_SERIF_DISPLAY -> R.layout.widget_textclock_dm_serif_display
    WidgetClockFont.PRESS_START_2P -> R.layout.widget_textclock_press_start_2p
    WidgetClockFont.PLAYFAIR_DISPLAY -> R.layout.widget_textclock_playfair_display
}
