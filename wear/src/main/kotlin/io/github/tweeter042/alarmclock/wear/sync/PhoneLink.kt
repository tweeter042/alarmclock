package io.github.tweeter042.alarmclock.wear.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.UserManager
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.wear.WatchLog
import androidx.core.net.toUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** A phone with the Alarm Clock app in reach. */
data class PhoneNode(val id: String, val name: String)

/** A state item read back from the Data Layer. */
data class SyncedItem(val path: String, val data: ByteArray?)

/** The phone side of the Wearable Data Layer as the watch uses it (faked in tests). */
interface PhoneLink {
    /** Reachable phones that have the app (capability [WearPaths.CAPABILITY_PHONE]). */
    suspend fun phones(): List<PhoneNode>

    /** Sends a message to every reachable phone with the app; true when at least one got it. */
    suspend fun send(path: String, data: ByteArray): Boolean

    /** The phone's items currently in the Data Layer ([SYNCED_PATHS]; catch-up after missed events). */
    suspend fun syncedItems(): List<SyncedItem>

    /** Opens the phone app (needs the phone's "open" deep link); true when the phone was asked. */
    suspend fun openOnPhone(): Boolean

    /**
     * Writes one of the watch's own DataClient items (its timers and stopwatch for the phone; synced
     * when the phone is in reach). True when the Data Layer took it.
     */
    suspend fun putData(path: String, data: ByteArray): Boolean = false

    companion object {
        /** The phone's state items the watch reads. */
        val SYNCED_PATHS = listOf(WearPaths.ALARMS, WearPaths.APPEARANCE, WearPaths.PHONE_TIMERS, WearPaths.PHONE_STOPWATCH)
    }
}

/** [PhoneLink] on Google Play services (play-services-wearable). Every call is bounded and never throws. */
class GmsPhoneLink(context: Context) : PhoneLink {
    private val appContext = context.applicationContext ?: context
    private val capabilities by lazy { Wearable.getCapabilityClient(appContext) }
    private val messages by lazy { Wearable.getMessageClient(appContext) }
    private val data by lazy { Wearable.getDataClient(appContext) }

    override suspend fun phones(): List<PhoneNode> = bounded("Finding the phone", emptyList()) {
        capabilities.getCapability(WearPaths.CAPABILITY_PHONE, CapabilityClient.FILTER_REACHABLE).await()
            .nodes.map { PhoneNode(it.id, it.displayName) }
    }

    override suspend fun send(path: String, data: ByteArray): Boolean {
        val targets = phones()
        if (targets.isEmpty()) return false
        return coroutineScope {
            targets.map { node ->
                async { bounded("Message to the phone", false) { messages.sendMessage(node.id, path, data).await(); true } }
            }.awaitAll().any { it }
        }
    }

    override suspend fun syncedItems(): List<SyncedItem> = bounded("Reading synced items", emptyList()) {
        PhoneLink.SYNCED_PATHS.map { path ->
            val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).authority("*").path(path).build()
            val buffer = data.getDataItems(uri).await()
            val items: List<DataItem> = try {
                (0 until buffer.count).map { buffer.get(it).freeze() }
            } finally {
                buffer.release()
            }
            // Several phones could have written; the newest payload wins later (generatedAt).
            items.map { SyncedItem(path, it.data) }
        }.flatten()
    }

    override suspend fun putData(path: String, data: ByteArray): Boolean {
        // Play services is not there before the first unlock (Direct Boot): try again later.
        if (!unlocked()) return false
        return bounded("Publishing ${path.substringAfterLast('/')}", false) {
            this.data.putDataItem(PutDataRequest.create(path).setData(data).setUrgent()).await()
            true
        }
    }

    private fun unlocked(): Boolean = runCatching { appContext.getSystemService(UserManager::class.java)?.isUserUnlocked != false }.getOrDefault(true)

    override suspend fun openOnPhone(): Boolean {
        val phone = phones().firstOrNull() ?: return false
        return bounded("Opening the phone app", false) {
            val intent = Intent(Intent.ACTION_VIEW)
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .setData(OPEN_APP_URI.toUri())
            RemoteActivityHelper(appContext).startRemoteActivity(intent, phone.id).await()
            true
        }
    }

    private suspend fun <T> bounded(what: String, fallback: T, block: suspend () -> T): T = try {
        withTimeout(TIMEOUT_MILLIS) { block() }
    } catch (e: CancellationException) {
        // A timeout is a CancellationException too; only rethrow real cancellation.
        if (e is kotlinx.coroutines.TimeoutCancellationException) {
            WatchLog.sync.w("$what timed out")
            fallback
        } else {
            throw e
        }
    } catch (e: Exception) {
        WatchLog.sync.w("$what failed", e)
        fallback
    }

    companion object {
        const val TIMEOUT_MILLIS = 5_000L

        /** Deep link of the phone app's main screen (VIEW + BROWSABLE). */
        const val OPEN_APP_URI = "io.github.tweeter042.alarmclock://open"
    }
}
