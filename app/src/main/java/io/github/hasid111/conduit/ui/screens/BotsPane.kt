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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hasid111.conduit.data.local.BotProfileEntity
import io.github.hasid111.conduit.data.network.GroupRoomDto
import io.github.hasid111.conduit.ui.components.BotSquircleAvatar
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette

@Composable
fun BotsPane(
    bots: List<BotProfileEntity>,
    groupsSupported: Boolean,
    groupRooms: List<GroupRoomDto>,
    loadAvatarBytes: suspend (String) -> ByteArray?,
    onSelectBot: (BotProfileEntity) -> Unit,
    onSelectGroupRoom: (GroupRoomDto) -> Unit,
    onCreateGroupRoom: (String, List<BotProfileEntity>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    var showCreateRoomDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.listSurface)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Bots",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Your Hermes profiles & group rooms",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                )
            }
            if (groupsSupported && bots.size >= 2) {
                IconButton(
                    onClick = { showCreateRoomDialog = true },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.accentContainer)
                        .border(1.dp, palette.accentBorder, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "New Group Room",
                        tint = palette.accent,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (bots.isEmpty() && groupRooms.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No bots loaded from Hermes yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textTertiary,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(bots, key = { it.name }) { bot ->
                    val shape = RoundedCornerShape(ConduitRadii.Card)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(palette.cardSurface)
                            .border(1.dp, palette.line, shape)
                            .clickable { onSelectBot(bot) }
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BotSquircleAvatar(
                            name = bot.displayName,
                            size = 54.dp,
                            isHighlighted = bot.isDefault,
                            profileKey = bot.name,
                            loadAvatarBytes = loadAvatarBytes,
                        )
                        Text(
                            text = bot.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        bot.model?.takeIf { it.isNotBlank() }?.let { model ->
                            Text(
                                text = model,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (groupsSupported) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "groups-header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Group Chats",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            if (bots.size >= 2) {
                                TextButton(onClick = { showCreateRoomDialog = true }) {
                                    Text("+ New Room", color = palette.accent)
                                }
                            }
                        }
                    }

                    if (groupRooms.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "groups-empty") {
                            Text(
                                text = "No group rooms yet. Create a room with 2–6 bots to collaborate together.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textTertiary,
                            )
                        }
                    } else {
                        val uniqueRooms = groupRooms.distinctBy { it.roomId }
                        items(uniqueRooms, key = { "room-${it.roomId}" }) { room ->
                            val shape = RoundedCornerShape(ConduitRadii.Card)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(palette.cardSurface)
                                    .border(1.dp, palette.line, shape)
                                    .clickable { onSelectGroupRoom(room) }
                                    .padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.accentContainer)
                                        .border(1.dp, palette.accentBorder, RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }
                                Text(
                                    text = room.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${room.members.size} bots",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textTertiary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateRoomDialog) {
        var roomName by remember { mutableStateOf("") }
        var selectedNames by remember { mutableStateOf(setOf<String>()) }

        AlertDialog(
            onDismissRequest = { showCreateRoomDialog = false },
            title = { Text("New Group Room") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { roomName = it },
                        label = { Text("Room name") },
                        placeholder = { Text("Engineering Room") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Select 2 to 6 bots (${selectedNames.size} selected):",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                    bots.forEach { bot ->
                        val isPicked = bot.name in selectedNames
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedNames = if (isPicked) {
                                        selectedNames - bot.name
                                    } else if (selectedNames.size < 6) {
                                        selectedNames + bot.name
                                    } else {
                                        selectedNames
                                    }
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (isPicked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (isPicked) palette.accent else palette.textTertiary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = bot.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = roomName.isNotBlank() && selectedNames.size in 2..6,
                    onClick = {
                        val pickedBots = bots.filter { it.name in selectedNames }
                        onCreateGroupRoom(roomName.trim(), pickedBots)
                        showCreateRoomDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateRoomDialog = false }) { Text("Cancel") }
            },
        )
    }
}
