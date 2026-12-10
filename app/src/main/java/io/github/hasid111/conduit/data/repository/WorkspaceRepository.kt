package io.github.hasid111.conduit.data.repository

import io.github.hasid111.conduit.data.network.AgentMemoryState
import io.github.hasid111.conduit.data.network.ArtifactItem
import io.github.hasid111.conduit.data.network.ConduitJson
import io.github.hasid111.conduit.data.network.CronJob
import io.github.hasid111.conduit.data.network.CronRun
import io.github.hasid111.conduit.data.network.FilePreview
import io.github.hasid111.conduit.data.network.HermesAuthClient
import io.github.hasid111.conduit.data.network.HermesGatewayClient
import io.github.hasid111.conduit.data.network.HermesSkillItem
import io.github.hasid111.conduit.data.network.HermesToolsetItem
import io.github.hasid111.conduit.data.network.InboxItem
import io.github.hasid111.conduit.data.network.InboxState
import io.github.hasid111.conduit.data.network.KanbanBoardRow
import io.github.hasid111.conduit.data.network.KanbanBoardState
import io.github.hasid111.conduit.data.network.KanbanColumn
import io.github.hasid111.conduit.data.network.KanbanComment
import io.github.hasid111.conduit.data.network.KanbanTask
import io.github.hasid111.conduit.data.network.KanbanTaskDetail
import io.github.hasid111.conduit.data.network.McpServerItem
import io.github.hasid111.conduit.data.network.McpTestResult
import io.github.hasid111.conduit.data.network.McpToolInfo
import io.github.hasid111.conduit.data.network.ModelUsageRow
import io.github.hasid111.conduit.data.network.PluginCapabilitiesState
import io.github.hasid111.conduit.data.network.PluginUpdateUiState
import io.github.hasid111.conduit.data.network.PulseCard
import io.github.hasid111.conduit.data.network.PulseFeedState
import io.github.hasid111.conduit.data.network.PulseProposal
import io.github.hasid111.conduit.data.network.UsageDayPoint
import io.github.hasid111.conduit.data.network.UsageReportState
import io.github.hasid111.conduit.data.network.UsageTokensSummary
import io.github.hasid111.conduit.data.network.WorkspaceEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Phase 6 productivity & host workspace coordinator:
 * - Kanban Tasks (`/api/plugins/kanban`)
 * - Scheduled Jobs (`/api/cron/jobs`) & Inbox (`inbox.list` / `inbox.read`)
 * - Pulse Briefings (`/api/plugins/conduit_push/pulse`)
 * - Artifacts (`/api/plugins/conduit_push/artifacts`) & Host Folder Browser (`/api/fs/list`, `/api/fs/read-text`)
 * - Conduit Plugin 1-Tap Updater (`/api/plugins/conduit_push/capabilities`, `/self/update`)
 */
