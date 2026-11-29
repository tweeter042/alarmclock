package io.github.tweeter042.alarmclock.feature.connected.smartthings

import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.AuthorizationInput
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsEndpoints
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsOAuth
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartThingsOAuthTest {

    @Test
    fun `authorize URL carries client, code flow, redirect, every scope and the state`() {
        val url = SmartThingsOAuth.authorizeUrl(SmartThingsEndpoints(), "client-1", SmartThingsOAuth.APP_REDIRECT_URI, "state-xyz").toHttpUrl()
        assertEquals("api.smartthings.com", url.host)
        assertEquals("/oauth/authorize", url.encodedPath)
        assertEquals("client-1", url.queryParameter("client_id"))
        assertEquals("code", url.queryParameter("response_type"))
        assertEquals(SmartThingsOAuth.APP_REDIRECT_URI, url.queryParameter("redirect_uri"))
        assertEquals("r:devices:* x:devices:* r:scenes:* x:scenes:* r:locations:*", url.queryParameter("scope"))
        assertEquals("state-xyz", url.queryParameter("state"))
    }

    @Test
    fun `states are random and URL safe`() {
        val a = SmartThingsOAuth.newState()
        val b = SmartThingsOAuth.newState()
        assertNotEquals(a, b)
        assertTrue(a.length >= 30)
        assertTrue(a.all { it.isLetterOrDigit() || it == '-' || it == '_' })
    }

    @Test
    fun `the code is found in a redirect URL, a query string or on its own`() {
        assertEquals(
            AuthorizationInput("Abc123", "st-1"),
            SmartThingsOAuth.parseAuthorization("io.github.tweeter042.alarmclock://smartthings-oauth?code=Abc123&state=st-1"),
        )
        assertEquals(
            AuthorizationInput("Abc123", "st 1"),
            SmartThingsOAuth.parseAuthorization("  https://httpbin.org/get?state=st%201&code=Abc123  "),
        )
        assertEquals(AuthorizationInput("Abc123", null), SmartThingsOAuth.parseAuthorization("code=Abc123"))
        assertEquals(AuthorizationInput("Abc123", null), SmartThingsOAuth.parseAuthorization("Abc123"))
    }

    @Test
    fun `nothing usable is null (errors, empty input, text with spaces)`() {
        assertNull(SmartThingsOAuth.parseAuthorization(""))
        assertNull(SmartThingsOAuth.parseAuthorization("https://httpbin.org/get?error=access_denied&state=s"))
        assertNull(SmartThingsOAuth.parseAuthorization("this is not a code"))
        assertNull(SmartThingsOAuth.parseAuthorization("https://httpbin.org/get?code=&state=s"))
    }

    @Test
    fun `personal tokens are cleaned of spaces and a Bearer prefix`() {
        assertEquals("a1b2c3d4-e5f6-4711-8899-aabbccddeeff", SmartThingsOAuth.cleanPersonalToken("  Bearer a1b2c3d4-e5f6-4711-8899-aabbccddeeff \n"))
        assertNull(SmartThingsOAuth.cleanPersonalToken("short"))
        assertNull(SmartThingsOAuth.cleanPersonalToken("two words token"))
    }

    @Test
    fun `redirect URIs must be absolute`() {
        assertTrue(SmartThingsOAuth.isValidRedirectUri(SmartThingsOAuth.APP_REDIRECT_URI))
        assertTrue(SmartThingsOAuth.isValidRedirectUri(SmartThingsOAuth.MANUAL_REDIRECT_URI))
        assertFalse(SmartThingsOAuth.isValidRedirectUri("/relative/path"))
        assertFalse(SmartThingsOAuth.isValidRedirectUri("not a uri"))
    }
}
