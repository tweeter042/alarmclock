package io.github.tweeter042.alarmclock.feature.connected.smartthings.api

import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * The SmartThings REST calls the app makes (https://api.smartthings.com/v1):
 *
 * - `GET /devices` (paged), `GET /locations`, `GET /locations/{id}/rooms`, `GET /scenes` (paged)
 * - `GET /devices/{id}/status` (whether a light is on, and how bright)
 * - `POST /scenes/{id}/execute`
 * - `POST /devices/{id}/commands` with `{"commands":[{"component":"main","capability":"switch","command":"on"}]}`
 *
 * Every request carries `Authorization: Bearer <token>` from [SmartThingsAuth]; a 401 is retried
 * once with a refreshed token (OAuth only). Failures throw [SmartThingsException].
 */
internal class SmartThingsApi(
    private val http: OkHttpClient,
    private val auth: SmartThingsAuth,
    private val endpoints: SmartThingsEndpoints = SmartThingsEndpoints(),
) {

    suspend fun devices(): List<StDevice> = list("devices", SmartThingsJson::devicesPage)

    suspend fun locations(): List<StLocation> = list("locations", SmartThingsJson::locationsPage)

    suspend fun rooms(locationId: String): List<StRoom> = list("locations/${segment(locationId)}/rooms", SmartThingsJson::roomsPage)

    suspend fun scenes(): List<StScene> = list("scenes", SmartThingsJson::scenesPage)

    suspend fun executeScene(sceneId: String) {
        send(url("scenes/${segment(sceneId)}/execute"), post = EMPTY_JSON)
    }

    /** The device's current attributes, every component (`GET /devices/{id}/status`); see [SmartThingsJson.lightReading]. */
    suspend fun deviceStatus(deviceId: String): String = send(url("devices/${segment(deviceId)}/status"), post = null)

    suspend fun sendCommands(deviceId: String, commands: List<JsonObject>) {
        send(url("devices/${segment(deviceId)}/commands"), post = SmartThingsCommands.body(commands))
    }

    /** Follows `_links.next` (same host only, so the token never leaves SmartThings). */
    private suspend fun <T> list(path: String, parse: (String) -> StPage<T>): List<T> {
        val result = ArrayList<T>()
        var next: HttpUrl? = url(path)
        var pages = 0
        while (next != null && pages < MAX_PAGES) {
            val page = parse(send(next, post = null))
            result += page.items
            pages++
            next = page.links?.next?.href?.toHttpUrlOrNull()?.takeIf { it.host == endpoints.api.host && it.isHttps }
        }
        return result
    }

    private fun url(path: String): HttpUrl = endpoints.api.resolve(path) ?: throw SmartThingsException(Kind.INVALID_INPUT)

    /** Ids are opaque: keep them inside one path segment. */
    private fun segment(id: String): String {
        if (id.isBlank() || id.any { it == '/' || it == '?' || it == '#' || it.isWhitespace() }) throw SmartThingsException(Kind.INVALID_INPUT)
        return id
    }

    private suspend fun send(url: HttpUrl, post: String?): String {
        val token = auth.accessToken()
        val first = execute(url, post, token)
        if (first.code != 401) return first.bodyOrThrow()
        val retryWith = auth.afterUnauthorized(token) ?: throw SmartThingsException(Kind.UNAUTHORIZED, 401)
        return execute(url, post, retryWith).bodyOrThrow()
    }

    private class Answer(val code: Int, val body: String) {
        fun bodyOrThrow(): String = if (code in 200..299) body else throw SmartThingsException(SmartThingsException.kindForStatus(code), code)
    }

    private suspend fun execute(url: HttpUrl, post: String?, token: String): Answer {
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.smartthings+json;v=1")
        if (post != null) builder.post(post.toRequestBody(JSON))
        val request = builder.build()
        return withContext(Dispatchers.IO) {
            http.newCall(request).await().use { response -> Answer(response.code, response.body.string()) }
        }
    }

    private companion object {
        const val MAX_PAGES = 20
        const val EMPTY_JSON = "{}"
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
