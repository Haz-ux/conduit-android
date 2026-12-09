package io.github.hasid111.conduit.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.ViewKanban
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hasid111.conduit.data.network.ArtifactItem
import io.github.hasid111.conduit.data.network.CronJob
import io.github.hasid111.conduit.data.network.CronRun
import io.github.hasid111.conduit.data.network.FilePreview
import io.github.hasid111.conduit.data.network.InboxItem
import io.github.hasid111.conduit.data.network.KanbanTask
import io.github.hasid111.conduit.data.network.KanbanTaskDetail
import io.github.hasid111.conduit.data.network.McpServerItem
import io.github.hasid111.conduit.data.network.McpTestResult
import io.github.hasid111.conduit.data.network.PulseCard
import io.github.hasid111.conduit.data.network.WorkspaceEntry
import io.github.hasid111.conduit.data.repository.WorkspaceRepository
import io.github.hasid111.conduit.ui.theme.ConduitCodeTextStyle
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlinx.coroutines.launch

enum class WorkspaceSubTab(val label: String, val icon: ImageVector) {
    Tasks("Tasks", Icons.Rounded.ViewKanban),
    Schedule("Schedule", Icons.Rounded.Schedule),
    Pulse("Pulse", Icons.Rounded.AutoAwesome),
    Files("Files", Icons.Rounded.FolderOpen),
    Mcp("MCP", Icons.Rounded.Hub),
    Memory("Memory", Icons.Rounded.Psychology),
    Skills("Skills", Icons.Rounded.Extension),
    Usage("Usage", Icons.Rounded.BarChart),
    Browser("Browser", Icons.Rounded.Public),
}

@Composable
fun WorkspacePane(
    workspace: WorkspaceRepository,
    botNames: List<String>,
    onOpenSession: (sessionId: String, title: String, profile: String?) -> Unit,
    onAskHermesFromBrowser: (String) -> Unit = {},
    onFollowUpInboxInChat: (InboxItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val scope = rememberCoroutineScope()
    var activeTab by rememberSaveable { mutableStateOf(WorkspaceSubTab.Tasks) }

    val kanbanState by workspace.kanban.collectAsStateWithLifecycle()
    val cronJobs by workspace.cronJobs.collectAsStateWithLifecycle()
    val cronLoading by workspace.cronLoading.collectAsStateWithLifecycle()
    val cronError by workspace.cronError.collectAsStateWithLifecycle()
    val inboxState by workspace.inbox.collectAsStateWithLifecycle()
    val pulseState by workspace.pulse.collectAsStateWithLifecycle()
    val artifacts by workspace.artifacts.collectAsStateWithLifecycle()
    val savedArtifacts by workspace.savedArtifacts.collectAsStateWithLifecycle()
    val artifactsAvailable by workspace.artifactsAvailable.collectAsStateWithLifecycle()
    val artifactsLoading by workspace.artifactsLoading.collectAsStateWithLifecycle()

    LaunchedEffect(activeTab) {
        when (activeTab) {
            WorkspaceSubTab.Tasks -> workspace.refreshKanban()
            WorkspaceSubTab.Schedule -> {
                workspace.refreshCronJobs()
                workspace.refreshInbox(botNames)
            }
            WorkspaceSubTab.Pulse -> workspace.refreshPulse()
            WorkspaceSubTab.Files -> workspace.refreshArtifacts()
            WorkspaceSubTab.Mcp -> workspace.refreshMcpServers()
            WorkspaceSubTab.Memory -> workspace.refreshMemory()
            WorkspaceSubTab.Skills -> workspace.refreshSkillsAndToolsets()
            WorkspaceSubTab.Usage -> workspace.refreshUsage()
            WorkspaceSubTab.Browser -> Unit
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Workspace",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
            )
            IconButton(
                onClick = {
                    scope.launch {
                        when (activeTab) {
                            WorkspaceSubTab.Tasks -> workspace.refreshKanban()
                            WorkspaceSubTab.Schedule -> {
                                workspace.refreshCronJobs()
                                workspace.refreshInbox(botNames)
                            }
                            WorkspaceSubTab.Pulse -> workspace.refreshPulse()
                            WorkspaceSubTab.Files -> workspace.refreshArtifacts()
                            WorkspaceSubTab.Mcp -> workspace.refreshMcpServers()
                            WorkspaceSubTab.Memory -> workspace.refreshMemory()
                            WorkspaceSubTab.Skills -> workspace.refreshSkillsAndToolsets()
                            WorkspaceSubTab.Usage -> workspace.refreshUsage()
                            WorkspaceSubTab.Browser -> Unit
                        }
                    }
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh",
                    tint = palette.textSecondary,
                )
            }
        }

        // Sub-tab pill bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WorkspaceSubTab.entries.forEach { tab ->
                val selected = activeTab == tab
                val badgeCount = when (tab) {
                    WorkspaceSubTab.Schedule -> inboxState.unreadCount
                    WorkspaceSubTab.Pulse -> pulseState.unseen
                    else -> 0
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) palette.accent.copy(alpha = 0.18f) else palette.cardSurface)
                        .border(
                            width = 1.dp,
                            color = if (selected) palette.accent else palette.line,
                            shape = RoundedCornerShape(999.dp),
                        )
                        .clickable { activeTab = tab }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        tint = if (selected) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) palette.accent else palette.textPrimary,
                    )
                    if (badgeCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.warning)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = badgeCount.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF1A1408),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        when (activeTab) {
            WorkspaceSubTab.Tasks -> KanbanTasksSection(
                workspace = workspace,
                botNames = botNames,
            )
            WorkspaceSubTab.Schedule -> ScheduleAndInboxSection(
                workspace = workspace,
                botNames = botNames,
                jobs = cronJobs,
                jobsLoading = cronLoading,
                jobsError = cronError,
                inbox = inboxState,
                onOpenSession = onOpenSession,
                onFollowUpInboxInChat = onFollowUpInboxInChat,
            )
            WorkspaceSubTab.Pulse -> PulseFeedSection(
                workspace = workspace,
                onOpenSession = onOpenSession,
            )
            WorkspaceSubTab.Files -> FilesAndArtifactsSection(
                workspace = workspace,
                artifacts = artifacts,
                savedArtifacts = savedArtifacts,
                artifactsAvailable = artifactsAvailable,
                artifactsLoading = artifactsLoading,
                onOpenSession = onOpenSession,
            )
            WorkspaceSubTab.Mcp -> McpServersSection(workspace = workspace)
            WorkspaceSubTab.Memory -> AgentMemorySection(workspace = workspace, botNames = botNames)
            WorkspaceSubTab.Skills -> SkillsAndToolsetsSection(workspace = workspace, botNames = botNames)
            WorkspaceSubTab.Usage -> UsageAnalyticsSection(workspace = workspace, botNames = botNames)
            WorkspaceSubTab.Browser -> SharedBrowserSection(onAskHermesWithPage = onAskHermesFromBrowser)
        }
    }
}

