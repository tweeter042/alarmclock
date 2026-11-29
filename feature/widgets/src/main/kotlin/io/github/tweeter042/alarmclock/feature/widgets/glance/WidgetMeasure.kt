package io.github.tweeter042.alarmclock.feature.widgets.glance

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetClockFont
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetStyle
import java.text.DateFormatSymbols
import java.util.Locale
import kotlin.math.ceil

/** The font scale widgets lay out for: the user's font size, never below 100 %. */
internal val Context.widgetFontScale: Float get() = resources.configuration.fontScale.coerceAtLeast(1f)

/** [text] as the style shows it as [kind] text (title prefix, capital labels). */
internal fun WidgetStyle.shown(text: String, kind: WidgetText): String = when (kind) {
    WidgetText.Title -> title(label(text))
    WidgetText.Button -> label(text)
    else -> text
}

/** Sizes of a big time and the AM/PM after it (see [TimeRow]). */
internal data class TimeRowFit(val time: TimeFitResult, val amPmDp: Float) {
    /** The AM/PM text size in sp (the launcher multiplies sp by the font scale). */
    fun amPmSp(fontScale: Float): Float = amPmDp / fontScale
}

/**
 * How a button fits a tight space: its top and bottom padding and its text size (dp). The text
 * keeps the user's size while it fits, and never goes below its 100 % size.
 */
internal data class ButtonFit(val verticalPadding: Float, val textSizeDp: Float) {
    /** The text size in sp (the launcher multiplies sp by the font scale). */
    fun textSizeSp(fontScale: Float): Float = textSizeDp / fontScale
}

/**
 * What text and controls take at the user's font size, in dp, so a widget can choose what to show
 * before it is drawn: the launcher shows the views as they are and cannot reflow them. Text is
 * measured with the system font families widget text uses, in the theme's font and label case.
 */
internal class WidgetMeasure(private val context: Context, private val style: WidgetStyle) {

    /** The user's font scale (at least 1). */
    val fontScale: Float = context.widgetFontScale

    /** The size (dp) [kind] text is drawn at. */
    fun textSize(kind: WidgetText): Float = kind.size * fontScale

    /** The width of [text] shown as [kind] text. */
    fun textWidth(text: String, kind: WidgetText, sizeDp: Float = textSize(kind), bold: Boolean = false): Float {
        val shown = style.shown(text, kind)
        if (shown.isEmpty()) return 0f
        return paint(kind, sizeDp, bold).measureText(shown) / SCALE
    }

    /** The height of [lines] lines of [kind] text like [text] (Thai, for one, needs taller lines). */
    fun textHeight(kind: WidgetText, text: String = "", lines: Int = 1, sizeDp: Float = textSize(kind)): Float {
        if (lines <= 0) return 0f
        val sample = style.shown(text, kind).ifEmpty { "Ag" }
        val paint = paint(kind, sizeDp)
        val width = ceil(paint.measureText(sample)).toInt().coerceAtLeast(1) + 1
        val layout = StaticLayout.Builder.obtain(sample, 0, sample.length, paint, width)
            .setIncludePad(true)
            .setUseLineSpacingFromFallbacks(true)
            .setMaxLines(1)
            .build()
        return layout.height / SCALE * lines
    }

    /** The height of a [WidgetButton]. */
    fun buttonHeight(hasText: Boolean = true, compact: Boolean = true): Float {
        val vertical = if (compact) 8f else 10f
        val icon = if (compact) 18f else 20f
        val content = if (hasText) maxOf(icon, textHeight(WidgetText.Button, "Ag")) else icon
        return 2 * vertical + content + buttonOutline()
    }

    /** The width a [WidgetButton] needs to show [text] (null = icon only) without cutting it. */
    fun buttonWidth(text: String?, hasIcon: Boolean, compact: Boolean = true, fillWidth: Boolean = false): Float {
        val vertical = if (compact) 8f else 10f
        val horizontal = when {
            text == null -> vertical
            fillWidth -> 4f
            compact -> 12f
            else -> 16f
        }
        val icon = if (hasIcon) (if (compact) 18f else 20f) else 0f
        val gap = if (hasIcon && text != null) 6f else 0f
        val label = text?.let { textWidth(it, WidgetText.Button) } ?: 0f
        return 2 * horizontal + icon + gap + label + buttonOutline()
    }

