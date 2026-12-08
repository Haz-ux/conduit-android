package io.github.hasid111.conduit.data.repository

import io.github.hasid111.conduit.data.local.BotProfileEntity
import io.github.hasid111.conduit.data.local.ChatMessageEntity
import io.github.hasid111.conduit.data.local.ChatSessionEntity
import io.github.hasid111.conduit.data.local.ConduitDao
import io.github.hasid111.conduit.data.local.ConduitPreferences
import io.github.hasid111.conduit.data.local.SecureCredentialStore
import io.github.hasid111.conduit.data.network.ClassicServerRequest
import io.github.hasid111.conduit.data.network.ConduitJson
import io.github.hasid111.conduit.data.network.GatewayConnectionState
import io.github.hasid111.conduit.data.network.GatewayEventEnvelope
import io.github.hasid111.conduit.data.network.HermesAuthClient
import io.github.hasid111.conduit.data.network.HermesConnectionConfig
import io.github.hasid111.conduit.data.network.HermesGatewayClient
import io.github.hasid111.conduit.data.network.HermesProbeResult
import io.github.hasid111.conduit.data.network.MutationSnapshotDto
import io.github.hasid111.conduit.data.network.NeedsYouKind
import io.github.hasid111.conduit.data.network.PendingNeedsYouItem
import io.github.hasid111.conduit.data.network.PreparedAttachmentUpload
import io.github.hasid111.conduit.data.network.ProfilesListResult
import io.github.hasid111.conduit.data.network.ReadDataUrlResponse
import io.github.hasid111.conduit.data.network.SearchResultDto
import io.github.hasid111.conduit.data.network.SearchResultsResponse
import io.github.hasid111.conduit.data.network.SessionsListResponse
import io.github.hasid111.conduit.ui.theme.ConduitAccentPreset
import io.github.hasid111.conduit.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import android.util.Base64
import android.util.LruCache

data class StreamingTurnState(
    val sessionId: String,
    val isRunning: Boolean = false,
    val assistantBuffer: String = "",
    val reasoningBuffer: String = "",
    val activeToolName: String? = null,
    val waitStatusLine: String? = null,
    val executionGeneration: Long? = null,
)

/**
 * Central state coordinator bridging the Hermes HTTP/WebSocket gateway,
 * Android Keystore credentials, and Room local cache.
 */
