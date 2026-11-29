package io.github.tweeter042.alarmclock.feature.sleep.ui

import androidx.compose.ui.graphics.Color
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppColors
import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class SleepColorsTest {

    private fun distance(a: Color, b: Color): Float {
        val dr = a.red - b.red
        val dg = a.green - b.green
        val db = a.blue - b.blue
        return sqrt(dr * dr + dg * dg + db * db)
    }

    private fun apart(a: Color, b: Color) = ColorContrast.ratio(a, b) >= 1.3f || distance(a, b) >= 0.25f

    @Test
    fun `sleep stages stay distinguishable and visible in every palette, light and dark`() {
        val problems = mutableListOf<String>()
        fun check(ok: Boolean, what: String) {
            if (!ok) problems += what
        }
        for (theme in ThemeCatalog.themes) {
            for (palette in theme.palettes) {
                val variants = buildList {
                    add(true to palette.dark)
                    if (theme.supportsLight) add(false to palette.light)
                }
                for ((dark, colors) in variants) {
                    val app = AppColors.fromPalette(colors, dark)
                    val chart = chartColors(app, app.surface)
                    val where = "${theme.id}/${palette.id}/${if (dark) "dark" else "light"}"
                    val stages = listOf("deep" to chart.deep, "light" to chart.light, "rem" to chart.rem, "awake" to chart.awake)
                    for (i in stages.indices) for (j in i + 1 until stages.size) {
                        check(apart(stages[i].second, stages[j].second), "$where: ${stages[i].first} vs ${stages[j].first}")
                    }
                    // The main bars and the deep stage are clearly visible on the card.
                    check(ColorContrast.ratio(chart.bar, app.surface) >= 3f, "$where: bars")
                    // Estimated bars differ from measured ones.
                    check(apart(chart.estimated, chart.bar), "$where: estimated")
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