class WorkspaceRepository(
    private val authClient: HermesAuthClient,
    private val gatewayClient: HermesGatewayClient,
    private val baseUrlProvider: () -> String?,
) {
    private val _kanban = MutableStateFlow(KanbanBoardState())
    val kanban: StateFlow<KanbanBoardState> = _kanban.asStateFlow()

    private val _cronJobs = MutableStateFlow<List<CronJob>>(emptyList())
    val cronJobs: StateFlow<List<CronJob>> = _cronJobs.asStateFlow()

    private val _cronLoading = MutableStateFlow(false)
    val cronLoading: StateFlow<Boolean> = _cronLoading.asStateFlow()

    private val _cronError = MutableStateFlow<String?>(null)
    val cronError: StateFlow<String?> = _cronError.asStateFlow()

    private val _inbox = MutableStateFlow(InboxState())
    val inbox: StateFlow<InboxState> = _inbox.asStateFlow()

    private val _pulse = MutableStateFlow(PulseFeedState())
    val pulse: StateFlow<PulseFeedState> = _pulse.asStateFlow()

    private val _artifacts = MutableStateFlow<List<ArtifactItem>>(emptyList())
    val artifacts: StateFlow<List<ArtifactItem>> = _artifacts.asStateFlow()

    private val _savedArtifacts = MutableStateFlow<List<ArtifactItem>>(emptyList())
    val savedArtifacts: StateFlow<List<ArtifactItem>> = _savedArtifacts.asStateFlow()

    private val _artifactsAvailable = MutableStateFlow(true)
    val artifactsAvailable: StateFlow<Boolean> = _artifactsAvailable.asStateFlow()

    private val _artifactsLoading = MutableStateFlow(false)
    val artifactsLoading: StateFlow<Boolean> = _artifactsLoading.asStateFlow()

    private val _pluginCapabilities = MutableStateFlow(PluginCapabilitiesState())
    val pluginCapabilities: StateFlow<PluginCapabilitiesState> = _pluginCapabilities.asStateFlow()

    private val _pluginUpdateState = MutableStateFlow<PluginUpdateUiState>(PluginUpdateUiState.Idle)
    val pluginUpdateState: StateFlow<PluginUpdateUiState> = _pluginUpdateState.asStateFlow()

    private val _mcpServers = MutableStateFlow<List<McpServerItem>>(emptyList())
    val mcpServers: StateFlow<List<McpServerItem>> = _mcpServers.asStateFlow()

    private val _mcpLoading = MutableStateFlow(false)
    val mcpLoading: StateFlow<Boolean> = _mcpLoading.asStateFlow()

    private val _mcpAvailable = MutableStateFlow(true)
    val mcpAvailable: StateFlow<Boolean> = _mcpAvailable.asStateFlow()

    private val _mcpTestResults = MutableStateFlow<Map<String, McpTestResult>>(emptyMap())
    val mcpTestResults: StateFlow<Map<String, McpTestResult>> = _mcpTestResults.asStateFlow()

    private val _memory = MutableStateFlow(AgentMemoryState())
    val memory: StateFlow<AgentMemoryState> = _memory.asStateFlow()

    private val _skills = MutableStateFlow<List<HermesSkillItem>>(emptyList())
    val skills: StateFlow<List<HermesSkillItem>> = _skills.asStateFlow()

    private val _toolsets = MutableStateFlow<List<HermesToolsetItem>>(emptyList())
    val toolsets: StateFlow<List<HermesToolsetItem>> = _toolsets.asStateFlow()

    private val _skillsLoading = MutableStateFlow(false)
    val skillsLoading: StateFlow<Boolean> = _skillsLoading.asStateFlow()

    private val _usage = MutableStateFlow(UsageReportState())
    val usage: StateFlow<UsageReportState> = _usage.asStateFlow()

    // =========================================================================
    // Kanban Tasks (/api/plugins/kanban)
    // =========================================================================

    suspend fun refreshKanban(slug: String? = _kanban.value.selectedSlug) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        _kanban.update { it.copy(loading = true, error = null) }
        try {
            val boardsRaw = runCatching {
                parseObject(authClient.getString(baseUrl, "/api/plugins/kanban/boards"))
            }.getOrNull()
            val boards = parseKanbanBoards(boardsRaw)

            val path = buildKanbanPath("/board", slug)
            val boardRaw = parseObject(authClient.getString(baseUrl, path))
            val columns = parseKanbanColumns(boardRaw)
            val assignees = boardRaw.array("assignees")
                .mapNotNull { it.strOrNull()?.takeIf(String::isNotBlank) }

            _kanban.value = KanbanBoardState(
                boards = boards,
                selectedSlug = slug ?: boards.firstOrNull { it.current }?.slug,
                columns = columns,
                assignees = assignees,
                available = true,
                loading = false,
                error = null,
            )
        } catch (t: Throwable) {
            if (isHttp404(t)) {
                _kanban.update { it.copy(available = false, loading = false, error = null) }
            } else {
                _kanban.update { it.copy(loading = false, error = t.message ?: "Failed to load Kanban board") }
            }
        }
    }

    suspend fun createKanbanTask(
        title: String,
        body: String?,
        status: String,
        assignee: String?,
        priority: Int = 0,
    ) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val payload = buildJsonObject {
            put("title", title.trim())
            if (!body.isNullOrBlank()) put("body", body.trim())
            put("status", status)
            if (!assignee.isNullOrBlank()) put("assignee", assignee.trim())
            put("priority", priority)
        }
        val path = buildKanbanPath("/tasks", _kanban.value.selectedSlug)
        authClient.postJson(baseUrl, path, payload.toString())
        refreshKanban(_kanban.value.selectedSlug)
    }

    suspend fun moveKanbanTask(taskId: String, newStatus: String) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val payload = buildJsonObject { put("status", newStatus) }
        val path = buildKanbanPath("/tasks/${enc(taskId)}", _kanban.value.selectedSlug)
        authClient.patchJson(baseUrl, path, payload.toString())
        refreshKanban(_kanban.value.selectedSlug)
    }

    suspend fun deleteKanbanTask(taskId: String) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val path = buildKanbanPath("/tasks/${enc(taskId)}", _kanban.value.selectedSlug)
        authClient.delete(baseUrl, path)
        refreshKanban(_kanban.value.selectedSlug)
    }

    suspend fun loadKanbanTaskDetail(taskId: String): KanbanTaskDetail? = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext null
        val path = buildKanbanPath("/tasks/${enc(taskId)}", _kanban.value.selectedSlug)
        val obj = parseObject(authClient.getString(baseUrl, path))
        val task = parseKanbanTask(obj["task"] as? JsonObject ?: return@withContext null) ?: return@withContext null
        val comments = obj.array("comments").mapNotNull { el ->
            val row = el as? JsonObject ?: return@mapNotNull null
            val id = row.str("id") ?: return@mapNotNull null
            KanbanComment(
                id = id,
                author = row.str("author") ?: "Hermes",
                body = row.str("body") ?: "",
                createdAtMillis = row.epochMillis("created_at"),
            )
        }
        KanbanTaskDetail(task = task, comments = comments)
    }

    suspend fun postKanbanComment(taskId: String, body: String) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val path = buildKanbanPath("/tasks/${enc(taskId)}/comments", _kanban.value.selectedSlug)
        val payload = buildJsonObject { put("body", body.trim()) }
        authClient.postJson(baseUrl, path, payload.toString())
    }

    private fun buildKanbanPath(subPath: String, slug: String?): String {
        val base = "/api/plugins/kanban$subPath"
        return if (slug.isNullOrBlank()) base else "$base?board=${enc(slug)}"
    }

    private fun parseKanbanBoards(obj: JsonObject?): List<KanbanBoardRow> {
        if (obj == null) return emptyList()
        val current = obj.str("current")
        return obj.array("boards").mapNotNull { el ->
            val row = el as? JsonObject ?: return@mapNotNull null
            val slug = row.str("slug") ?: return@mapNotNull null
            KanbanBoardRow(
                slug = slug,
                name = row.str("name") ?: slug,
                total = row.int("total") ?: 0,
                current = row.bool("is_current") == true || slug == current,
            )
        }
    }

    private fun parseKanbanColumns(obj: JsonObject): List<KanbanColumn> {
        val cols = obj.array("columns").mapNotNull { el ->
            val row = el as? JsonObject ?: return@mapNotNull null
            val name = row.str("name") ?: return@mapNotNull null
            val tasks = row.array("tasks").mapNotNull { tEl ->
                parseKanbanTask(tEl as? JsonObject ?: return@mapNotNull null)
            }
            KanbanColumn(name = name, tasks = tasks)
        }
        return cols.sortedBy { col ->
            val idx = KANBAN_COLUMN_ORDER.indexOf(col.name)
            if (idx < 0) KANBAN_COLUMN_ORDER.size else idx
        }
    }

    private fun parseKanbanTask(row: JsonObject): KanbanTask? {
        val id = row.str("id") ?: return null
        val progress = row["progress"] as? JsonObject
        return KanbanTask(
            id = id,
            title = row.str("title") ?: id,
            body = row.str("body"),
            assignee = row.str("assignee"),
            status = row.str("status") ?: "todo",
            priority = row.int("priority") ?: 0,
            createdAtMillis = row.epochMillis("created_at"),
            latestSummary = row.str("latest_summary"),
            lastFailureError = row.str("last_failure_error"),
            commentCount = row.int("comment_count") ?: 0,
            progressDone = progress?.int("done"),
            progressTotal = progress?.int("total"),
            blockKind = row.str("block_kind"),
        )
    }

    // =========================================================================
    // Scheduled Jobs (/api/cron/jobs) & Inbox (inbox.list / inbox.read)
    // =========================================================================

    suspend fun refreshCronJobs() = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        _cronLoading.value = true
        _cronError.value = null
        try {
            val raw = authClient.getString(baseUrl, "/api/cron/jobs?profile=all")
            val el = ConduitJson.parseToJsonElement(raw)
            val arr = when (el) {
                is JsonArray -> el
                is JsonObject -> el.array("jobs")
                else -> emptyList()
            }
            val parsed = arr.mapNotNull { item ->
                val row = item as? JsonObject ?: return@mapNotNull null
                val id = row.str("id") ?: row.str("job_id") ?: return@mapNotNull null
                val schedObj = row["schedule"] as? JsonObject
                val schedDisp = row.str("schedule_display")
                    ?: schedObj?.str("display")
                    ?: schedObj?.str("expr")
                    ?: row.str("schedule")
                CronJob(
                    id = id,
                    name = row.str("name") ?: id,
                    prompt = row.str("prompt"),
                    enabled = row.bool("enabled") ?: false,
                    state = row.str("state"),
                    deliver = row.str("deliver"),
                    scheduleDisplay = schedDisp,
                    nextRunAt = row.str("next_run_at"),
                    lastRunAt = row.str("last_run_at"),
                    lastError = row.str("last_error"),
                    profile = row.str("profile"),
                )
            }.sortedBy { it.name.lowercase() }
            _cronJobs.value = parsed
        } catch (t: Throwable) {
            _cronError.value = t.message ?: "Failed to load scheduled jobs"
        } finally {
            _cronLoading.value = false
        }
    }

    suspend fun triggerCronAction(job: CronJob, action: String) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val path = cronPath("/api/cron/jobs/${enc(job.id)}/$action", job.profile)
        val body = buildJsonObject {
            if (!job.profile.isNullOrBlank()) put("profile", job.profile)
        }
        authClient.postJson(baseUrl, path, body.toString())
        refreshCronJobs()
    }

    suspend fun createCronJob(
        name: String,
        prompt: String,
        schedule: String,
        deliver: String = "inbox",
        profile: String? = null,
    ) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val path = cronPath("/api/cron/jobs", profile)
        val body = buildJsonObject {
            put("name", name.trim())
            put("prompt", prompt.trim())
            put("schedule", schedule.trim())
            if (deliver.isNotBlank()) put("deliver", deliver.trim())
            if (!profile.isNullOrBlank()) put("profile", profile)
        }
        authClient.postJson(baseUrl, path, body.toString())
        refreshCronJobs()
    }

    suspend fun deleteCronJob(job: CronJob) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val path = cronPath("/api/cron/jobs/${enc(job.id)}", job.profile)
        authClient.delete(baseUrl, path)
        refreshCronJobs()
    }

    suspend fun loadCronJobRuns(job: CronJob): List<CronRun> = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext emptyList()
        val path = cronPath("/api/cron/jobs/${enc(job.id)}/runs?limit=20", job.profile)
        val el = ConduitJson.parseToJsonElement(authClient.getString(baseUrl, path))
        val arr = when (el) {
            is JsonArray -> el
            is JsonObject -> el.array("runs").ifEmpty { el.array("items") }
            else -> emptyList()
        }
        arr.mapIndexedNotNull { idx, item ->
            val outer = item as? JsonObject ?: return@mapIndexedNotNull null
            val row = (outer["session"] as? JsonObject) ?: outer
            val rowId = row.str("id") ?: row.str("session_id")
            val source = row.str("source") ?: outer.str("source")
            val outputOnly = !source.isNullOrBlank() && source != "cron"
            val ts = row.epochMillis("started_at") ?: row.epochMillis("last_active")
            CronRun(
                key = rowId ?: "run-$idx",
                sessionId = if (outputOnly) null else rowId,
                title = row.str("title") ?: row.str("name"),
                preview = row.str("preview") ?: row.str("summary"),
                profile = row.str("profile") ?: job.profile,
                startedAtMillis = ts,
                active = row.bool("is_active") == true,
                outputOnly = outputOnly,
            )
        }
    }

    private fun cronPath(path: String, profile: String?): String {
        if (profile.isNullOrBlank()) return path
        val sep = if (path.contains("?")) "&" else "?"
        return "$path${sep}profile=${enc(profile)}"
    }

    suspend fun refreshInbox(profiles: List<String> = emptyList()) = withContext(Dispatchers.IO) {
        _inbox.update { it.copy(loading = true, error = null) }
        val profileTargets = buildList {
            add(null as String?)
            profiles.map { it.trim() }
                .filter { it.isNotEmpty() && it != "default" }
                .distinct()
                .forEach { add(it) }
        }

        val mergedById = LinkedHashMap<String, InboxItem>()
        var anyRpcSucceeded = false
        var allMissingRpc = true
        var lastError: String? = null

        for (prof in profileTargets) {
            try {
                val params = buildJsonObject {
                    put("limit", 200)
                    if (!prof.isNullOrBlank()) put("profile", prof)
                }
                val result = gatewayClient.rpc("inbox.list", params) as? JsonObject
                anyRpcSucceeded = true
                allMissingRpc = false
                result?.array("items")?.forEach { el ->
                    val row = el as? JsonObject ?: return@forEach
                    val sid = row.str("session_id") ?: return@forEach
                    val jobId = row.str("job_id") ?: ""
                    val item = InboxItem(
                        sessionId = sid,
                        jobId = jobId,
                        jobName = row.str("job_name")?.takeIf(String::isNotBlank) ?: jobId.ifBlank { sid },
                        deliveredAtSec = row.long("delivered_at") ?: 0L,
                        preview = row.str("preview") ?: "",
                        unread = row.bool("unread") == true,
                        running = row.bool("running") == true,
                        profile = prof,
                    )
                    mergedById[sid] = item
                }
            } catch (t: Throwable) {
                val msg = t.message.orEmpty().lowercase()
                val missing = msg.contains("-32601") || msg.contains("method not found") || msg.contains("unknown method")
                if (!missing) {
                    allMissingRpc = false
                    lastError = t.message ?: "Failed to load inbox"
                }
            }
        }

        if (anyRpcSucceeded && mergedById.isNotEmpty()) {
            val sorted = mergedById.values.sortedByDescending { it.deliveredAtSec }
            _inbox.value = InboxState(
                items = sorted,
                unreadCount = sorted.count { it.unread },
                available = true,
                usingCronFallback = false,
                loading = false,
                error = null,
            )
            return@withContext
        }

        // Fallback: if inbox.list isn't supported yet OR returned empty, surface recent scheduled job runs
        val fallbackItems = loadCronRunsFallback()
        if (fallbackItems.isNotEmpty()) {
            _inbox.value = InboxState(
                items = fallbackItems,
                unreadCount = 0,
                available = true,
                usingCronFallback = true,
                loading = false,
                error = null,
            )
        } else if (anyRpcSucceeded) {
            _inbox.value = InboxState(
                items = emptyList(),
                unreadCount = 0,
                available = true,
                usingCronFallback = false,
                loading = false,
                error = null,
            )
        } else if (allMissingRpc) {
            _inbox.value = InboxState(
                items = emptyList(),
                unreadCount = 0,
                available = false,
                usingCronFallback = false,
                loading = false,
                error = null,
            )
        } else {
            _inbox.update { it.copy(loading = false, error = lastError ?: "Failed to load inbox") }
        }
    }

    private suspend fun loadCronRunsFallback(): List<InboxItem> {
        if (_cronJobs.value.isEmpty()) {
            runCatching { refreshCronJobs() }
        }
        val jobs = _cronJobs.value.take(15)
        if (jobs.isEmpty()) return emptyList()
        val collected = mutableListOf<InboxItem>()
        for (job in jobs) {
            val runs = runCatching { loadCronJobRuns(job) }.getOrDefault(emptyList())
            runs.take(5).forEach { run ->
                val sid = run.sessionId ?: return@forEach
                collected.add(
                    InboxItem(
                        sessionId = sid,
                        jobId = job.id,
                        jobName = run.title?.takeIf { it.isNotBlank() } ?: job.name,
                        deliveredAtSec = (run.startedAtMillis ?: 0L) / 1000L,
                        preview = run.preview.orEmpty(),
                        unread = false,
                        running = run.active,
                        profile = run.profile ?: job.profile,
                    )
                )
            }
        }
        return collected
            .distinctBy { it.sessionId }
            .sortedByDescending { it.deliveredAtSec }
    }

    suspend fun markInboxRead(sessionId: String, read: Boolean, profile: String? = null, allProfiles: List<String> = emptyList()) = withContext(Dispatchers.IO) {
        val params = buildJsonObject {
            put("session_id", sessionId)
            put("read", read)
            if (!profile.isNullOrBlank() && profile != "default") put("profile", profile)
        }
        runCatching { gatewayClient.rpc("inbox.read", params) }
        refreshInbox(allProfiles)
    }

    // =========================================================================
    // Pulse Briefings (/api/plugins/conduit_push/pulse)
    // =========================================================================

    suspend fun refreshPulse() = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        _pulse.update { it.copy(loading = true, error = null) }
        try {
            val feedObj = parseObject(authClient.getString(baseUrl, "/api/plugins/conduit_push/pulse/feed?looks=1&proposals=1"))
            val stateObj = runCatching {
                parseObject(authClient.getString(baseUrl, "/api/plugins/conduit_push/pulse"))
            }.getOrNull()
            val cards = feedObj.array("cards").mapNotNull { el ->
                val row = el as? JsonObject ?: return@mapNotNull null
                val id = row.int("id") ?: return@mapNotNull null
                val propObj = row["proposal"] as? JsonObject
                val proposal = propObj?.int("id")?.let { pid ->
                    PulseProposal(
                        id = pid,
                        kind = propObj.str("kind") ?: "",
                        line = propObj.str("line") ?: "",
                        state = propObj.str("state") ?: "waiting",
                        note = propObj.str("note") ?: "",
                    )
                }
                PulseCard(
                    id = id,
                    kind = row.str("kind") ?: "noticed",
                    level = row.str("level") ?: "screen",
                    title = row.str("title") ?: "",
                    quote = row.str("quote") ?: "",
                    news = row.str("news") ?: "",
                    why = row.str("why") ?: "",
                    profile = row.str("profile") ?: "",
                    chatId = row.str("chat_id") ?: "",
                    chatTitle = row.str("chat_title") ?: "",
                    topic = row.str("topic") ?: "",
                    createdAtMillis = row.epochMillis("created_at"),
                    doneAtMillis = row.epochMillis("done_at"),
                    dismissedAtMillis = row.epochMillis("dismissed_at"),
                    rating = row.str("rating") ?: "",
                    proposal = proposal,
                )
            }
            val quietNow = feedObj.str("quiet_now")
            _pulse.value = PulseFeedState(
                cards = cards,
                unseen = feedObj.int("unseen") ?: 0,
                quietToday = quietNow == "until" || quietNow == "day",
                trouble = feedObj.str("trouble") ?: "",
                available = true,
                enabled = stateObj?.bool("enabled") != false,
                loading = false,
                error = null,
            )
        } catch (t: Throwable) {
            if (isHttp404(t)) {
                _pulse.update { it.copy(available = false, loading = false, error = null) }
            } else {
                _pulse.update { it.copy(loading = false, error = t.message ?: "Failed to load Pulse") }
            }
        }
    }

    suspend fun markPulseCardDone(cardId: Int, done: Boolean) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        val body = buildJsonObject {
            put("card", cardId)
            put("done", done)
        }
        runCatching { authClient.postJson(baseUrl, "/api/plugins/conduit_push/pulse/done", body.toString()) }
        refreshPulse()
    }

    suspend fun dismissPulseCard(cardId: Int, dismissed: Boolean) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        val body = buildJsonObject {
            put("card", cardId)
            put("dismissed", dismissed)
        }
        runCatching { authClient.postJson(baseUrl, "/api/plugins/conduit_push/pulse/dismiss", body.toString()) }
        refreshPulse()
    }

    suspend fun ratePulseCard(cardId: Int, rating: String) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        val body = buildJsonObject {
            put("card", cardId)
            put("rating", rating)
        }
        runCatching { authClient.postJson(baseUrl, "/api/plugins/conduit_push/pulse/rate", body.toString()) }
        refreshPulse()
    }

    suspend fun setPulseQuietToday(enabled: Boolean) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        val body = buildJsonObject {
            if (enabled) put("quiet_until", "today") else put("quiet_until", JsonPrimitive(null as String?))
        }
        runCatching { authClient.putJson(baseUrl, "/api/plugins/conduit_push/pulse", body.toString()) }
        refreshPulse()
    }

    // =========================================================================
    // Artifacts & Host Workspace Browser
    // =========================================================================

    suspend fun refreshArtifacts(
        filter: String = "all",
        query: String = "",
        profile: String? = null,
    ) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        _artifactsLoading.value = true
        try {
            val params = mutableListOf("limit=60")
            if (filter != "all" && filter != "saved") params.add("kind=${enc(filter)}")
            if (query.isNotBlank()) params.add("q=${enc(query.trim())}")
            if (!profile.isNullOrBlank() && profile != "default") params.add("profile=${enc(profile)}")

            val obj = parseObject(authClient.getString(baseUrl, "/api/plugins/conduit_push/artifacts?${params.joinToString("&")}"))
            _artifacts.value = obj.array("items").mapNotNull { parseArtifact(it as? JsonObject) }

            val pinsPath = if (!profile.isNullOrBlank() && profile != "default") {
                "/api/plugins/conduit_push/artifacts/pins?profile=${enc(profile)}"
            } else {
                "/api/plugins/conduit_push/artifacts/pins"
            }
            val pinsObj = runCatching { parseObject(authClient.getString(baseUrl, pinsPath)) }.getOrNull()
            _savedArtifacts.value = pinsObj?.array("pins")?.mapNotNull { parseArtifact(it as? JsonObject) } ?: emptyList()
            _artifactsAvailable.value = true
        } catch (t: Throwable) {
            if (isHttp404(t)) {
                _artifactsAvailable.value = false
            }
        } finally {
            _artifactsLoading.value = false
        }
    }

    suspend fun toggleArtifactPin(item: ArtifactItem, currentlyPinned: Boolean, profile: String? = null) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        val profSuffix = if (!profile.isNullOrBlank() && profile != "default") "&profile=${enc(profile)}" else ""
        if (currentlyPinned) {
            val id = item.path ?: item.url ?: return@withContext
            authClient.delete(baseUrl, "/api/plugins/conduit_push/artifacts/pins?id=${enc(id)}$profSuffix")
        } else {
            val pinsPath = if (!profile.isNullOrBlank() && profile != "default") {
                "/api/plugins/conduit_push/artifacts/pins?profile=${enc(profile)}"
            } else {
                "/api/plugins/conduit_push/artifacts/pins"
            }
            val body = buildJsonObject {
                put("kind", item.kind)
                put("source", item.source)
                put("name", item.name)
                put("session_id", item.sessionId)
                put("session_title", item.sessionTitle)
                put("message_id", item.messageId)
                put("timestamp", item.timestampMillis / 1000.0)
                item.path?.let { put("path", it) }
                item.url?.let { put("url", it) }
            }
            authClient.postJson(baseUrl, pinsPath, body.toString())
        }
        refreshArtifacts(profile = profile)
    }

    private fun parseArtifact(row: JsonObject?): ArtifactItem? {
        if (row == null) return null
        val kind = row.str("kind") ?: return null
        val source = row.str("source") ?: return null
        val path = row.str("path")
        val url = row.str("url")
        if (source == "link" && url.isNullOrBlank()) return null
        if (source != "link" && path.isNullOrBlank()) return null
        val name = row.str("name")?.takeIf(String::isNotBlank)
            ?: path?.substringAfterLast('/')?.substringAfterLast('\\')
            ?: url
            ?: "Artifact"
        return ArtifactItem(
            id = path ?: url ?: name,
            kind = kind,
            source = source,
            name = name,
            path = path,
            url = url,
            exists = source == "link" || row.bool("exists") != false,
            sizeBytes = row.long("size"),
            sessionId = row.str("session_id") ?: "",
            sessionTitle = row.str("session_title") ?: "",
            messageId = row.int("message_id") ?: 0,
            timestampMillis = row.epochMillis("timestamp") ?: 0L,
            savedAtMillis = row.epochMillis("pinned_at"),
            note = row.str("note"),
        )
    }

    suspend fun listHostDirectory(path: String): List<WorkspaceEntry> = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val obj = parseObject(authClient.getString(baseUrl, "/api/fs/list?path=${enc(path)}"))
        obj.str("error")?.takeIf(String::isNotBlank)?.let { throw IOException(it) }
        obj.array("entries").mapNotNull { el ->
            val row = el as? JsonObject ?: return@mapNotNull null
            val entryPath = row.str("path") ?: return@mapNotNull null
            val name = row.str("name")?.takeIf(String::isNotBlank)
                ?: entryPath.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
            WorkspaceEntry(
                name = name,
                path = entryPath,
                isDirectory = row.bool("isDirectory") == true,
                sizeBytes = row.long("size"),
                mtimeMillis = row.epochMillis("mtime"),
            )
        }.sortedWith(compareByDescending<WorkspaceEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    suspend fun readHostTextFile(path: String): FilePreview = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val obj = parseObject(authClient.getString(baseUrl, "/api/fs/read-text?path=${enc(path)}"))
        FilePreview(
            path = obj.str("path") ?: path,
            text = obj.str("text") ?: "",
            binary = obj.bool("binary") == true,
            truncated = obj.bool("truncated") == true,
            sizeBytes = obj.long("byteSize"),
            language = obj.str("language") ?: "text",
        )
    }

    // =========================================================================
    // Conduit Plugin 1-Tap Updater (/api/plugins/conduit_push/capabilities & /self/update)
    // =========================================================================

    suspend fun refreshPluginCapabilities() = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        try {
            val obj = parseObject(authClient.getString(baseUrl, "/api/plugins/conduit_push/capabilities"))
            _pluginCapabilities.value = PluginCapabilitiesState(
                state = "reported",
                version = obj.str("version"),
                loadedVersion = obj.str("loaded_version"),
                restartNeeded = obj.bool("restart_needed") == true,
                capabilities = obj.array("capabilities").mapNotNull { it.strOrNull() },
                managedBy = obj.str("managed_by"),
                degraded = obj.array("degraded").mapNotNull { it.strOrNull() },
            )
        } catch (t: Throwable) {
            if (isHttp404(t)) {
                _pluginCapabilities.value = PluginCapabilitiesState(state = "missing")
            } else {
                _pluginCapabilities.value = PluginCapabilitiesState(state = "unknown")
            }
        }
    }

    suspend fun runPluginSelfUpdate(acceptScan: Boolean = false) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        _pluginUpdateState.value = PluginUpdateUiState.Updating("downloading", "Downloading Conduit plugin…")
        val path = if (acceptScan) {
            "/api/plugins/conduit_push/self/update?force=true"
        } else {
            "/api/plugins/conduit_push/self/update"
        }
        val startedObj = try {
            parseObject(authClient.postJson(baseUrl, path, "{}"))
        } catch (t: Throwable) {
            _pluginUpdateState.value = PluginUpdateUiState.Failed(t.message ?: "Failed to start plugin update")
            return@withContext
        }
        val initialJob = startedObj["job"] as? JsonObject
        val jobId = initialJob?.str("id")
        if (initialJob == null || jobId.isNullOrBlank()) {
            _pluginUpdateState.value = PluginUpdateUiState.Failed("Host did not return an update job ID")
            return@withContext
        }
        var job: JsonObject = initialJob

        val deadline = System.currentTimeMillis() + 5 * 60_000L
        while (System.currentTimeMillis() < deadline) {
            val mapped = mapUpdateJobState(job)
            if (mapped != null) {
                _pluginUpdateState.value = mapped
                if (mapped !is PluginUpdateUiState.Updating) {
                    refreshPluginCapabilities()
                    if (!verifyPluginUpdatedVersion()) {
                        _pluginUpdateState.value = PluginUpdateUiState.Failed(
                            "Plugin update rejected: version mismatch (possible tampering)"
                        )
                        return@withContext
                    }
                    return@withContext
                }
            }
            delay(2_000L)
            val polled = runCatching {
                parseObject(authClient.getString(baseUrl, "/api/plugins/conduit_push/self/update"))
            }.getOrNull() ?: continue

            val nextJob = polled["job"] as? JsonObject
            if (nextJob == null || nextJob.str("id") != jobId) {
                // Dashboard restarted and cleared the job — read capabilities to confirm
                refreshPluginCapabilities()
                if (!verifyPluginUpdatedVersion()) {
                    _pluginUpdateState.value = PluginUpdateUiState.Failed(
                        "Plugin update rejected: version mismatch (possible tampering)"
                    )
                    return@withContext
                }
                val caps = _pluginCapabilities.value
                _pluginUpdateState.value = if (caps.state == "reported" && !caps.restartNeeded) {
                    PluginUpdateUiState.Updated(caps.loadedVersion ?: caps.version)
                } else {
                    PluginUpdateUiState.NeedsRestart(null)
                }
                return@withContext
            }
            job = nextJob
        }
        _pluginUpdateState.value = PluginUpdateUiState.Failed("Timed out waiting for host update to finish")
    }

    private fun mapUpdateJobState(job: JsonObject): PluginUpdateUiState? {
        val step = job.str("step") ?: return null
        val detail = job.str("detail")
        return when (step) {
            "downloading" -> PluginUpdateUiState.Updating(step, "Step 1/3 · Downloading plugin…")
            "restarting_gateway" -> PluginUpdateUiState.Updating(step, "Step 2/3 · Restarting gateway…")
            "waiting_for_chats" -> PluginUpdateUiState.Updating(step, "Waiting for active chats to finish…")
            "restarting_dashboard" -> PluginUpdateUiState.Updating(step, "Step 3/3 · Restarting dashboard…")
            "done" -> PluginUpdateUiState.Updated(job.str("loaded_version") ?: job.str("version"))
            "failed" -> {
                val code = job.str("code")
                when {
                    code == "restart_needed" -> PluginUpdateUiState.NeedsRestart(detail)
                    code == "scan_blocked" && job.str("scan_verdict") == "caution" -> {
                        val findings = job.array("scan_findings").mapNotNull { el ->
                            val f = el as? JsonObject ?: return@mapNotNull null
                            listOfNotNull(f.str("severity"), f.str("category"), f.str("description"))
                                .joinToString(" · ")
                                .takeIf(String::isNotBlank)
                        }
                        PluginUpdateUiState.ScanHeld(findings)
                    }
                    else -> PluginUpdateUiState.Failed(detail ?: "Plugin update failed")
                }
            }
            else -> PluginUpdateUiState.Updating(step, "Updating plugin ($step)…")
        }
    }

    /**
     * Verifies that the loaded plugin version matches the expected version.
     * Returns true if verification passes or is not configured; false if tampering
     * is suspected (loaded version differs from EXPECTED_PLUGIN_VERSION).
     */
    private fun verifyPluginUpdatedVersion(): Boolean {
        val expected = EXPECTED_PLUGIN_VERSION.takeIf { it.isNotBlank() }
        if (expected == null) return true // Verification not configured; skip.

        val loaded = _pluginCapabilities.value.loadedVersion
            ?: _pluginCapabilities.value.version
        if (loaded == null || loaded != expected) {
            return false // Version mismatch — potential tampering.
        }
        return true
    }

    // =========================================================================
    // MCP Servers Command Center (Hermes v1.0 /api/mcp/servers)
    // =========================================================================

    suspend fun refreshMcpServers(profile: String? = null) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        _mcpLoading.value = true
        try {
            val suffix = if (!profile.isNullOrBlank() && profile != "default") "?profile=${enc(profile)}" else ""
            val obj = parseObject(authClient.getString(baseUrl, "/api/mcp/servers$suffix"))
            val parsed = obj.array("servers").mapNotNull { el ->
                val row = el as? JsonObject ?: return@mapNotNull null
                val name = row.str("name") ?: return@mapNotNull null
                val args = row.array("args").mapNotNull { it.strOrNull() }
                val runs = row.str("url")
                    ?: listOfNotNull(row.str("command"), *args.toTypedArray()).joinToString(" ").trim()
                McpServerItem(
                    name = name,
                    transport = row.str("transport") ?: "",
                    runs = runs,
                    auth = row.str("auth") ?: "",
                    enabled = row.bool("enabled") != false,
                    plugin = if (row.str("source") == "plugin") (row.str("plugin") ?: "Plugin") else "",
                )
            }
            _mcpServers.value = parsed
            _mcpAvailable.value = true
        } catch (t: Throwable) {
            if (isHttp404(t)) {
                _mcpAvailable.value = false
            }
        } finally {
            _mcpLoading.value = false
        }
    }

    suspend fun setMcpServerEnabled(name: String, enabled: Boolean, profile: String? = null) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val suffix = if (!profile.isNullOrBlank() && profile != "default") "?profile=${enc(profile)}" else ""
        val body = buildJsonObject { put("enabled", enabled) }
        authClient.putJson(baseUrl, "/api/mcp/servers/${enc(name)}/enabled$suffix", body.toString())
        refreshMcpServers(profile)
    }

    suspend fun testMcpServer(name: String, profile: String? = null) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        _mcpTestResults.update { it + (name to McpTestResult.Testing) }
        try {
            val suffix = if (!profile.isNullOrBlank() && profile != "default") "?profile=${enc(profile)}" else ""
            val obj = parseObject(authClient.postJson(baseUrl, "/api/mcp/servers/${enc(name)}/test$suffix", "{}"))
            val result = if (obj.bool("ok") == true) {
                val tools = obj.array("tools").mapNotNull { el ->
                    val row = el as? JsonObject ?: return@mapNotNull null
                    val toolName = row.str("name") ?: return@mapNotNull null
                    McpToolInfo(name = toolName, description = row.str("description") ?: "")
                }
                McpTestResult.Success(tools)
            } else {
                McpTestResult.Failed(obj.str("error") ?: "Server test failed")
            }
            _mcpTestResults.update { it + (name to result) }
        } catch (t: Throwable) {
            _mcpTestResults.update { it + (name to McpTestResult.Failed(t.message ?: "Test failed")) }
        }
    }

    suspend fun addMcpServer(
        name: String,
        url: String?,
        command: String?,
        token: String?,
        profile: String? = null,
    ) = withContext(Dispatchers.IO) {
        val params = buildJsonObject {
            put("name", name.trim())
            if (!profile.isNullOrBlank() && profile != "default") put("profile", profile)
            if (!url.isNullOrBlank()) {
                put("url", url.trim())
            } else if (!command.isNullOrBlank()) {
                val parts = command.trim().split(Regex("\\s+"))
                put("command", parts.first())
                if (parts.size > 1) {
                    put("args", kotlinx.serialization.json.buildJsonArray {
                        parts.drop(1).forEach { add(JsonPrimitive(it)) }
                    })
                }
            }
            if (!token.isNullOrBlank()) put("token", token.trim())
        }
        gatewayClient.rpc("mcp.servers.add", params)
        refreshMcpServers(profile)
    }

    // =========================================================================
    // Agent Memory, Skills, Toolsets & Usage (v0.3.0 Phase 9)
    // =========================================================================

    suspend fun refreshMemory(profile: String? = null) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        _memory.update { it.copy(loading = true, error = null) }
        val suffix = profileQuery(profile)
        try {
            val memObj = parseObject(authClient.getString(baseUrl, "/api/plugins/conduit_push/memory/context$suffix"))
            val persObj = runCatching {
                parseObject(authClient.getString(baseUrl, "/api/plugins/conduit_push/personality$suffix"))
            }.getOrNull()
            val ctx = if (memObj.bool("ok") == true && memObj.bool("available") == true) {
                memObj.str("context") ?: ""
            } else ""
            val pers = if (persObj?.bool("ok") == true && persObj.bool("available") == true) {
                persObj.str("content") ?: persObj.str("personality") ?: ""
            } else ""
            _memory.value = AgentMemoryState(
                contextText = ctx,
                personalityText = pers,
                canRecall = memObj.bool("recall") == true,
                available = true,
                loading = false,
                error = null,
            )
        } catch (t: Throwable) {
            if (isHttp404(t)) {
                _memory.update { it.copy(available = false, loading = false, error = null) }
            } else {
                _memory.update { it.copy(loading = false, error = t.message ?: "Failed to load memory") }
            }
        }
    }

    suspend fun recallMemory(query: String, profile: String? = null): String = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val suffix = profileQuery(profile)
        val body = buildJsonObject { put("query", query.trim()) }
        val obj = parseObject(authClient.postJson(baseUrl, "/api/plugins/conduit_push/memory/recall$suffix", body.toString()))
        if (obj.bool("ok") == true && obj.bool("available") != false) {
            obj.str("results") ?: "No matching memories found."
        } else {
            obj.str("detail") ?: obj.str("error") ?: obj.str("reason") ?: "Memory search unavailable."
        }
    }

    suspend fun refreshSkillsAndToolsets(profile: String? = null) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        _skillsLoading.value = true
        val suffix = profileQuery(profile)
        try {
            val skillsEl = runCatching {
                ConduitJson.parseToJsonElement(authClient.getString(baseUrl, "/api/skills$suffix"))
            }.getOrNull()
            val skillArr = when (skillsEl) {
                is JsonArray -> skillsEl
                is JsonObject -> skillsEl.array("skills")
                else -> emptyList()
            }
            _skills.value = skillArr.mapNotNull { el ->
                val row = el as? JsonObject ?: return@mapNotNull null
                val name = row.str("name") ?: return@mapNotNull null
                HermesSkillItem(
                    name = name,
                    description = row.str("description") ?: "",
                    category = row.str("category") ?: "",
                    enabled = row.bool("enabled") != false,
                    provenance = row.str("provenance") ?: "",
                    usage = row.int("usage") ?: 0,
                    locked = row.bool("locked"),
                )
            }.distinctBy { it.name }.sortedBy { it.name.lowercase() }

            val toolsEl = runCatching {
                ConduitJson.parseToJsonElement(authClient.getString(baseUrl, "/api/tools/toolsets$suffix"))
            }.getOrNull()
            val toolArr = when (toolsEl) {
                is JsonArray -> toolsEl
                is JsonObject -> toolsEl.array("toolsets")
                else -> emptyList()
            }
            _toolsets.value = toolArr.mapNotNull { el ->
                val row = el as? JsonObject ?: return@mapNotNull null
                val name = row.str("name") ?: return@mapNotNull null
                HermesToolsetItem(
                    name = name,
                    label = row.str("label") ?: name,
                    description = row.str("description") ?: "",
                    enabled = row.bool("enabled") == true,
                    configured = row.bool("configured") != false,
                    tools = row.array("tools").mapNotNull { it.strOrNull() },
                )
            }.sortedBy { it.label.lowercase() }
        } finally {
            _skillsLoading.value = false
        }
    }

    suspend fun setSkillEnabled(name: String, enabled: Boolean, profile: String? = null) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val suffix = profileQuery(profile)
        val body = buildJsonObject {
            put("name", name)
            put("enabled", enabled)
        }
        authClient.putJson(baseUrl, "/api/skills/toggle$suffix", body.toString())
        refreshSkillsAndToolsets(profile)
    }

    suspend fun setSkillLocked(name: String, locked: Boolean, profile: String? = null) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val suffix = profileQuery(profile)
        val body = buildJsonObject {
            put("name", name)
            put("locked", locked)
        }
        authClient.putJson(baseUrl, "/api/skills/lock$suffix", body.toString())
        refreshSkillsAndToolsets(profile)
    }

    suspend fun readSkillContent(name: String, profile: String? = null): String = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val profPart = if (!profile.isNullOrBlank() && profile != "default") "&profile=${enc(profile)}" else ""
        val obj = parseObject(authClient.getString(baseUrl, "/api/skills/content?name=${enc(name)}$profPart"))
        obj.str("content") ?: "(No content)"
    }

    suspend fun setToolsetEnabled(name: String, enabled: Boolean, profile: String? = null) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: throw IOException("Not connected")
        val suffix = profileQuery(profile)
        val body = buildJsonObject { put("enabled", enabled) }
        authClient.putJson(baseUrl, "/api/tools/toolsets/${enc(name)}$suffix", body.toString())
        refreshSkillsAndToolsets(profile)
    }

    suspend fun refreshUsage(days: Int = _usage.value.days, profile: String? = null) = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext
        _usage.update { it.copy(days = days, loading = true, error = null) }
        val profPart = if (!profile.isNullOrBlank() && profile != "default") "&profile=${enc(profile)}" else ""
        try {
            val uObj = parseObject(authClient.getString(baseUrl, "/api/analytics/usage?days=$days$profPart"))
            val mObj = runCatching {
                parseObject(authClient.getString(baseUrl, "/api/analytics/models?days=$days$profPart"))
            }.getOrNull()

            val totalsObj = uObj["totals"] as? JsonObject
            val totals = UsageTokensSummary(
                input = totalsObj?.long("total_input") ?: 0L,
                output = totalsObj?.long("total_output") ?: 0L,
                cacheRead = totalsObj?.long("total_cache_read") ?: 0L,
                reasoning = totalsObj?.long("total_reasoning") ?: 0L,
                estimatedCost = totalsObj?.dbl("total_estimated_cost") ?: 0.0,
                actualCost = totalsObj?.dbl("total_actual_cost") ?: 0.0,
                sessions = totalsObj?.long("total_sessions") ?: 0L,
                apiCalls = totalsObj?.long("total_api_calls") ?: 0L,
            )

            val daily = uObj.array("daily").mapNotNull { el ->
                val row = el as? JsonObject ?: return@mapNotNull null
                val day = row.str("day") ?: return@mapNotNull null
                UsageDayPoint(day = day, usage = parseUsageRow(row))
            }.sortedBy { it.day }

            val modelRowsRaw = mObj?.array("models")?.takeIf { it.isNotEmpty() } ?: uObj.array("by_model")
            val models = modelRowsRaw.mapNotNull { el ->
                val row = el as? JsonObject ?: return@mapNotNull null
                val model = row.str("model") ?: return@mapNotNull null
                val provider = row.str("provider") ?: row.str("billing_provider") ?: ""
                ModelUsageRow(model = model, provider = provider, usage = parseUsageRow(row))
            }.sortedByDescending { it.usage.totalIo }

            _usage.value = UsageReportState(
                days = days,
                totals = totals,
                daily = daily,
                models = models,
                available = true,
                loading = false,
                error = null,
            )
        } catch (t: Throwable) {
            if (isHttp404(t)) {
                _usage.update { it.copy(available = false, loading = false, error = null) }
            } else {
                _usage.update { it.copy(loading = false, error = t.message ?: "Failed to load usage analytics") }
            }
        }
    }

    private fun parseUsageRow(row: JsonObject): UsageTokensSummary = UsageTokensSummary(
        input = row.long("input_tokens") ?: 0L,
        output = row.long("output_tokens") ?: 0L,
        cacheRead = row.long("cache_read_tokens") ?: 0L,
        reasoning = row.long("reasoning_tokens") ?: 0L,
        estimatedCost = row.dbl("estimated_cost") ?: 0.0,
        actualCost = row.dbl("actual_cost") ?: 0.0,
        sessions = row.long("sessions") ?: 0L,
        apiCalls = row.long("api_calls") ?: 0L,
    )

    private fun profileQuery(profile: String?): String =
        if (!profile.isNullOrBlank() && profile != "default") "?profile=${enc(profile)}" else ""

    private fun JsonObject.dbl(key: String): Double? =
        (this[key] as? JsonPrimitive)?.doubleOrNull

    // =========================================================================
    // JSON & HTTP Helpers
    // =========================================================================

    private fun parseObject(raw: String): JsonObject {
        if (raw.isBlank()) return JsonObject(emptyMap())
        return ConduitJson.parseToJsonElement(raw) as? JsonObject ?: JsonObject(emptyMap())
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.epochMillis(key: String): Long? {
        val d = (this[key] as? JsonPrimitive)?.doubleOrNull ?: return null
        if (d <= 0.0) return null
        return if (d > 10_000_000_000.0) d.toLong() else (d * 1000.0).toLong()
    }

    private fun JsonObject.array(key: String): List<JsonElement> =
        (this[key] as? JsonArray)?.toList() ?: emptyList()

    private fun JsonElement.strOrNull(): String? =
        (this as? JsonPrimitive)?.contentOrNull

    private fun isHttp404(t: Throwable): Boolean =
        t.message?.contains("HTTP 404") == true

    private fun enc(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    companion object {
        val KANBAN_COLUMN_ORDER = listOf(
            "triage", "todo", "scheduled", "ready", "running", "blocked", "review", "done", "archived"
        )
        val KANBAN_MOVABLE = listOf("triage", "todo", "ready", "blocked", "done")

        /**
         * Expected Conduit plugin version. Haz must set this to the version of the
         * plugin they trust (e.g. "0.5.0"). After a plugin self-update, the loaded
         * version is compared against this — if it doesn't match, the update is
         * rejected as potentially tampered.
         *
         * Leave empty to skip version verification (not recommended for production).
         */
        const val EXPECTED_PLUGIN_VERSION = ""
    }
}
