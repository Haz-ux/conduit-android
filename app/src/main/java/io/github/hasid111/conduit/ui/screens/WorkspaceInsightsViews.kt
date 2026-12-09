package io.github.hasid111.conduit.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hasid111.conduit.data.network.UsageDayPoint
import io.github.hasid111.conduit.data.repository.WorkspaceRepository
import io.github.hasid111.conduit.ui.components.MarkdownText
import io.github.hasid111.conduit.ui.theme.ConduitCodeTextStyle
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
private fun AgentScopeChips(
    botNames: List<String>,
    selectedAgent: String,
    onSelect: (String) -> Unit,
) {
    val agents = remember(botNames) {
        (listOf("default") + botNames.filter { it.isNotBlank() && it != "default" }).distinct()
    }
    if (agents.size <= 1) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        agents.forEach { slug ->
            FilterChip(
                selected = selectedAgent == slug,
                onClick = { onSelect(slug) },
                label = { Text(if (slug == "default") "Default" else "@$slug") },
            )
        }
    }
}

// =============================================================================
// 1. Agent Memory & Personality Section
// =============================================================================

@Composable
fun AgentMemorySection(
    workspace: WorkspaceRepository,
    botNames: List<String>,
) {
    val palette = LocalConduitPalette.current
    val scope = rememberCoroutineScope()
    val state by workspace.memory.collectAsStateWithLifecycle()
    var selectedAgent by rememberSaveable { mutableStateOf("default") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var recallResult by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    var showPersonality by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(selectedAgent) {
        recallResult = null
        workspace.refreshMemory(profile = selectedAgent)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AgentScopeChips(botNames = botNames, selectedAgent = selectedAgent) { selectedAgent = it }

        if (!state.available) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Memory endpoint not detected", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    Text(
                        "Install or update the Conduit Push plugin (`conduit_push`) on your Hermes host to browse and search agent memory here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }
            return
        }

        if (state.loading && state.contextText.isBlank()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
            return
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.error?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = palette.danger)
            }

            // Search / Recall Memory
            if (state.canRecall) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search agent memory…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textTertiary) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        enabled = searchQuery.isNotBlank() && !searching,
                        onClick = {
                            scope.launch {
                                searching = true
                                recallResult = runCatching {
                                    workspace.recallMemory(searchQuery, profile = selectedAgent)
                                }.getOrElse { "Error: ${it.message}" }
                                searching = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.bubbleTop,
                            contentColor = palette.bubbleInk,
                        ),
                        shape = RoundedCornerShape(999.dp),
                    ) { Text(if (searching) "…" else "Recall") }
                }

                recallResult?.let { res ->
                    val shape = RoundedCornerShape(ConduitRadii.Card)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(palette.accentContainer)
                            .border(1.dp, palette.accentBorder, shape)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Recall Results", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                        MarkdownText(markdown = res, textColor = palette.textPrimary)
                    }
                }
            }

            // Active Memory Context
            val shape = RoundedCornerShape(ConduitRadii.Card)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(palette.cardSurface)
                    .border(1.dp, palette.line, shape)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("What Hermes Remembers", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                if (state.contextText.isBlank()) {
                    Text(
                        "No stored memory entries for this agent yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textTertiary,
                    )
                } else {
                    MarkdownText(markdown = state.contextText, textColor = palette.textSecondary)
                }
            }

            // Agent Personality (SOUL.md)
            if (state.personalityText.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(palette.cardSurface)
                        .border(1.dp, palette.line, shape)
                        .clickable { showPersonality = !showPersonality }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Agent Personality (SOUL.md)", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                        Text(
                            text = if (showPersonality) "Hide" else "Show",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accent,
                        )
                    }
                    if (showPersonality) {
                        MarkdownText(markdown = state.personalityText, textColor = palette.textSecondary)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

// =============================================================================
// 2. Skills Hub & Toolsets Section
// =============================================================================

@Composable
fun SkillsAndToolsetsSection(
    workspace: WorkspaceRepository,
    botNames: List<String>,
) {
    val palette = LocalConduitPalette.current
    val scope = rememberCoroutineScope()
    val skills by workspace.skills.collectAsStateWithLifecycle()
    val toolsets by workspace.toolsets.collectAsStateWithLifecycle()
    val loading by workspace.skillsLoading.collectAsStateWithLifecycle()

    var selectedAgent by rememberSaveable { mutableStateOf("default") }
    var showToolsets by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var viewingSkillName by remember { mutableStateOf<String?>(null) }
    var viewingSkillContent by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedAgent) {
        workspace.refreshSkillsAndToolsets(profile = selectedAgent)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AgentScopeChips(botNames = botNames, selectedAgent = selectedAgent) { selectedAgent = it }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = !showToolsets,
                onClick = { showToolsets = false },
                label = { Text("Skills (${skills.size})") },
            )
            FilterChip(
                selected = showToolsets,
                onClick = { showToolsets = true },
                label = { Text("Toolsets (${toolsets.size})") },
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(if (showToolsets) "Filter toolsets…" else "Filter skills…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textTertiary) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
        )

        if (loading && skills.isEmpty() && toolsets.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
        } else if (!showToolsets) {
            val filtered = remember(skills, query) {
                val q = query.trim().lowercase()
                if (q.isEmpty()) skills
                else skills.filter {
                    it.name.lowercase().contains(q) ||
                        it.description.lowercase().contains(q) ||
                        it.category.lowercase().contains(q)
                }
            }
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No skills found.", style = MaterialTheme.typography.bodyMedium, color = palette.textTertiary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtered, key = { it.name }) { skill ->
                        val shape = RoundedCornerShape(ConduitRadii.Card)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(palette.cardSurface)
                                .border(1.dp, palette.line, shape)
                                .clickable {
                                    viewingSkillName = skill.name
                                    viewingSkillContent = null
                                    scope.launch {
                                        viewingSkillContent = runCatching {
                                            workspace.readSkillContent(skill.name, profile = selectedAgent)
                                        }.getOrElse { "Could not load skill content: ${it.message}" }
                                    }
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(skill.name, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                val meta = listOfNotNull(
                                    skill.category.takeIf { it.isNotBlank() },
                                    skill.provenance.takeIf { it.isNotBlank() },
                                    if (skill.usage > 0) "${skill.usage} uses" else null,
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(meta, style = MaterialTheme.typography.labelSmall, color = palette.accent)
                                }
                                if (skill.description.isNotBlank()) {
                                    Text(
                                        skill.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            skill.locked?.let { isLocked ->
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            runCatching { workspace.setSkillLocked(skill.name, !isLocked, profile = selectedAgent) }
                                        }
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                        contentDescription = if (isLocked) "Unlock skill" else "Lock skill",
                                        tint = if (isLocked) palette.warning else palette.textTertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Switch(
                                checked = skill.enabled,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        runCatching { workspace.setSkillEnabled(skill.name, enabled, profile = selectedAgent) }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        } else {
            val filtered = remember(toolsets, query) {
                val q = query.trim().lowercase()
                if (q.isEmpty()) toolsets
                else toolsets.filter {
                    it.label.lowercase().contains(q) ||
                        it.name.lowercase().contains(q) ||
                        it.description.lowercase().contains(q) ||
                        it.tools.any { t -> t.lowercase().contains(q) }
                }
            }
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No toolsets found.", style = MaterialTheme.typography.bodyMedium, color = palette.textTertiary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtered, key = { it.name }) { toolset ->
                        val shape = RoundedCornerShape(ConduitRadii.Card)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(palette.cardSurface)
                                .border(1.dp, palette.line, shape)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(toolset.label, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                    if (!toolset.configured) {
                                        Text("Needs keys", style = MaterialTheme.typography.labelSmall, color = palette.warning)
                                    }
                                }
                                if (toolset.description.isNotBlank()) {
                                    Text(
                                        toolset.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (toolset.tools.isNotEmpty()) {
                                    Text(
                                        "${toolset.tools.size} tools: ${toolset.tools.take(5).joinToString(", ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Switch(
                                checked = toolset.enabled,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        runCatching { workspace.setToolsetEnabled(toolset.name, enabled, profile = selectedAgent) }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    viewingSkillName?.let { skillName ->
        AlertDialog(
            onDismissRequest = { viewingSkillName = null },
            title = { Text(skillName) },
            text = {
                val content = viewingSkillContent
                if (content == null) {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent)
                    }
                } else {
                    Text(
                        text = content.take(10_000),
                        style = ConduitCodeTextStyle,
                        color = palette.textPrimary,
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingSkillName = null }) { Text("Close") }
            },
        )
    }
}

// =============================================================================
// 3. Usage & Cost Analytics Section
// =============================================================================

@Composable
fun UsageAnalyticsSection(
    workspace: WorkspaceRepository,
    botNames: List<String>,
) {
    val palette = LocalConduitPalette.current
    val state by workspace.usage.collectAsStateWithLifecycle()
    var selectedAgent by rememberSaveable { mutableStateOf("default") }
    var days by rememberSaveable { mutableStateOf(30) }

    LaunchedEffect(selectedAgent, days) {
        workspace.refreshUsage(days = days, profile = selectedAgent)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AgentScopeChips(botNames = botNames, selectedAgent = selectedAgent) { selectedAgent = it }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(7, 30, 90).forEach { period ->
                FilterChip(
                    selected = days == period,
                    onClick = { days = period },
                    label = { Text("${period}d") },
                )
            }
        }

        if (!state.available) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Usage analytics route (/api/analytics/usage) is not available on this host.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
            return
        }

        if (state.loading && state.daily.isEmpty() && state.models.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
            return
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.error?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = palette.danger)
            }

            // 2x2 Summary Metrics
            val t = state.totals
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                UsageMetricCard(
                    label = if (t.isEstimated) "Est. Cost" else "Billed Cost",
                    value = formatUsd(t.resolvedCost),
                    modifier = Modifier.weight(1f),
                )
                UsageMetricCard(
                    label = "Tokens (I/O)",
                    value = formatCompactTokens(t.totalIo),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                UsageMetricCard(
                    label = "Cache Reads",
                    value = formatCompactTokens(t.cacheRead),
                    modifier = Modifier.weight(1f),
                )
                UsageMetricCard(
                    label = "Sessions / Calls",
                    value = "${t.sessions} / ${t.apiCalls}",
                    modifier = Modifier.weight(1f),
                )
            }

            // Daily Bar Chart
            if (state.daily.isNotEmpty()) {
                val shape = RoundedCornerShape(ConduitRadii.Card)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(palette.cardSurface)
                        .border(1.dp, palette.line, shape)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Daily Token Volume", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                    UsageDailyBarChart(
                        days = state.daily,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(state.daily.first().day, style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                        Text(state.daily.last().day, style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                    }
                }
            }

            // Per-Model Breakdown
            if (state.models.isNotEmpty()) {
                Text("By Model", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                state.models.forEach { row ->
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(palette.cardSurface)
                            .border(1.dp, palette.line, shape)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = row.model.substringAfterLast('/'),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = listOfNotNull(
                                    row.provider.takeIf { it.isNotBlank() },
                                    "${formatCompactTokens(row.usage.totalIo)} tok",
                                    if (row.usage.cacheRead > 0) "${formatCompactTokens(row.usage.cacheRead)} cached" else null,
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary,
                            )
                        }
                        Text(
                            text = formatUsd(row.usage.resolvedCost),
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.accent,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun UsageMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val shape = RoundedCornerShape(ConduitRadii.Card)
    Column(
        modifier = modifier
            .clip(shape)
            .background(palette.cardSurface)
            .border(1.dp, palette.line, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
        Text(value, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
    }
}

@Composable
private fun UsageDailyBarChart(
    days: List<UsageDayPoint>,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val peak = remember(days) { days.maxOfOrNull { it.usage.totalIo }?.coerceAtLeast(1L) ?: 1L }
    Canvas(modifier = modifier) {
        if (days.isEmpty()) return@Canvas
        val gap = 4f
        val barWidth = ((size.width - gap * (days.size - 1)) / days.size).coerceAtLeast(3f)
        days.forEachIndexed { idx, point ->
            val ratio = point.usage.totalIo.toFloat() / peak.toFloat()
            val barH = if (point.usage.totalIo > 0) (size.height * ratio).coerceAtLeast(4f) else 2f
            val x = idx * (barWidth + gap)
            val y = size.height - barH
            drawRoundRect(
                color = if (point.usage.totalIo > 0) palette.accent else palette.line,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

private fun formatCompactTokens(tokens: Long): String = when {
    tokens >= 1_000_000L -> String.format(Locale.US, "%.1fM", tokens / 1_000_000.0)
    tokens >= 1_000L -> String.format(Locale.US, "%.1fK", tokens / 1_000.0)
    else -> tokens.toString()
}

private fun formatUsd(amount: Double): String =
    if (amount < 0.01 && amount > 0.0) String.format(Locale.US, "$%.4f", amount)
    else String.format(Locale.US, "$%.2f", amount)

// =============================================================================
// 4. Shared In-App Browser (Phase 11)
// =============================================================================

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SharedBrowserSection(
    onAskHermesWithPage: (promptText: String) -> Unit,
) {
    val palette = LocalConduitPalette.current
    var urlInput by rememberSaveable { mutableStateOf("https://duckduckgo.com") }
    var currentUrl by rememberSaveable { mutableStateOf("https://duckduckgo.com") }
    var currentTitle by remember { mutableStateOf("Browser") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = { webViewRef?.takeIf { it.canGoBack() }?.goBack() },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = { webViewRef?.takeIf { it.canGoForward() }?.goForward() },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                singleLine = true,
                placeholder = { Text("Enter URL…") },
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = {
                    val trimmed = urlInput.trim()
                    val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                        trimmed
                    } else if (trimmed.contains('.') && !trimmed.contains(' ')) {
                        "https://$trimmed"
                    } else {
                        "https://duckduckgo.com/?q=${android.net.Uri.encode(trimmed)}"
                    }
                    currentUrl = normalized
                    urlInput = normalized
                    webViewRef?.loadUrl(normalized)
                },
            ) { Text("Go") }
            IconButton(
                onClick = { webViewRef?.reload() },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = currentTitle,
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = {
                    val wv = webViewRef
                    if (wv != null) {
                        wv.evaluateJavascript("(document.body && document.body.innerText ? document.body.innerText.slice(0, 1500) : '')") { raw ->
                            val excerpt = raw?.trim('"')
                                ?.replace("\\n", "\n")
                                ?.replace("\\\"", "\"")
                                ?.take(1200)
                                .orEmpty()
                            val prompt = buildString {
                                appendLine("Shared page from Conduit Browser:")
                                appendLine("Title: $currentTitle")
                                appendLine("URL: $currentUrl")
                                if (excerpt.isNotBlank()) {
                                    appendLine()
                                    appendLine("Excerpt:")
                                    append(excerpt)
                                }
                            }
                            onAskHermesWithPage(prompt)
                        }
                    } else {
                        onAskHermesWithPage("Shared page: $currentTitle\n$currentUrl")
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.bubbleTop,
                    contentColor = palette.bubbleInk,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text("Ask Hermes", style = MaterialTheme.typography.labelMedium)
            }
        }

        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            url?.let {
                                currentUrl = it
                                urlInput = it
                            }
                            view?.title?.takeIf { it.isNotBlank() }?.let { currentTitle = it }
                        }
                    }
                    webChromeClient = WebChromeClient()
                    loadUrl(currentUrl)
                    webViewRef = this
                }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )
    }
}
