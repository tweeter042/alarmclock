package io.github.tweeter042.alarmclock.feature.alarms.sound

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource

/** A persisted URI permission the app holds (`ContentResolver.getPersistedUriPermissions`). */
internal data class HeldGrant(
    val uri: String,
    val read: Boolean,
    val write: Boolean,
    /** When it was last taken (`UriPermission.getPersistedTime`). */
    val persistedAt: Long,
)

/** What [SoundGrants.plan] decided: grants to give back and grants to take again. */
internal data class GrantPlan(val release: List<HeldGrant>, val refresh: List<HeldGrant>)

/**
 * Which picked documents get a grant ([SoundGrants.admit]): [admitted] in order; the others were
 * left out because the playlist is full ([overPlaylist]) or the app holds as many grants as it
 * may ([overLimit]).
 */
internal data class Admission(val admitted: List<String>, val overPlaylist: Int, val overLimit: Int)

/**
 * The rules for the persisted read grants of the audio documents alarms play (pure; unit tested).
 *
 * Android keeps at most [SYSTEM_LIMIT] persisted URI grants per app and, when another one is
 * taken, silently drops the oldest — which may be the backup folder or the sound of an alarm
 * that then rings the fallback tone. So the app never takes a grant past [MAX_HELD], gives back
 * the grants of sounds nothing has used for [RELEASE_AFTER_MILLIS], and takes the grants still in
 * use again at least every [REFRESH_AFTER_MILLIS] (taking one again makes it the newest, so the
 * oldest are always unused ones).
 */
internal object SoundGrants {
    /** Android's limit of persisted URI grants per app. */
    const val SYSTEM_LIMIT = 512

    /** The sound picker takes no grant past this many in all: room for the backup folder and the like. */
    const val MAX_HELD = 500

    /** Songs in one playlist. */
    const val PLAYLIST_MAX = 100

    /**
     * A sound grant nothing uses is given back once it was last taken this long ago — not sooner:
     * an unsaved editor draft (kept across process death) may still hold a file picked for it.
     */
    const val RELEASE_AFTER_MILLIS: Long = 7L * 24 * 60 * 60 * 1000

    /** Grants in use are taken again when last taken longer ago than this. */
    const val REFRESH_AFTER_MILLIS: Long = 24L * 60 * 60 * 1000

    /** The documents [sound] plays: a file or a playlist's songs (a system sound needs no grant, but counts). */
    fun uris(sound: SoundConfig): Set<String> = when (val source = sound.source) {
        is SoundSource.LocalFile -> setOf(source.uri)
        is SoundSource.Playlist -> source.items.mapTo(HashSet()) { it.uri }
        is SoundSource.SystemRingtone -> setOf(source.uri)
        is SoundSource.BuiltIn, is SoundSource.Spotify -> emptySet()
    }.filterTo(HashSet()) { it.isNotBlank() }

    /**
     * Every document something stored or ringing may play: the saved [alarms], [templates] (the
     * alarm defaults, calendar and location rules) and the configuration snapshot of each ring the
     * engine holds (a snoozed ring plays the sound it started with, even if its alarm changed).
     */
    fun inUse(alarms: List<Alarm>, templates: List<Alarm>, rings: List<ActiveRing>): Set<String> =
        (alarms.asSequence() + templates.asSequence() + rings.asSequence().map { it.alarm })
            .flatMap { uris(it.sound) }
            .toHashSet()

    /**
     * What to do with the [held] grants at [now]. Given back: the alarm sounds' grants ([owned])
     * that are not [inUse] and were last taken at least [RELEASE_AFTER_MILLIS] ago. Taken again
     * (oldest first, so the newest are the ones in use) when last taken over
     * [REFRESH_AFTER_MILLIS] ago: the sounds in use and every grant another part of the app holds
     * (the backup folder). An unused sound taken more recently is left alone: it may belong to a
     * draft, and it is given back later if it stays unused.
     */
    fun plan(held: List<HeldGrant>, owned: Set<String>, inUse: Set<String>, now: Long): GrantPlan {
        val release = held.filter { it.uri in owned && it.uri !in inUse && now - it.persistedAt >= RELEASE_AFTER_MILLIS }
        val refresh = held
            .filter { (it.uri in inUse || it.uri !in owned) && now - it.persistedAt > REFRESH_AFTER_MILLIS }
            .sortedBy { it.persistedAt }
        return GrantPlan(release, refresh)
    }

    /**
     * Which of the [picked] documents join a playlist that has [current] (documents; [max] at
     * most): no duplicates, and no new grant past [MAX_HELD] — [held] is every document the app
     * holds a grant for (one held already costs nothing, e.g. a song another alarm plays).
     */
    fun admit(picked: List<String>, current: List<String>, held: Set<String>, max: Int = PLAYLIST_MAX): Admission {
        val seen = current.toHashSet()
        var room = max - current.size
        var grantRoom = MAX_HELD - held.size
        val admitted = ArrayList<String>()
        var overPlaylist = 0
        var overLimit = 0
        for (uri in picked) {
            if (!seen.add(uri)) continue
            when {
                room <= 0 -> overPlaylist++
                uri in held -> {
                    admitted += uri
                    room--
                }
                grantRoom <= 0 -> overLimit++
                else -> {
                    admitted += uri
                    room--
                    grantRoom--
                }
            }
        }
        return Admission(admitted, overPlaylist, overLimit)
    }
}
