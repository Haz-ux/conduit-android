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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hasid111.conduit.data.local.ChatSessionEntity
import io.github.hasid111.conduit.data.network.GatewayConnectionState
import io.github.hasid111.conduit.ui.components.BotSquircleAvatar
import io.github.hasid111.conduit.ui.components.ConnectionStatusPill
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette

@Composable
fun ChatsPane(
    activeSessions: List<ChatSessionEntity>,
    archivedSessions: List<ChatSessionEntity>,
    selectedSessionId: String?,
    connectionState: GatewayConnectionState,
    onSelectSession: (ChatSessionEntity) -> Unit,
    onNewChat: () -> Unit,
    onRefreshArchived: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    var showArchived by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val sourceList = if (showArchived) archivedSessions else activeSessions
    val filtered = remember(sourceList, query) {
        if (query.isBlank()) {
            sourceList
        } else {
            val q = query.trim().lowercase()
            sourceList.filter {
                it.title.lowercase().contains(q) || it.preview.lowercase().contains(q)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.listSurface)
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Chats",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary,
                )
                ConnectionStatusPill(state = connectionState)
            }

            IconButton(
                onClick = onNewChat,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.accentContainer)
                    .border(1.dp, palette.accentBorder, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "New Chat",
                    tint = palette.accent,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search chats…") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = palette.textTertiary,
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !showArchived,
                onClick = { showArchived = false },
                label = { Text("Active (${activeSessions.size})") },
            )
            FilterChip(
                selected = showArchived,
                onClick = {
                    showArchived = true
                    onRefreshArchived()
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Archive,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text("Archived") },
            )
        }

        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (showArchived) "No archived chats" else "No chats yet — tap + to start one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textTertiary,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(filtered, key = { it.id }) { session ->
                    ChatSessionRow(
                        session = session,
                        isSelected = session.id == selectedSessionId,
                        onClick = { onSelectSession(session) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatSessionRow(
    session: ChatSessionEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalConduitPalette.current
    val shape = RoundedCornerShape(ConduitRadii.SelectedRow)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isSelected) palette.accentContainer else Color.Transparent)
            .border(
                width = if (isSelected) 1.dp else 0.dp,
                color = if (isSelected) palette.accentBorder else Color.Transparent,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            BotSquircleAvatar(
                name = session.profile ?: "Hermes",
                size = 40.dp,
                isHighlighted = isSelected,
            )
            if (session.unread) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (session.pinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = palette.accent,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            if (session.preview.isNotBlank()) {
                Text(
                    text = session.preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
