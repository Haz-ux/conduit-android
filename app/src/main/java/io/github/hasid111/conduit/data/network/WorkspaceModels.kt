package io.github.hasid111.conduit.data.network

// --- Kanban Tasks (/api/plugins/kanban) ---

data class KanbanBoardRow(
    val slug: String,
    val name: String,
    val total: Int = 0,
    val current: Boolean = false,
)

data class KanbanTask(
    val id: String,
    val title: String,
    val body: String? = null,
    val assignee: String? = null,
    val status: String = "todo",
    val priority: Int = 0,
    val createdAtMillis: Long? = null,
    val latestSummary: String? = null,
    val lastFailureError: String? = null,
    val commentCount: Int = 0,
    val progressDone: Int? = null,
    val progressTotal: Int? = null,
    val blockKind: String? = null,
)

data class KanbanColumn(
    val name: String,
    val tasks: List<KanbanTask>,
)

data class KanbanBoardState(
    val boards: List<KanbanBoardRow> = emptyList(),
    val selectedSlug: String? = null,
    val columns: List<KanbanColumn> = emptyList(),
    val assignees: List<String> = emptyList(),
    val available: Boolean = true,
    val loading: Boolean = false,
    val error: String? = null,
)

data class KanbanComment(
    val id: String,
    val author: String,
    val body: String,
    val createdAtMillis: Long? = null,
)

data class KanbanTaskDetail(
    val task: KanbanTask,
    val comments: List<KanbanComment> = emptyList(),
)

// --- Scheduled Jobs (/api/cron/jobs) & Inbox (inbox.list / inbox.read) ---

data class CronJob(
    val id: String,
    val name: String,
    val prompt: String? = null,
    val enabled: Boolean = true,
    val state: String? = null,
    val deliver: String? = null,
    val scheduleDisplay: String? = null,
    val nextRunAt: String? = null,
    val lastRunAt: String? = null,
    val lastError: String? = null,
    val profile: String? = null,
) {
    val isFinished: Boolean get() = state.equals("completed", ignoreCase = true)
    val isActive: Boolean get() = enabled && !isFinished
}

data class CronRun(
    val key: String,
    val sessionId: String? = null,
    val title: String? = null,
    val preview: String? = null,
    val profile: String? = null,
    val startedAtMillis: Long? = null,
    val active: Boolean = false,
    val outputOnly: Boolean = false,
)

data class InboxItem(
    val sessionId: String,
    val jobId: String,
    val jobName: String,
    val deliveredAtSec: Long,
    val preview: String,
    val unread: Boolean,
    val running: Boolean,
    val profile: String? = null,
)

data class InboxState(
    val items: List<InboxItem> = emptyList(),
    val unreadCount: Int = 0,
    val available: Boolean = true,
    val usingCronFallback: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
)

// --- Pulse Briefings (/api/plugins/conduit_push/pulse) ---

data class PulseProposal(
    val id: Int,
    val kind: String,
    val line: String,
    val state: String,
    val note: String = "",
)

data class PulseCard(
    val id: Int,
    val kind: String,
    val level: String,
    val title: String,
    val quote: String = "",
    val news: String = "",
    val why: String = "",
    val profile: String = "",
    val chatId: String = "",
    val chatTitle: String = "",
    val topic: String = "",
    val createdAtMillis: Long? = null,
    val doneAtMillis: Long? = null,
    val dismissedAtMillis: Long? = null,
    val rating: String = "",
    val proposal: PulseProposal? = null,
) {
    val isCleared: Boolean get() = doneAtMillis != null || dismissedAtMillis != null
}

data class PulseFeedState(
    val cards: List<PulseCard> = emptyList(),
    val unseen: Int = 0,
    val quietToday: Boolean = false,
    val trouble: String = "",
    val available: Boolean = true,
    val enabled: Boolean = true,
    val loading: Boolean = false,
    val error: String? = null,
)

// --- Artifacts & Workspace Browser ---

