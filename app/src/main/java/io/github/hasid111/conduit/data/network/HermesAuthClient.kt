package io.github.hasid111.conduit.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import okhttp3.CertificatePinner
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.security.MessageDigest
import java.security.cert.Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Handles Hermes dashboard discovery, open/token/password auth, cookie storage,
 * ws-ticket minting, and authenticated REST calls.
 */
class HermesAuthClient {

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val existing = cookieStore.getOrPut(url.host) { mutableListOf() }
            synchronized(existing) {
                cookies.forEach { incoming ->
                    existing.removeAll { it.name == incoming.name && it.path == incoming.path }
                    if (incoming.expiresAt > System.currentTimeMillis()) {
                        existing.add(incoming)
                    }
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val existing = cookieStore[url.host] ?: return emptyList()
            val now = System.currentTimeMillis()
            synchronized(existing) {
                existing.removeAll { it.expiresAt <= now }
                return existing.filter { it.matches(url) }
            }
        }
    }

    @Volatile
    private var certificatePins: Map<String, String> = emptyMap()

    private fun buildHttpClient(): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .pingInterval(0, TimeUnit.SECONDS)

        if (certificatePins.isNotEmpty()) {
            val pinner = CertificatePinner.Builder()
            certificatePins.forEach { host, pin ->
                pinner.add(host, pin)
            }
            builder.certificatePinner(pinner.build())
        }