// =============================================================================
// 1. Kanban Tasks Section
// =============================================================================

@Composable
private fun KanbanTasksSection(
    workspace: WorkspaceRepository,
    botNames: List<String>,
) {
    val palette = LocalConduitPalette.current
    val scope = rememberCoroutineScope()
    val state by workspace.kanban.collectAsStateWithLifecycle()

    var selectedLane by rememberSaveable { mutableStateOf("all") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var activeTaskDetail by remember { mutableStateOf<KanbanTaskDetail?>(null) }
    var loadingDetail by remember { mutableStateOf(false) }

    if (!state.available) {
        EmptyPluginNotice(
            title = "Kanban plugin not detected",
            body = "Install or enable Hermes' kanban plugin on your host to manage cross-agent task boards from Conduit.",
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Board picker + New Task action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                state.boards.forEach { board ->
                    val isSel = (state.selectedSlug ?: state.boards.firstOrNull { it.current }?.slug) == board.slug
                    FilterChip(
                        selected = isSel,
                        onClick = { scope.launch { workspace.refreshKanban(board.slug) } },
                        label = { Text("${board.name} (${board.total})") },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { showCreateDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.bubbleTop,
                    contentColor = palette.bubbleInk,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Task", style = MaterialTheme.typography.labelLarge)
            }
        }

        // Lane filter chips
        val allTasks = state.columns.flatMap { it.tasks }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = selectedLane == "all",
                onClick = { selectedLane = "all" },
                label = { Text("All (${allTasks.size})") },
            )
            state.columns.forEach { col ->
                FilterChip(
                    selected = selectedLane == col.name,
                    onClick = { selectedLane = col.name },
                    label = { Text("${formatLaneName(col.name)} (${col.tasks.size})") },
                )
            }
        }

        state.error?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = palette.danger,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        if (state.loading && allTasks.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
        } else {
            val shownTasks = if (selectedLane == "all") {
                allTasks.filter { it.status != "archived" }
            } else {
                state.columns.firstOrNull { it.name == selectedLane }?.tasks.orEmpty()
            }

            if (shownTasks.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No tasks in this lane yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textTertiary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(shownTasks, key = { it.id }) { task ->
                        KanbanTaskCard(
                            task = task,
                            onClick = {
                                scope.launch {
                                    loadingDetail = true
                                    activeTaskDetail = runCatching { workspace.loadKanbanTaskDetail(task.id) }.getOrNull()
                                        ?: KanbanTaskDetail(task = task)
                                    loadingDetail = false
                                }
                            },
                            onMoveStatus = { nextStatus ->
                                scope.launch { runCatching { workspace.moveKanbanTask(task.id, nextStatus) } }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateKanbanTaskDialog(
            assignees = (state.assignees + botNames).distinct(),
            onDismiss = { showCreateDialog = false },
            onCreate = { title, body, status, assignee ->
                showCreateDialog = false
                scope.launch {
                    runCatching { workspace.createKanbanTask(title, body, status, assignee) }
                }
            },
        )
    }

    if (loadingDetail) {
        AlertDialog(
            onDismissRequest = { loadingDetail = false },
            confirmButton = {},
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Loading task details…")
                }
            },
        )
    }

    activeTaskDetail?.let { detail ->
        KanbanTaskDetailDialog(
            detail = detail,
            onDismiss = { activeTaskDetail = null },
            onMoveStatus = { status ->
                scope.launch {
                    runCatching { workspace.moveKanbanTask(detail.task.id, status) }
                    activeTaskDetail = null
                }
            },
            onPostComment = { text ->
                scope.launch {
                    runCatching {
                        workspace.postKanbanComment(detail.task.id, text)
                        activeTaskDetail = workspace.loadKanbanTaskDetail(detail.task.id)
                    }
                }
            },
            onDelete = {
                scope.launch {
                    runCatching { workspace.deleteKanbanTask(detail.task.id) }
                    activeTaskDetail = null
                }
            },
        )
    }
}

@Composable
private fun KanbanTaskCard(
    task: KanbanTask,
    onClick: () -> Unit,
    onMoveStatus: (String) -> Unit,
) {
    val palette = LocalConduitPalette.current
    val shape = RoundedCornerShape(ConduitRadii.Card)
    val statusColor = when (task.status) {
        "running" -> palette.working
        "blocked" -> palette.danger
        "done" -> palette.success
        "review" -> palette.warning
        else -> palette.accent
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardSurface)
            .border(1.dp, palette.line, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(statusColor.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = formatLaneName(task.status),
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                task.assignee?.let { who ->
                    Text(
                        text = "@$who",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary,
                    )
                }
                if (task.commentCount > 0) {
                    Text(
                        text = "💬 ${task.commentCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary,
                    )
                }
            }
        }

        Text(
            text = task.title,
            style = MaterialTheme.typography.titleSmall,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        val subtitle = task.lastFailureError ?: task.latestSummary ?: task.body
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (task.lastFailureError != null) palette.danger else palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Quick status move row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            WorkspaceRepository.KANBAN_MOVABLE.filter { it != task.status }.forEach { target ->
                Text(
                    text = "→ ${formatLaneName(target)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.glassSurface)
                        .border(1.dp, palette.line, RoundedCornerShape(999.dp))
                        .clickable { onMoveStatus(target) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun CreateKanbanTaskDialog(
    assignees: List<String>,
    onDismiss: () -> Unit,
    onCreate: (title: String, body: String?, status: String, assignee: String?) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("todo") }
    var assignee by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Kanban Task") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Description (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Lane", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("triage", "todo", "ready", "blocked").forEach { lane ->
                        FilterChip(
                            selected = status == lane,
                            onClick = { status = lane },
                            label = { Text(formatLaneName(lane)) },
                        )
                    }
                }
                if (assignees.isNotEmpty()) {
                    Text("Assignee", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = assignee.isBlank(),
                            onClick = { assignee = "" },
                            label = { Text("Unassigned") },
                        )
                        assignees.forEach { who ->
                            FilterChip(
                                selected = assignee == who,
                                onClick = { assignee = who },
                                label = { Text(who) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = { onCreate(title, body.takeIf { it.isNotBlank() }, status, assignee.takeIf { it.isNotBlank() }) },
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun KanbanTaskDetailDialog(
    detail: KanbanTaskDetail,
    onDismiss: () -> Unit,
    onMoveStatus: (String) -> Unit,
    onPostComment: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalConduitPalette.current
    var commentDraft by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(detail.task.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Status: ${formatLaneName(detail.task.status)}" +
                        (detail.task.assignee?.let { " · @$it" } ?: ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accent,
                )
                detail.task.body?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                }
                detail.task.lastFailureError?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = palette.danger)
                }

                Text("Move to lane", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WorkspaceRepository.KANBAN_MOVABLE.forEach { lane ->
                        FilterChip(
                            selected = detail.task.status == lane,
                            onClick = { onMoveStatus(lane) },
                            label = { Text(formatLaneName(lane)) },
                        )
                    }
                }

                HorizontalDivider(color = palette.line)
                Text("Comments (${detail.comments.size})", style = MaterialTheme.typography.labelMedium)
                detail.comments.forEach { c ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.codeBg)
                            .padding(8.dp),
                    ) {
                        Text(c.author, style = MaterialTheme.typography.labelSmall, color = palette.accent)
                        Text(c.body, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                    }
                }

                OutlinedTextField(
                    value = commentDraft,
                    onValueChange = { commentDraft = it },
                    label = { Text("Add comment…") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                )
                if (commentDraft.isNotBlank()) {
                    Button(
                        onClick = {
                            val txt = commentDraft.trim()
                            commentDraft = ""
                            onPostComment(txt)
                        },
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text("Post Comment")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        dismissButton = {
            TextButton(onClick = onDelete) {
                Text("Delete", color = palette.danger)
            }
        },
    )
}

// =============================================================================
// 2. Scheduled Jobs & Inbox Section
// =============================================================================

@Composable
private fun ScheduleAndInboxSection(
    workspace: WorkspaceRepository,
    botNames: List<String>,
    jobs: List<CronJob>,
    jobsLoading: Boolean,
    jobsError: String?,
    inbox: io.github.hasid111.conduit.data.network.InboxState,
    onOpenSession: (sessionId: String, title: String, profile: String?) -> Unit,
    onFollowUpInboxInChat: (InboxItem) -> Unit,
) {
    val palette = LocalConduitPalette.current
    val scope = rememberCoroutineScope()
    var showInbox by rememberSaveable { mutableStateOf(false) }
    var showCreateJob by remember { mutableStateOf(false) }
    var viewingRunsFor by remember { mutableStateOf<CronJob?>(null) }
    var runsList by remember { mutableStateOf<List<CronRun>>(emptyList()) }
    var runsLoading by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showInbox,
                    onClick = { showInbox = false },
                    label = { Text("Scheduled (${jobs.size})") },
                )
                FilterChip(
                    selected = showInbox,
                    onClick = { showInbox = true },
                    label = {
                        val badge = if (inbox.unreadCount > 0) " · ${inbox.unreadCount} new" else ""
                        Text("Inbox$badge")
                    },
                )
            }
            if (!showInbox) {
                Button(
                    onClick = { showCreateJob = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.bubbleTop,
                        contentColor = palette.bubbleInk,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Job", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (!showInbox) {
            jobsError?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = palette.danger, modifier = Modifier.padding(16.dp))
            }
            if (jobsLoading && jobs.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.accent)
                }
            } else if (jobs.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No scheduled cron jobs yet.", style = MaterialTheme.typography.bodyMedium, color = palette.textTertiary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(jobs, key = { "${it.profile.orEmpty()}:${it.id}" }) { job ->
                        CronJobCard(
                            job = job,
                            onTogglePause = {
                                scope.launch {
                                    runCatching {
                                        workspace.triggerCronAction(job, if (job.isActive) "pause" else "resume")
                                    }
                                }
                            },
                            onRunNow = {
                                scope.launch { runCatching { workspace.triggerCronAction(job, "trigger") } }
                            },
                            onViewRuns = {
                                viewingRunsFor = job
                                runsLoading = true
                                scope.launch {
                                    runsList = runCatching { workspace.loadCronJobRuns(job) }.getOrDefault(emptyList())
                                    runsLoading = false
                                }
                            },
                            onDelete = {
                                scope.launch { runCatching { workspace.deleteCronJob(job) } }
                            },
                        )
                    }
                }
            }
        } else {
            if (!inbox.available) {
                EmptyPluginNotice(
                    title = "Inbox not supported by this host",
                    body = "Upgrade Hermes to a version supporting `inbox.list` to view scheduled-job inbox deliveries here.",
                )
            } else if (inbox.loading && inbox.items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.accent)
                }
            } else if (inbox.items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Inbox is clear.", style = MaterialTheme.typography.bodyMedium, color = palette.textTertiary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (inbox.usingCronFallback) {
                        item(key = "cron-fallback-banner") {
                            Text(
                                text = "Showing recent scheduled job runs across all agents.",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textTertiary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                    items(inbox.items, key = { it.sessionId }) { item ->
                        InboxDeliveryCard(
                            item = item,
                            onOpen = {
                                if (item.unread) {
                                    scope.launch {
                                        workspace.markInboxRead(
                                            sessionId = item.sessionId,
                                            read = true,
                                            profile = item.profile,
                                            allProfiles = botNames,
                                        )
                                    }
                                }
                                onOpenSession(item.sessionId, item.jobName, item.profile)
                            },
                            onToggleRead = {
                                scope.launch {
                                    workspace.markInboxRead(
                                        sessionId = item.sessionId,
                                        read = item.unread,
                                        profile = item.profile,
                                        allProfiles = botNames,
                                    )
                                }
                            },
                            onFollowUpInChat = {
                                if (item.unread) {
                                    scope.launch {
                                        workspace.markInboxRead(
                                            sessionId = item.sessionId,
                                            read = true,
                                            profile = item.profile,
                                            allProfiles = botNames,
                                        )
                                    }
                                }
                                onFollowUpInboxInChat(item)
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCreateJob) {
        CreateCronJobDialog(
            onDismiss = { showCreateJob = false },
            onCreate = { name, prompt, schedule ->
                showCreateJob = false
                scope.launch { runCatching { workspace.createCronJob(name, prompt, schedule) } }
            },
        )
    }

    viewingRunsFor?.let { job ->
        AlertDialog(
            onDismissRequest = { viewingRunsFor = null },
            title = { Text("Runs · ${job.name}") },
            text = {
                if (runsLoading) {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent)
                    }
                } else if (runsList.isEmpty()) {
                    Text("No recorded runs yet.", color = palette.textTertiary)
                } else {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        runsList.forEach { run ->
                            val shape = RoundedCornerShape(10.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(palette.codeBg)
                                    .clickable(enabled = run.sessionId != null) {
                                        run.sessionId?.let { sid ->
                                            viewingRunsFor = null
                                            onOpenSession(sid, run.title ?: job.name, run.profile)
                                        }
                                    }
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = run.title ?: if (run.outputOnly) "Script Output" else "Cron Run",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (run.sessionId != null) palette.accent else palette.textPrimary,
                                )
                                run.preview?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingRunsFor = null }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun CronJobCard(
    job: CronJob,
    onTogglePause: () -> Unit,
    onRunNow: () -> Unit,
    onViewRuns: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalConduitPalette.current
    val shape = RoundedCornerShape(ConduitRadii.Card)
    val badgeColor = when {
        job.isFinished -> palette.textTertiary
        job.isActive -> palette.success
        else -> palette.warning
    }
    val badgeLabel = when {
        job.isFinished -> "Finished"
        job.isActive -> "Active"
        else -> "Paused"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardSurface)
            .border(1.dp, palette.line, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = job.name,
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(badgeLabel, style = MaterialTheme.typography.labelSmall, color = badgeColor)
            }
        }

        val meta = listOfNotNull(
            job.scheduleDisplay,
            job.profile?.takeIf { it != "default" }?.let { "@$it" },
            job.deliver?.let { "→ $it" },
        ).joinToString(" · ")
        if (meta.isNotBlank()) {
            Text(meta, style = MaterialTheme.typography.labelMedium, color = palette.accent)
        }

        job.prompt?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        job.lastError?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = palette.danger, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onRunNow,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Run", style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = onTogglePause,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                Icon(
                    imageVector = if (job.isActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(if (job.isActive) "Pause" else "Resume", style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = onViewRuns, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.History, contentDescription = "View runs", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete job", tint = palette.danger, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun InboxDeliveryCard(
    item: InboxItem,
    onOpen: () -> Unit,
    onToggleRead: () -> Unit,
    onFollowUpInChat: () -> Unit,
) {
    val palette = LocalConduitPalette.current
    val shape = RoundedCornerShape(ConduitRadii.Card)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (item.unread) palette.accent.copy(alpha = 0.08f) else palette.cardSurface)
            .border(1.dp, if (item.unread) palette.accent.copy(alpha = 0.45f) else palette.line, shape)
            .clickable(onClick = onOpen)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (item.unread) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(palette.accent),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.jobName,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    item.profile?.takeIf { it.isNotBlank() && it != "default" }?.let { prof ->
                        Text("@$prof", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                    }
                    if (item.running) {
                        Text("Running…", style = MaterialTheme.typography.labelSmall, color = palette.working)
                    }
                }
                if (item.preview.isNotBlank()) {
                    Text(
                        text = item.preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onToggleRead, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (item.unread) Icons.Rounded.MarkEmailRead else Icons.Rounded.MarkEmailUnread,
                    contentDescription = if (item.unread) "Mark read" else "Mark unread",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onFollowUpInChat,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Chat,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Follow up in Chat", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun CreateCronJobDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, prompt: String, schedule: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var schedule by remember { mutableStateOf("0 8 * * 1-5") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Scheduled Job") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Job name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = schedule,
                    onValueChange = { schedule = it },
                    label = { Text("Schedule (cron or e.g. every 30m)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Prompt for Hermes") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && prompt.isNotBlank() && schedule.isNotBlank(),
                onClick = { onCreate(name, prompt, schedule) },
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

// =============================================================================
// 3. Pulse Briefings Section
// =============================================================================

@Composable
private fun PulseFeedSection(
    workspace: WorkspaceRepository,
    onOpenSession: (sessionId: String, title: String, profile: String?) -> Unit,
) {
    val palette = LocalConduitPalette.current
    val scope = rememberCoroutineScope()
    val state by workspace.pulse.collectAsStateWithLifecycle()
    var showCleared by rememberSaveable { mutableStateOf(false) }

    if (!state.available) {
        EmptyPluginNotice(
            title = "Pulse not available on this host",
            body = "Install the Conduit Push plugin (`conduit_push`) with Pulse enabled on your Hermes host to see proactive briefings and follow-ups.",
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Quiet Today toggle bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("Quiet today", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                Text(
                    text = if (state.quietToday) "Pulse notifications paused for today" else "Proactive briefings active",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                )
            }
            Switch(
                checked = state.quietToday,
                onCheckedChange = { enabled ->
                    scope.launch { workspace.setPulseQuietToday(enabled) }
                },
            )
        }

        if (state.trouble.isNotBlank()) {
            Text(
                text = state.trouble,
                style = MaterialTheme.typography.bodySmall,
                color = palette.warning,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        val activeCards = state.cards.filterNot { it.isCleared }
        val clearedCards = state.cards.filter { it.isCleared }

        if (state.loading && state.cards.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
        } else if (activeCards.isEmpty() && clearedCards.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No Pulse briefings right now.", style = MaterialTheme.typography.bodyMedium, color = palette.textTertiary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(activeCards, key = { it.id }) { card ->
                    PulseCardItem(
                        card = card,
                        onDone = { scope.launch { workspace.markPulseCardDone(card.id, true) } },
                        onDismiss = { scope.launch { workspace.dismissPulseCard(card.id, true) } },
                        onRate = { r -> scope.launch { workspace.ratePulseCard(card.id, r) } },
                        onOpenChat = if (card.chatId.isNotBlank()) {
                            {
                                onOpenSession(
                                    card.chatId,
                                    card.chatTitle.ifBlank { card.title.ifBlank { "Pulse Chat" } },
                                    card.profile.takeIf { it.isNotBlank() && it != "default" },
                                )
                            }
                        } else null,
                    )
                }

                if (clearedCards.isNotEmpty()) {
                    item(key = "cleared-toggle") {
                        TextButton(onClick = { showCleared = !showCleared }) {
                            Text(if (showCleared) "Hide cleared (${clearedCards.size})" else "Show cleared (${clearedCards.size})")
                        }
                    }
                    if (showCleared) {
                        items(clearedCards, key = { "cleared-${it.id}" }) { card ->
                            PulseCardItem(
                                card = card,
                                onDone = { scope.launch { workspace.markPulseCardDone(card.id, false) } },
                                onDismiss = { scope.launch { workspace.dismissPulseCard(card.id, false) } },
                                onRate = { r -> scope.launch { workspace.ratePulseCard(card.id, r) } },
                                onOpenChat = if (card.chatId.isNotBlank()) {
                                    {
                                        onOpenSession(
                                            card.chatId,
                                            card.chatTitle.ifBlank { card.title.ifBlank { "Pulse Chat" } },
                                            card.profile.takeIf { it.isNotBlank() && it != "default" },
                                        )
                                    }
                                } else null,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PulseCardItem(
    card: PulseCard,
    onDone: () -> Unit,
    onDismiss: () -> Unit,
    onRate: (String) -> Unit,
    onOpenChat: (() -> Unit)?,
) {
    val palette = LocalConduitPalette.current
    val shape = RoundedCornerShape(ConduitRadii.Card)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardSurface)
            .border(1.dp, palette.line, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = card.kind.replaceFirstChar { it.uppercase() } +
                    (card.topic.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
            )
            if (card.isCleared) {
                Text("Cleared", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
            }
        }

        if (card.title.isNotBlank()) {
            Text(card.title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
        }
        val body = card.news.ifBlank { card.quote }
        if (body.isNotBlank()) {
            Text(body, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
        }
        if (card.why.isNotBlank()) {
            Text(card.why, style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
        }
        card.proposal?.let { p ->
            Text(
                text = "Suggestion: ${p.line} (${p.state})",
                style = MaterialTheme.typography.labelMedium,
                color = palette.working,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(
                onClick = onDone,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (card.doneAtMillis != null) "Undo" else "Done", style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Not now", style = MaterialTheme.typography.labelMedium)
            }
            if (onOpenChat != null) {
                IconButton(onClick = onOpenChat, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "Open chat", tint = palette.accent, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { onRate("up") }, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.ThumbUp,
                    contentDescription = "Helpful",
                    tint = if (card.rating == "up") palette.success else palette.textTertiary,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(onClick = { onRate("down") }, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.ThumbDown,
                    contentDescription = "Not helpful",
                    tint = if (card.rating == "down") palette.danger else palette.textTertiary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

// =============================================================================
// 4. Artifacts & Host Workspace Folder Browser Section
// =============================================================================

@Composable
private fun FilesAndArtifactsSection(
    workspace: WorkspaceRepository,
    artifacts: List<ArtifactItem>,
    savedArtifacts: List<ArtifactItem>,
    artifactsAvailable: Boolean,
    artifactsLoading: Boolean,
    onOpenSession: (sessionId: String, title: String, profile: String?) -> Unit,
) {
    val palette = LocalConduitPalette.current
    val scope = rememberCoroutineScope()
    var showFolderBrowser by rememberSaveable { mutableStateOf(false) }

    // Artifacts state
    var artifactFilter by rememberSaveable { mutableStateOf("all") }
    var artifactQuery by rememberSaveable { mutableStateOf("") }

    // Host Folder Browser state
    var currentPath by rememberSaveable { mutableStateOf("~") }
    var pathInput by rememberSaveable { mutableStateOf("~") }
    var entries by remember { mutableStateOf<List<WorkspaceEntry>>(emptyList()) }
    var folderLoading by remember { mutableStateOf(false) }
    var folderError by remember { mutableStateOf<String?>(null) }

    // Shared in-app file preview dialog
    var previewFile by remember { mutableStateOf<FilePreview?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(showFolderBrowser, currentPath) {
        if (showFolderBrowser) {
            folderLoading = true
            folderError = null
            runCatching { workspace.listHostDirectory(currentPath) }
                .onSuccess { entries = it }
                .onFailure { folderError = it.message ?: "Unable to list folder" }
            folderLoading = false
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = !showFolderBrowser,
                onClick = { showFolderBrowser = false },
                label = { Text("Artifacts") },
            )
            FilterChip(
                selected = showFolderBrowser,
                onClick = { showFolderBrowser = true },
                label = { Text("Host Folder") },
            )
        }

        if (!showFolderBrowser) {
            if (!artifactsAvailable) {
                EmptyPluginNotice(
                    title = "Artifacts route not available",
                    body = "Install or update the Conduit Push plugin (`conduit_push`) on your host to browse chat artifacts, or switch to Host Folder above.",
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("all" to "All", "saved" to "Saved", "images" to "Images", "pages" to "Pages", "files" to "Files", "links" to "Links").forEach { (key, label) ->
                        FilterChip(
                            selected = artifactFilter == key,
                            onClick = {
                                artifactFilter = key
                                scope.launch { workspace.refreshArtifacts(filter = key, query = artifactQuery) }
                            },
                            label = { Text(label) },
                        )
                    }
                }

                OutlinedTextField(
                    value = artifactQuery,
                    onValueChange = {
                        artifactQuery = it
                        scope.launch { workspace.refreshArtifacts(filter = artifactFilter, query = it) }
                    },
                    placeholder = { Text("Filter artifacts…") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                )

                val pinnedIds = remember(savedArtifacts) { savedArtifacts.map { it.id }.toSet() }
                val displayed = if (artifactFilter == "saved") savedArtifacts else artifacts

                if (artifactsLoading && displayed.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent)
                    }
                } else if (displayed.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No artifacts found.", style = MaterialTheme.typography.bodyMedium, color = palette.textTertiary)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(displayed, key = { it.id }) { item ->
                            val isPinned = pinnedIds.contains(item.id)
                            val shape = RoundedCornerShape(ConduitRadii.Card)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(palette.cardSurface)
                                    .border(1.dp, palette.line, shape)
                                    .clickable {
                                        val filePath = item.path
                                        if (!filePath.isNullOrBlank()) {
                                            scope.launch {
                                                runCatching { workspace.readHostTextFile(filePath) }
                                                    .onSuccess { previewFile = it }
                                                    .onFailure { previewError = it.message }
                                            }
                                        }
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            item.kind,
                                            item.sessionTitle.takeIf { it.isNotBlank() },
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (item.sessionId.isNotBlank()) {
                                    IconButton(
                                        onClick = { onOpenSession(item.sessionId, item.sessionTitle.ifBlank { "Chat" }, null) },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "Open chat", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch { runCatching { workspace.toggleArtifactPin(item, isPinned) } }
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isPinned) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = if (isPinned) "Unpin" else "Save",
                                        tint = if (isPinned) palette.accent else palette.textTertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Host Folder Browser
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = {
                        val trimmed = currentPath.trimEnd('/', '\\')
                        val parent = trimmed.substringBeforeLast('/', missingDelimiterValue = "/")
                            .ifBlank { "/" }
                        currentPath = parent
                        pathInput = parent
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Parent folder", tint = palette.textPrimary)
                }
                OutlinedTextField(
                    value = pathInput,
                    onValueChange = { pathInput = it },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    label = { Text("Host path") },
                )
                TextButton(
                    onClick = { currentPath = pathInput.trim().ifBlank { "~" } },
                ) { Text("Go") }
            }

            folderError?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = palette.danger, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }

            if (folderLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.accent)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(entries, key = { it.path }) { entry ->
                        val shape = RoundedCornerShape(12.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(palette.cardSurface)
                                .border(1.dp, palette.line, shape)
                                .clickable {
                                    if (entry.isDirectory) {
                                        currentPath = entry.path
                                        pathInput = entry.path
                                    } else {
                                        scope.launch {
                                            runCatching { workspace.readHostTextFile(entry.path) }
                                                .onSuccess { previewFile = it }
                                                .onFailure { previewError = it.message }
                                        }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description,
                                contentDescription = null,
                                tint = if (entry.isDirectory) palette.accent else palette.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (!entry.isDirectory && entry.sizeBytes != null) {
                                Text(
                                    text = formatBytes(entry.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textTertiary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    previewFile?.let { file ->
        AlertDialog(
            onDismissRequest = { previewFile = null },
            title = {
                Text(
                    text = file.path.substringAfterLast('/').substringAfterLast('\\'),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                if (file.binary) {
                    Text("Binary file (${formatBytes(file.sizeBytes ?: 0L)}) — cannot preview as text.")
                } else {
                    Text(
                        text = file.text.take(12_000),
                        style = ConduitCodeTextStyle,
                        color = palette.textPrimary,
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { previewFile = null }) { Text("Close") }
            },
        )
    }

    previewError?.let { err ->
        AlertDialog(
            onDismissRequest = { previewError = null },
            title = { Text("Could not open file") },
            text = { Text(err) },
            confirmButton = { TextButton(onClick = { previewError = null }) { Text("OK") } },
        )
    }
}

// =============================================================================
// 5. MCP Servers Command Center (Hermes v1.0)
// =============================================================================

@Composable
private fun McpServersSection(workspace: WorkspaceRepository) {
    val palette = LocalConduitPalette.current
    val scope = rememberCoroutineScope()
    val servers by workspace.mcpServers.collectAsStateWithLifecycle()
    val loading by workspace.mcpLoading.collectAsStateWithLifecycle()
    val available by workspace.mcpAvailable.collectAsStateWithLifecycle()
    val testResults by workspace.mcpTestResults.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    if (!available) {
        EmptyPluginNotice(
            title = "MCP endpoint not available",
            body = "Upgrade your Hermes host to v1.0+ to manage MCP servers directly from Conduit.",
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${servers.size} MCP server(s)",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            Button(
                onClick = { showAddDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.bubbleTop,
                    contentColor = palette.bubbleInk,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add MCP", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (loading && servers.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
        } else if (servers.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No MCP servers configured yet.", style = MaterialTheme.typography.bodyMedium, color = palette.textTertiary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(servers, key = { it.name }) { server ->
                    McpServerCard(
                        server = server,
                        testResult = testResults[server.name],
                        onToggleEnabled = { enabled ->
                            scope.launch { runCatching { workspace.setMcpServerEnabled(server.name, enabled) } }
                        },
                        onTest = {
                            scope.launch { workspace.testMcpServer(server.name) }
                        },
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        var command by remember { mutableStateOf("") }
        var token by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add MCP Server") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Server name (slug)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("HTTP/SSE URL (for remote MCP)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = command,
                        onValueChange = { command = it },
                        label = { Text("OR stdio command (e.g. npx -y ...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("Bearer token (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() && (url.isNotBlank() || command.isNotBlank()),
                    onClick = {
                        showAddDialog = false
                        scope.launch {
                            runCatching {
                                workspace.addMcpServer(
                                    name = name,
                                    url = url.takeIf { it.isNotBlank() },
                                    command = command.takeIf { it.isNotBlank() },
                                    token = token.takeIf { it.isNotBlank() },
                                )
                            }
                        }
                    },
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun McpServerCard(
    server: McpServerItem,
    testResult: McpTestResult?,
    onToggleEnabled: (Boolean) -> Unit,
    onTest: () -> Unit,
) {
    val palette = LocalConduitPalette.current
    val shape = RoundedCornerShape(ConduitRadii.Card)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardSurface)
            .border(1.dp, palette.line, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(server.name, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                val meta = listOfNotNull(
                    server.transport.takeIf { it.isNotBlank() },
                    server.plugin.takeIf { it.isNotBlank() }?.let { "plugin: $it" },
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, style = MaterialTheme.typography.labelSmall, color = palette.accent)
                }
            }
            Switch(
                checked = server.enabled,
                enabled = server.plugin.isBlank(),
                onCheckedChange = onToggleEnabled,
            )
        }

        if (server.runs.isNotBlank()) {
            Text(
                text = server.runs,
                style = ConduitCodeTextStyle,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onTest,
                enabled = testResult !is McpTestResult.Testing,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(if (testResult is McpTestResult.Testing) "Testing…" else "Test Connection", style = MaterialTheme.typography.labelMedium)
            }
            when (testResult) {
                is McpTestResult.Success -> Text(
                    text = "OK · ${testResult.tools.size} tool(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.success,
                )
                is McpTestResult.Failed -> Text(
                    text = testResult.error,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.danger,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                else -> Unit
            }
        }
    }
}

@Composable
private fun EmptyPluginNotice(title: String, body: String) {
    val palette = LocalConduitPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
        }
    }
}

private fun formatLaneName(raw: String): String = when (raw.lowercase()) {
    "todo" -> "To Do"
    "triage" -> "Triage"
    "scheduled" -> "Scheduled"
    "ready" -> "Ready"
    "running" -> "Running"
    "blocked" -> "Blocked"
    "review" -> "Review"
    "done" -> "Done"
    "archived" -> "Archived"
    else -> raw.replaceFirstChar { it.uppercase() }
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
}
