package io.github.hasid111.conduit.data.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

val ConduitJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
    explicitNulls = false
}

enum class HermesAuthMode(val wireName: String) {
    Open("open"),
    Token("token"),
    Password("password"),
    OAuth("oauth"),
    ;

    companion object {
        fun fromWire(value: String?): HermesAuthMode =
            entries.firstOrNull { it.wireName == value } ?: Open
    }
}

@Serializable
data class AuthProviderInfo(
    val name: String,
    @SerialName("supports_password") val supportsPassword: Boolean? = null,
    @SerialName("supports_session") val supportsSession: Boolean? = null,
)

@Serializable
data class AuthProvidersResponse(
    @SerialName("auth_flows") val authFlows: List<String> = emptyList(),
    val providers: List<AuthProviderInfo> = emptyList(),
)

// ── OAuth / OIDC support ──────────────────────────────────────────────

@Serializable
data class OAuthConfig(
    val authorizationUrl: String,
    val tokenUrl: String,
    val clientId: String,
    val redirectUri: String,
    val scopes: List<String> = emptyList(),
) : java.io.Serializable

@Serializable
data class OAuthTokenResponse(
    val access_token: String,
    val token_type: String = "Bearer",
    val expires_in: Int? = null,
    val refresh_token: String? = null,
    val id_token: String? = null,
)

@Serializable
data class HermesStatusResponse(
    val version: String? = null,
    @SerialName("auth_required") val authRequired: Boolean? = null,
    @SerialName("auth_providers") val authProviders: List<String> = emptyList(),
    @SerialName("auth_flows") val authFlows: List<String> = emptyList(),
)

data class HermesProbeResult(
    val baseUrl: String,
    val version: String?,
    val authRequired: Boolean,
    val supportedModes: List<HermesAuthMode>,
)

@Serializable
data class PasswordLoginRequest(
    val provider: String = "basic",
    val username: String,
    val password: String,
)

@Serializable
data class WsTicketResponse(
    val ticket: String,
)

