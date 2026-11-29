package io.github.tweeter042.alarmclock.feature.connected.smartthings

import io.github.tweeter042.alarmclock.core.model.repository.SecretStore
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsAuthMode
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsSettings
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsApi
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsAuth
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsCommands
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsEndpoints
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSecretStore
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSmartThingsServer
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSmartThingsServer.Companion.ok
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSmartThingsServer.FakeResponse
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.Credentials
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.URLDecoder

/**
 * Token handling against a fake SmartThings server (an OkHttp interceptor): bearer headers,
 * refresh before expiry and after a 401 (basic auth, form body), refresh-token rotation, one
 * refresh for concurrent 401s, expired sign-ins, the authorization-code exchange and paging.
 */
class SmartThingsAuthTest {

    private val now = 1_800_000_000_000L
    private val endpoints = SmartThingsEndpoints()

    private fun oauthSettings(expiresAt: Long?) = FakeSettingsRepository(
        AppSettings(
            smartThings = SmartThingsSettings(
                enabled = true,
                authMode = SmartThingsAuthMode.OAUTH,
                oauthClientId = "client-1",
                oauthRedirectUri = "io.github.tweeter042.alarmclock://smartthings-oauth",
                accessTokenExpiresAt = expiresAt,
            ),
        ),
    )

    private fun oauthSecrets() = FakeSecretStore(
        mapOf(
            SecretStore.SMARTTHINGS_ACCESS_TOKEN to "old-access",
            SecretStore.SMARTTHINGS_REFRESH_TOKEN to "old-refresh",
            SecretStore.SMARTTHINGS_CLIENT_SECRET to "secret-1",
        ),
    )

    private class Setup(val server: FakeSmartThingsServer, val auth: SmartThingsAuth, val api: SmartThingsApi)

    private fun setup(settings: FakeSettingsRepository, secrets: FakeSecretStore, handler: (FakeSmartThingsServer.RecordedRequest) -> FakeResponse): Setup {
        val server = FakeSmartThingsServer(handler)
        val client = server.client()
        val auth = SmartThingsAuth(settings, secrets, client, endpoints) { now }
        return Setup(server, auth, SmartThingsApi(client, auth, endpoints))
    }

    private fun form(body: String): Map<String, String> = body.split('&').associate {
        URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
    }

    private fun isToken(r: FakeSmartThingsServer.RecordedRequest) = r.url.startsWith("https://auth-global.api.smartthings.com/oauth/token")

