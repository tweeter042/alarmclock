package io.github.tweeter042.alarmclock.feature.integrations.common

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** A downloaded document. */
internal class HttpBody(val bytes: ByteArray, val contentType: String?) {
    fun text(): String = String(bytes, Charsets.UTF_8)
}

/**
 * GET requests used by the integrations (Open-Meteo, news feeds). Failures are
 * [IntegrationException]s: [OfflineException] for transport errors, [ServerException] for HTTP
 * errors, [ParseException] for bodies larger than [maxBytes].
 */
internal fun interface HttpFetcher {
    suspend fun get(url: String, accept: String?, maxBytes: Long): HttpBody
}

internal suspend fun HttpFetcher.get(url: String, accept: String? = null): HttpBody = get(url, accept, DEFAULT_MAX_BYTES)

internal const val DEFAULT_MAX_BYTES: Long = 2L * 1024 * 1024

/** One shared client per process: bounded timeouts so nothing can hang an alarm or a screen. */
internal object IntegrationsHttp {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}

/** [HttpFetcher] on OkHttp; cancelling the coroutine cancels the call. */
internal class OkHttpFetcher(
    private val userAgent: String,
    private val client: OkHttpClient = IntegrationsHttp.client,
) : HttpFetcher {

    override suspend fun get(url: String, accept: String?, maxBytes: Long): HttpBody {
        val request = try {
            Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .apply { if (accept != null) header("Accept", accept) }
                .get()
                .build()
        } catch (e: IllegalArgumentException) {
            throw ParseException(e)
        }
        return suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(OfflineException(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching { response.use { read(it, maxBytes) } }
                    if (!cont.isActive) return
                    result.fold(
                        onSuccess = { cont.resume(it) },
                        onFailure = { cont.resumeWithException(if (it is IntegrationException) it else OfflineException(it)) },
                    )
                }
            })
        }
    }

    private fun read(response: Response, maxBytes: Long): HttpBody {
        if (!response.isSuccessful) throw ServerException(response.code)
        val body = response.body
        val length = body.contentLength()
        if (length > maxBytes) throw ParseException()
        val source = body.source()
        if (source.request(maxBytes + 1)) throw ParseException()
        return HttpBody(source.buffer.readByteArray(), body.contentType()?.toString())
    }
}
