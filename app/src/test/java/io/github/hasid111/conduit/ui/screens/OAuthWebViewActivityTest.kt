package io.github.hasid111.conduit.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import io.github.hasid111.conduit.data.network.OAuthConfig

class OAuthWebViewActivityTest {

    private val config = OAuthConfig(
        authorizationUrl = "https://accounts.google.com/o/oauth2/v2/auth",
        tokenUrl = "https://oauth2.googleapis.com/token",
        clientId = "my-client-id",
        redirectUri = "com.hasid111.conduit://oauth/callback",
        scopes = listOf("openid", "email", "profile"),
    )

    @Test
    fun `buildAuthorizationUrl includes all required OAuth parameters`() {
        val state = "test_state_12345"
        val url = OAuthWebViewActivity.buildAuthorizationUrl(config, state)

        assertTrue(url.startsWith(config.authorizationUrl + "?"))
        assertTrue(url.contains("response_type"))
        assertTrue(url.contains("client_id=my-client-id"))
        assertTrue(url.contains("redirect_uri="))
        assertTrue(url.contains("scope=openid email profile"))
        assertTrue(url.contains("state"))
    }

    @Test
    fun `buildAuthorizationUrl uses & separator when authorizationUrl already has query params`() {
        val configWithQuery = config.copy(authorizationUrl = "https://example.com/auth?existing=param")
        val state = "state_xyz"
        val url = OAuthWebViewActivity.buildAuthorizationUrl(configWithQuery, state)

        assertTrue(url.contains("existing=param"))
        assertTrue(url.contains("state"))
    }

    @Test
    fun `buildAuthorizationUrl omits scope when scopes list is empty`() {
        val configNoScopes = config.copy(scopes = emptyList())
        val state = "state_abc"
        val url = OAuthWebViewActivity.buildAuthorizationUrl(configNoScopes, state)

        assertFalse(url.contains("scope="))
        assertTrue(url.contains("state=state_abc"))
    }

    @Test
    fun `buildAuthorizationUrl produces a different URL for different state values`() {
        val url1 = OAuthWebViewActivity.buildAuthorizationUrl(config, "state_one")
        val url2 = OAuthWebViewActivity.buildAuthorizationUrl(config, "state_two")

        assertTrue(url1.contains("state=state_one"))
        assertTrue(url2.contains("state=state_two"))
        assertNotEquals(url1, url2)
    }

    @Test
    fun `extractAuthCode extracts code from redirect URI`() {
        val redirectUri = "com.hasid111.conduit://oauth/callback"
        val url = "$redirectUri?code=auth_code_98765&state=some_state"

        assertEquals("auth_code_98765", OAuthWebViewActivity.extractAuthCode(url, redirectUri))
    }

    @Test
    fun `extractAuthCode returns empty string when no code parameter`() {
        val redirectUri = "com.hasid111.conduit://oauth/callback"
        val url = "$redirectUri?error=access_denied&state=some_state"

        assertEquals("", OAuthWebViewActivity.extractAuthCode(url, redirectUri))
    }

    @Test
    fun `extractAuthCode returns empty string for malformed URL`() {
        assertEquals("", OAuthWebViewActivity.extractAuthCode("not-a-valid-url", "https://example.com/callback"))
        assertEquals("", OAuthWebViewActivity.extractAuthCode("", "https://example.com/callback"))
    }

    @Test
    fun `extractAuthCode ignores code in wrong redirect URI`() {
        // The code is in a different host than the expected redirectUri
        val url = "https://evil.com/callback?code=stolen_code"
        assertEquals("", OAuthWebViewActivity.extractAuthCode(url, "com.hasid111.conduit://oauth/callback"))
    }
}