@Serializable
data class JsonRpcRequest(
    val jsonrpc: String = "2.0",
    val id: String,
    val method: String,
    val params: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class JsonRpcError(
    val code: Int = -1,
    val message: String = "Unknown RPC error",
    val data: JsonElement? = null,
)

@Serializable
data class JsonRpcFrame(
    val jsonrpc: String? = null,
    val id: String? = null,
    val method: String? = null,
    val params: JsonObject? = null,
    val result: JsonElement? = null,
    val error: JsonRpcError? = null,
)

@Serializable
data class GatewayEventEnvelope(
    val type: String,
    @SerialName("session_id") val sessionId: String? = null,
    val seq: Long? = null,
    @SerialName("replay_epoch") val replayEpoch: String? = null,
    @SerialName("authority_epoch") val authorityEpoch: Long? = null,
    @SerialName("execution_generation") val executionGeneration: Long? = null,
    @SerialName("admission_id") val admissionId: String? = null,
    val payload: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class GatewayReadyPayload(
    @SerialName("change_events") val changeEvents: Boolean = false,
    @SerialName("replay_epoch") val replayEpoch: String? = null,
    val heartbeat: Boolean = false,
    @SerialName("session_authority") val sessionAuthority: Boolean = false,
)

@Serializable
data class SessionsListResponse(
    val sessions: List<SessionSummaryDto> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("next_offset") val nextOffset: Int? = null,
)

@Serializable
data class SessionSummaryDto(
    val id: String? = null,
    @SerialName("session_id") val sessionId: String? = null,
    val title: String? = null,
    val preview: String? = null,
    val profile: String? = null,
    val source: String? = null,
    @SerialName("last_active") val lastActive: Double? = null,
    @SerialName("updated_at") val updatedAt: Double? = null,
    @SerialName("started_at") val startedAt: Double? = null,
    val pinned: JsonElement? = null,
    val unread: JsonElement? = null,
    val archived: JsonElement? = null,
    @SerialName("message_count") val messageCount: Int? = null,
) {
    val resolvedId: String
        get() = sessionId ?: id.orEmpty()

    val resolvedTimestampMillis: Long
        get() {
            val raw = lastActive ?: updatedAt ?: startedAt ?: 0.0
            return if (raw > 1_000_000_000_000.0) raw.toLong() else (raw * 1000.0).toLong()
        }
}

@Serializable
data class ProfilesListResult(
    val profiles: List<BotProfileDto> = emptyList(),
    @SerialName("bot_mode_protocol") val botModeProtocol: Boolean = false,
)

@Serializable
data class BotCanonicalSessionDto(
    val id: String? = null,
    @SerialName("resolved_id") val resolvedId: String? = null,
    val title: String? = null,
    val preview: String? = null,
    @SerialName("last_active") val lastActive: Double? = null,
)

@Serializable
data class BotProfileDto(
    val name: String,
    @SerialName("is_default") val isDefault: Boolean = false,
    val model: String? = null,
    val provider: String? = null,
    val description: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("has_avatar") val hasAvatar: Boolean = false,
    @SerialName("canonical_session") val canonicalSession: BotCanonicalSessionDto? = null,
    @SerialName("last_session") val lastSession: BotCanonicalSessionDto? = null,
    @SerialName("ui_meta") val uiMeta: JsonObject? = null,
)

@Serializable
data class WaitingListResponse(
    val ok: Boolean = false,
    @SerialName("card_answers") val cardAnswers: Boolean = false,
    val waiting: List<WaitingItemDto> = emptyList(),
)

@Serializable
data class WaitingDecisionQuestionDto(
    val qid: String = "0",
    val question: String = "",
    val choices: List<String> = emptyList(),
    @SerialName("multi_select") val multiSelect: Boolean = false,
)

@Serializable
data class WaitingDecisionDto(
    val kind: String = "",
    @SerialName("request_id") val requestId: String? = null,
    @SerialName("command_sha") val commandSha: String? = null,
    val command: String? = null,
    val questions: List<WaitingDecisionQuestionDto> = emptyList(),
)

@Serializable
data class WaitingItemDto(
    val id: String,
    val kind: String,
    @SerialName("session_ids") val sessionIds: List<String> = emptyList(),
    val title: String? = null,
    val summary: String? = null,
    val questions: Int = 0,
    val at: Double? = null,
    val room: String? = null,
    val decision: WaitingDecisionDto? = null,
)

@Serializable
data class SearchResultsResponse(
    val results: List<SearchResultDto> = emptyList(),
)

@Serializable
data class SearchResultDto(
    val id: String? = null,
    @SerialName("session_id") val sessionId: String? = null,
    val title: String? = null,
    val snippet: String? = null,
    val preview: String? = null,
    val profile: String? = null,
    val archived: Boolean = false,
) {
    val resolvedId: String
        get() = sessionId ?: id.orEmpty()
}

@Serializable
data class MutationSnapshotDto(
    @SerialName("runtime_revision") val runtimeRevision: Long? = null,
    @SerialName("runtime_generation") val runtimeGeneration: Long? = null,
)

@Serializable
data class ReadDataUrlResponse(
    val dataUrl: String? = null,
)

data class ClarifyQuestion(
    val qid: String,
    val question: String,
    val choices: List<String> = emptyList(),
    val multiSelect: Boolean = false,
    val lockedAnswer: String? = null,
)

enum class NeedsYouKind {
    Approval,
    Clarify,
}

data class PendingNeedsYouItem(
    val id: String,
    val sessionId: String,
    val kind: NeedsYouKind,
    val title: String,
    val summary: String,
    val command: String? = null,
    val choices: List<String> = listOf("once", "session", "always", "deny"),
    val questions: List<ClarifyQuestion> = emptyList(),
    val isCanonicalAuthority: Boolean = false,
    val executionGeneration: Long? = null,
    val serverRequestId: String? = null,
    val isPluginWaiting: Boolean = false,
    val commandSha: String? = null,
    val profile: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
data class GroupMemberDto(
    @SerialName("member_id") val memberId: String,
    val profile: String,
    val handle: String,
    @SerialName("display_name") val displayName: String? = null,
)

@Serializable
data class GroupRoomDto(
    @SerialName("room_id") val roomId: String,
    val name: String,
    val members: List<GroupMemberDto> = emptyList(),
    @SerialName("updated_at") val updatedAt: Double? = null,
    @SerialName("created_at") val createdAt: Double? = null,
    @SerialName("disbanded_at") val disbandedAt: Double? = null,
)

@Serializable
data class GroupsCapabilitiesDto(
    val methods: List<String> = emptyList(),
) {
    val isSupported: Boolean
        get() = REQUIRED_METHODS.all { it in methods }

    companion object {
        private val REQUIRED_METHODS = listOf(
            "groups.list",
            "groups.create",
            "groups.state",
            "groups.send",
            "groups.log",
        )
    }
}

@Serializable
data class GroupsListResultDto(
    val rooms: List<GroupRoomDto> = emptyList(),
    @SerialName("next_offset") val nextOffset: Int? = null,
)

data class GroupChatMessage(
    val eventId: String,
    val seq: Long,
    val senderName: String,
    val senderProfile: String?,
    val text: String,
    val isUser: Boolean,
    val isError: Boolean = false,
)

data class GroupPendingApproval(
    val requestId: String,
    val memberId: String,
    val taskId: String,
    val executionGeneration: Long,
    val command: String?,
    val description: String,
    val choices: List<String> = listOf("once", "deny"),
)

data class GroupRoomDetailState(
    val room: GroupRoomDto,
    val messages: List<GroupChatMessage> = emptyList(),
    val activeMemberNames: List<String> = emptyList(),
    val isRunning: Boolean = false,
    val pendingApprovals: List<GroupPendingApproval> = emptyList(),
    val lastCursor: Long = 0L,
)

@Serializable
data class ModelProviderDto(
    val slug: String,
    val name: String,
    val models: List<String> = emptyList(),
    @SerialName("is_current") val isCurrent: Boolean? = null,
    @SerialName("unavailable_models") val unavailableModels: List<String>? = null,
)

@Serializable
data class ModelOptionsResultDto(
    val providers: List<ModelProviderDto> = emptyList(),
    @SerialName("current_model") val currentModel: String? = null,
    @SerialName("current_provider") val currentProvider: String? = null,
)

data class ActiveChatMeta(
    val sessionId: String? = null,
    val model: String? = null,
    val provider: String? = null,
    val reasoning: String? = null,
    val yolo: Boolean = false,
    val contextPercent: Int? = null,
    val cwd: String? = null,
)

data class HostDiagnostics(
    val hermesVersion: String? = null,
    val sessionAuthority: Boolean = false,
    val pluginInstalled: Boolean = false,
    val pluginVersion: String? = null,
    val groupsSupported: Boolean = false,
)

object AuthProbeResolver {
    fun resolveSupportedModes(
        status: HermesStatusResponse,
        providers: AuthProvidersResponse?,
    ): List<HermesAuthMode> {
        val hasDeclaredProviders = providers != null && providers.providers.isNotEmpty()
        if (status.authRequired == false || (status.authRequired != true && !hasDeclaredProviders)) {
            return listOf(HermesAuthMode.Open)
        }

        val modes = mutableListOf<HermesAuthMode>()
        val supportsPassword = providers?.providers?.any { it.supportsPassword == true } == true ||
            (providers?.providers?.none { it.supportsPassword != null } != false &&
                status.authProviders.contains("basic"))
        if (supportsPassword) {
            modes += HermesAuthMode.Password
        }

        val supportsToken = status.authProviders.contains("session-token") ||
            providers?.providers?.any { it.name == "session-token" } == true
        if (supportsToken) {
            modes += HermesAuthMode.Token
        }

        if (modes.isEmpty()) {
            modes += HermesAuthMode.Password
            modes += HermesAuthMode.Token
        }
        return modes
    }
}
