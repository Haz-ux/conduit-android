package io.github.hasid111.conduit.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import io.github.hasid111.conduit.data.network.GroupPendingApproval
import io.github.hasid111.conduit.data.network.GroupRoomDetailState
import io.github.hasid111.conduit.ui.components.BotSquircleAvatar
import io.github.hasid111.conduit.ui.components.MarkdownText
import io.github.hasid111.conduit.ui.components.ThinkingOrb
import io.github.hasid111.conduit.ui.components.ThinkingOrbMode
import io.github.hasid111.conduit.ui.theme.ConduitCodeTextStyle
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlinx.coroutines.delay

@Composable
fun GroupChatDetailPane(
    roomState: GroupRoomDetailState,
    showBackButton: Boolean,
    hasBottomNavBar: Boolean = false,
    loadAvatarBytes: suspend (String) -> ByteArray?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSendMessage: (String) -> Unit,
    onStopRoom: () -> Unit,
    onApproveAction: (GroupPendingApproval, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // 3-second polling backstop while room is open (mirrors desktop useGroups.ts)
    LaunchedEffect(roomState.room.roomId) {
        while (true) {
            delay(3_000L)
            onRefresh()
        }
    }

    LaunchedEffect(roomState.messages.size) {
        if (roomState.messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(roomState.messages.size - 1) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .then(
                if (hasBottomNavBar) {
                    Modifier
                } else {
                    Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                }
            ),
    ) {
        // Floating pill header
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
                Icon(
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp),
                )
                Column {
                    Text(
                        text = roomState.room.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = roomState.room.members.joinToString(", ") { "@${it.handle}" },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (roomState.activeMemberNames.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            ) {
                ThinkingOrb(mode = ThinkingOrbMode.Working, size = 20.dp)
                Text(
                    text = "Working: ${roomState.activeMemberNames.joinToString(", ")}…",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.working,
                )
            }
        }

        // Room transcript
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(roomState.messages, key = { it.eventId }) { msg ->
                if (msg.isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = 460.dp)
                                .clip(RoundedCornerShape(ConduitRadii.UserBubble))
                                .background(
                                    Brush.verticalGradient(listOf(palette.bubbleTop, palette.bubbleBottom))
                                )
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                        ) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.bubbleInk,
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BotSquircleAvatar(
                                name = msg.senderName,
                                size = 22.dp,
                                profileKey = msg.senderProfile,
                                loadAvatarBytes = loadAvatarBytes,
                            )
                            Text(
                                text = msg.senderName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (msg.isError) palette.danger else palette.textSecondary,
                            )
                        }
                        if (msg.isError) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.danger,
                            )
                        } else {
                            MarkdownText(
                                markdown = msg.text,
                                textColor = palette.textPrimary,
                            )
                        }
                    }
                }
            }

            items(roomState.pendingApprovals, key = { "appr-${it.requestId}" }) { appr ->
                val shape = RoundedCornerShape(ConduitRadii.Card)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(palette.warning.copy(alpha = 0.09f))
                        .border(1.dp, palette.warning.copy(alpha = 0.34f), shape)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = palette.warning,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "ROOM APPROVAL · ${appr.memberId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.warning,
                        )
                    }
                    Text(
                        text = appr.description,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                    )
                    appr.command?.takeIf { it.isNotBlank() }?.let { cmd ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(ConduitRadii.CodeBlock))
                                .background(palette.codeBg)
                                .padding(10.dp),
                        ) {
                            Text(text = cmd, style = ConduitCodeTextStyle, color = palette.textPrimary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApproveAction(appr, "once") },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.bubbleTop,
                                contentColor = palette.bubbleInk,
                            ),
                            shape = RoundedCornerShape(999.dp),
                        ) { Text("Run") }

                        Button(
                            onClick = { onApproveAction(appr, "deny") },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.danger,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(999.dp),
                        ) { Text("Reject") }
                    }
                }
            }
        }

        // Composer bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ConduitRadii.Composer))
                    .background(palette.composerSurface)
                    .border(1.dp, palette.lineStrong, RoundedCornerShape(ConduitRadii.Composer))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 7.dp),
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = "Message room (use @handle to direct)…",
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

                if (roomState.isRunning) {
                    IconButton(
                        onClick = onStopRoom,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(palette.stopButton),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop room",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    val canSend = draft.isNotBlank()
                    IconButton(
                        onClick = {
                            val text = draft.trim()
                            if (text.isNotEmpty()) {
                                draft = ""
                                onSendMessage(text)
                            }
                        },
                        enabled = canSend,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (canSend) palette.bubbleTop else palette.fieldSurface),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = "Send to room",
                            tint = if (canSend) palette.bubbleInk else palette.textQuaternary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
