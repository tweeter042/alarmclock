package io.github.tweeter042.alarmclock.feature.connected.smartthings.api

import io.github.tweeter042.alarmclock.core.model.repository.SecretStore
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsAuthMode
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Bearer tokens for the SmartThings API.
 *
 * - PERSONAL_TOKEN: the pasted personal access token, used as is (a 401 cannot be fixed here;
 *   new personal tokens may expire 24 hours after they were created).
 * - OAUTH: an access token from the authorization-code flow, refreshed with the refresh token
 *   (HTTP basic auth with the client id and secret) shortly before it expires and after a 401.
 *   SmartThings rotates refresh tokens, so refreshes are serialized and the newest pair is stored
 *   at once.
 *
 * Tokens and the client secret are kept in [SecretStore]; the expiry, mode, client id and redirect
 * URI in the settings.
 */
internal class SmartThingsAuth(
    private val settings: SettingsRepository,
    private val secrets: SecretStore,
    private val http: OkHttpClient,
    private val endpoints: SmartThingsEndpoints,
    private val clock: () -> Long,
) {
    private val refreshLock = Mutex()

    /** A token for the next request. OAuth tokens that expire within [REFRESH_MARGIN_MILLIS] are refreshed first. */
    suspend fun accessToken(): String {
        val st = settings.current().smartThings
        val token = secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN)
        return when (st.authMode) {
            SmartThingsAuthMode.PERSONAL_TOKEN -> token ?: throw SmartThingsException(Kind.NOT_CONFIGURED)
            SmartThingsAuthMode.OAUTH -> {
                val expiresAt = st.accessTokenExpiresAt
                if (token != null && (expiresAt == null || expiresAt - clock() > REFRESH_MARGIN_MILLIS)) token else refresh(stale = token)
            }
        }
    }

    /**
     * After the API answered 401 to [rejected]: a fresh token to retry with (OAuth), or null when
     * nothing can be done (personal token).
     */
    suspend fun afterUnauthorized(rejected: String): String? =
        if (settings.current().smartThings.authMode == SmartThingsAuthMode.OAUTH) refresh(stale = rejected) else null

    /** Exchanges an authorization [code] for tokens and stores them (switches to OAuth). */
    suspend fun exchangeCode(code: String) {
        val st = settings.current().smartThings
        val clientId = st.oauthClientId.trim()
        val redirectUri = st.oauthRedirectUri.trim()
        val secret = secrets.get(SecretStore.SMARTTHINGS_CLIENT_SECRET)
        if (clientId.isEmpty() || redirectUri.isEmpty() || secret.isNullOrEmpty()) throw SmartThingsException(Kind.MISSING_CLIENT)
        refreshLock.withLock {
            val response = tokenRequest(
                clientId,
                secret,
                FormBody.Builder()
                    .add("grant_type", "authorization_code")
                    .add("code", code)
                    .add("redirect_uri", redirectUri)
                    .add("client_id", clientId)
                    .build(),
                invalidGrant = Kind.INVALID_INPUT,
            )
            store(response, previousRefresh = null)
        }
    }

    /** Refreshes now (also used by the periodic keep-alive). Returns the new access token. */
    suspend fun refreshNow(): String = refresh(stale = secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN))

    private suspend fun refresh(stale: String?): String = refreshLock.withLock {
        // Another request may have refreshed while this one waited for the lock.
        val current = secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN)
        val st = settings.current().smartThings
        val expiresAt = st.accessTokenExpiresAt
        if (current != null && current != stale && (expiresAt == null || expiresAt - clock() > REFRESH_MARGIN_MILLIS)) {
            return@withLock current
        }
        val refreshToken = secrets.get(SecretStore.SMARTTHINGS_REFRESH_TOKEN)
            ?: throw SmartThingsException(if (current == null) Kind.NOT_CONFIGURED else Kind.AUTH_EXPIRED)
        val clientId = st.oauthClientId.trim()
        val secret = secrets.get(SecretStore.SMARTTHINGS_CLIENT_SECRET)
        if (clientId.isEmpty() || secret.isNullOrEmpty()) throw SmartThingsException(Kind.MISSING_CLIENT)
        val response = tokenRequest(
            clientId,
            secret,
            FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", refreshToken)
                .add("client_id", clientId)
                .build(),
            invalidGrant = Kind.AUTH_EXPIRED,
        )
        store(response, previousRefresh = refreshToken)
        ConnLog.i(ConnLog.SMART_THINGS, "Access token refreshed")
        response.accessToken
    }

    private suspend fun tokenRequest(clientId: String, secret: String, form: FormBody, invalidGrant: Kind): StTokenResponse {
        val request = Request.Builder()
            .url(endpoints.token)
            .header("Authorization", Credentials.basic(clientId, secret))
            .header("Accept", "application/json")
            .post(form)
            .build()
        return withContext(Dispatchers.IO) {
            http.newCall(request).await().use { response ->
                val body = response.body.string()
                when {
                    response.isSuccessful -> SmartThingsJson.token(body)
                    response.code in 400..499 -> {
                        val error = SmartThingsJson.oauthError(body)
                        throw SmartThingsException(
                            when (error) {
                                "invalid_grant" -> invalidGrant
                                "invalid_client", "unauthorized_client" -> Kind.MISSING_CLIENT
                                else -> if (response.code == 401) Kind.MISSING_CLIENT else invalidGrant
                            },
                            response.code,
                        )
                    }
                    else -> throw SmartThingsException(SmartThingsException.kindForStatus(response.code), response.code)
                }
            }
        }
    }

    private suspend fun store(response: StTokenResponse, previousRefresh: String?) {
        val expiresAt = response.expiresIn?.takeIf { it > 0 }?.let { clock() + it * 1_000L }
        secrets.put(SecretStore.SMARTTHINGS_ACCESS_TOKEN, response.accessToken)
        secrets.put(SecretStore.SMARTTHINGS_REFRESH_TOKEN, response.refreshToken ?: previousRefresh)
        settings.update { s ->
            s.copy(
                smartThings = s.smartThings.copy(
                    enabled = true,
                    authMode = SmartThingsAuthMode.OAUTH,
                    accessTokenExpiresAt = expiresAt,
                ),
            )
        }
    }

    companion object {
        /** Refresh OAuth tokens this long before they expire. */
        const val REFRESH_MARGIN_MILLIS: Long = 5 * 60_000L
    }
}
