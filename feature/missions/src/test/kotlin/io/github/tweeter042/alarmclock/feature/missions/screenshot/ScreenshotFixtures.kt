package io.github.tweeter042.alarmclock.feature.missions.screenshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSheetSurface
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.missions.platform.InkPoint
import io.github.tweeter042.alarmclock.feature.missions.support.FakePlatform
import io.github.tweeter042.alarmclock.feature.missions.support.MissionTestHost
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.HandwritingMissionState
import io.github.tweeter042.alarmclock.feature.missions.ui.runner.MissionEvents
import kotlin.math.PI
import kotlin.math.sin

internal const val OUT = "build/screenshots-out"

/** Renders [content] full screen in a theme (status/navigation bar insets like on the phone). */
internal fun capture(
    name: String,
    themeId: ThemeId,
    dark: Boolean,
    region: RegionSettings = RegionSettings(),
    platform: FakePlatform = FakePlatform(),
    graph: io.github.tweeter042.alarmclock.core.model.AppGraph = io.github.tweeter042.alarmclock.feature.missions.support.TestAppGraph(),
    insets: Boolean = true,
    content: @Composable () -> Unit,
) {
    captureRoboImage("$OUT/$name.png") {
        MissionTestHost(platform.platform, graph, themeId = themeId, dark = dark, region = region) {
            if (insets) {
                Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) { content() }
            } else {
                content()
            }
        }
    }
}

/**
 * A bottom sheet as `AppBottomSheet` shows it: its body drawn by [AppSheetSurface] ([title]
 * included) at the bottom of the dimmed screen. Robolectric draws the sheet's own window blank.
 */
internal fun captureSheet(
    name: String,
    themeId: ThemeId,
    dark: Boolean,
    title: @Composable () -> String?,
    region: RegionSettings = RegionSettings(),
    content: @Composable ColumnScope.() -> Unit,
) = capture(name, themeId, dark, region = region, insets = false) {
    Box(Modifier.fillMaxSize().background(AppTheme.colors.scrim), contentAlignment = Alignment.BottomCenter) {
        AppSheetSurface(title = title(), content = content)
    }
}

internal val NoEvents = MissionEvents(onInteraction = {}, onSolved = {}, onSwitchToMath = {})

internal val sampleCodes = listOf(
    RegisteredCode(id = 1, label = "Bathroom mirror", value = "WAKE-UP-7f3a91", format = 256),
    RegisteredCode(id = 2, label = "Coffee beans", value = "8851234567892", format = 32),
)

internal val sampleCodesThai = listOf(
    RegisteredCode(id = 1, label = "กระจกห้องน้ำ", value = "WAKE-UP-7f3a91", format = 256),
    RegisteredCode(id = 2, label = "ถุงกาแฟ", value = "8851234567892", format = 32),
)

internal val samplePhotos = listOf(
    PhotoTarget(id = 11, label = "Kettle", imagePath = "/photos/kettle.jpg", labels = mapOf("Kettle" to 0.92f, "Kitchen appliance" to 0.81f, "Small appliance" to 0.6f)),
    PhotoTarget(id = 12, label = "Bathroom sink", imagePath = "/photos/sink.jpg", labels = mapOf("Sink" to 0.9f, "Tap" to 0.84f, "Bathroom" to 0.7f)),
)

internal val samplePhotosThai = listOf(
    PhotoTarget(id = 11, label = "กาต้มน้ำ", imagePath = "/photos/kettle.jpg", labels = mapOf("Kettle" to 0.92f, "Kitchen appliance" to 0.81f)),
    PhotoTarget(id = 12, label = "อ่างล้างหน้า", imagePath = "/photos/sink.jpg", labels = mapOf("Sink" to 0.9f, "Tap" to 0.84f)),
)

internal val sampleMissions = listOf(
    MissionConfig(MissionType.MATH, MissionDifficulty.HARD, count = 3),
    MissionConfig(MissionType.BARCODE, targetIds = listOf(1)),
    MissionConfig(MissionType.HANDWRITING, MissionDifficulty.MEDIUM, count = 2, stylusOnly = true),
    MissionConfig(MissionType.STEPS, count = 40),
)

/** A warm, photo-like gradient standing in for a reference picture. */
internal fun samplePhoto(warm: Boolean = true): Bitmap {
    val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint().apply {
        shader = LinearGradient(
            0f, 0f, 192f, 192f,
            if (warm) 0xFFE8B98A.toInt() else 0xFF8FB8D8.toInt(),
            if (warm) 0xFF6B4A33.toInt() else 0xFF2F4F6B.toInt(),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, 192f, 192f, paint)
    paint.shader = null
    paint.color = 0xCCFFFFFF.toInt()
    canvas.drawCircle(96f, 104f, 46f, paint)
    return bitmap
}

/** Fake handwriting strokes, roughly the word "sun", on the writing line of a full-height canvas. */
internal fun HandwritingMissionState.scribble() {
    fun stroke(points: List<Pair<Float, Float>>) {
        points.forEachIndexed { i, (x, y) ->
            // Shifted down so the word sits on the writing line of a full-height canvas.
            val p = InkPoint(x, y + 660f, i * 12L)
            if (i == 0) start(p) else extend(p)
        }
        end()
    }
    // "s"
    stroke((0..28).map { i ->
        val t = i / 28f
        val x = 255f - 62f * sin(2 * PI * t).toFloat() + 20f * (t - 0.5f)
        val y = 150f + 175f * t
        x to y
    })
    // "u"
    stroke((0..30).map { i ->
        val t = i / 30f
        val x = 360f + 150f * t
        val y = 170f + 140f * sin(PI * t).toFloat()
        x to y
    } + listOf(510f to 175f, 512f to 320f))
    // "n"
    stroke(listOf(590f to 330f, 592f to 180f) + (0..24).map { i ->
        val t = i / 24f
        val x = 592f + 140f * t
        val y = 320f - 140f * sin(PI * t).toFloat()
        x to y
    })
}
