package io.github.tweeter042.alarmclock.feature.widgets.android

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.feature.widgets.glance.dayNightRes
import io.github.tweeter042.alarmclock.feature.widgets.glance.resolved
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestWidgetsApplication
import io.github.tweeter042.alarmclock.feature.widgets.theme.DynamicRole
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetColor
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetDarkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Material You (wallpaper) colours: looked up now for switches and pinned modes, by the launcher otherwise. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestWidgetsApplication::class)
class DynamicColorsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `roles are looked up from the wallpaper tonal palette`() {
        val light = context.getColor(android.R.color.system_accent1_600)
        val dark = context.getColor(android.R.color.system_accent1_200)
        assertEquals(WidgetColor.DayNight(light, dark), WidgetColor.Dynamic(DynamicRole.PRIMARY, WidgetDarkMode.SYSTEM).resolved(context))
        assertEquals(WidgetColor.Fixed(light), WidgetColor.Dynamic(DynamicRole.PRIMARY, WidgetDarkMode.LIGHT).resolved(context))
        assertEquals(WidgetColor.Fixed(dark), WidgetColor.Dynamic(DynamicRole.PRIMARY, WidgetDarkMode.DARK).resolved(context))
    }

    @Test
    fun `colours that are not dynamic stay as they are`() {
        val fixed = WidgetColor.Fixed(0xFF123456.toInt())
        val pair = WidgetColor.DayNight(0xFFFFFFFF.toInt(), 0xFF000000.toInt())
        assertSame(fixed, fixed.resolved(context))
        assertSame(pair, pair.resolved(context))
    }

    @Test
    fun `the module's light and dark resources match every role`() {
        val night = context.createConfigurationContext(
            Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
            },
        )
        for (role in DynamicRole.entries) {
            assertEquals(role.name, context.getColor(role.light), context.getColor(role.dayNightRes()))
            assertEquals(role.name, night.getColor(role.dark), night.getColor(role.dayNightRes()))
        }
    }
}
