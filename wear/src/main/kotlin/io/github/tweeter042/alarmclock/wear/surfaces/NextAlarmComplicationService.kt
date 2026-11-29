package io.github.tweeter042.alarmclock.wear.surfaces

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ui.WearMainActivity
import io.github.tweeter042.alarmclock.wear.ui.format.WatchFormats
import io.github.tweeter042.alarmclock.wear.ui.theme.WatchLocale
import io.github.tweeter042.alarmclock.wear.watchGraph
import java.time.ZoneId

/**
 * Complication "Next alarm": SHORT_TEXT "06:30" (12 h: "6:30" + "AM"), LONG_TEXT "06:30 Work".
 * Tapping it opens the app. Pushed by Surfaces when the next alarm, the day (the long text's
 * "Today" / "Tomorrow": DayChangeReceiver at local midnight) or the time zone changes; no polling.
 */
class NextAlarmComplicationService : SuspendingComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val graph = watchGraph()
        return data(request.complicationType, graph.store.current(), graph.clock.now())
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val preview = WatchState()
        return data(type, preview, System.currentTimeMillis(), previewText = true)
    }

    private fun data(type: ComplicationType, state: WatchState, now: Long, previewText: Boolean = false): ComplicationData? {
        val context = WatchLocale.localized(this, state.language)
        val texts = ResourceSurfaceTexts(context, state.language)
        val content = if (previewText) {
            val time = WatchFormats.clock(PREVIEW_HOUR, 30, state.use24h, texts.amPm)
            val long = "${time.full} ${texts.kindTitle(RingKind.ALARM)}"
            ComplicationContent(time.time, time.marker, long, null, texts.complicationDescription(long), hasAlarm = true)
        } else {
            ComplicationContent.build(state, now, ZoneId.systemDefault(), texts)
        }
        val icon = MonochromaticImage.Builder(Icon.createWithResource(this, if (content.hasAlarm) R.drawable.wear_ic_alarm else R.drawable.wear_ic_alarm_off)).build()
        val description = PlainComplicationText.Builder(content.description).build()
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(PlainComplicationText.Builder(content.shortText).build(), description)
                .apply { content.shortTitle?.let { setTitle(PlainComplicationText.Builder(it).build()) } }
                .setMonochromaticImage(icon)
                .setTapAction(openApp())
                .build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(PlainComplicationText.Builder(content.longText).build(), description)
                .apply { content.longTitle?.let { setTitle(PlainComplicationText.Builder(it).build()) } }
                .setMonochromaticImage(icon)
                .setTapAction(openApp())
                .build()
            else -> null
        }
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this,
        REQUEST_OPEN,
        Intent(this, WearMainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val REQUEST_OPEN = 71
        const val PREVIEW_HOUR = 6
    }
}