class ConduitRepository(
    val authClient: HermesAuthClient,
    val gatewayClient: HermesGatewayClient,
    private val dao: ConduitDao,
    private val credentialStore: SecureCredentialStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Maps stored DB session IDs <-> live gateway session IDs returned by session.create / session.resume
    private val storedToLiveId = ConcurrentHashMap<String, String>()
    private val liveToStoredId = ConcurrentHashMap<String, String>()

    // LRU cache for decoded host images loaded via /api/fs/read-data-url (16 MB budget)
    private val imageCache = object : LruCache<String, ByteArray>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    @Volatile
    private var serverSearchSupported: Boolean = true

    val preferences: Flow<ConduitPreferences> = credentialStore.preferences
    val connectionState: StateFlow<GatewayConnectionState> = gatewayClient.connectionState
    val activeSessions: Flow<List<ChatSessionEntity>> = dao.observeActiveSessions()
    val archivedSessions: Flow<List<ChatSessionEntity>> = dao.observeArchivedSessions()
    val bots: Flow<List<BotProfileEntity>> = dao.observeBots()

    private val _pendingNeedsYou = MutableStateFlow<List<PendingNeedsYouItem>>(emptyList())
    val pendingNeedsYou: StateFlow<List<PendingNeedsYouItem>> = _pendingNeedsYou.asStateFlow()

    private val _streamingTurn = MutableStateFlow<StreamingTurnState?>(null)
    val streamingTurn: StateFlow<StreamingTurnState?> = _streamingTurn.asStateFlow()

    @Volatile
    private var activeBaseUrl: String? = null

    init {
        scope.launch {
            gatewayClient.events.collect { event ->
                runCatching { handleGatewayEvent(event) }
            }
        }
        scope.launch {
            gatewayClient.serverRequests.collect { req ->
                runCatching { handleClassicServerRequest(req) }
            }
        }
    }

    suspend fun probeHost(rawAddress: String): HermesProbeResult = authClient.probe(rawAddress)

    suspend fun connectAndSave(config: HermesConnectionConfig) {
        activeBaseUrl = config.baseUrl
        credentialStore.saveConnection(config)
        gatewayClient.connect(config)
    }

    suspend fun reconnectFromSaved(): Boolean {
        val saved = credentialStore.loadSavedConnection() ?: return false
        activeBaseUrl = saved.baseUrl
        gatewayClient.connect(saved)
        return true
    }

    suspend fun disconnectAndForget() {
        gatewayClient.disconnect()
        authClient.clearAuthState()
        credentialStore.clearConnection()
        activeBaseUrl = null
        storedToLiveId.clear()
        liveToStoredId.clear()
        _pendingNeedsYou.value = emptyList()
        _streamingTurn.value = null
    }

    suspend fun setBackgroundListenerEnabled(enabled: Boolean) =
        credentialStore.setBackgroundListenerEnabled(enabled)

    suspend fun setThemeMode(mode: ThemeMode) = credentialStore.setThemeMode(mode)

    suspend fun setAccentPreset(preset: ConduitAccentPreset) =
        credentialStore.setAccentPreset(preset)

    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>> =
        dao.observeMessages(sessionId)

    suspend fun refreshSessions(archived: Boolean = false) {
        val baseUrl = activeBaseUrl ?: return
        val archivedParam = if (archived) "only" else "exclude"
        val path = "/api/profiles/sessions?limit=200&offset=0&min_messages=1&archived=$archivedParam&order=recent&exclude_sources=cron,kanban,oneshot,tool"

        val parsed = runCatching {
            val raw = authClient.getString(baseUrl, path)
            ConduitJson.decodeFromString<SessionsListResponse>(raw).sessions
        }.getOrElse {
            val result = runCatching {
                gatewayClient.rpc(
                    method = "session.list",
                    params = buildJsonObject { put("limit", 200) },
                )
            }.getOrNull() ?: return
            runCatching {
                ConduitJson.decodeFromJsonElement<SessionsListResponse>(result).sessions
            }.getOrDefault(emptyList())
        }

        val entities = parsed
            .filter { it.resolvedId.isNotBlank() }
            .filterNot { it.source in EXCLUDED_SOURCES }
            .map { dto ->
                ChatSessionEntity(
                    id = dto.resolvedId,
                    title = dto.title?.takeIf { it.isNotBlank() } ?: "Untitled Chat",
                    preview = dto.preview.orEmpty(),
                    profile = dto.profile,
                    source = dto.source,
                    lastActiveMillis = dto.resolvedTimestampMillis,
                    pinned = dto.pinned.asFlexBoolean(),
                    unread = dto.unread.asFlexBoolean(),
                    archived = archived || dto.archived.asFlexBoolean(),
                    messageCount = dto.messageCount ?: 0,
                )
            }

        dao.clearSessionsByArchive(archived)
        dao.upsertSessions(entities)
    }

    suspend fun refreshBots() {
        val result = runCatching {
            gatewayClient.rpc(
                method = "profiles.list",
                params = buildJsonObject { put("include_sessions", true) },
            )
        }.getOrNull() ?: return

        val parsed = runCatching {
            ConduitJson.decodeFromJsonElement<ProfilesListResult>(result)
        }.getOrNull() ?: return

        val entities = parsed.profiles.map { dto ->
            val session = dto.canonicalSession ?: dto.lastSession
            val rawTs = session?.lastActive ?: 0.0
            val tsMillis = if (rawTs > 1_000_000_000_000.0) rawTs.toLong() else (rawTs * 1000.0).toLong()
            BotProfileEntity(
                name = dto.name,
                displayName = dto.displayName?.takeIf { it.isNotBlank() } ?: dto.name,
                description = dto.description.orEmpty(),
                model = dto.model,
                isDefault = dto.isDefault,
                canonicalSessionId = dto.canonicalSession?.resolvedId ?: dto.canonicalSession?.id,
                lastActiveMillis = tsMillis,
            )
        }
        dao.clearBots()
        dao.upsertBots(entities)
    }

    suspend fun openSession(sessionId: String, profile: String? = null) = withContext(Dispatchers.IO) {
        val params = buildJsonObject {
            put("session_id", sessionId)
            put("cols", 96)
            put("source", "desktop")
            if (!profile.isNullOrBlank()) put("profile", profile)
        }
        val result = runCatching {
            gatewayClient.rpc("session.resume", params)
        }.getOrNull() as? JsonObject ?: return@withContext

        val liveId = result["session_id"].asStringOrNull() ?: sessionId
        val storedId = result["stored_session_id"].asStringOrNull() ?: sessionId
        registerSessionMapping(storedId = storedId, liveId = liveId)
        if (storedId != sessionId) {
            registerSessionMapping(storedId = sessionId, liveId = liveId)
        }

        val messages = result["messages"] as? JsonArray
        if (messages != null) {
            val entities = messages.mapIndexedNotNull { index, element ->
                val obj = element as? JsonObject ?: return@mapIndexedNotNull null
                val role = obj["role"].asStringOrNull() ?: "assistant"
                val content = extractMessageContent(obj["content"])
                    .ifEmpty { extractMessageContent(obj["text"]) }
                val reasoning = obj["reasoning"].asStringOrNull()
                val toolName = obj["tool_name"].asStringOrNull()
                    ?: obj["name"].asStringOrNull()
                val rowId = obj["id"].asStringOrNull()
                    ?: obj["row_id"].asStringOrNull()
                    ?: "$sessionId-$index"
                ChatMessageEntity(
                    id = rowId,
                    sessionId = sessionId,
                    role = role,
                    content = content,
                    reasoning = reasoning,
                    toolName = toolName,
                    toolStatus = if (role == "tool") "done" else null,
                    timestampMillis = System.currentTimeMillis() - ((messages.size - index) * 1000L),
                    sortOrder = index,
                )
            }
            dao.clearMessagesForSession(sessionId)
            dao.upsertMessages(entities)
        }

        val isRunning = result["running"].asBooleanOrNull() == true
        val execGen = result["execution_generation"].asLongOrNull()
        _streamingTurn.value = StreamingTurnState(
            sessionId = sessionId,
            isRunning = isRunning,
            executionGeneration = execGen,
        )
    }

    suspend fun sendMessage(
        sessionId: String?,
        text: String,
        profile: String? = null,
        attachments: List<PreparedAttachmentUpload> = emptyList(),
    ): String = withContext(Dispatchers.IO) {
        val (storedId, liveId) = if (sessionId == null) {
            createNewSession(profile = profile)
        } else {
            val existingLive = storedToLiveId[sessionId]
            if (existingLive != null) {
                sessionId to existingLive
            } else {
                val resumedLive = resumeForLiveId(sessionId = sessionId, profile = profile)
                sessionId to resumedLive
            }
        }

        val isCanonical = gatewayClient.sessionAuthority.value
        val attachedImageRefs = mutableListOf<Pair<String, String>>() // path to mime
        val attachedFileRefs = mutableListOf<String>()

        for (item in attachments) {
            val uploadTimeoutMs = maxOf(120_000L, (item.base64Content.length / 64L) + 15_000L)
            var uploadedAsImage = false
            if (item.isImage) {
                val imgParams = buildJsonObject {
                    put("session_id", liveId)
                    put("content_base64", item.base64Content)
                    put("filename", item.displayName)
                    if (!profile.isNullOrBlank()) put("profile", profile)
                }
                val imgRes = runCatching {
                    gatewayClient.rpc("image.attach_bytes", imgParams, timeoutMillis = uploadTimeoutMs)
                }
                val obj = imgRes.getOrNull() as? JsonObject
                val path = obj?.get("path").asStringOrNull()
                if (path != null) {
                    val mime = obj?.get("mime").asStringOrNull() ?: item.mimeType
                    attachedImageRefs += (path to mime)
                    uploadedAsImage = true
                }
            }
            if (!uploadedAsImage) {
                val fileParams = buildJsonObject {
                    put("session_id", liveId)
                    put("data_url", "data:${item.mimeType};base64,${item.base64Content}")
                    put("name", item.displayName)
                    put("path", "")
                    if (!profile.isNullOrBlank()) put("profile", profile)
                }
                val fileRes = gatewayClient.rpc("file.attach", fileParams, timeoutMillis = uploadTimeoutMs) as? JsonObject
                val refText = fileRes?.get("ref_text").asStringOrNull()
                    ?: fileRes?.get("path").asStringOrNull()?.let { "@file:$it" }
                if (!refText.isNullOrBlank()) {
                    attachedFileRefs += refText
                }
            }
        }

        val composedText = buildString {
            if (attachedFileRefs.isNotEmpty()) {
                append(attachedFileRefs.joinToString("\n"))
                if (text.isNotBlank()) append("\n\n")
            }
            append(text)
        }

        val optimisticDisplay = buildString {
            attachedImageRefs.forEach { (path, _) -> append("@image:$path\n") }
            append(composedText)
        }.trim()

        // Optimistically insert user message into Room cache under storedId
        dao.upsertMessages(
            listOf(
                ChatMessageEntity(
                    id = "local-${UUID.randomUUID()}",
                    sessionId = storedId,
                    role = "user",
                    content = optimisticDisplay.ifBlank { text },
                    timestampMillis = System.currentTimeMillis(),
                    sortOrder = Int.MAX_VALUE / 2,
                )
            )
        )

        val params = buildJsonObject {
            put("session_id", liveId)
            put("text", composedText)
            if (!profile.isNullOrBlank()) put("profile", profile)
            if (isCanonical) {
                put("submission_id", UUID.randomUUID().toString())
                if (attachedImageRefs.isNotEmpty()) {
                    put(
                        "attachments",
                        buildJsonArray {
                            attachedImageRefs.forEach { (path, mime) ->
                                add(
                                    buildJsonObject {
                                        put("path", path)
                                        put("mime", mime)
                                    }
                                )
                            }
                        }
                    )
                }
            }
        }

        try {
            gatewayClient.rpc("prompt.submit", params)
        } catch (t: Throwable) {
            if (!isCanonical && attachedImageRefs.isNotEmpty()) {
                attachedImageRefs.forEach { (path, _) ->
                    runCatching {
                        gatewayClient.rpc(
                            "image.detach",
                            buildJsonObject {
                                put("session_id", liveId)
                                put("path", path)
                                if (!profile.isNullOrBlank()) put("profile", profile)
                            },
                            timeoutMillis = 10_000L,
                        )
                    }
                }
            }
            throw t
        }

        _streamingTurn.value = StreamingTurnState(
            sessionId = storedId,
            isRunning = true,
            executionGeneration = _streamingTurn.value?.executionGeneration,
        )
        storedId
    }

    suspend fun loadHostImageBytes(path: String, profile: String? = null): ByteArray? =
        withContext(Dispatchers.IO) {
            val cacheKey = "${profile.orEmpty()}::$path"
            imageCache.get(cacheKey)?.let { return@withContext it }

            val baseUrl = activeBaseUrl ?: return@withContext null
            val encodedPath = URLEncoder.encode(path, StandardCharsets.UTF_8.name())
            val profileParam = if (!profile.isNullOrBlank()) {
                "&profile=${URLEncoder.encode(profile, StandardCharsets.UTF_8.name())}"
            } else {
                ""
            }
            val raw = runCatching {
                authClient.getString(baseUrl, "/api/fs/read-data-url?path=$encodedPath$profileParam")
            }.getOrNull() ?: return@withContext null

            val dataUrl = runCatching {
                ConduitJson.decodeFromString<ReadDataUrlResponse>(raw).dataUrl
            }.getOrNull() ?: return@withContext null

            val base64Part = dataUrl.substringAfter("base64,", "")
            if (base64Part.isBlank()) return@withContext null

            runCatching {
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                if (bytes.isNotEmpty()) imageCache.put(cacheKey, bytes)
                bytes
            }.getOrNull()
        }

    suspend fun searchSessions(query: String): List<SearchResultDto> = withContext(Dispatchers.IO) {
        val baseUrl = activeBaseUrl ?: return@withContext emptyList()
        if (!serverSearchSupported || query.trim().length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        val path = "/api/sessions/search?q=$encoded&limit=60&exclude_sources=kanban,oneshot,tool"
        runCatching {
            val raw = authClient.getString(baseUrl, path)
            ConduitJson.decodeFromString<SearchResultsResponse>(raw).results
        }.onFailure { err ->
            val msg = err.message.orEmpty()
            if (msg.contains("HTTP 404") || msg.contains("HTTP 405") || msg.contains("HTTP 410")) {
                serverSearchSupported = false
            }
        }.getOrDefault(emptyList())
    }

    suspend fun stopStreaming(sessionId: String, profile: String? = null) {
        val liveId = storedToLiveId[sessionId] ?: sessionId
        val isCanonical = gatewayClient.sessionAuthority.value
        val params = buildJsonObject {
            put("session_id", liveId)
            if (!profile.isNullOrBlank()) put("profile", profile)
            if (isCanonical) {
                _streamingTurn.value?.executionGeneration?.let { put("execution_generation", it) }
            }
        }
        runCatching { gatewayClient.rpc("session.interrupt", params) }
        _streamingTurn.update { current ->
            if (current?.sessionId == sessionId) current.copy(isRunning = false) else current
        }
    }

    suspend fun respondToApproval(item: PendingNeedsYouItem, choice: String) {
        val liveId = storedToLiveId[item.sessionId] ?: item.sessionId
        if (item.isCanonicalAuthority) {
            val params = buildJsonObject {
                put("session_id", liveId)
                put("prompt_id", item.id)
                put("choice", choice)
                item.executionGeneration?.let { put("execution_generation", it) }
            }
            gatewayClient.rpc("approval.respond", params, timeoutMillis = 300_000L)
        } else {
            val reqId = item.serverRequestId ?: item.id
            gatewayClient.replyToServerRequest(
                requestId = reqId,
                result = buildJsonObject { put("choice", choice) },
            )
        }
        _pendingNeedsYou.update { list -> list.filterNot { it.id == item.id } }
    }

    suspend fun answerClarify(item: PendingNeedsYouItem, answer: String) {
        val liveId = storedToLiveId[item.sessionId] ?: item.sessionId
        if (item.isCanonicalAuthority) {
            val params = buildJsonObject {
                put("session_id", liveId)
                put("prompt_id", item.id)
                put("answer", answer)
                item.executionGeneration?.let { put("execution_generation", it) }
            }
            gatewayClient.rpc("clarify.respond", params)
        } else {
            val reqId = item.serverRequestId ?: item.id
            gatewayClient.rpc(
                method = "clarify.lock",
                params = buildJsonObject {
                    put("request_id", reqId)
                    put("question_id", "0")
                    put("answer", answer)
                },
            )
        }
        _pendingNeedsYou.update { list -> list.filterNot { it.id == item.id } }
    }

    suspend fun setSessionArchived(sessionId: String, archived: Boolean, profile: String? = null) =
        withContext(Dispatchers.IO) {
            patchSessionWithSnapshot(sessionId, profile) { put("archived", archived) }
            refreshSessions(archived = false)
            refreshSessions(archived = true)
        }

    suspend fun togglePinSession(sessionId: String, pinned: Boolean, profile: String? = null) =
        withContext(Dispatchers.IO) {
            patchSessionWithSnapshot(sessionId, profile) { put("pinned", pinned) }
            refreshSessions(archived = false)
        }

    suspend fun renameSession(sessionId: String, newTitle: String, profile: String? = null) =
        withContext(Dispatchers.IO) {
            patchSessionWithSnapshot(sessionId, profile) { put("title", newTitle.trim()) }
            refreshSessions(archived = false)
            refreshSessions(archived = true)
        }

    suspend fun deleteSession(sessionId: String, profile: String? = null) =
        withContext(Dispatchers.IO) {
            val baseUrl = activeBaseUrl ?: return@withContext
            val snap = fetchMutationSnapshot(baseUrl, sessionId, profile)
            val queryParts = mutableListOf<String>()
            if (!profile.isNullOrBlank()) {
                queryParts += "profile=${URLEncoder.encode(profile, StandardCharsets.UTF_8.name())}"
            }
            snap?.runtimeRevision?.takeIf { it >= 0 }?.let { rev ->
                queryParts += "request_id=${UUID.randomUUID()}"
                queryParts += "expected_revision=$rev"
                snap.runtimeGeneration?.let { gen -> queryParts += "expected_generation=$gen" }
            }
            val qs = if (queryParts.isNotEmpty()) "?${queryParts.joinToString("&")}" else ""
            runCatching { authClient.delete(baseUrl, "/api/sessions/$sessionId$qs") }
            dao.clearMessagesForSession(sessionId)
            refreshSessions(archived = false)
            refreshSessions(archived = true)
        }

    private suspend fun patchSessionWithSnapshot(
        sessionId: String,
        profile: String?,
        fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
    ) {
        val baseUrl = activeBaseUrl ?: return
        val profileQuery = if (!profile.isNullOrBlank()) {
            "?profile=${URLEncoder.encode(profile, StandardCharsets.UTF_8.name())}"
        } else {
            ""
        }
        repeat(2) { attempt ->
            val snap = fetchMutationSnapshot(baseUrl, sessionId, profile)
            val body = buildJsonObject {
                fields()
                if (!profile.isNullOrBlank()) put("profile", profile)
                snap?.runtimeRevision?.takeIf { it >= 0 }?.let { rev ->
                    put("request_id", UUID.randomUUID().toString())
                    put("expected_revision", rev)
                    snap.runtimeGeneration?.let { gen -> put("expected_generation", gen) }
                }
            }.toString()
            val result = runCatching {
                authClient.patchJson(baseUrl, "/api/sessions/$sessionId$profileQuery", body)
            }
            if (result.isSuccess) return
            val errMsg = result.exceptionOrNull()?.message.orEmpty()
            if (attempt > 0 || !errMsg.contains("HTTP 409")) return
        }
    }

    private suspend fun fetchMutationSnapshot(
        baseUrl: String,
        sessionId: String,
        profile: String?,
    ): MutationSnapshotDto? {
        val profileQuery = if (!profile.isNullOrBlank()) {
            "?profile=${URLEncoder.encode(profile, StandardCharsets.UTF_8.name())}"
        } else {
            ""
        }
        return runCatching {
            val raw = authClient.getString(baseUrl, "/api/sessions/$sessionId/mutation-snapshot$profileQuery")
            ConduitJson.decodeFromString<MutationSnapshotDto>(raw)
        }.getOrNull()
    }

    private suspend fun createNewSession(profile: String?): Pair<String, String> {
        val isCanonical = gatewayClient.sessionAuthority.value
        val params = buildJsonObject {
            put("source", if (isCanonical) "gui" else "desktop")
            if (!isCanonical) put("cols", 96)
            if (!profile.isNullOrBlank()) put("profile", profile)
        }
        val result = gatewayClient.rpc("session.create", params) as? JsonObject
            ?: throw IOException("Hermes did not return a valid session from session.create")
        val liveId = result["session_id"].asStringOrNull()
            ?: throw IOException("Hermes session.create response missing session_id")
        val storedId = result["stored_session_id"].asStringOrNull() ?: liveId
        registerSessionMapping(storedId = storedId, liveId = liveId)
        return storedId to liveId
    }

    private suspend fun resumeForLiveId(sessionId: String, profile: String?): String {
        val params = buildJsonObject {
            put("session_id", sessionId)
            put("cols", 96)
            put("source", "desktop")
            put("omit_messages", true)
            if (!profile.isNullOrBlank()) put("profile", profile)
        }
        val result = gatewayClient.rpc("session.resume", params) as? JsonObject
        val liveId = result?.get("session_id").asStringOrNull() ?: sessionId
        registerSessionMapping(storedId = sessionId, liveId = liveId)
        return liveId
    }

    private fun registerSessionMapping(storedId: String, liveId: String) {
        storedToLiveId[storedId] = liveId
        liveToStoredId[liveId] = storedId
    }

    private fun resolveStoredId(liveOrStoredId: String): String =
        liveToStoredId[liveOrStoredId] ?: liveOrStoredId

    private suspend fun handleGatewayEvent(event: GatewayEventEnvelope) {
        when (event.type) {
            "gateway.ready" -> {
                storedToLiveId.clear()
                liveToStoredId.clear()
                refreshSessions(archived = false)
                refreshBots()
            }

            "sessions.changed", "session.title" -> {
                refreshSessions(archived = false)
            }

            "profiles.changed" -> {
                refreshBots()
            }

            "message.start" -> {
                val rawSid = event.sessionId ?: return
                val sid = resolveStoredId(rawSid)
                _streamingTurn.value = StreamingTurnState(
                    sessionId = sid,
                    isRunning = true,
                    executionGeneration = event.executionGeneration,
                )
            }

            "message.delta" -> {
                val rawSid = event.sessionId ?: return
                val sid = resolveStoredId(rawSid)
                val chunk = event.payload["text"].asStringOrNull()
                _streamingTurn.update { current ->
                    val base = if (current?.sessionId == sid) current else StreamingTurnState(sid, isRunning = true)
                    if (chunk == null) {
                        base
                    } else {
                        base.copy(isRunning = true, assistantBuffer = base.assistantBuffer + chunk)
                    }
                }
            }

            "reasoning.delta", "reasoning.available" -> {
                val rawSid = event.sessionId ?: return
                val sid = resolveStoredId(rawSid)
                val chunk = event.payload["text"].asStringOrNull().orEmpty()
                _streamingTurn.update { current ->
                    val base = if (current?.sessionId == sid) current else StreamingTurnState(sid, isRunning = true)
                    base.copy(reasoningBuffer = base.reasoningBuffer + chunk)
                }
            }

            "thinking.delta" -> {
                val rawSid = event.sessionId ?: return
                val sid = resolveStoredId(rawSid)
                val statusLine = event.payload["text"].asStringOrNull()
                _streamingTurn.update { current ->
                    if (current?.sessionId == sid) current.copy(waitStatusLine = statusLine) else current
                }
            }

            "tool.start" -> {
                val rawSid = event.sessionId ?: return
                val sid = resolveStoredId(rawSid)
                val name = event.payload["name"].asStringOrNull() ?: "tool"
                _streamingTurn.update { current ->
                    val base = if (current?.sessionId == sid) current else StreamingTurnState(sid, isRunning = true)
                    base.copy(activeToolName = name)
                }
            }

            "tool.complete" -> {
                val rawSid = event.sessionId ?: return
                val sid = resolveStoredId(rawSid)
                _streamingTurn.update { current ->
                    if (current?.sessionId == sid) current.copy(activeToolName = null) else current
                }
            }

            "message.complete", "message.interrupted", "session.interrupted" -> {
                val rawSid = event.sessionId ?: return
                val sid = resolveStoredId(rawSid)
                val finalText = event.payload["text"].asStringOrNull()?.takeIf { it.isNotBlank() }
                    ?: _streamingTurn.value?.takeIf { it.sessionId == sid }?.assistantBuffer
                val reasoning = event.payload["reasoning"].asStringOrNull()?.takeIf { it.isNotBlank() }
                    ?: _streamingTurn.value?.takeIf { it.sessionId == sid }?.reasoningBuffer?.takeIf { it.isNotBlank() }

                if (!finalText.isNullOrBlank()) {
                    dao.upsertMessages(
                        listOf(
                            ChatMessageEntity(
                                id = "assistant-${UUID.randomUUID()}",
                                sessionId = sid,
                                role = "assistant",
                                content = finalText,
                                reasoning = reasoning,
                                timestampMillis = System.currentTimeMillis(),
                                sortOrder = Int.MAX_VALUE / 2 + 1,
                            )
                        )
                    )
                }
                _streamingTurn.update { current ->
                    if (current?.sessionId == sid) {
                        current.copy(isRunning = false, assistantBuffer = "", reasoningBuffer = "", activeToolName = null, waitStatusLine = null)
                    } else {
                        current
                    }
                }
                refreshSessions(archived = false)
            }

            "approval.request" -> {
                val rawSid = event.sessionId ?: return
                val sid = resolveStoredId(rawSid)
                val promptId = event.payload["prompt_id"].asStringOrNull() ?: return
                val choices = event.payload["choices"].asStringList()
                    .takeIf { it.isNotEmpty() }
                    ?: listOf("once", "session", "always", "deny")
                val item = PendingNeedsYouItem(
                    id = promptId,
                    sessionId = sid,
                    kind = NeedsYouKind.Approval,
                    title = "Approval needed",
                    summary = event.payload["description"].asStringOrNull() ?: "Hermes wants to run a command",
                    command = event.payload["command"].asStringOrNull(),
                    choices = choices,
                    isCanonicalAuthority = true,
                    executionGeneration = event.payload["execution_generation"].asLongOrNull()
                        ?: event.executionGeneration,
                )
                addPendingNeedsYou(item)
            }

            "clarify.request" -> {
                val rawSid = event.sessionId ?: return
                val sid = resolveStoredId(rawSid)
                val promptId = event.payload["prompt_id"].asStringOrNull() ?: return
                val choices = event.payload["choices"].asStringList()
                val item = PendingNeedsYouItem(
                    id = promptId,
                    sessionId = sid,
                    kind = NeedsYouKind.Clarify,
                    title = "Question from Hermes",
                    summary = event.payload["question"].asStringOrNull() ?: "Hermes has a question",
                    choices = choices,
                    isCanonicalAuthority = true,
                    executionGeneration = event.payload["execution_generation"].asLongOrNull()
                        ?: event.executionGeneration,
                )
                addPendingNeedsYou(item)
            }

            "approval.settled", "clarify.settled" -> {
                val promptId = event.payload["prompt_id"].asStringOrNull() ?: return
                _pendingNeedsYou.update { list -> list.filterNot { it.id == promptId } }
            }

            "request.cancel" -> {
                val reqId = event.payload["id"].asStringOrNull() ?: return
                _pendingNeedsYou.update { list -> list.filterNot { it.id == reqId || it.serverRequestId == reqId } }
            }
        }
    }

    private fun handleClassicServerRequest(req: ClassicServerRequest) {
        val rawSid = req.params["session_id"].asStringOrNull() ?: return
        val sid = resolveStoredId(rawSid)
        when (req.method) {
            "approval" -> {
                val choices = req.params["choices"].asStringList()
                    .takeIf { it.isNotEmpty() }
                    ?: listOf("once", "session", "always", "deny")
                addPendingNeedsYou(
                    PendingNeedsYouItem(
                        id = req.id,
                        sessionId = sid,
                        kind = NeedsYouKind.Approval,
                        title = "Approval needed",
                        summary = req.params["description"].asStringOrNull()
                            ?: "Hermes wants to run a command",
                        command = req.params["command"].asStringOrNull(),
                        choices = choices,
                        isCanonicalAuthority = false,
                        serverRequestId = req.id,
                    )
                )
            }

            "clarify" -> {
                val firstQuestion = (req.params["questions"] as? JsonArray)?.firstOrNull() as? JsonObject
                val questionText = firstQuestion?.get("question").asStringOrNull()
                    ?: "Hermes has a question"
                val choices = firstQuestion?.get("choices").asStringList()
                addPendingNeedsYou(
                    PendingNeedsYouItem(
                        id = req.id,
                        sessionId = sid,
                        kind = NeedsYouKind.Clarify,
                        title = "Question from Hermes",
                        summary = questionText,
                        choices = choices,
                        isCanonicalAuthority = false,
                        serverRequestId = req.id,
                    )
                )
            }
        }
    }

    private fun addPendingNeedsYou(item: PendingNeedsYouItem) {
        _pendingNeedsYou.update { existing ->
            existing.filterNot { it.id == item.id } + item
        }
    }

    companion object {
        private val EXCLUDED_SOURCES = setOf("cron", "kanban", "oneshot", "tool")

        internal fun extractMessageContent(element: JsonElement?): String = when (element) {
            null -> ""
            is JsonPrimitive -> element.contentOrNull.orEmpty()
            is JsonArray -> element.mapNotNull { part ->
                when (part) {
                    is JsonPrimitive -> part.contentOrNull
                    is JsonObject -> part["text"].asStringOrNull() ?: part["content"].asStringOrNull()
                    else -> null
                }
            }.joinToString("\n")
            is JsonObject -> element["text"].asStringOrNull() ?: element["content"].asStringOrNull() ?: ""
        }
    }
}

private fun JsonElement?.asStringOrNull(): String? = (this as? JsonPrimitive)?.contentOrNull

private fun JsonElement?.asLongOrNull(): Long? = (this as? JsonPrimitive)?.longOrNull

private fun JsonElement?.asBooleanOrNull(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull

private fun JsonElement?.asStringList(): List<String> =
    (this as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

private fun JsonElement?.asFlexBoolean(): Boolean {
    val prim = this as? JsonPrimitive ?: return false
    prim.booleanOrNull?.let { return it }
    prim.intOrNull?.let { return it != 0 }
    return false
}
