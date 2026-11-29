package io.github.tweeter042.alarmclock.core.alarm

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import io.github.tweeter042.alarmclock.core.alarm.ring.ToneResources
import io.github.tweeter042.alarmclock.core.model.alarm.BuiltInTones

/**
 * URIs of the tones bundled with core:alarm (`res/raw/tone_<id>.ogg`, one per [BuiltInTones] id),
 * for previews in the sound pickers and anything else that plays a built-in tone outside a ring:
 *
 * ```
 * val source = alarm.sound.source as SoundSource.BuiltIn
 * mediaPlayer.setDataSource(context, ToneUris.builtIn(context, source.toneId))
 * ```
 *
 * The URIs name the resource (`android.resource://<package>/raw/tone_<id>`), so they stay valid
 * across app updates; this module keeps every `tone_*` from resource shrinking
 * (`res/raw/engine_keep.xml`). Playable with MediaPlayer, ExoPlayer and Ringtone, also in Direct Boot.
 */
object ToneUris {

    /** Every bundled tone id: the alarm tones of [BuiltInTones.ALL] plus [BuiltInTones.SYSTEM_TONES]. */
    val ids: Set<String> get() = ToneResources.ids

    /** True if [toneId] is a bundled tone. */
    fun isBuiltIn(toneId: String): Boolean = toneId in ToneResources.ids

    /** The bundled tone [toneId]; an unknown id gives the fallback tone ([BuiltInTones.FALLBACK_ID]). */
    fun builtIn(context: Context, toneId: String): Uri =
        resourceUri(context, if (isBuiltIn(toneId)) toneId else BuiltInTones.FALLBACK_ID)

    /** The tone played when the configured sound cannot be ([BuiltInTones.FALLBACK_ID]). */
    fun fallback(context: Context): Uri = resourceUri(context, BuiltInTones.FALLBACK_ID)

    private fun resourceUri(context: Context, toneId: String): Uri = Uri.Builder()
        .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
        .authority(context.packageName)
        .appendPath("raw")
        .appendPath("tone_$toneId")
        .build()
}
