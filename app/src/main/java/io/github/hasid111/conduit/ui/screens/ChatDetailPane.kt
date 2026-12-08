package io.github.hasid111.conduit.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.hasid111.conduit.data.local.ChatMessageEntity
import io.github.hasid111.conduit.data.network.ActiveChatMeta
import io.github.hasid111.conduit.data.network.AttachmentHelper
import io.github.hasid111.conduit.data.network.MediaExtractor
import io.github.hasid111.conduit.data.network.ModelProviderDto
import io.github.hasid111.conduit.data.network.PendingAttachment
import io.github.hasid111.conduit.data.network.PreparedAttachmentUpload
import io.github.hasid111.conduit.data.repository.StreamingTurnState
import io.github.hasid111.conduit.ui.components.BotSquircleAvatar
import io.github.hasid111.conduit.ui.components.ConduitPhotoMosaic
import io.github.hasid111.conduit.ui.components.FileAttachmentChips
import io.github.hasid111.conduit.ui.components.MarkdownText
import io.github.hasid111.conduit.ui.components.ThinkingOrb
import io.github.hasid111.conduit.ui.components.ThinkingOrbMode
import io.github.hasid111.conduit.ui.theme.ConduitCodeTextStyle
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlinx.coroutines.launch

private val REASONING_LEVELS = listOf(
    "none" to "Off",
    "minimal" to "Minimal",
    "low" to "Low",
    "medium" to "Medium",
    "high" to "High",
    "xhigh" to "Extra High",
    "max" to "Max",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatDetailPane(
    title: String,
    profileName: String?,
    messages: List<ChatMessageEntity>,
    streamingTurn: StreamingTurnState?,
    chatMeta: ActiveChatMeta,
    modelProviders: List<ModelProviderDto>,
    chatTextScale: Float,
    autoExpandThinking: Boolean,
    autoExpandTools: Boolean,
    errorBanner: String?,
    showBackButton: Boolean,
    loadImageBytes: suspend (String) -> ByteArray?,
    onBack: () -> Unit,
    onDismissError: () -> Unit,
    onRefreshModels: () -> Unit,
    onSelectModel: suspend (model: String, provider: String, confirmed: Boolean) -> String?,
    onSelectReasoning: (String) -> Unit,
    onSendMessage: (String, List<PreparedAttachmentUpload>) -> Unit,
    onStopStreaming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var draft by remember { mutableStateOf("") }
    var pendingAttachments by remember { mutableStateOf<List<PendingAttachment>>(emptyList()) }
    var isPreparingSend by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showModelSheet by remember { mutableStateOf(false) }
    var pendingModelConfirm by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val listState = rememberLazyListState()
    val isRunning = streamingTurn?.isRunning == true

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val inspected = uris.mapNotNull { uri ->
                    runCatching { AttachmentHelper.inspectUri(context, uri) }.getOrNull()
                }
                pendingAttachments = (pendingAttachments + inspected).take(8)
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val inspected = uris.mapNotNull { uri ->
                    runCatching { AttachmentHelper.inspectUri(context, uri) }.getOrNull()
                }
                pendingAttachments = (pendingAttachments + inspected).take(8)
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            scope.launch {
                runCatching { AttachmentHelper.inspectUri(context, uri) }
                    .onSuccess { att -> pendingAttachments = (pendingAttachments + att).take(8) }
            }
        }
    }

    LaunchedEffect(messages.size, streamingTurn?.assistantBuffer?.length, isRunning) {
        val total = messages.size + if (isRunning) 1 else 0
        if (total > 0) {
            runCatching { listState.animateScrollToItem(total - 1) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Floating pill header matching Conduit Desktop/iOS
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showBackButton) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(palette.glassSurface)
                        .border(1.dp, palette.line, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = palette.textPrimary,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.glassSurface)
                    .border(1.dp, palette.line, RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BotSquircleAvatar(name = profileName ?: "Hermes", size = 22.dp)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.weight(1f))

            // Tappable AI Model & Reasoning chip
            val shortModel = chatMeta.model
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?: "Model"
            val chipLabel = if (!chatMeta.reasoning.isNullOrBlank() && chatMeta.reasoning != "none") {
                "$shortModel · ${chatMeta.reasoning}"
            } else {
                shortModel
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.accentContainer)
                    .border(1.dp, palette.accentBorder, RoundedCornerShape(999.dp))
                    .clickable {
                        onRefreshModels()
                        showModelSheet = true
                    }
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "Change AI model",
                    tint = palette.accent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = chipLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 150.dp),
                )
            }
        }

        // Message transcript (respecting user's Chat Text Size preference)
        val baseDensity = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(
                density = baseDensity.density,
                fontScale = baseDensity.fontScale * chatTextScale,
            )
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(messages, key = { it.id }) { msg ->
                    when (msg.role) {
                        "user" -> UserMessageBubble(
                            rawText = msg.content,
                            loadImageBytes = loadImageBytes,
                        )

                        "tool" -> ToolStepCard(
                            toolName = msg.toolName ?: "tool",
                            content = msg.content,
                            isRunning = msg.toolStatus == "running",
                            initiallyExpanded = autoExpandTools,
                        )

                        else -> AssistantEditorialMessage(
                            botName = profileName ?: "Hermes",
                            rawContent = msg.content,
                            reasoning = msg.reasoning,
                            autoExpandThinking = autoExpandThinking,
                            loadImageBytes = loadImageBytes,
                        )
                    }
                }

                if (isRunning && streamingTurn != null) {
                    item(key = "streaming-live") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (streamingTurn.reasoningBuffer.isNotBlank()) {
                                ThinkingAccordionCard(
                                    reasoning = streamingTurn.reasoningBuffer,
                                    initiallyExpanded = autoExpandThinking,
                                    isLive = true,
                                )
                            }
                            streamingTurn.activeToolName?.let { tool ->
                                ToolStepCard(
                                    toolName = tool,
                                    content = "Running…",
                                    isRunning = true,
                                    initiallyExpanded = autoExpandTools,
                                )
                            }
                            if (streamingTurn.assistantBuffer.isNotBlank()) {
                                AssistantEditorialMessage(
                                    botName = profileName ?: "Hermes",
                                    rawContent = streamingTurn.assistantBuffer,
                                    reasoning = null,
                                    autoExpandThinking = autoExpandThinking,
                                    loadImageBytes = loadImageBytes,
                                )
                            }
                            // Animated Conduit ThinkingOrb status row while prompted / streaming
                            val activeTool = streamingTurn.activeToolName
                            val orbMode = when {
                                activeTool != null && (
                                    activeTool.contains("search", ignoreCase = true) ||
                                        activeTool.contains("web", ignoreCase = true) ||
                                        activeTool.contains("browse", ignoreCase = true)
                                    ) -> ThinkingOrbMode.Searching
                                activeTool != null -> ThinkingOrbMode.Braid
                                streamingTurn.reasoningBuffer.isNotBlank() && streamingTurn.assistantBuffer.isBlank() ->
                                    ThinkingOrbMode.Reasoning
                                else -> ThinkingOrbMode.Working
                            }
                            val statusLabel = streamingTurn.waitStatusLine?.takeIf { it.isNotBlank() }
                                ?: when {
                                    activeTool != null -> "Running $activeTool…"
                                    streamingTurn.reasoningBuffer.isNotBlank() && streamingTurn.assistantBuffer.isBlank() -> "Thinking…"
                                    streamingTurn.assistantBuffer.isNotBlank() -> "Writing…"
                                    else -> "${profileName ?: "Hermes"} is thinking…"
                                }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(top = 4.dp),
                            ) {
                                ThinkingOrb(mode = orbMode, size = 24.dp)
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.working,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Inline non-crashing error banner if an RPC or network send fails
        if (!errorBanner.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.danger.copy(alpha = 0.14f))
                    .border(1.dp, palette.danger.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onDismissError)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = errorBanner,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.danger,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Dismiss",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.danger,
                )
            }
        }

        // Pre-send attachment preview strip
        if (pendingAttachments.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(pendingAttachments, key = { it.id }) { att ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.glassStrong)
                            .border(1.dp, palette.lineStrong, RoundedCornerShape(14.dp)),
                    ) {
                        if (att.isImage) {
                            AsyncImage(
                                model = att.uri,
                                contentDescription = att.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(64.dp),
                            )
                        } else {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.InsertDriveFile,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = att.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 120.dp),
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                pendingAttachments = pendingAttachments.filterNot { it.id == att.id }
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove attachment",
                                tint = Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
        }

        // Floating capsule composer bar (26.dp continuous radius)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ConduitRadii.Composer))
                    .background(palette.composerSurface)
                    .border(1.dp, palette.lineStrong, RoundedCornerShape(ConduitRadii.Composer))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = { showAttachSheet = true },
                    enabled = !isPreparingSend,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = "Attach file or photo",
                        tint = if (pendingAttachments.isNotEmpty()) palette.accent else palette.textTertiary,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 7.dp),
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = "Message ${profileName ?: "Hermes"}…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textQuaternary,
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (isRunning) {
                    IconButton(
                        onClick = onStopStreaming,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(palette.stopButton),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop generating",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    val canSend = (draft.isNotBlank() || pendingAttachments.isNotEmpty()) && !isPreparingSend
                    IconButton(
                        onClick = {
                            val toSend = draft.trim()
                            val toAttach = pendingAttachments
                            if (toSend.isNotEmpty() || toAttach.isNotEmpty()) {
                                draft = ""
                                pendingAttachments = emptyList()
                                scope.launch {
                                    isPreparingSend = true
                                    val prepared = toAttach.mapNotNull { att ->
                                        runCatching { AttachmentHelper.prepareUpload(context, att) }.getOrNull()
                                    }
                                    isPreparingSend = false
                                    onSendMessage(toSend, prepared)
                                }
                            }
                        },
                        enabled = canSend,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                if (canSend) palette.bubbleTop else palette.fieldSurface
                            ),
                    ) {
                        if (isPreparingSend) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = palette.bubbleInk,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = "Send",
                                tint = if (canSend) palette.bubbleInk else palette.textQuaternary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showModelSheet) {
        var modelQuery by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showModelSheet = false },
            containerColor = palette.menuSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "AI Model & Reasoning",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    IconButton(onClick = onRefreshModels) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh models",
                            tint = palette.accent,
                        )
                    }
                }

                Text(
                    text = "Reasoning effort",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    REASONING_LEVELS.forEach { (level, label) ->
                        FilterChip(
                            selected = chatMeta.reasoning.equals(level, ignoreCase = true),
                            onClick = { onSelectReasoning(level) },
                            label = { Text(label) },
                        )
                    }
                }

                HorizontalDivider(color = palette.line)

                OutlinedTextField(
                    value = modelQuery,
                    onValueChange = { modelQuery = it },
                    placeholder = { Text("Filter models or providers…") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textTertiary)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                val filteredProviders = remember(modelProviders, modelQuery) {
                    val q = modelQuery.trim().lowercase()
                    modelProviders.mapNotNull { prov ->
                        val models = if (q.isEmpty()) {
                            prov.models
                        } else if (prov.name.lowercase().contains(q) || prov.slug.lowercase().contains(q)) {
                            prov.models
                        } else {
                            prov.models.filter { it.lowercase().contains(q) }
                        }
                        if (models.isEmpty()) null else prov.copy(models = models)
                    }
                }

                if (filteredProviders.isEmpty()) {
                    Text(
                        text = "No models returned by Hermes yet. Tap refresh above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        filteredProviders.forEach { prov ->
                            item(key = "prov-${prov.slug}") {
                                Text(
                                    text = prov.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.accent,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                )
                            }
                            items(prov.models, key = { "${prov.slug}::$it" }) { modelId ->
                                val isCurrent = chatMeta.model == modelId &&
                                    (chatMeta.provider == null || chatMeta.provider == prov.slug)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isCurrent) palette.accentContainer else Color.Transparent)
                                        .clickable {
                                            showModelSheet = false
                                            scope.launch {
                                                val confirmMsg = runCatching {
                                                    onSelectModel(modelId, prov.slug, false)
                                                }.getOrNull()
                                                if (!confirmMsg.isNullOrBlank()) {
                                                    pendingModelConfirm = Triple(modelId, prov.slug, confirmMsg)
                                                }
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = modelId,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isCurrent) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = palette.accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingModelConfirm?.let { (modelId, providerSlug, msg) ->
        AlertDialog(
            onDismissRequest = { pendingModelConfirm = null },
            title = { Text("Confirm Model Switch") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingModelConfirm = null
                        scope.launch {
                            runCatching { onSelectModel(modelId, providerSlug, true) }
                        }
                    },
                ) { Text("Switch") }
            },
            dismissButton = {
                TextButton(onClick = { pendingModelConfirm = null }) { Text("Cancel") }
            },
        )
    }

    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            containerColor = palette.menuSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            ) {
                ListItem(
                    headlineContent = { Text("Photos", color = palette.textPrimary) },
                    supportingContent = { Text("Pick up to 8 images from gallery", color = palette.textTertiary) },
                    leadingContent = {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = palette.accent)
                    },
                    modifier = Modifier.clickable {
                        showAttachSheet = false
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                )
                ListItem(
                    headlineContent = { Text("Take photo", color = palette.textPrimary) },
                    supportingContent = { Text("Capture with camera", color = palette.textTertiary) },
                    leadingContent = {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = palette.accent)
                    },
                    modifier = Modifier.clickable {
                        showAttachSheet = false
                        runCatching {
                            val uri = AttachmentHelper.createCameraCaptureUri(context)
                            pendingCameraUri = uri
                            cameraLauncher.launch(uri)
                        }
                    },
                )
                ListItem(
                    headlineContent = { Text("Files", color = palette.textPrimary) },
                    supportingContent = { Text("Attach PDFs, code, or documents (up to 16 MB)", color = palette.textTertiary) },
                    leadingContent = {
                        Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, tint = palette.accent)
                    },
                    modifier = Modifier.clickable {
                        showAttachSheet = false
                        filePicker.launch(arrayOf("*/*"))
                    },
                )
            }
        }
    }
}

