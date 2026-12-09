package io.github.hasid111.conduit.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.hasid111.conduit.data.local.BotProfileEntity
import io.github.hasid111.conduit.data.local.ChatSessionEntity
import io.github.hasid111.conduit.data.network.GatewayConnectionState
import io.github.hasid111.conduit.data.network.MediaExtractor
import io.github.hasid111.conduit.data.network.SearchResultDto
import io.github.hasid111.conduit.ui.components.BotSquircleAvatar
import io.github.hasid111.conduit.ui.components.ConnectionStatusPill
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlinx.coroutines.delay

private data class ProfileOption(
    val slug: String, // "default" for Hermes default profile, or bot slug
    val displayName: String,
    val faceIndex: Int?,
    val model: String?,
    val isDefault: Boolean,
)

private fun normalizedProfileSlug(profile: String?): String =
    profile?.trim()?.takeIf { it.isNotEmpty() } ?: "default"

@Composable
fun ChatsPane(
    activeSessions: List<ChatSessionEntity>,
    archivedSessions: List<ChatSessionEntity>,
    bots: List<BotProfileEntity>,
    selectedSessionId: String?,
    connectionState: GatewayConnectionState,
    loadAvatarBytes: suspend (String) -> ByteArray?,
    onSearchServer: suspend (String) -> List<SearchResultDto>,
    onSelectSession: (ChatSessionEntity) -> Unit,
    onSelectSearchResult: (SearchResultDto) -> Unit,
    onNewChat: (profile: String?, displayName: String?) -> Unit,
    onRefreshArchived: () -> Unit,
    onTogglePin: (ChatSessionEntity) -> Unit,
    onRenameSession: (ChatSessionEntity, String) -> Unit,
    onToggleArchive: (ChatSessionEntity) -> Unit,
    onDeleteSession: (ChatSessionEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val focusManager = LocalFocusManager.current
    var showArchived by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
    }
    var selectedProfileFilter by rememberSaveable { mutableStateOf<String?>(null) } // null = All Profiles
    var profileMenuExpanded by remember { mutableStateOf(false) }
    var showNewChatProfilePicker by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var serverResults by remember { mutableStateOf<List<SearchResultDto>>(emptyList()) }
    var renamingSession by remember { mutableStateOf<ChatSessionEntity?>(null) }
    var deletingSession by remember { mutableStateOf<ChatSessionEntity?>(null) }

    val botBySlug = remember(bots) {
        bots.associateBy { if (it.isDefault) "default" else it.name }
    }

    val profileOptions = remember(bots, activeSessions, archivedSessions) {
        val list = mutableListOf<ProfileOption>()
        val seen = mutableSetOf<String>()
        val defaultBot = bots.firstOrNull { it.isDefault || it.name == "default" }
        list.add(
            ProfileOption(
                slug = "default",
                displayName = defaultBot?.displayName?.takeIf { it.isNotBlank() } ?: "Hermes (Default)",
                faceIndex = defaultBot?.faceIndex,
                model = defaultBot?.model,
                isDefault = true,
            )
        )
        seen.add("default")
        bots.forEach { bot ->
            val slug = if (bot.isDefault) "default" else bot.name
            if (seen.add(slug)) {
                list.add(
                    ProfileOption(
                        slug = slug,
                        displayName = bot.displayName.ifBlank { slug },
                        faceIndex = bot.faceIndex,
                        model = bot.model,
                        isDefault = false,
                    )
                )
            }
        }
        (activeSessions + archivedSessions).forEach { s ->
            val slug = normalizedProfileSlug(s.profile)
            if (seen.add(slug)) {
                list.add(
                    ProfileOption(
                        slug = slug,
                        displayName = slug.replaceFirstChar { it.uppercase() },
                        faceIndex = null,
                        model = null,
                        isDefault = false,
                    )
                )
            }
        }
        list
    }

    val selectedProfileOption = remember(profileOptions, selectedProfileFilter) {
        selectedProfileFilter?.let { slug -> profileOptions.firstOrNull { it.slug == slug } }
    }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            serverResults = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        serverResults = runCatching { onSearchServer(trimmed) }.getOrDefault(emptyList())
    }

    val profileScopedActive = remember(activeSessions, selectedProfileFilter) {
        val filter = selectedProfileFilter ?: return@remember activeSessions
        activeSessions.filter { normalizedProfileSlug(it.profile) == filter }
    }
    val profileScopedArchived = remember(archivedSessions, selectedProfileFilter) {
        val filter = selectedProfileFilter ?: return@remember archivedSessions
        archivedSessions.filter { normalizedProfileSlug(it.profile) == filter }
    }

    val sourceList = if (showArchived) profileScopedArchived else profileScopedActive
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

    val extraServerMatches = remember(serverResults, filtered, showArchived, selectedProfileFilter) {
        val localIds = filtered.map { it.id }.toSet()
        serverResults.filter { res ->
            res.resolvedId.isNotBlank() &&
                res.resolvedId !in localIds &&
                res.archived == showArchived &&
                (selectedProfileFilter == null || normalizedProfileSlug(res.profile) == selectedProfileFilter)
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
                onClick = { showNewChatProfilePicker = true },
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
            placeholder = { Text("Search chats & messages…") },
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Profile selector dropdown menu
            Box {
                FilterChip(
                    selected = selectedProfileFilter != null,
                    onClick = { profileMenuExpanded = true },
                    leadingIcon = {
                        if (selectedProfileOption != null) {
                            BotSquircleAvatar(
                                name = selectedProfileOption.displayName,
                                size = 18.dp,
                                profileKey = selectedProfileOption.slug,
                                faceIndex = selectedProfileOption.faceIndex,
                                loadAvatarBytes = loadAvatarBytes,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Choose profile",
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    label = {
                        Text(selectedProfileOption?.displayName ?: "All Profiles")
                    },
                )

                DropdownMenu(
                    expanded = profileMenuExpanded,
                    onDismissRequest = { profileMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("All Profiles (${activeSessions.size})") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (selectedProfileFilter == null) Icons.Rounded.Check else Icons.Rounded.Person,
                                contentDescription = null,
                                tint = if (selectedProfileFilter == null) palette.accent else palette.textSecondary,
                            )
                        },
                        onClick = {
                            selectedProfileFilter = null
                            profileMenuExpanded = false
                        },
                    )
                    profileOptions.forEach { opt ->
                        val count = activeSessions.count { normalizedProfileSlug(it.profile) == opt.slug }
                        val isCurrent = selectedProfileFilter == opt.slug
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = "${opt.displayName} ($count)",
                                        color = if (isCurrent) palette.accent else palette.textPrimary,
                                    )
                                    if (!opt.isDefault) {
                                        Text(
                                            text = "@${opt.slug}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textTertiary,
                                        )
                                    }
                                }
                            },
                            leadingIcon = {
                                BotSquircleAvatar(
                                    name = opt.displayName,
                                    size = 24.dp,
                                    profileKey = opt.slug,
                                    faceIndex = opt.faceIndex,
                                    loadAvatarBytes = loadAvatarBytes,
                                )
                            },
                            trailingIcon = if (isCurrent) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = {
                                selectedProfileFilter = opt.slug
                                profileMenuExpanded = false
                            },
                        )
                    }
                }
            }

            FilterChip(
                selected = !showArchived,
                onClick = { showArchived = false },
                label = { Text("Active (${profileScopedActive.size})") },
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

        if (filtered.isEmpty() && extraServerMatches.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = when {
                        showArchived -> "No archived chats"
                        selectedProfileOption != null -> "No chats in ${selectedProfileOption.displayName} — tap + to start one."
                        else -> "No chats yet — tap + to start one."
                    },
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
                    val slug = normalizedProfileSlug(session.profile)
                    val matchedBot = botBySlug[slug]
                    ChatSessionRow(
                        session = session,
                        botDisplayName = matchedBot?.displayName ?: session.profile ?: "Hermes",
                        botFaceIndex = matchedBot?.faceIndex,
                        showProfileBadge = selectedProfileFilter == null && slug != "default",
                        loadAvatarBytes = loadAvatarBytes,
                        isSelected = session.id == selectedSessionId,
                        onClick = { onSelectSession(session) },
                        onTogglePin = { onTogglePin(session) },
                        onRequestRename = { renamingSession = session },
                        onToggleArchive = { onToggleArchive(session) },
                        onRequestDelete = { deletingSession = session },
                    )
                }

                if (extraServerMatches.isNotEmpty()) {
                    item(key = "server-search-header") {
                        Text(
                            text = "Message matches",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textTertiary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    items(extraServerMatches, key = { "srv-${it.resolvedId}" }) { result ->
                        ServerSearchResultRow(
                            result = result,
                            isSelected = result.resolvedId == selectedSessionId,
                            onClick = { onSelectSearchResult(result) },
                        )
                    }
                }
            }
        }
    }

    renamingSession?.let { target ->
        var newTitle by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renamingSession = null },
            title = { Text("Rename chat") },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    singleLine = true,
                    label = { Text("Title") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newTitle.isNotBlank()) {
                            onRenameSession(target, newTitle.trim())
                        }
                        renamingSession = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingSession = null }) { Text("Cancel") }
            },
        )
    }

    if (showNewChatProfilePicker) {
        AlertDialog(
            onDismissRequest = { showNewChatProfilePicker = false },
            title = { Text("Start New Chat") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Choose which profile to run this chat under:",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary,
                    )
                    profileOptions.forEach { opt ->
                        val isPreferred = selectedProfileFilter == opt.slug
                        val cardShape = RoundedCornerShape(12.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(if (isPreferred) palette.accentContainer else palette.cardSurface)
                                .border(
                                    width = 1.dp,
                                    color = if (isPreferred) palette.accentBorder else palette.line,
                                    shape = cardShape,
                                )
                                .clickable {
                                    showNewChatProfilePicker = false
                                    onNewChat(
                                        if (opt.isDefault) null else opt.slug,
                                        if (opt.isDefault) null else opt.displayName,
                                    )
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            BotSquircleAvatar(
                                name = opt.displayName,
                                size = 36.dp,
                                profileKey = opt.slug,
                                faceIndex = opt.faceIndex,
                                loadAvatarBytes = loadAvatarBytes,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = opt.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = listOfNotNull(
                                    if (!opt.isDefault) "@${opt.slug}" else "Default profile",
                                    opt.model?.takeIf { it.isNotBlank() },
                                ).joinToString(" · ")
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewChatProfilePicker = false }) { Text("Cancel") }
            },
        )
    }

    deletingSession?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingSession = null },
            title = { Text("Delete chat?") },
            text = {
                Text("Permanently delete \"${target.title}\" from your Hermes host? This cannot be undone.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSession(target)
                        deletingSession = null
                    }
                ) { Text("Delete", color = palette.danger) }
            },
            dismissButton = {
                TextButton(onClick = { deletingSession = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatSessionRow(
    session: ChatSessionEntity,
    botDisplayName: String,
    botFaceIndex: Int?,
    showProfileBadge: Boolean,
    loadAvatarBytes: suspend (String) -> ByteArray?,
    isSelected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onRequestRename: () -> Unit,
    onToggleArchive: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val palette = LocalConduitPalette.current
    val shape = RoundedCornerShape(ConduitRadii.SelectedRow)
    var menuExpanded by remember { mutableStateOf(false) }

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
            .combinedClickable(
                onClick = onClick,
                onLongClick = { menuExpanded = true },
            )
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            BotSquircleAvatar(
                name = botDisplayName,
                size = 40.dp,
                isHighlighted = isSelected,
                profileKey = normalizedProfileSlug(session.profile),
                faceIndex = botFaceIndex,
                loadAvatarBytes = loadAvatarBytes,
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
                if (showProfileBadge) {
                    Text(
                        text = "@${normalizedProfileSlug(session.profile)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent,
                        maxLines = 1,
                    )
                }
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

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Chat actions",
                    tint = palette.textTertiary,
                    modifier = Modifier.size(18.dp),
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(if (session.pinned) "Unpin" else "Pin") },
                    leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onTogglePin()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Rename") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onRequestRename()
                    },
                )
                DropdownMenuItem(
                    text = { Text(if (session.archived) "Restore" else "Archive") },
                    leadingIcon = {
                        Icon(
                            if (session.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleArchive()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = palette.danger) },
                    leadingIcon = {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = palette.danger)
                    },
                    onClick = {
                        menuExpanded = false
                        onRequestDelete()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerSearchResultRow(
    result: SearchResultDto,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalConduitPalette.current
    val shape = RoundedCornerShape(ConduitRadii.SelectedRow)
    val snippetParts = remember(result.snippet) {
        MediaExtractor.parseSearchSnippet(result.snippet.orEmpty())
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isSelected) palette.accentContainer else palette.cardSurface)
            .border(1.dp, if (isSelected) palette.accentBorder else palette.line, shape)
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = result.title?.takeIf { it.isNotBlank() } ?: "Untitled Chat",
            style = MaterialTheme.typography.titleSmall,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (snippetParts.isNotEmpty()) {
            val annotated = buildAnnotatedString {
                snippetParts.forEach { part ->
                    if (part.highlighted) {
                        withStyle(
                            SpanStyle(
                                color = palette.accent,
                                fontWeight = FontWeight.SemiBold,
                            )
                        ) {
                            append(part.text)
                        }
                    } else {
                        append(part.text)
                    }
                }
            }
            Text(
                text = annotated,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