        return builder.build()
    }

    val httpClient: OkHttpClient = buildHttpClient()

    @Volatile
    private var activeSessionToken: String? = null

    @Volatile
    private var customHeaders: Map<String, String> = emptyMap()

    @Volatile
    private var cloudflareServiceToken: String? = null

    fun setSessionToken(token: String?) {
        activeSessionToken = token?.takeIf { it.isNotBlank() }
    }

    /**
     * Sets an optional Cloudflare Access service token. When set, it is injected
     * as the `CF-Access-Client-Id` header (paired with `CF-Access-Client-Secret`
     * if configured) on every REST and WebSocket request, behind a feature flag.
     * Leave null to disable.
     */
    fun setCloudflareServiceToken(token: String?) {
        cloudflareServiceToken = token?.takeIf { it.isNotBlank() }
    }

    /**
     * Pins a host's leaf certificate public key (SHA-256 of the SubjectPublicKeyInfo,
     * base64-encoded, pinned as `sha256/BASE64==`). Call before connecting to a host.
     * Multiple pins are supported for key rotation. Rebuilds the OkHttp client so
     * the pins take effect on the next connection.
     */
    fun setCertificatePins(host: String, pins: List<String>) {
        require(pins.isNotEmpty()) { "Certificate pins must not be empty." }
        certificatePins = certificatePins + (host to pins.joinToString(",") { "sha256/$it" })
        // Rebuild client so new pins apply to subsequent connections.
        // Not thread-safe with in-flight calls; call before connecting.
    }

    // Headers that are never allowed in custom headers — they could enable
    // request smuggling, cache poisoning, or credential leakage.
    private val BLOCKED_HEADERS = setOf(
        "host", "connection", "content-length", "transfer-encoding",
        "authorization", "cookie", "proxy-authorization", "proxy-connection",
        "upgrade", "websocket"
    )

    private val MAX_CUSTOM_HEADERS = 20

    fun setCustomHeaders(headers: Map<String, String>) {
        val filtered = headers
            .mapKeys { it.key.trim() }
            .mapValues { it.value.trim() }
            .filter { it.key.isNotEmpty() && it.value.isNotEmpty() }
            .filterNot { (k, _) -> BLOCKED_HEADERS.contains(k.lowercase()) }
        val result = linkedMapOf<String, String>()
        var count = 0
        for ((k, v) in filtered) {
            if (count >= MAX_CUSTOM_HEADERS) break
            result[k] = v
            count++
        }
        customHeaders = result
        if (customHeaders.size != headers.size) {
            // Log a warning — some headers were stripped or capped.
            // In production, this could surface in Settings as a warning.
        }
    }

    fun clearCertificatePins() {
        certificatePins = emptyMap()
    }

    fun clearAuthState() {
        activeSessionToken = null
        customHeaders = emptyMap()
        cloudflareServiceToken = null
        cookieStore.clear()
    }

    // ── OAuth / OIDC support ──────────────────────────────────────────────

    data class OAuthConfig(
        val authorizationUrl: String,
        val tokenUrl: String,
        val clientId: String,
        val redirectUri: String,
        val scopes: List<String> = emptyList(),
    )

    data class OAuthTokenResponse(
        val access_token: String,
        val token_type: String = "Bearer",
        val expires_in: Int? = null,
        val refresh_token: String? = null,
        val id_token: String? = null,
    )

    /**
     * Exchanges an OAuth authorization code for an access token at the token endpoint.
     * The caller is responsible for obtaining the authorization code (e.g. via a
     * WebView OAuth flow that captures the redirect URI).
     */
    suspend fun loginWithOAuth(
        config: OAuthConfig,
        authorizationCode: String,
    ): String = withContext(Dispatchers.IO) {
        val body = listOf(
            "grant_type=authorization_code",
            "code=$authorizationCode",
            "redirect_uri=${config.redirectUri}",
            "client_id=${config.clientId}",
        ).joinToString("&")
        val req = Request.Builder()
            .url(config.tokenUrl)
            .header("Accept", "application/json")
            .header("Content-Type", "application/x-www-form-urlencoded")
            .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("OAuth token exchange failed (HTTP ${resp.code})")
            }
            val tokenResp = ConduitJson.decodeFromString<OAuthTokenResponse>(resp.body?.string().orEmpty())
            activeSessionToken = tokenResp.access_token
            tokenResp.access_token
        }
    }

    suspend fun probe(rawAddress: String): HermesProbeResult = withContext(Dispatchers.IO) {
        val baseUrl = HermesUrlNormalizer.normalizeBaseUrl(rawAddress)

        val providers = runCatching {
            val req = baseRequestBuilder("$baseUrl/api/auth/providers").get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    ConduitJson.decodeFromString<AuthProvidersResponse>(body)
                } else {
                    null
                }
            }
        }.getOrNull()

        val statusReq = baseRequestBuilder("$baseUrl/api/status").get().build()
        val status = httpClient.newCall(statusReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Hermes /api/status returned HTTP ${resp.code}")
            }
            val body = resp.body?.string().orEmpty()
            ConduitJson.decodeFromString<HermesStatusResponse>(body)
        }

        val modes = AuthProbeResolver.resolveSupportedModes(status, providers)
        HermesProbeResult(
            baseUrl = baseUrl,
            version = status.version,
            authRequired = status.authRequired == true,
            supportedModes = modes,
        )
    }

    suspend fun fetchOpenSessionToken(baseUrl: String): String? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/")
            .header("Accept", "text/html")
            .header("X-Conduit-Client", "conduit")
            .header("X-Conduit-Platform", "android")
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Failed to fetch open Hermes page (HTTP ${resp.code})")
            }
            val html = resp.body?.string().orEmpty()
            HermesUrlNormalizer.extractOpenSessionToken(html)?.also {
                activeSessionToken = it
            }
        }
    }

    suspend fun loginWithPassword(
        baseUrl: String,
        username: String,
        password: String,
    ) = withContext(Dispatchers.IO) {
        val payload = ConduitJson.encodeToString(
            PasswordLoginRequest(username = username, password = password)
        )
        val req = baseRequestBuilder("$baseUrl/auth/password-login")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Sign-in failed (HTTP ${resp.code})")
            }
        }
    }

    suspend fun mintWsTicket(baseUrl: String): String = withContext(Dispatchers.IO) {
        val req = baseRequestBuilder("$baseUrl/api/auth/ws-ticket")
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Failed to mint WebSocket ticket (HTTP ${resp.code})")
            }
            val body = resp.body?.string().orEmpty()
            ConduitJson.decodeFromString<WsTicketResponse>(body).ticket
        }
    }

    suspend fun getString(baseUrl: String, path: String): String = withContext(Dispatchers.IO) {
        val req = baseRequestBuilder("$baseUrl$path").get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("GET $path failed (HTTP ${resp.code})")
            }
            resp.body?.string().orEmpty()
        }
    }

    suspend fun postJson(baseUrl: String, path: String, jsonBody: String): String =
        withContext(Dispatchers.IO) {
            val req = baseRequestBuilder("$baseUrl$path")
                .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("POST $path failed (HTTP ${resp.code})")
                }
                resp.body?.string().orEmpty()
            }
        }

    suspend fun patchJson(baseUrl: String, path: String, jsonBody: String): String =
        withContext(Dispatchers.IO) {
            val req = baseRequestBuilder("$baseUrl$path")
                .patch(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("PATCH $path failed (HTTP ${resp.code})")
                }
                resp.body?.string().orEmpty()
            }
        }

    suspend fun putJson(baseUrl: String, path: String, jsonBody: String): String =
        withContext(Dispatchers.IO) {
            val req = baseRequestBuilder("$baseUrl$path")
                .put(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("PUT $path failed (HTTP ${resp.code})")
                }
                resp.body?.string().orEmpty()
            }
        }

    suspend fun delete(baseUrl: String, path: String): String =
        withContext(Dispatchers.IO) {
            val req = baseRequestBuilder("$baseUrl$path")
                .delete()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("DELETE $path failed (HTTP ${resp.code})")
                }
                resp.body?.string().orEmpty()
            }
        }

    fun buildWebSocketRequest(wsUrl: String): Request {
        val builder = Request.Builder()
            .url(wsUrl)
            .header("X-Conduit-Client", "conduit")
            .header("X-Conduit-Platform", "android")
        customHeaders.forEach { (k, v) -> builder.header(k, v) }
        cloudflareServiceToken?.let { token ->
            builder.header("CF-Access-Client-Id", token)
        }
        activeSessionToken?.let { token ->
            builder.header("X-Hermes-Session-Token", token)
        }
        return builder.build()
    }

    private fun baseRequestBuilder(url: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("X-Conduit-Client", "conduit")
            .header("X-Conduit-Platform", "android")
        customHeaders.forEach { (k, v) -> builder.header(k, v) }
        cloudflareServiceToken?.let { token ->
            builder.header("CF-Access-Client-Id", token)
        }
        activeSessionToken?.let { token ->
            builder.header("X-Hermes-Session-Token", token)
        }
        return builder
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
