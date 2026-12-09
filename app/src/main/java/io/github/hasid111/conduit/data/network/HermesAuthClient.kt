package io.github.hasid111.conduit.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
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

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .pingInterval(0, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var activeSessionToken: String? = null

    @Volatile
    private var customHeaders: Map<String, String> = emptyMap()

    fun setSessionToken(token: String?) {
        activeSessionToken = token?.takeIf { it.isNotBlank() }
    }

    fun setCustomHeaders(headers: Map<String, String>) {
        customHeaders = headers
            .mapKeys { it.key.trim() }
            .mapValues { it.value.trim() }
            .filter { it.key.isNotEmpty() && it.value.isNotEmpty() }
    }

    fun clearAuthState() {
        activeSessionToken = null
        customHeaders = emptyMap()
        cookieStore.clear()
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
        activeSessionToken?.let { token ->
            builder.header("X-Hermes-Session-Token", token)
        }
        return builder
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
