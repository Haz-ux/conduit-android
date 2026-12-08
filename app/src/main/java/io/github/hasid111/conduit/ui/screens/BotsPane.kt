package io.github.hasid111.conduit.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hasid111.conduit.data.local.BotProfileEntity
import io.github.hasid111.conduit.data.network.AttachmentHelper
import io.github.hasid111.conduit.data.network.GroupRoomDto
import io.github.hasid111.conduit.data.network.ModelProviderDto
import io.github.hasid111.conduit.ui.components.BotSquircleAvatar
import io.github.hasid111.conduit.ui.components.StarterFaceCanvas
import io.github.hasid111.conduit.ui.components.StarterFaces
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BotsPane(
    bots: List<BotProfileEntity>,
    groupsSupported: Boolean,
    groupRooms: List<GroupRoomDto>,
    modelProviders: List<ModelProviderDto>,
    loadAvatarBytes: suspend (String) -> ByteArray?,
    onSelectBot: (BotProfileEntity) -> Unit,
    onCreateBot: (slug: String, displayName: String, description: String, model: String?, provider: String?, faceIndex: Int, avatarDataUrl: String?) -> Unit,
    onUpdateBot: (botName: String, displayName: String, description: String, model: String?, provider: String?, faceIndex: Int, avatarDataUrl: String?, removeAvatar: Boolean) -> Unit,
    onDuplicateBot: (BotProfileEntity) -> Unit,
    onDeleteBot: (BotProfileEntity) -> Unit,
    onSelectGroupRoom: (GroupRoomDto) -> Unit,
    onCreateGroupRoom: (String, List<BotProfileEntity>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    var showAddMenu by remember { mutableStateOf(false) }
    var showCreateBotDialog by remember { mutableStateOf(false) }
    var editingBot by remember { mutableStateOf<BotProfileEntity?>(null) }
    var deletingBot by remember { mutableStateOf<BotProfileEntity?>(null) }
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
            Box {
                IconButton(
                    onClick = { showAddMenu = true },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.accentContainer)
                        .border(1.dp, palette.accentBorder, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Create Bot or Room",
                        tint = palette.accent,
                    )
                }
                DropdownMenu(
                    expanded = showAddMenu,
                    onDismissRequest = { showAddMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("New Bot") },
                        leadingIcon = { Icon(Icons.Rounded.SmartToy, contentDescription = null) },
                        onClick = {
                            showAddMenu = false
                            showCreateBotDialog = true
                        },
                    )
                    if (groupsSupported && bots.size >= 2) {
                        DropdownMenuItem(
                            text = { Text("New Group Room") },
                            leadingIcon = { Icon(Icons.Rounded.Groups, contentDescription = null) },
                            onClick = {
                                showAddMenu = false
                                showCreateRoomDialog = true
                            },
                        )
                    }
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
                    var cardMenuOpen by remember { mutableStateOf(false) }
                    val shape = RoundedCornerShape(ConduitRadii.Card)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(palette.cardSurface)
                            .border(1.dp, palette.line, shape)
                            .combinedClickable(
                                onClick = { onSelectBot(bot) },
                                onLongClick = { cardMenuOpen = true },
                            ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BotSquircleAvatar(
                                name = bot.displayName,
                                size = 54.dp,
                                isHighlighted = bot.isDefault,
                                profileKey = bot.name,
                                faceIndex = bot.faceIndex,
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
                                    text = model.substringAfterLast('/'),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Box(modifier = Modifier.align(Alignment.TopEnd)) {
                            IconButton(
                                onClick = { cardMenuOpen = true },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Bot options",
                                    tint = palette.textQuaternary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = cardMenuOpen,
                                onDismissRequest = { cardMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Edit Bot") },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                    onClick = {
                                        cardMenuOpen = false
                                        editingBot = bot
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Duplicate") },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        cardMenuOpen = false
                                        onDuplicateBot(bot)
                                    },
                                )
                                if (!bot.isDefault) {
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = palette.danger) },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = palette.danger)
                                        },
                                        onClick = {
                                            cardMenuOpen = false
                                            deletingBot = bot
                                        },
                                    )
                                }
                            }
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

    if (showCreateBotDialog) {
        BotEditorDialog(
            existingBot = null,
            modelProviders = modelProviders,
            onDismiss = { showCreateBotDialog = false },
            onSave = { slug, displayName, desc, model, provider, faceIndex, avatarDataUrl, _ ->
                onCreateBot(slug, displayName, desc, model, provider, faceIndex, avatarDataUrl)
                showCreateBotDialog = false
            },
        )
    }

    editingBot?.let { bot ->
        BotEditorDialog(
            existingBot = bot,
            modelProviders = modelProviders,
            onDismiss = { editingBot = null },
            onSave = { _, displayName, desc, model, provider, faceIndex, avatarDataUrl, removeAvatar ->
                onUpdateBot(bot.name, displayName, desc, model, provider, faceIndex, avatarDataUrl, removeAvatar)
                editingBot = null
            },
        )
    }

    deletingBot?.let { bot ->
        AlertDialog(
            onDismissRequest = { deletingBot = null },
            title = { Text("Delete ${bot.displayName}?") },
            text = { Text("Delete profile \"${bot.name}\" from your Hermes host? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteBot(bot)
                        deletingBot = null
                    },
                ) { Text("Delete", color = palette.danger) }
            },
            dismissButton = {
                TextButton(onClick = { deletingBot = null }) { Text("Cancel") }
            },
        )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BotEditorDialog(
    existingBot: BotProfileEntity?,
    modelProviders: List<ModelProviderDto>,
    onDismiss: () -> Unit,
    onSave: (
        slug: String,
        displayName: String,
        description: String,
        model: String?,
        provider: String?,
        faceIndex: Int,
        avatarDataUrl: String?,
        removeAvatar: Boolean,
    ) -> Unit,
) {
    val palette = LocalConduitPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayName by remember { mutableStateOf(existingBot?.displayName.orEmpty()) }
    var slugName by remember { mutableStateOf(existingBot?.name.orEmpty()) }
    var description by remember { mutableStateOf(existingBot?.description.orEmpty()) }
    var selectedModel by remember { mutableStateOf(existingBot?.model) }
    var selectedProvider by remember { mutableStateOf<String?>(null) }
    var selectedFace by remember { mutableStateOf(existingBot?.faceIndex ?: 0) }
    var avatarDataUrl by remember { mutableStateOf<String?>(null) }
    var removeAvatar by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val att = AttachmentHelper.inspectUri(context, uri)
                    val prepared = AttachmentHelper.prepareUpload(context, att)
                    avatarDataUrl = "data:${prepared.mimeType};base64,${prepared.base64Content}"
                    removeAvatar = false
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingBot == null) "New Bot" else "Edit ${existingBot.displayName}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(2.dp, palette.accent, RoundedCornerShape(16.dp)),
                    ) {
                        StarterFaceCanvas(faceIndex = selectedFace)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = {
                                avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (avatarDataUrl != null) "Custom Photo Ready" else "Upload Photo")
                        }
                    }
                }

                Text(
                    text = "Or pick a premade Conduit bot icon:",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StarterFaces.ALL.indices.forEach { index ->
                        val isSelected = avatarDataUrl == null && selectedFace == index
                        val tileShape = RoundedCornerShape(12.dp)
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(tileShape)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) palette.accent else palette.lineStrong,
                                    shape = tileShape,
                                )
                                .clickable {
                                    selectedFace = index
                                    avatarDataUrl = null
                                    removeAvatar = true
                                },
                        ) {
                            StarterFaceCanvas(faceIndex = index)
                        }
                    }
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = {
                        displayName = it
                        if (existingBot == null) {
                            slugName = it.lowercase().replace(Regex("[^a-z0-9_-]"), "-").trim('-')
                        }
                    },
                    label = { Text("Display name") },
                    placeholder = { Text("Code Reviewer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (existingBot == null) {
                    OutlinedTextField(
                        value = slugName,
                        onValueChange = { slugName = it },
                        label = { Text("Profile ID (slug)") },
                        placeholder = { Text("code-reviewer") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description / Role") },
                    placeholder = { Text("Short note on what this bot does") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedButton(
                    onClick = { showModelPicker = !showModelPicker },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = selectedModel?.let { "Model: ${it.substringAfterLast('/')}" }
                            ?: "Default Model (Inherit host)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (showModelPicker && modelProviders.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.cardSurface)
                            .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        modelProviders.forEach { prov ->
                            Text(prov.name, style = MaterialTheme.typography.labelSmall, color = palette.accent)
                            prov.models.take(8).forEach { modelId ->
                                Text(
                                    text = modelId,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textPrimary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            selectedModel = modelId
                                            selectedProvider = prov.slug
                                            showModelPicker = false
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = displayName.isNotBlank() && (existingBot != null || slugName.isNotBlank()),
                onClick = {
                    onSave(
                        slugName.ifBlank { existingBot?.name.orEmpty() },
                        displayName.trim(),
                        description.trim(),
                        selectedModel,
                        selectedProvider,
                        selectedFace,
                        avatarDataUrl,
                        removeAvatar,
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
