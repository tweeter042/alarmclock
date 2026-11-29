package io.github.tweeter042.alarmclock.feature.connected.smartthings.api

import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

/**
 * SmartThings endpoints. Overridable so tests can point the client at a fake server.
 *
 * NOTE: verified against the public SmartThings documentation as known when this was written;
 * the OAuth host in particular (auth-global) should be re-checked if sign-in stops working.
 */
internal data class SmartThingsEndpoints(
    val api: HttpUrl = "https://api.smartthings.com/v1/".toHttpUrl(),
    val authorize: HttpUrl = "https://api.smartthings.com/oauth/authorize".toHttpUrl(),
    val token: HttpUrl = "https://auth-global.api.smartthings.com/oauth/token".toHttpUrl(),
    /** Where personal access tokens are created. */
    val tokensPage: String = "https://account.smartthings.com/tokens",
)

/** The app's OkHttp client for SmartThings: short timeouts, an alarm must never wait on it. */
internal fun smartThingsHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .callTimeout(25, TimeUnit.SECONDS)
    .retryOnConnectionFailure(true)
    .build()

/** Enqueues the call and suspends until the response; cancelling the coroutine cancels the call. */
internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    enqueue(
        object : Callback {
            override fun onResponse(call: Call, response: Response) {
                continuation.resume(response) { _, value, _ -> value.close() }
            }

            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(SmartThingsException(SmartThingsException.Kind.NETWORK, cause = e))
            }
        },
    )
    continuation.invokeOnCancellation { runCatching { cancel() } }
}

/** A code from the OAuth redirect (or pasted by the user), with the redirect's `state` if known. */
internal data class AuthorizationInput(val code: String, val state: String?)

/** OAuth 2 "authorization code" helpers for SmartThings (pure). */
internal object SmartThingsOAuth {

    /** Read and control devices and scenes, read locations (for room names). */
    val SCOPES: List<String> = listOf("r:devices:*", "x:devices:*", "r:scenes:*", "x:scenes:*", "r:locations:*")

    /** Redirect URI handled by this app (OAuthRedirectActivity's intent filter). */
    const val APP_REDIRECT_URI = "io.github.tweeter042.alarmclock://smartthings-oauth"

    /** A page that just shows the redirect URL, for copying the code by hand. */
    const val MANUAL_REDIRECT_URI = "https://httpbin.org/get"

    /** A sign-in request expires after this long (the `state` is then rejected). */
    const val STATE_MAX_AGE_MILLIS: Long = 30 * 60_000L

    private val codePattern = Regex("^[A-Za-z0-9._~+/=-]{4,512}$")

    fun authorizeUrl(endpoints: SmartThingsEndpoints, clientId: String, redirectUri: String, state: String): String =
        endpoints.authorize.newBuilder()
            .addQueryParameter("client_id", clientId)
            .addQueryParameter("response_type", "code")
            .addQueryParameter("redirect_uri", redirectUri)
            .addQueryParameter("scope", SCOPES.joinToString(" "))
            .addQueryParameter("state", state)
            .build()
            .toString()

    /** Random, URL-safe `state` for one sign-in attempt. */
    fun newState(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(24).also(random::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    /**
     * The code from what the user pasted or what the redirect delivered: a full redirect URL
     * (`…?code=abc&state=xyz`, any scheme), a query string (`code=abc&state=xyz`) or the bare
     * code. Null if nothing usable is in [input] (including an OAuth `error=` redirect).
     */
    fun parseAuthorization(input: String): AuthorizationInput? {
        val text = input.trim()
        if (text.isEmpty()) return null
        val query = when {
            text.contains("://") -> runCatching { URI(text).rawQuery }.getOrNull()
                ?: text.substringAfter('?', "").substringBefore('#')
            text.contains("code=") -> text.substringAfter('?')
            else -> null
        }
        if (query == null) return text.takeIf { codePattern.matches(it) }?.let { AuthorizationInput(it, null) }
        val params = parseQuery(query)
        val code = params["code"]?.takeIf { codePattern.matches(it) } ?: return null
        return AuthorizationInput(code, params["state"]?.takeIf { it.isNotBlank() })
    }

    private fun parseQuery(query: String): Map<String, String> =
        query.split('&')
            .filter { it.isNotBlank() }
            .associate { part ->
                val name = part.substringBefore('=')
                val value = part.substringAfter('=', "")
                decode(name) to decode(value)
            }

    private fun decode(value: String): String = runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)

    /** True if [redirectUri] can be used with SmartThings (absolute, http(s) or an app scheme). */
    fun isValidRedirectUri(redirectUri: String): Boolean {
        val uri = runCatching { URI(redirectUri.trim()) }.getOrNull() ?: return false
        return uri.isAbsolute && !uri.scheme.isNullOrBlank() && (uri.host != null || uri.schemeSpecificPart.isNotBlank())
    }

    /** A personal access token as pasted: without spaces or a "Bearer " prefix. Null if unusable. */
    fun cleanPersonalToken(input: String): String? {
        val text = input.trim().removePrefix("Bearer ").removePrefix("bearer ").trim()
        return text.takeIf { it.length in 8..512 && it.none(Char::isWhitespace) && codePattern.matches(it) }
    }
}