    /**
     * Fits buttons showing [texts] into [maxWidth] × [maxHeight] each: less top and bottom padding
     * first, then smaller text.
     */
    fun buttonFit(texts: List<String>, maxWidth: Float, maxHeight: Float, hasIcon: Boolean = false, fillWidth: Boolean = true, compact: Boolean = true): ButtonFit {
        val full = textSize(WidgetText.Button)
        val normal = if (compact) 8f else 10f
        val horizontal = when {
            fillWidth -> 4f
            compact -> 12f
            else -> 16f
        }
        val icon = if (hasIcon) (if (compact) 18f else 20f) else 0f
        val fixedWidth = 2 * horizontal + (if (hasIcon) icon + 6f else 0f) + buttonOutline()
        // Text width and line height grow in proportion to the text size: measure them at 100 dp.
        val widthPerDp = (texts.maxOfOrNull { textWidth(it, WidgetText.Button, sizeDp = 100f) } ?: 0f) / 100f
        val heightPerDp = (texts.maxOfOrNull { textHeight(WidgetText.Button, it, sizeDp = 100f) } ?: 0f) / 100f
        val byWidth = if (widthPerDp > 0f) (maxWidth - fixedWidth) / widthPerDp else full
        val fits = listOf(normal, 4f, 2f).map { padding ->
            val byHeight = if (heightPerDp > 0f) (maxHeight - buttonOutline() - 2 * padding) / heightPerDp else full
            padding to minOf(full, byWidth, byHeight)
        }
        val best = fits.maxOf { it.second }
        // The roomiest padding that still gives the largest text.
        val (padding, size) = fits.first { it.second >= best - 0.5f }
        return ButtonFit(padding, size.coerceAtLeast(WidgetText.Button.size))
    }

    /** The smallest big time worth showing: never smaller than a caption scaled up a little. */
    fun minTime(base: Float = MIN_TIME_DP): Float = maxOf(base, TIME_OVER_CAPTION * textSize(WidgetText.Caption))

    /**
     * Fits [digits] in the clock font, with [amPm] after it, into [maxWidth] × [maxHeight]. AM/PM
     * has its usual size (14 sp, growing with the font size) unless that would be large next to a
     * small time: then it follows the time, down to its 100 % size.
     */
    fun fitTime(font: WidgetClockFont, digits: String, amPm: String?, maxWidth: Float, maxHeight: Float, maxDp: Float, minDp: Float = 12f): TimeRowFit {
        if (amPm.isNullOrEmpty()) return TimeRowFit(TimeFit.fit(context, font, digits, maxWidth, maxHeight, minDp, maxDp), 0f)
        var amPmDp = textSize(WidgetText.Body)
        var fit = TimeFit.fit(context, font, digits, maxWidth - amPmWidth(amPm, amPmDp), maxHeight, minDp, maxDp)
        val following = (fit.sizeDp * AM_PM_RATIO).coerceIn(WidgetText.Body.size, amPmDp)
        if (following < amPmDp) {
            amPmDp = following
            fit = TimeFit.fit(context, font, digits, maxWidth - amPmWidth(amPm, amPmDp), maxHeight, minDp, maxDp)
        }
        return TimeRowFit(fit, amPmDp)
    }

    /** The widest AM/PM marker a TextClock shows in the device's language. */
    fun systemAmPm(): String = DateFormatSymbols.getInstance(Locale.getDefault()).amPmStrings
        .maxByOrNull { textWidth(it, WidgetText.Body) } ?: "AM"

    private fun amPmWidth(amPm: String, sizeDp: Float): Float = AM_PM_GAP + textWidth(amPm, WidgetText.Body, sizeDp)

    private fun buttonOutline(): Float = if (style.hasShadow) 2 * maxOf(1.5f, style.borderWidth.coerceAtMost(2.5f)) else 0f

    private fun paint(kind: WidgetText, sizeDp: Float, bold: Boolean = false): TextPaint {
        val isTitle = kind == WidgetText.Title
        val family = (if (isTitle) style.titleFont else style.font).family
        val weight = when {
            bold || (isTitle && style.boldTitles) -> 700
            isTitle || kind == WidgetText.Button -> 500
            else -> 400
        }
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.create(family, Typeface.NORMAL), weight, false)
            textSize = sizeDp * SCALE
            // Off, so a line measures as tall as a TextView's (Thai included, through fallback
            // line spacing); a paint's default can be on, which adds about a third.
            isElegantTextHeight = false
        }
    }

    companion object {
        /** Measures at 10× so rounding to whole pixels does not matter. */
        private const val SCALE = 10f
        private const val MIN_TIME_DP = 18f
        private const val TIME_OVER_CAPTION = 1.3f
        private const val AM_PM_RATIO = 0.42f
        private const val AM_PM_GAP = 4f
    }
}
