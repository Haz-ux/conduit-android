package io.github.hasid111.conduit.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HermesUrlNormalizerTest {

    @Test
    fun `defaults LAN and Tailscale hosts to http`() {
        assertEquals("http://192.168.1.20:9119", HermesUrlNormalizer.normalizeBaseUrl("192.168.1.20:9119"))
        assertEquals("http://100.80.12.5:9119", HermesUrlNormalizer.normalizeBaseUrl("100.80.12.5:9119/"))
        assertEquals("http://localhost:9119", HermesUrlNormalizer.normalizeBaseUrl("localhost:9119"))
        assertEquals("http://hermes.local:9119", HermesUrlNormalizer.normalizeBaseUrl("hermes.local:9119"))
    }

    @Test
    fun `defaults public hosts to https and preserves proxy path`() {
        assertEquals(
            "https://hermes.example.com/agent",
            HermesUrlNormalizer.normalizeBaseUrl("hermes.example.com/agent/"),
        )
        assertEquals(
            "https://hermes.tailnet.ts.net:9119",
            HermesUrlNormalizer.normalizeBaseUrl("hermes.tailnet.ts.net:9119"),
        )
    }

    @Test
    fun `tailscale CGNAT detection covers 100_64_0_0_10 only`() {
        assertTrue(HermesUrlNormalizer.isLocalOrTailscaleHost("100.64.0.1"))
        assertTrue(HermesUrlNormalizer.isLocalOrTailscaleHost("100.127.255.254"))
        assertFalse(HermesUrlNormalizer.isLocalOrTailscaleHost("100.63.0.1"))
        assertFalse(HermesUrlNormalizer.isLocalOrTailscaleHost("100.128.0.1"))
    }

    @Test
    fun `builds websocket URLs for token and ticket`() {
        assertEquals(
            "ws://192.168.1.20:9119/api/ws?token=abc123",
            HermesUrlNormalizer.buildWebSocketUrl("http://192.168.1.20:9119", token = "abc123"),
        )
        assertEquals(
            "wss://hermes.example.com/sub/api/ws?ticket=tkt-9",
            HermesUrlNormalizer.buildWebSocketUrl("https://hermes.example.com/sub/", ticket = "tkt-9"),
        )
    }

    @Test
    fun `extracts open session token from dashboard html`() {
        val html = """<script>window.__HERMES_SESSION_TOKEN__ = "tok_live_98765";</script>"""
        assertEquals("tok_live_98765", HermesUrlNormalizer.extractOpenSessionToken(html))
        assertNull(HermesUrlNormalizer.extractOpenSessionToken("<html><body>no token</body></html>"))
    }
}
