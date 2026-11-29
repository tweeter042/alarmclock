package io.github.tweeter042.alarmclock.feature.connected.wear

import android.content.Context
import android.net.Uri
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** A DataClient item read back: the node that wrote it and its bytes (null = deleted). */
internal class WearDataItem(val path: String, val sourceNodeId: String, val data: ByteArray?)

/** The Wearable Data Layer as the bridge uses it (faked in tests). */
internal interface WearDataLayer {
    /** Reachable nodes that have the watch app (capability [WearPaths.CAPABILITY_WATCH]). */
    suspend fun watchNodes(): List<WearNode>

    /** Every connected node (a paired watch, with or without the app). */
    suspend fun connectedNodes(): List<WearNode>

    /** Writes a DataClient item (delivered after reconnecting, too). */
    suspend fun putData(path: String, data: ByteArray)

    suspend fun deleteData(path: String)

    suspend fun sendMessage(nodeId: String, path: String, data: ByteArray)

    /** Emits when the set of watches with the app changes (app installed, watch connected). */
    fun watchChanges(): Flow<Unit>

    /** The items at [path] written by any node (the watch's timers and stopwatch: catch-up after missed events). */
    suspend fun dataItems(path: String): List<WearDataItem> = emptyList()
}

/** Thrown when Google Play services has no Wearable API on this phone (no Wear OS companion). */
internal class WearUnavailableException(cause: Throwable? = null) : Exception("Wearable API unavailable", cause)

/** [WearDataLayer] on Google Play services (play-services-wearable). */
internal class GmsWearDataLayer(context: Context) : WearDataLayer {
    private val appContext = context.applicationContext ?: context
    private val capabilities by lazy { Wearable.getCapabilityClient(appContext) }
    private val nodesClient by lazy { Wearable.getNodeClient(appContext) }
    private val dataClient by lazy { Wearable.getDataClient(appContext) }
    private val messages by lazy { Wearable.getMessageClient(appContext) }

    override suspend fun watchNodes(): List<WearNode> = gms {
        capabilities.getCapability(WearPaths.CAPABILITY_WATCH, CapabilityClient.FILTER_REACHABLE).await().nodes.map { it.toWearNode() }
    }

    override suspend fun connectedNodes(): List<WearNode> = gms { nodesClient.connectedNodes.await().map { it.toWearNode() } }

    override suspend fun putData(path: String, data: ByteArray) {
        gms { dataClient.putDataItem(PutDataRequest.create(path).setData(data).setUrgent()).await() }
    }

    override suspend fun deleteData(path: String) {
        val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(path).build()
        gms { dataClient.deleteDataItems(uri, DataClient.FILTER_LITERAL).await() }
    }

    override suspend fun sendMessage(nodeId: String, path: String, data: ByteArray) {
        gms { messages.sendMessage(nodeId, path, data).await() }
    }

    override suspend fun dataItems(path: String): List<WearDataItem> = gms {
        val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).authority("*").path(path).build()
        val buffer = dataClient.getDataItems(uri, DataClient.FILTER_LITERAL).await()
        try {
            (0 until buffer.count).map { index ->
                // Frozen: the buffer's items are only valid until it is released.
                val item = buffer.get(index).freeze()
                WearDataItem(path, item.uri.host.orEmpty(), item.data)
            }
        } finally {
            buffer.release()
        }
    }

    override fun watchChanges(): Flow<Unit> = callbackFlow {
        val listener = CapabilityClient.OnCapabilityChangedListener { trySend(Unit) }
        val added = runCatching { capabilities.addListener(listener, WearPaths.CAPABILITY_WATCH).await() }.isSuccess
        awaitClose { if (added) runCatching { capabilities.removeListener(listener, WearPaths.CAPABILITY_WATCH) } }
    }

    private suspend fun <T> gms(block: suspend () -> T): T = try {
        block()
    } catch (e: ApiException) {
        if (e.statusCode == CommonStatusCodes.API_NOT_CONNECTED || e.statusCode == API_UNAVAILABLE) throw WearUnavailableException(e)
        throw e
    }

    private fun Node.toWearNode() = WearNode(id = id, displayName = displayName, nearby = isNearby)

    private companion object {
        /** ConnectionResult.API_UNAVAILABLE: the Wearable API is missing on this phone. */
        const val API_UNAVAILABLE = 17
    }
}