@Composable
private fun UserMessageBubble(
    rawText: String,
    loadImageBytes: suspend (String) -> ByteArray?,
) {
    val palette = LocalConduitPalette.current
    val extracted = remember(rawText) { MediaExtractor.extract(rawText) }
    val shape = RoundedCornerShape(ConduitRadii.UserBubble)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (extracted.imagePaths.isNotEmpty()) {
            ConduitPhotoMosaic(
                imagePaths = extracted.imagePaths,
                loadImageBytes = loadImageBytes,
            )
        }
        if (extracted.filePaths.isNotEmpty()) {
            FileAttachmentChips(filePaths = extracted.filePaths)
        }
        if (extracted.cleanedText.isNotBlank()) {
            Box(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(palette.bubbleTop, palette.bubbleBottom),
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 11.dp),
            ) {
                Text(
                    text = extracted.cleanedText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.bubbleInk,
                )
            }
        }
    }
}

@Composable
private fun AssistantEditorialMessage(
    botName: String,
    rawContent: String,
    reasoning: String?,
    autoExpandThinking: Boolean,
    loadImageBytes: suspend (String) -> ByteArray?,
) {
    val palette = LocalConduitPalette.current
    val extracted = remember(rawContent) { MediaExtractor.extract(rawContent) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BotSquircleAvatar(name = botName, size = 22.dp)
            Text(
                text = botName,
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
            )
        }

        if (!reasoning.isNullOrBlank()) {
            ThinkingAccordionCard(
                reasoning = reasoning,
                initiallyExpanded = autoExpandThinking,
                isLive = false,
            )
        }

        if (extracted.cleanedText.isNotBlank()) {
            MarkdownText(
                markdown = extracted.cleanedText,
                textColor = palette.textPrimary,
            )
        }

        if (extracted.imagePaths.isNotEmpty()) {
            ConduitPhotoMosaic(
                imagePaths = extracted.imagePaths,
                loadImageBytes = loadImageBytes,
            )
        }

        if (extracted.filePaths.isNotEmpty()) {
            FileAttachmentChips(filePaths = extracted.filePaths)
        }
    }
}