data class ArtifactItem(
    val id: String,
    val kind: String,
    val source: String,
    val name: String,
    val path: String? = null,
    val url: String? = null,
    val exists: Boolean = true,
    val sizeBytes: Long? = null,
    val sessionId: String = "",
    val sessionTitle: String = "",
    val messageId: Int = 0,
    val timestampMillis: Long = 0L,
    val savedAtMillis: Long? = null,
    val note: String? = null,
)

data class WorkspaceEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long? = null,
    val mtimeMillis: Long? = null,
)

data class FilePreview(
    val path: String,
    val text: String,
    val binary: Boolean = false,
    val truncated: Boolean = false,
    val sizeBytes: Long? = null,
    val language: String = "text",
)

// --- Conduit Plugin 1-Tap Updater ---

data class PluginCapabilitiesState(
    val state: String = "unknown", // unknown | missing | reported
    val version: String? = null,
    val loadedVersion: String? = null,
    val restartNeeded: Boolean = false,
    val capabilities: List<String> = emptyList(),
    val managedBy: String? = null,
    val degraded: List<String> = emptyList(),
) {
    val canSelfUpdate: Boolean
        get() = state == "reported" && capabilities.contains("self-update") && managedBy == null
}

sealed interface PluginUpdateUiState {
    data object Idle : PluginUpdateUiState
    data class Updating(val step: String, val label: String) : PluginUpdateUiState
    data class Updated(val version: String?) : PluginUpdateUiState
    data class NeedsRestart(val detail: String?) : PluginUpdateUiState
    data class ScanHeld(val findings: List<String>) : PluginUpdateUiState
    data class Failed(val detail: String) : PluginUpdateUiState
}

// --- MCP Servers Command Center (Hermes v1.0 /api/mcp/servers) ---

data class McpServerItem(
    val name: String,
    val transport: String = "",
    val runs: String = "",
    val auth: String = "",
    val enabled: Boolean = true,
    val plugin: String = "",
)

data class McpToolInfo(
    val name: String,
    val description: String = "",
)

sealed interface McpTestResult {
    data object Testing : McpTestResult
    data class Success(val tools: List<McpToolInfo>) : McpTestResult
    data class Failed(val error: String) : McpTestResult
}

// --- Agent Memory, Skills, Toolsets & Usage (v0.3.0 Phase 9) ---

data class AgentMemoryState(
    val contextText: String = "",
    val personalityText: String = "",
    val canRecall: Boolean = false,
    val available: Boolean = true,
    val loading: Boolean = false,
    val error: String? = null,
)

data class HermesSkillItem(
    val name: String,
    val description: String = "",
    val category: String = "",
    val enabled: Boolean = true,
    val provenance: String = "",
    val usage: Int = 0,
    val locked: Boolean? = null,
)

data class HermesToolsetItem(
    val name: String,
    val label: String,
    val description: String = "",
    val enabled: Boolean = false,
    val configured: Boolean = true,
    val tools: List<String> = emptyList(),
)

data class UsageTokensSummary(
    val input: Long = 0L,
    val output: Long = 0L,
    val cacheRead: Long = 0L,
    val reasoning: Long = 0L,
    val estimatedCost: Double = 0.0,
    val actualCost: Double = 0.0,
    val sessions: Long = 0L,
    val apiCalls: Long = 0L,
) {
    val totalIo: Long get() = input + output
    val allTokens: Long get() = input + output + cacheRead
    val resolvedCost: Double get() = if (actualCost > 0.0) actualCost else estimatedCost
    val isEstimated: Boolean get() = actualCost <= 0.0
}

data class UsageDayPoint(
    val day: String,
    val usage: UsageTokensSummary,
)

data class ModelUsageRow(
    val model: String,
    val provider: String,
    val usage: UsageTokensSummary,
)

data class UsageReportState(
    val days: Int = 30,
    val totals: UsageTokensSummary = UsageTokensSummary(),
    val daily: List<UsageDayPoint> = emptyList(),
    val models: List<ModelUsageRow> = emptyList(),
    val available: Boolean = true,
    val loading: Boolean = false,
    val error: String? = null,
)
