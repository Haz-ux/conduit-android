package io.github.hasid111.conduit.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hasid111.conduit.data.local.ChatMessageEntity
import io.github.hasid111.conduit.data.repository.StreamingTurnState
import io.github.hasid111.conduit.ui.components.BotSquircleAvatar
import io.github.hasid111.conduit.ui.theme.ConduitCodeTextStyle
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette

@Composable
fun ChatDetailPane(
    title: String,
    profileName: String?,
    messages: List<ChatMessageEntity>,
    streamingTurn: StreamingTurnState?,
    errorBanner: String?,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onDismissError: () -> Unit,
    onSendMessage: (String) -> Unit,
    onStopStreaming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val isRunning = streamingTurn?.isRunning == true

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
        }

        // Message transcript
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
                    "user" -> UserMessageBubble(text = msg.content)
                    "tool" -> ToolStepCard(
                        toolName = msg.toolName ?: "tool",
                        content = msg.content,
                        isRunning = msg.toolStatus == "running",
                    )

                    else -> AssistantEditorialMessage(
                        botName = profileName ?: "Hermes",
                        content = msg.content,
                        reasoning = msg.reasoning,
                    )
                }
            }

            if (isRunning && streamingTurn != null) {
                item(key = "streaming-live") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (streamingTurn.reasoningBuffer.isNotBlank()) {
                            ThinkingAccordionCard(
                                reasoning = streamingTurn.reasoningBuffer,
                                initiallyExpanded = false,
                                isLive = true,
                            )
                        }
                        streamingTurn.activeToolName?.let { tool ->
                            ToolStepCard(
                                toolName = tool,
                                content = "Running…",
                                isRunning = true,
                            )
                        }
                        streamingTurn.waitStatusLine?.takeIf { it.isNotBlank() }?.let { waitLine ->
                            Text(
                                text = waitLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.working,
                            )
                        }
                        if (streamingTurn.assistantBuffer.isNotBlank()) {
                            AssistantEditorialMessage(
                                botName = profileName ?: "Hermes",
                                content = streamingTurn.assistantBuffer,
                                reasoning = null,
                            )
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
                    onClick = { /* Wired in Phase 2 photo/file picker */ },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = "Attach file or photo",
                        tint = palette.textTertiary,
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
                    val canSend = draft.isNotBlank()
                    IconButton(
                        onClick = {
                            val toSend = draft.trim()
                            if (toSend.isNotEmpty()) {
                                draft = ""
                                onSendMessage(toSend)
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

@Composable
private fun UserMessageBubble(text: String) {
    val palette = LocalConduitPalette.current
    val shape = RoundedCornerShape(ConduitRadii.UserBubble)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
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
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.bubbleInk,
            )
        }
    }
}

@Composable
private fun AssistantEditorialMessage(
    botName: String,
    content: String,
    reasoning: String?,
) {
    val palette = LocalConduitPalette.current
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
                initiallyExpanded = false,
                isLive = false,
            )
        }

        Text(
            text = content,
            style = MaterialTheme.typography.bodyLarge,
            color = palette.textPrimary,
        )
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
            Icon(
                imageVector = Icons.Rounded.Psychology,
                contentDescription = null,
                tint = if (isLive) palette.working else palette.textTertiary,
                modifier = Modifier.size(18.dp),
            )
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
) {
    val palette = LocalConduitPalette.current
    var expanded by remember { mutableStateOf(false) }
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
                Icon(
                    imageVector = Icons.Rounded.Build,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(15.dp),
                )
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
