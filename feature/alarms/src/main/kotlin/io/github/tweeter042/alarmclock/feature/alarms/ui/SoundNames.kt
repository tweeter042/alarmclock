package io.github.tweeter042.alarmclock.feature.alarms.ui

import io.github.tweeter042.alarmclock.core.model.alarm.BuiltInTones
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.feature.alarms.R

/**
 * Names of what an alarm plays, in the language and numerals of [formatters]. Pure: the editor
 * (through [soundName] / [toneName]) and the S Pen hover card share it.
 */
internal class SoundNames(private val formatters: UiFormatters) {
    private val strings get() = formatters.strings

    /** A bundled tone's name; an unknown id (a tone removed in an update) names the default tone. */
    fun tone(toneId: String): String {
        val tone = BuiltInTones.byId(toneId) ?: BuiltInTones.byId(BuiltInTones.DEFAULT_ID)!!
        return if (strings.language == AppLanguage.THAI) tone.nameTh else tone.nameEn
    }

    /** What plays: tone, ringtone or file name, playlist size, Spotify title, or "Vibrate only". */
    fun of(sound: SoundConfig): String {
        if (sound.vibrateOnly) return strings.string(R.string.alarms_sound_vibrate_only)
        return when (val source = sound.source) {
            is SoundSource.BuiltIn -> tone(source.toneId)
            is SoundSource.SystemRingtone -> source.title.ifBlank { strings.string(R.string.alarms_picker_ringtones) }
            is SoundSource.LocalFile -> source.title.ifBlank { strings.string(R.string.alarms_picker_file) }
            is SoundSource.Playlist -> formatters.time.localize(
                strings.plural(
                    if (source.shuffle) R.plurals.alarms_sound_playlist_shuffled else R.plurals.alarms_sound_playlist,
                    source.items.size,
                    source.items.size,
                ),
            )
            is SoundSource.Spotify -> source.title.ifBlank { strings.string(R.string.alarms_spotify_title) }
        }
    }
}
