package io.github.tweeter042.alarmclock.feature.connected.smartthings

import io.github.tweeter042.alarmclock.core.model.repository.SecretStore
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeConnection
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsAuthMode
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsSettings
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsApi
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsAuth
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsEndpoints
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsOAuth
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSecretStore
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSmartThingsServer
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSmartThingsServer.Companion.ok
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSmartThingsServer.FakeResponse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SmartThingsControllerTest {

    private var now = 1_800_000_000_000L

    private class Setup(
        val controller: SmartThingsController,
        val server: FakeSmartThingsServer,
        val settings: FakeSettingsRepository,
        val secrets: FakeSecretStore,
        val local: MemorySmartThingsLocalStore,
    )

    private fun setup(
        settings: FakeSettingsRepository = FakeSettingsRepository(),
        secrets: FakeSecretStore = FakeSecretStore(),
        handler: (FakeSmartThingsServer.RecordedRequest) -> FakeResponse,
    ): Setup {
        val server = FakeSmartThingsServer(handler)
        val endpoints = SmartThingsEndpoints()
        val auth = SmartThingsAuth(settings, secrets, server.client(), endpoints) { now }
        val local = MemorySmartThingsLocalStore()
        val controller = SmartThingsController(settings, secrets, local, SmartThingsApi(server.client(), auth, endpoints), auth, endpoints) { now }
        return Setup(controller, server, settings, secrets, local)
    }

    private fun api(r: FakeSmartThingsServer.RecordedRequest): FakeResponse = when {
        r.path.endsWith("/locations") -> ok(Fixtures.LOCATIONS)
        r.path.endsWith("/rooms") -> ok(Fixtures.ROOMS)
        r.path.endsWith("/devices") && r.url.contains("page=1") -> ok(Fixtures.DEVICES_PAGE_2)
        r.path.endsWith("/devices") -> ok(Fixtures.DEVICES_PAGE_1)
        r.path.endsWith("/scenes") -> ok(Fixtures.SCENES)
        else -> ok()
    }

    @Test
    fun `a working personal token is saved, checked and makes SmartThings configured`() = runBlocking {
        val s = setup(handler = ::api)
        assertFalse(s.controller.isConfigured.first())

        val result = s.controller.savePersonalToken("  a1b2c3d4-e5f6-4711-8899-aabbccddeeff ")

        assertEquals(listOf("Home"), result.getOrThrow())
        assertEquals("a1b2c3d4-e5f6-4711-8899-aabbccddeeff", s.secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN))
        assertEquals(SmartThingsAuthMode.PERSONAL_TOKEN, s.settings.current().smartThings.authMode)
        assertTrue(s.controller.isConfigured.first())
        val status = s.controller.status.first()
        assertEquals(now, status.tokenSavedAt)
        assertEquals(now, status.lastSuccessAt)
        assertNull(status.lastFailureKind)
    }

    @Test
    fun `a token SmartThings rejects is not kept, the previous one is restored`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true)))
        val secrets = FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "old-token-1234"))
        val s = setup(settings, secrets) { r ->
            if (r.headers["Authorization"] == "Bearer new-token-5678") FakeResponse(401) else api(r)
        }
        val result = s.controller.savePersonalToken("new-token-5678")
        assertEquals(SmartThingsException.Kind.UNAUTHORIZED, (result.exceptionOrNull() as SmartThingsException).kind)
        assertEquals("old-token-1234", secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN))
        assertTrue(s.settings.current().smartThings.enabled)
    }

    @Test
    fun `a token that cannot be checked offline is kept`() = runBlocking {
        val s = setup { FakeResponse(503) }
        val result = s.controller.savePersonalToken("new-token-5678")
        assertEquals(SmartThingsException.Kind.SERVER, (result.exceptionOrNull() as SmartThingsException).kind)
        assertEquals("new-token-5678", s.secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN))
        assertTrue(s.controller.isConfigured.first())
        assertEquals(SmartThingsException.Kind.SERVER, s.controller.status.first().lastFailureKind)
    }

    @Test
    fun `garbage is not saved as a token`() = runBlocking {
        val s = setup(handler = ::api)
        val result = s.controller.savePersonalToken("not a token")
        assertEquals(SmartThingsException.Kind.INVALID_INPUT, (result.exceptionOrNull() as SmartThingsException).kind)
        assertNull(s.secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN))
        assertTrue(s.server.requests.isEmpty())
    }

    @Test
    fun `OAuth sign-in - the redirect must carry the pending state, then tokens are exchanged`() = runBlocking {
        val s = setup { r -> if (r.path == "/oauth/token") ok(Fixtures.TOKEN) else api(r) }
        s.controller.saveOAuthClient("client-1", "secret-1", SmartThingsOAuth.APP_REDIRECT_URI).getOrThrow()
        val url = s.controller.beginAuthorization().getOrThrow().toHttpUrl()
        val state = url.queryParameter("state")!!
        assertTrue(s.controller.status.first().signInPending)

        // A redirect with another state (e.g. from an old or a foreign sign-in) is refused.
        val forged = s.controller.completeAuthorization("${SmartThingsOAuth.APP_REDIRECT_URI}?code=code-1&state=other", fromRedirect = true)
        assertEquals(SmartThingsException.Kind.STATE_MISMATCH, (forged.exceptionOrNull() as SmartThingsException).kind)
        // A deep link without any state is refused too.
        val bare = s.controller.completeAuthorization("${SmartThingsOAuth.APP_REDIRECT_URI}?code=code-1", fromRedirect = true)
        assertEquals(SmartThingsException.Kind.STATE_MISMATCH, (bare.exceptionOrNull() as SmartThingsException).kind)
        assertTrue(s.server.requests.none { it.path == "/oauth/token" })

        val result = s.controller.completeAuthorization("${SmartThingsOAuth.APP_REDIRECT_URI}?code=code-1&state=$state", fromRedirect = true)
        assertEquals(listOf("Home"), result.getOrThrow())
        assertEquals("new-access", s.secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN))
        val status = s.controller.status.first()
        assertTrue(status.connected)
        assertEquals(SmartThingsAuthMode.OAUTH, status.mode)
        assertFalse(status.signInPending)
    }

    @Test
    fun `a pasted bare code is accepted without a state`() = runBlocking {
        val s = setup { r -> if (r.path == "/oauth/token") ok(Fixtures.TOKEN) else api(r) }
        s.controller.saveOAuthClient("client-1", "secret-1", SmartThingsOAuth.MANUAL_REDIRECT_URI).getOrThrow()
        s.controller.beginAuthorization().getOrThrow()
        assertTrue(s.controller.completeAuthorization("code-1").isSuccess)
    }

    @Test
    fun `an expired sign-in request is refused`() = runBlocking {
        val s = setup { r -> if (r.path == "/oauth/token") ok(Fixtures.TOKEN) else api(r) }
        s.controller.saveOAuthClient("client-1", "secret-1", SmartThingsOAuth.APP_REDIRECT_URI).getOrThrow()
        val state = s.controller.beginAuthorization().getOrThrow().toHttpUrl().queryParameter("state")
        now += SmartThingsOAuth.STATE_MAX_AGE_MILLIS + 1
        val result = s.controller.completeAuthorization("x://y?code=code-1&state=$state", fromRedirect = true)
        assertEquals(SmartThingsException.Kind.STATE_MISMATCH, (result.exceptionOrNull() as SmartThingsException).kind)
    }

    @Test
    fun `the OAuth client needs an id, a valid redirect and a secret`() = runBlocking {
        val s = setup(handler = ::api)
        assertTrue(s.controller.saveOAuthClient("", "secret", SmartThingsOAuth.APP_REDIRECT_URI).isFailure)
        assertTrue(s.controller.saveOAuthClient("id", "secret", "not a uri").isFailure)
        assertTrue(s.controller.saveOAuthClient("id", null, SmartThingsOAuth.APP_REDIRECT_URI).isFailure)
        assertTrue(s.controller.saveOAuthClient("id", "secret", SmartThingsOAuth.APP_REDIRECT_URI).isSuccess)
        // A stored secret is kept when the field is left empty.
        assertTrue(s.controller.saveOAuthClient("id-2", null, SmartThingsOAuth.APP_REDIRECT_URI).isSuccess)
        assertEquals("secret", s.secrets.get(SecretStore.SMARTTHINGS_CLIENT_SECRET))
        assertEquals("id-2", s.settings.current().smartThings.oauthClientId)
        // Saving the client does not switch away from a personal token before a sign-in completes.
        assertEquals(SmartThingsAuthMode.PERSONAL_TOKEN, s.settings.current().smartThings.authMode)
    }

    @Test
    fun `devices come with room names and are cached, a forced refresh asks again`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true)))
        val s = setup(settings, FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat-123456"))) { r -> api(r) }

        val devices = s.controller.devices().getOrThrow()
        assertEquals("Bedroom", devices.first { it.id == "dev-bedside" }.roomName)
        val requests = s.server.requests.size
        s.controller.devices().getOrThrow()
        assertEquals(requests, s.server.requests.size)
        assertEquals(devices, s.controller.cachedDevices())

        s.controller.devices(forceRefresh = true).getOrThrow()
        assertTrue(s.server.requests.size > requests)
    }

    @Test
    fun `room names are optional - a token without location access still lists devices`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true)))
        val s = setup(settings, FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat-123456"))) { r ->
            if (r.path.contains("/locations")) FakeResponse(403) else api(r)
        }
        val devices = s.controller.devices().getOrThrow()
        assertEquals(4, devices.size)
        assertTrue(devices.all { it.roomName == null })
    }

    @Test
    fun `paused SmartThings runs no scenes and sends no commands`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = false)))
        val s = setup(settings, FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat-123456"))) { r -> api(r) }
        assertEquals(SmartThingsException.Kind.NOT_CONFIGURED, (s.controller.runScene("scene-1").exceptionOrNull() as SmartThingsException).kind)
        assertTrue(s.controller.setSwitch(listOf("dev-1"), true).isFailure)
        assertTrue(s.server.requests.isEmpty())
        // Not recorded as a connection problem.
        assertNull(s.controller.status.first().lastFailureKind)
    }

    @Test
    fun `commands go to every device, one failure fails the call`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true)))
        val s = setup(settings, FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat-123456"))) { r ->
            if (r.path.contains("dev-broken")) FakeResponse(404) else ok()
        }
        assertTrue(s.controller.setLevel(listOf("dev-1", "dev-2"), 40).isSuccess)
        assertEquals(2, s.server.requests.size)
        val failed = s.controller.setColorTemperature(listOf("dev-1", "dev-broken"), 3_000)
        assertEquals(SmartThingsException.Kind.NOT_FOUND, (failed.exceptionOrNull() as SmartThingsException).kind)
    }

    @Test
    fun `light readings come from each device's status, one failure stays with its light`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true)))
        val s = setup(settings, FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat-123456"))) { r ->
            when (r.path) {
                "/v1/devices/dev-1/status" -> ok(Fixtures.STATUS_ON_70)
                else -> FakeResponse(404)
            }
        }
        val readings = s.controller.lightReadings(listOf("dev-1", "dev-gone", "dev-1"))
        assertEquals(LightReading(on = true, levelPercent = 70), readings.getValue("dev-1").getOrThrow())
        assertEquals(SmartThingsException.Kind.NOT_FOUND, (readings.getValue("dev-gone").exceptionOrNull() as SmartThingsException).kind)
        assertEquals(listOf("GET", "GET"), s.server.requests.map { it.method })
    }

    @Test
    fun `a slow dim never falls back to setting the level at once`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true)))
        val s = setup(settings, FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat-123456"))) { ok() }
        assertTrue(s.controller.dimSlowly(listOf(" "), 10, 5).isSuccess)
        // Built without its ConnectedServices (no dimmer to run it): refused, not a jump to 10 %.
        val refused = s.controller.dimSlowly(listOf("dev-1"), 10, 5).exceptionOrNull() as SmartThingsException
        assertEquals(SmartThingsException.Kind.NOT_CONFIGURED, refused.kind)
        assertTrue(s.server.requests.isEmpty())
    }

    @Test
    fun `paused SmartThings reads no lights`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = false)))
        val s = setup(settings, FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat-123456"))) { ok(Fixtures.STATUS_ON_70) }
        val reading = s.controller.lightReadings(listOf("dev-1")).getValue("dev-1")
        assertEquals(SmartThingsException.Kind.NOT_CONFIGURED, (reading.exceptionOrNull() as SmartThingsException).kind)
        assertTrue(s.server.requests.isEmpty())
    }

    @Test
    fun `disconnect forgets tokens, secret and caches`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true, oauthClientId = "client-1")))
        val secrets = FakeSecretStore(
            mapOf(
                SecretStore.SMARTTHINGS_ACCESS_TOKEN to "a",
                SecretStore.SMARTTHINGS_REFRESH_TOKEN to "r",
                SecretStore.SMARTTHINGS_CLIENT_SECRET to "s",
            ),
        )
        val s = setup(settings, secrets) { r -> api(r) }
        s.controller.scenes().getOrThrow()
        assertNotNull(s.controller.cachedScenes())

        s.controller.disconnect()

        assertTrue(secrets.values.isEmpty())
        assertFalse(settings.current().smartThings.enabled)
        // The client id is not secret and stays for the next sign-in.
        assertEquals("client-1", settings.current().smartThings.oauthClientId)
        assertNull(s.controller.cachedScenes())
        assertFalse(s.controller.isConfigured.first())
    }

    @Test
    fun `credentials rejected after the last success shows in the status`() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true)))
        var reject = false
        val s = setup(settings, FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat-123456"))) { r ->
            if (reject) FakeResponse(401) else api(r)
        }
        assertTrue(s.controller.check().isSuccess)
        assertFalse(s.controller.status.first().credentialsRejected)
        assertEquals(SmartHomeConnection.CONNECTED, s.controller.connection.first())
        reject = true
        now += 60_000L
        assertTrue(s.controller.check().isFailure)
        val status = s.controller.status.first()
        assertTrue(status.credentialsRejected)
        assertEquals(SmartThingsException.Kind.UNAUTHORIZED, status.lastFailureKind)
        // What other screens show (Settings › Integrations): not "Connected" any more.
        assertTrue(s.controller.isConfigured.first())
        assertEquals(SmartHomeConnection.SIGN_IN_AGAIN, s.controller.connection.first())
    }

    @Test
    fun `the connection reads like the setup screen's status`() {
        val signedIn = SmartThingsStatus(enabled = true, hasToken = true, lastSuccessAt = 100L)
        assertEquals(SmartHomeConnection.CONNECTED, signedIn.connection)
        assertEquals(SmartHomeConnection.PAUSED, signedIn.copy(enabled = false).connection)
        assertEquals(SmartHomeConnection.NOT_SET_UP, SmartThingsStatus().connection)
        assertEquals(SmartHomeConnection.NOT_SET_UP, SmartThingsStatus(enabled = true).connection)
        val expired = signedIn.copy(lastFailureKind = SmartThingsException.Kind.AUTH_EXPIRED, lastFailureAt = 200L)
        assertEquals(SmartHomeConnection.SIGN_IN_AGAIN, expired.connection)
        assertEquals(SmartHomeConnection.SIGN_IN_AGAIN, expired.copy(lastFailureKind = SmartThingsException.Kind.FORBIDDEN).connection)
        // A network failure is no reason to sign in again; a success after the refusal clears it.
        assertEquals(SmartHomeConnection.CONNECTED, expired.copy(lastFailureKind = SmartThingsException.Kind.SERVER).connection)
        assertEquals(SmartHomeConnection.CONNECTED, expired.copy(lastSuccessAt = 300L).connection)
        assertEquals("paused wins over a refusal", SmartHomeConnection.PAUSED, expired.copy(enabled = false).connection)
    }

    @Test
    fun `a failed connection test says whether only the user can fix it`() = runBlocking {
        // What the health check reads (LocalizedError.needsUserAction): ERROR or WARNING.
        val settings = FakeSettingsRepository(AppSettings(smartThings = SmartThingsSettings(enabled = true)))
        var answer: () -> FakeResponse = { ok(Fixtures.LOCATIONS) }
        val s = setup(settings, FakeSecretStore(mapOf(SecretStore.SMARTTHINGS_ACCESS_TOKEN to "pat-123456"))) { answer() }
        suspend fun failure(): LocalizedError? = s.controller.testConnection().exceptionOrNull()?.let { it as LocalizedError }

        assertNull(failure())
        // An expired or revoked token, or one without the scopes: only a new token or sign-in helps.
        listOf(401, 403).forEach { code ->
            answer = { FakeResponse(code) }
            assertEquals("HTTP $code", true, failure()?.needsUserAction)
        }
        // Rate limits, server trouble and a missing network may pass by themselves.
        listOf(429, 503).forEach { code ->
            answer = { FakeResponse(code) }
            assertEquals("HTTP $code", false, failure()?.needsUserAction)
        }
        answer = { throw IOException("offline") }
        assertEquals(SmartThingsException.Kind.NETWORK, (failure() as SmartThingsException).kind)
        assertEquals(false, failure()?.needsUserAction)
    }

    @Test
    fun `an OAuth sign-in whose refresh is refused needs the user`() = runBlocking {
        val settings = FakeSettingsRepository(
            AppSettings(
                smartThings = SmartThingsSettings(
                    enabled = true,
                    authMode = SmartThingsAuthMode.OAUTH,
                    oauthClientId = "client-1",
                    oauthRedirectUri = SmartThingsOAuth.APP_REDIRECT_URI,
                    accessTokenExpiresAt = now - 1L,
                ),
            ),
        )
        val secrets = FakeSecretStore(
            mapOf(
                SecretStore.SMARTTHINGS_ACCESS_TOKEN to "old-access",
                SecretStore.SMARTTHINGS_REFRESH_TOKEN to "old-refresh",
                SecretStore.SMARTTHINGS_CLIENT_SECRET to "secret-1",
            ),
        )
        val s = setup(settings, secrets) { r -> if (r.path == "/oauth/token") FakeResponse(400, Fixtures.INVALID_GRANT) else api(r) }

        val error = s.controller.testConnection().exceptionOrNull()

        assertEquals(SmartThingsException.Kind.AUTH_EXPIRED, (error as SmartThingsException).kind)
        assertTrue((error as LocalizedError).needsUserAction)
    }
}