    @Test
    fun `personal token is sent as bearer and a 401 is reported without any refresh`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true)))
        val secrets = FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat-123"))
        val s = setup(settings, secrets) { FakeResponse(401, """{"error":"unauthorized"}""") }
        try {
            s.api.locations()
            fail("expected a 401")
        } catch (e: SmartThingsException) {
            assertEquals(SmartThingsException.Kind.UNAUTHORIZED, e.kind)
            assertEquals(401, e.httpCode)
        }
        assertEquals(1, s.server.requests.size)
        assertEquals("Bearer pat-123", s.server.requests.single().headers["Authorization"])
    }

    @Test
    fun `no token at all is not configured and nothing is sent`() = runBlocking {
        val s = setup(FakeSettingsRepository(), FakeSecretStore()) { ok() }
        try {
            s.api.scenes()
            fail("expected NOT_CONFIGURED")
        } catch (e: SmartThingsException) {
            assertEquals(SmartThingsException.Kind.NOT_CONFIGURED, e.kind)
        }
        assertTrue(s.server.requests.isEmpty())
    }

    @Test
    fun `an OAuth token that expires soon is refreshed before the request, with basic auth`() = runBlocking {
        val settings = oauthSettings(expiresAt = now + 60_000L)
        val secrets = oauthSecrets()
        val s = setup(settings, secrets) { r -> if (isToken(r)) ok(Fixtures.TOKEN) else ok(Fixtures.LOCATIONS) }

        val locations = s.api.locations()

        assertEquals(listOf("Home"), locations.map { it.name })
        val token = s.server.requests[0]
        assertTrue(isToken(token))
        assertEquals(Credentials.basic("client-1", "secret-1"), token.headers["Authorization"])
        assertEquals(mapOf("grant_type" to "refresh_token", "refresh_token" to "old-refresh", "client_id" to "client-1"), form(token.body))
        assertEquals("Bearer new-access", s.server.requests[1].headers["Authorization"])
        // Rotated tokens and the new expiry are stored at once.
        assertEquals("new-access", secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN))
        assertEquals("new-refresh", secrets.get(SecretStore.SMARTTHINGS_REFRESH_TOKEN))
        assertEquals(now + 86_399_000L, settings.current().smartThings.accessTokenExpiresAt)
    }

    @Test
    fun `a valid OAuth token is used without refreshing`() = runBlocking {
        val s = setup(oauthSettings(expiresAt = now + 3_600_000L), oauthSecrets()) { ok(Fixtures.LOCATIONS) }
        s.api.locations()
        assertEquals(1, s.server.requests.size)
        assertEquals("Bearer old-access", s.server.requests.single().headers["Authorization"])
    }

    @Test
    fun `a 401 with OAuth refreshes once and retries with the new token`() = runBlocking {
        val secrets = oauthSecrets()
        val s = setup(oauthSettings(expiresAt = now + 3_600_000L), secrets) { r ->
            when {
                isToken(r) -> ok(Fixtures.TOKEN)
                r.headers["Authorization"] == "Bearer old-access" -> FakeResponse(401)
                else -> ok(Fixtures.SCENES)
            }
        }
        val scenes = s.api.scenes()
        assertEquals(3, scenes.size)
        assertEquals(listOf("/v1/scenes", "/oauth/token", "/v1/scenes"), s.server.requests.map { it.path })
        assertEquals("new-refresh", secrets.get(SecretStore.SMARTTHINGS_REFRESH_TOKEN))
    }

    @Test
    fun `concurrent 401s share one refresh (rotated refresh tokens must not be used twice)`() = runBlocking {
        val s = setup(oauthSettings(expiresAt = now + 3_600_000L), oauthSecrets()) { r ->
            when {
                isToken(r) -> ok(Fixtures.TOKEN)
                r.headers["Authorization"] == "Bearer old-access" -> FakeResponse(401)
                else -> ok("""{"items":[]}""")
            }
        }
        listOf(async { s.api.scenes() }, async { s.api.devices() }, async { s.api.locations() }).awaitAll()
        assertEquals(1, s.server.requests.count(::isToken))
    }

    @Test
    fun `a rejected refresh token means the sign-in expired`() = runBlocking {
        val s = setup(oauthSettings(expiresAt = now - 1L), oauthSecrets()) { r ->
            if (isToken(r)) FakeResponse(400, Fixtures.INVALID_GRANT) else ok(Fixtures.LOCATIONS)
        }
        try {
            s.api.locations()
            fail("expected AUTH_EXPIRED")
        } catch (e: SmartThingsException) {
            assertEquals(SmartThingsException.Kind.AUTH_EXPIRED, e.kind)
        }
        assertEquals(1, s.server.requests.size)
    }

    @Test
    fun `a wrong client secret is reported as a client problem`() = runBlocking {
        val s = setup(oauthSettings(expiresAt = now - 1L), oauthSecrets()) { FakeResponse(401, """{"error":"invalid_client"}""") }
        try {
            s.auth.refreshNow()
            fail("expected MISSING_CLIENT")
        } catch (e: SmartThingsException) {
            assertEquals(SmartThingsException.Kind.MISSING_CLIENT, e.kind)
        }
    }

    @Test
    fun `the authorization code is exchanged for tokens and OAuth is switched on`() = runBlocking {
        val settings = oauthSettings(expiresAt = null).also { repo ->
            repo.update { it.copy(smartThings = it.smartThings.copy(enabled = false, authMode = SmartThingsAuthMode.PERSONAL_TOKEN)) }
        }
        val secrets = FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_CLIENT_SECRET to "secret-1"))
        val s = setup(settings, secrets) { ok(Fixtures.TOKEN) }

        s.auth.exchangeCode("code-abc")

        val request = s.server.requests.single()
        assertEquals(Credentials.basic("client-1", "secret-1"), request.headers["Authorization"])
        assertEquals(
            mapOf(
                "grant_type" to "authorization_code",
                "code" to "code-abc",
                "redirect_uri" to "io.github.tweeter042.alarmclock://smartthings-oauth",
                "client_id" to "client-1",
            ),
            form(request.body),
        )
        assertEquals("new-access", secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN))
        assertEquals("new-refresh", secrets.get(SecretStore.SMARTTHINGS_REFRESH_TOKEN))
        val st = settings.current().smartThings
        assertEquals(SmartThingsAuthMode.OAUTH, st.authMode)
        assertTrue(st.enabled)
    }

    @Test
    fun `an exchange without the client secret is refused before calling SmartThings`() = runBlocking {
        val s = setup(oauthSettings(expiresAt = null), FakeSecretStore()) { ok(Fixtures.TOKEN) }
        try {
            s.auth.exchangeCode("code")
            fail("expected MISSING_CLIENT")
        } catch (e: SmartThingsException) {
            assertEquals(SmartThingsException.Kind.MISSING_CLIENT, e.kind)
        }
        assertTrue(s.server.requests.isEmpty())
    }

    @Test
    fun `device lists follow next links on the SmartThings host only`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true)))
        val secrets = FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat"))
        val s = setup(settings, secrets) { r ->
            if (r.url.contains("page=1")) ok(Fixtures.DEVICES_PAGE_2) else ok(Fixtures.DEVICES_PAGE_1)
        }
        assertEquals(4, s.api.devices().size)
        assertEquals(2, s.server.requests.size)

        // A next link to another host is never followed (the token must not leave SmartThings).
        val foreign = setup(settings, secrets) {
            ok("""{"items":[{"deviceId":"a"}],"_links":{"next":{"href":"https://evil.example.com/v1/devices?page=1"}}}""")
        }
        assertEquals(1, foreign.api.devices().size)
        assertEquals(1, foreign.server.requests.size)
    }

    @Test
    fun `commands and scenes are posted to the documented paths`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true)))
        val secrets = FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat"))
        val s = setup(settings, secrets) { ok("""{"results":[{"id":"1","status":"ACCEPTED"}]}""") }
        s.api.sendCommands("dev-1", listOf(SmartThingsCommands.switch(true)))
        s.api.executeScene("scene-1")
        assertEquals(listOf("POST", "POST"), s.server.requests.map { it.method })
        assertEquals(listOf("/v1/devices/dev-1/commands", "/v1/scenes/scene-1/execute"), s.server.requests.map { it.path })
        assertEquals("""{"commands":[{"component":"main","capability":"switch","command":"on"}]}""", s.server.requests[0].body)
    }

    @Test
    fun `ids that would leave their path segment are refused`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true)))
        val s = setup(settings, FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat"))) { ok() }
        try {
            s.api.executeScene("../devices")
            fail("expected INVALID_INPUT")
        } catch (e: SmartThingsException) {
            assertEquals(SmartThingsException.Kind.INVALID_INPUT, e.kind)
        }
        assertTrue(s.server.requests.isEmpty())
    }

    @Test
    fun `HTTP statuses map to error kinds`() {
        assertEquals(SmartThingsException.Kind.FORBIDDEN, SmartThingsException.kindForStatus(403))
        assertEquals(SmartThingsException.Kind.NOT_FOUND, SmartThingsException.kindForStatus(404))
        assertEquals(SmartThingsException.Kind.UNSUPPORTED_COMMAND, SmartThingsException.kindForStatus(422))
        assertEquals(SmartThingsException.Kind.RATE_LIMITED, SmartThingsException.kindForStatus(429))
        assertEquals(SmartThingsException.Kind.SERVER, SmartThingsException.kindForStatus(503))
    }
}