@Composable
private fun ThinkingAccordionCard(
    reasoning: String,
    initiallyExpanded: Boolean,
    isLive: Boolean,
) {
    val palette = LocalConduitPalette.current
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val shape = RoundedCornerShape(ConduitRadii.Card)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardSurface)
            .border(1.dp, palette.line, shape)
            .clickable { expanded = !expanded }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isLive) {
                ThinkingOrb(mode = ThinkingOrbMode.Reasoning, size = 20.dp)
            } else {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = if (isLive) "Thinking…" else "Thought process",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = palette.textTertiary,
            )
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = reasoning,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
            )
        }
    }
}

@Composable
private fun ToolStepCard(
    toolName: String,
    content: String,
    isRunning: Boolean,
    initiallyExpanded: Boolean = false,
) {
    val palette = LocalConduitPalette.current
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val shape = RoundedCornerShape(ConduitRadii.Card)
    val badgeColor = if (isRunning) palette.working else palette.success

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardSurface)
            .border(1.dp, palette.line, shape)
            .clickable { expanded = !expanded }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                if (isRunning) {
                    ThinkingOrb(mode = ThinkingOrbMode.Braid, size = 20.dp)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Build,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            Text(
                text = toolName,
                style = MaterialTheme.typography.labelLarge,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = palette.textTertiary,
            )
        }
        if (expanded && content.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ConduitRadii.CodeBlock))
                    .background(palette.codeBg)
                    .padding(10.dp),
            ) {
                Text(
                    text = content,
                    style = ConduitCodeTextStyle,
                    color = palette.textSecondary,
                )
            }
        }
    }
}
