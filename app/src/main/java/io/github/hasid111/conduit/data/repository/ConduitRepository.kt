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
import io.github.hasid111.conduit.data.network.NeedsYouKind
import io.github.hasid111.conduit.data.network.PendingNeedsYouItem
import io.github.hasid111.conduit.data.network.ProfilesListResult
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.UUID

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
            gatewayClient.events.collect { handleGatewayEvent(it) }
        }
        scope.launch {
            gatewayClient.serverRequests.collect { handleClassicServerRequest(it) }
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
            // Fallback to JSON-RPC session.list on older Hermes builds
            val result = gatewayClient.rpc(
                method = "session.list",
                params = buildJsonObject { put("limit", 200) },
            ) ?: return
            ConduitJson.decodeFromJsonElement<SessionsListResponse>(result).sessions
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

    suspend fun openSession(sessionId: String, profile: String? = null) {
        val params = buildJsonObject {
            put("session_id", sessionId)
            put("cols", 96)
            put("source", "desktop")
            if (!profile.isNullOrBlank()) put("profile", profile)
        }
        val result = runCatching {
            gatewayClient.rpc("session.resume", params)
        }.getOrNull()?.jsonObject ?: return

        val messages = result["messages"] as? JsonArray ?: return
        val entities = messages.mapIndexedNotNull { index, element ->
            val obj = element as? JsonObject ?: return@mapIndexedNotNull null
            val role = obj["role"]?.jsonPrimitive?.contentOrNull ?: "assistant"
            val content = obj["content"]?.jsonPrimitive?.contentOrNull
                ?: obj["text"]?.jsonPrimitive?.contentOrNull
                ?: ""
            val reasoning = obj["reasoning"]?.jsonPrimitive?.contentOrNull
            val toolName = obj["tool_name"]?.jsonPrimitive?.contentOrNull
                ?: obj["name"]?.jsonPrimitive?.contentOrNull
            val rowId = obj["id"]?.jsonPrimitive?.contentOrNull
                ?: obj["row_id"]?.jsonPrimitive?.contentOrNull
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

        val isRunning = result["running"]?.jsonPrimitive?.booleanOrNull == true
        val execGen = result["execution_generation"]?.jsonPrimitive?.longOrNull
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
    ): String {
        val resolvedSessionId = sessionId ?: createNewSession(profile = profile)

        // Optimistically insert user message into Room cache
        dao.upsertMessages(
            listOf(
                ChatMessageEntity(
                    id = "local-${UUID.randomUUID()}",
                    sessionId = resolvedSessionId,
                    role = "user",
                    content = text,
                    timestampMillis = System.currentTimeMillis(),
                    sortOrder = Int.MAX_VALUE / 2,
                )
            )
        )

        val isCanonical = gatewayClient.sessionAuthority.value
        val params = buildJsonObject {
            put("session_id", resolvedSessionId)
            put("text", text)
            if (!profile.isNullOrBlank()) put("profile", profile)
            if (isCanonical) put("submission_id", UUID.randomUUID().toString())
        }
        gatewayClient.rpc("prompt.submit", params)
        _streamingTurn.value = StreamingTurnState(
            sessionId = resolvedSessionId,
            isRunning = true,
            executionGeneration = _streamingTurn.value?.executionGeneration,
        )
        return resolvedSessionId
    }

    suspend fun stopStreaming(sessionId: String, profile: String? = null) {
        val isCanonical = gatewayClient.sessionAuthority.value
        val params = buildJsonObject {
            put("session_id", sessionId)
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
        if (item.isCanonicalAuthority) {
            val params = buildJsonObject {
                put("session_id", item.sessionId)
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
        if (item.isCanonicalAuthority) {
            val params = buildJsonObject {
                put("session_id", item.sessionId)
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

    suspend fun setSessionArchived(sessionId: String, archived: Boolean) {
        val baseUrl = activeBaseUrl ?: return
        val body = buildJsonObject { put("archived", archived) }.toString()
        runCatching {
            authClient.patchJson(baseUrl, "/api/sessions/$sessionId", body)
        }
        refreshSessions(archived = false)
        refreshSessions(archived = true)
    }

    private suspend fun createNewSession(profile: String?): String {
        val isCanonical = gatewayClient.sessionAuthority.value
        val params = buildJsonObject {
            put("source", if (isCanonical) "gui" else "desktop")
            if (!isCanonical) put("cols", 96)
            if (!profile.isNullOrBlank()) put("profile", profile)
        }
        val result = gatewayClient.rpc("session.create", params)?.jsonObject
        return result?.get("stored_session_id")?.jsonPrimitive?.contentOrNull
            ?: result?.get("session_id")?.jsonPrimitive?.contentOrNull
            ?: UUID.randomUUID().toString()
    }

    private suspend fun handleGatewayEvent(event: GatewayEventEnvelope) {
        when (event.type) {
            "gateway.ready" -> {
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
                val sid = event.sessionId ?: return
                _streamingTurn.value = StreamingTurnState(
                    sessionId = sid,
                    isRunning = true,
                    executionGeneration = event.executionGeneration,
                )
            }

            "message.delta" -> {
                val sid = event.sessionId ?: return
                val chunk = event.payload["text"]?.jsonPrimitive?.contentOrNull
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
                val sid = event.sessionId ?: return
                val chunk = event.payload["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                _streamingTurn.update { current ->
                    val base = if (current?.sessionId == sid) current else StreamingTurnState(sid, isRunning = true)
                    base.copy(reasoningBuffer = base.reasoningBuffer + chunk)
                }
            }

            "thinking.delta" -> {
                val sid = event.sessionId ?: return
                val statusLine = event.payload["text"]?.jsonPrimitive?.contentOrNull
                _streamingTurn.update { current ->
                    if (current?.sessionId == sid) current.copy(waitStatusLine = statusLine) else current
                }
            }

            "tool.start" -> {
                val sid = event.sessionId ?: return
                val name = event.payload["name"]?.jsonPrimitive?.contentOrNull ?: "tool"
                _streamingTurn.update { current ->
                    val base = if (current?.sessionId == sid) current else StreamingTurnState(sid, isRunning = true)
                    base.copy(activeToolName = name)
                }
            }

            "tool.complete" -> {
                val sid = event.sessionId ?: return
                _streamingTurn.update { current ->
                    if (current?.sessionId == sid) current.copy(activeToolName = null) else current
                }
            }

            "message.complete", "message.interrupted", "session.interrupted" -> {
                val sid = event.sessionId ?: return
                val finalText = event.payload["text"]?.jsonPrimitive?.contentOrNull
                    ?: _streamingTurn.value?.takeIf { it.sessionId == sid }?.assistantBuffer
                val reasoning = event.payload["reasoning"]?.jsonPrimitive?.contentOrNull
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
                val sid = event.sessionId ?: return
                val promptId = event.payload["prompt_id"]?.jsonPrimitive?.contentOrNull ?: return
                val choices = event.payload["choices"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    ?.takeIf { it.isNotEmpty() }
                    ?: listOf("once", "session", "always", "deny")
                val item = PendingNeedsYouItem(
                    id = promptId,
                    sessionId = sid,
                    kind = NeedsYouKind.Approval,
                    title = "Approval needed",
                    summary = event.payload["description"]?.jsonPrimitive?.contentOrNull ?: "Hermes wants to run a command",
                    command = event.payload["command"]?.jsonPrimitive?.contentOrNull,
                    choices = choices,
                    isCanonicalAuthority = true,
                    executionGeneration = event.payload["execution_generation"]?.jsonPrimitive?.longOrNull
                        ?: event.executionGeneration,
                )
                addPendingNeedsYou(item)
            }

            "clarify.request" -> {
                val sid = event.sessionId ?: return
                val promptId = event.payload["prompt_id"]?.jsonPrimitive?.contentOrNull ?: return
                val choices = event.payload["choices"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    .orEmpty()
                val item = PendingNeedsYouItem(
                    id = promptId,
                    sessionId = sid,
                    kind = NeedsYouKind.Clarify,
                    title = "Question from Hermes",
                    summary = event.payload["question"]?.jsonPrimitive?.contentOrNull ?: "Hermes has a question",
                    choices = choices,
                    isCanonicalAuthority = true,
                    executionGeneration = event.payload["execution_generation"]?.jsonPrimitive?.longOrNull
                        ?: event.executionGeneration,
                )
                addPendingNeedsYou(item)
            }

            "approval.settled", "clarify.settled" -> {
                val promptId = event.payload["prompt_id"]?.jsonPrimitive?.contentOrNull ?: return
                _pendingNeedsYou.update { list -> list.filterNot { it.id == promptId } }
            }

            "request.cancel" -> {
                val reqId = event.payload["id"]?.jsonPrimitive?.contentOrNull ?: return
                _pendingNeedsYou.update { list -> list.filterNot { it.id == reqId || it.serverRequestId == reqId } }
            }
        }
    }

    private fun handleClassicServerRequest(req: ClassicServerRequest) {
        val sid = req.params["session_id"]?.jsonPrimitive?.contentOrNull ?: return
        when (req.method) {
            "approval" -> {
                val choices = req.params["choices"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    ?.takeIf { it.isNotEmpty() }
                    ?: listOf("once", "session", "always", "deny")
                addPendingNeedsYou(
                    PendingNeedsYouItem(
                        id = req.id,
                        sessionId = sid,
                        kind = NeedsYouKind.Approval,
                        title = "Approval needed",
                        summary = req.params["description"]?.jsonPrimitive?.contentOrNull
                            ?: "Hermes wants to run a command",
                        command = req.params["command"]?.jsonPrimitive?.contentOrNull,
                        choices = choices,
                        isCanonicalAuthority = false,
                        serverRequestId = req.id,
                    )
                )
            }

            "clarify" -> {
                val firstQuestion = req.params["questions"]?.jsonArray?.firstOrNull()?.jsonObject
                val questionText = firstQuestion?.get("question")?.jsonPrimitive?.contentOrNull
                    ?: "Hermes has a question"
                val choices = firstQuestion?.get("choices")?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    .orEmpty()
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
    }
}

private fun JsonElement?.asFlexBoolean(): Boolean {
    val prim = this as? JsonPrimitive ?: return false
    prim.booleanOrNull?.let { return it }
    prim.intOrNull?.let { return it != 0 }
    return false
}
