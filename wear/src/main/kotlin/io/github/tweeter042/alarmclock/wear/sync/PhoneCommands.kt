package io.github.tweeter042.alarmclock.wear.sync

import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearNapRequest
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearTimerAction
import io.github.tweeter042.alarmclock.shared.wear.WearTimerCommand
import io.github.tweeter042.alarmclock.shared.wear.WearToggleAlarm
import io.github.tweeter042.alarmclock.wear.WatchEngine

/** Result of a nap request from the watch. */
sealed interface NapResult {
    /** The phone set the nap: it rings on both (the watch also keeps a backup of it). */
    data class OnPhone(val minutes: Int) : NapResult

    /** The phone was out of reach (or does not sync with the watch): the watch rings by itself at [until]. */
    data class OnWatch(val minutes: Int, val until: Long) : NapResult
}

/**
 * The watch's requests to the phone (switch an alarm, nap, sync, open the app, a phone timer's
 * buttons), with the watch's fallbacks: switches are shown flipped at once (optimistic) and snap
 * back when the phone cannot be reached; a nap becomes a watch nap when the phone is away, and the
 * phone's nap is backed up on the watch.
 */
class PhoneCommands(private val engine: WatchEngine, private val phone: PhoneLink) {

    /** Returns false when no phone got the request (the switch snapped back). */
    suspend fun toggleAlarm(alarmId: Long, enabled: Boolean, fromTile: Boolean = false): Boolean {
        engine.setPendingToggle(alarmId, enabled, fromTile)
        val delivered = phone.send(WearPaths.MSG_TOGGLE_ALARM, WearCodec.encode(WearToggleAlarm.serializer(), WearToggleAlarm(alarmId, enabled)))
        if (!delivered) engine.clearPendingToggle(alarmId)
        engine.recordPhone(reachable = delivered, name = null)
        return delivered
    }

    /**
     * A nap of [minutes]: set on the phone, which rings it on both (never phone-only for a nap the
     * watch asked for) — and the watch keeps a backup that rings if the phone's ring does not reach
     * it ([WatchEngine.backUpPhoneNap]); with the phone away, a watch nap.
     *
     * With watch sync off on the phone (it removes its ALARMS item then; also a watch that never
     * synced) the phone would set the nap but never tell the watch that it rings or stops it, so
     * the backup would ring after the phone's ring every time: the nap is the watch's alone then,
     * and nothing is sent.
     */
    suspend fun nap(minutes: Int): NapResult {
        val length = minutes.coerceIn(1, WatchEngine.MAX_NAP_MINUTES)
        if (engine.current().alarms == null) return NapResult.OnWatch(length, engine.startLocalNap(length))
        val request = WearNapRequest(length, ringOnWatch = true)
        val delivered = phone.send(WearPaths.MSG_NAP, WearCodec.encode(WearNapRequest.serializer(), request))
        engine.recordPhone(reachable = delivered, name = null)
        if (delivered) {
            engine.backUpPhoneNap(length)
            return NapResult.OnPhone(length)
        }
        return NapResult.OnWatch(length, engine.startLocalNap(length))
    }

    /** Asks the phone to push everything again; false when it could not be reached. */
    suspend fun requestSync(): Boolean {
        engine.recordSyncRequest()
        val delivered = phone.send(WearPaths.MSG_REQUEST_SYNC, ByteArray(0))
        engine.recordPhone(reachable = delivered, name = null)
        return delivered
    }

    suspend fun openOnPhone(): Boolean = phone.openOnPhone()

    /**
     * A button for phone timer [timerId] ("On phone", its notification): the phone applies [action]
     * like its own timer screen and publishes the result. Returns false when no phone got it.
     */
    suspend fun phoneTimer(timerId: Long, action: WearTimerAction): Boolean {
        val command = WearTimerCommand(timerId, action, engine.now())
        val delivered = phone.send(WearPaths.MSG_TIMER_COMMAND, WearCodec.encode(WearTimerCommand.serializer(), command))
        engine.recordPhone(reachable = delivered, name = null)
        return delivered
    }

    /** Checks whether a phone with the app is in reach (and remembers its name). */
    suspend fun checkPhone(): Boolean {
        val phones = phone.phones()
        engine.recordPhone(reachable = phones.isNotEmpty(), name = phones.firstOrNull()?.name)
        return phones.isNotEmpty()
    }
}
