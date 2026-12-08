package io.github.hasid111.conduit.data.network

import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HermesProtocolSerializationTest {

    @Test
    fun `resolves open mode when auth_required is false`() {
        val status = ConduitJson.decodeFromString<HermesStatusResponse>(
            """{"version":"0.23.1","auth_required":false,"auth_providers":[]}"""
        )
        val modes = AuthProbeResolver.resolveSupportedModes(status, providers = null)
        assertEquals(listOf(HermesAuthMode.Open), modes)
    }

    @Test
    fun `resolves password and token modes from status and providers`() {
        val status = ConduitJson.decodeFromString<HermesStatusResponse>(
            """{"version":"0.23.1","auth_required":true,"auth_providers":["basic","session-token"]}"""
        )
        val providers = ConduitJson.decodeFromString<AuthProvidersResponse>(
            """{"providers":[{"name":"basic","supports_password":true}]}"""
        )
        val modes = AuthProbeResolver.resolveSupportedModes(status, providers)
        assertEquals(listOf(HermesAuthMode.Password, HermesAuthMode.Token), modes)
    }

    @Test
    fun `parses gateway ready canonical session authority event`() {
        val raw = """
            {
              "jsonrpc": "2.0",
              "method": "event",
              "params": {
                "type": "gateway.ready",
                "replay_epoch": "ep-42",
                "payload": {
                  "change_events": true,
                  "replay_epoch": "ep-42",
                  "heartbeat": true,
                  "session_authority": true
                }
              }
            }
        """.trimIndent()

        val frame = ConduitJson.decodeFromString<JsonRpcFrame>(raw)
        assertEquals("event", frame.method)
        val env = ConduitJson.decodeFromJsonElement<GatewayEventEnvelope>(frame.params!!)
        assertEquals("gateway.ready", env.type)
        val ready = ConduitJson.decodeFromJsonElement<GatewayReadyPayload>(env.payload)
        assertTrue(ready.sessionAuthority)
        assertTrue(ready.heartbeat)
        assertEquals("ep-42", ready.replayEpoch)
    }

    @Test
    fun `parses classic server-to-client approval request frame`() {
        val raw = """
            {
              "jsonrpc": "2.0",
              "id": "srv-7",
              "method": "approval",
              "params": {
                "session_id": "s-1",
                "command": "ls -la",
                "description": "List directory",
                "choices": ["once", "session", "deny"]
              }
            }
        """.trimIndent()

        val frame = ConduitJson.decodeFromString<JsonRpcFrame>(raw)
        assertEquals("srv-7", frame.id)
        assertEquals("approval", frame.method)
        assertFalse(frame.params.isNullOrEmpty())
    }

    @Test
    fun `extracts text safely from string and multimodal array message content`() {
        val plain = ConduitJson.parseToJsonElement(""""Hello Hermes"""")
        assertEquals("Hello Hermes", io.github.hasid111.conduit.data.repository.ConduitRepository.extractMessageContent(plain))

        val blocks = ConduitJson.parseToJsonElement("""[{"type":"text","text":"Line 1"},{"type":"image_url","url":"..."},{"type":"text","text":"Line 2"}]""")
        assertEquals("Line 1\nLine 2", io.github.hasid111.conduit.data.repository.ConduitRepository.extractMessageContent(blocks))

        assertEquals("", io.github.hasid111.conduit.data.repository.ConduitRepository.extractMessageContent(null))
    }
}
