package io.github.hasid111.conduit.data.network

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Normalizes user-entered Hermes dashboard addresses and builds REST + WebSocket URLs.
 * Mirrors `.reference/hermes-conduit-desktop/src/main/auth.ts`.
 */
object HermesUrlNormalizer {

    private val TAILSCALE_CGNAT_REGEX = Regex("""^100\.(6[4-9]|[7-9]\d|1[01]\d|12[0-7])\.""")
    private val PRIVATE_172_REGEX = Regex("""^172\.(1[6-9]|2\d|3[01])\.""")
    private val OPEN_SESSION_TOKEN_REGEX = Regex("""__HERMES_SESSION_TOKEN__\s*=\s*["']([^"']+)["']""")

    fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Hermes dashboard address cannot be empty." }

        val withScheme = if (trimmed.contains("://")) {
            trimmed
        } else {
            val hostPart = trimmed.substringBefore('/').substringBefore('?').substringBefore('#')
            val hostOnly = if (hostPart.startsWith("[")) {
                hostPart.substringAfter('[').substringBefore(']')
            } else {
                hostPart.substringBefore(':')
            }
            val scheme = if (isLocalOrTailscaleHost(hostOnly)) "http" else "https"
            "$scheme://$trimmed"
        }

        val uri = URI(withScheme)
        val scheme = uri.scheme?.lowercase()
        require(scheme == "http" || scheme == "https") {
            "Only http:// and https:// Hermes addresses are supported."
        }
        val host = uri.host
        require(!host.isNullOrBlank()) { "Invalid Hermes host address." }

        val portSuffix = if (uri.port != -1) ":${uri.port}" else ""
        val cleanPath = (uri.rawPath ?: "").trimEnd('/')
        return "$scheme://$host$portSuffix$cleanPath"
    }

    fun isLocalOrTailscaleHost(host: String): Boolean {
        val h = host.lowercase()
        return h == "localhost" ||
            h.endsWith(".local") ||
            h.startsWith("127.") ||
            h == "::1" ||
            h.startsWith("10.") ||
            h.startsWith("192.168.") ||
            PRIVATE_172_REGEX.containsMatchIn(h) ||
            TAILSCALE_CGNAT_REGEX.containsMatchIn(h)
    }

    fun buildWebSocketUrl(
        baseUrl: String,
        token: String? = null,
        ticket: String? = null,
    ): String {
        val normalized = normalizeBaseUrl(baseUrl)
        val wsBase = when {
            normalized.startsWith("https://") -> "wss://" + normalized.removePrefix("https://")
            normalized.startsWith("http://") -> "ws://" + normalized.removePrefix("http://")
            else -> throw IllegalArgumentException("Unsupported scheme in $normalized")
        }
        val query = when {
            !ticket.isNullOrBlank() -> "?ticket=${encodeQuery(ticket)}"
            !token.isNullOrBlank() -> "?token=${encodeQuery(token)}"
            else -> ""
        }
        return "$wsBase/api/ws$query"
    }

    fun extractOpenSessionToken(html: String): String? =
        OPEN_SESSION_TOKEN_REGEX.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }

    private fun encodeQuery(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}
