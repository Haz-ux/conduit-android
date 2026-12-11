package io.github.hasid111.conduit.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.width
import androidx.compose.material3.VerticalDivider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hasid111.conduit.IncomingSharePayload
import io.github.hasid111.conduit.data.local.ConduitPreferences
import io.github.hasid111.conduit.data.repository.ConduitRepository
import io.github.hasid111.conduit.service.ActiveChatTracker
import io.github.hasid111.conduit.ui.components.AttentionCountBadge
import io.github.hasid111.conduit.ui.components.LivingCanvas
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlinx.coroutines.launch

enum class ConduitDestination(
    val label: String,
    val icon: ImageVector,
) {
    Chats("Chats", Icons.Rounded.ChatBubbleOutline),
    Bots("Bots", Icons.Rounded.SmartToy),
    Workspace("Workspace", Icons.Rounded.Widgets),
    NeedsYou("Needs you", Icons.Rounded.NotificationsActive),
    Settings("Settings", Icons.Rounded.Tune),
}

/**
 * Adaptive phone + tablet shell:
 * - Compact screens (phones): Bottom Navigation Bar + single-pane list -> conversation push.
 * - Medium/Expanded screens (tablets & foldables): Leading Navigation Rail + two-pane
 *   list/detail layout via Material 3 Adaptive `NavigableListDetailPaneScaffold`.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun ConduitAppShell(
    repository: ConduitRepository,
    preferences: ConduitPreferences,
    incomingShare: IncomingSharePayload? = null,
    onConsumeIncomingShare: () -> Unit = {},
) {
    val palette = LocalConduitPalette.current
    val scope = rememberCoroutineScope()

    var currentDestination by rememberSaveable { mutableStateOf(ConduitDestination.Chats) }
    var activeProfile by rememberSaveable { mutableStateOf<String?>(null) }
    var activeTitle by rememberSaveable { mutableStateOf("New Chat") }
    var chatError by remember { mutableStateOf<String?>(null) }
    var besideSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var besideTitle by rememberSaveable { mutableStateOf("Pinned Chat") }
    var besideProfile by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingShareUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val connectionState by repository.connectionState.collectAsStateWithLifecycle()
    val activeSessions by repository.activeSessions.collectAsStateWithLifecycle(initialValue = emptyList())
    val archivedSessions by repository.archivedSessions.collectAsStateWithLifecycle(initialValue = emptyList())
    val bots by repository.bots.collectAsStateWithLifecycle(initialValue = emptyList())
    val groupsSupported by repository.groupsSupported.collectAsStateWithLifecycle()
    val groupRooms by repository.groupRooms.collectAsStateWithLifecycle()
    val activeGroupRoom by repository.activeGroupRoom.collectAsStateWithLifecycle()
    val pendingNeedsYou by repository.pendingNeedsYou.collectAsStateWithLifecycle()
    val streamingTurn by repository.streamingTurn.collectAsStateWithLifecycle()
    val modelProviders by repository.modelProviders.collectAsStateWithLifecycle()
    val activeChatMeta by repository.activeChatMeta.collectAsStateWithLifecycle()
    val hostDiagnostics by repository.hostDiagnostics.collectAsStateWithLifecycle()
    val pluginCapabilities by repository.workspace.pluginCapabilities.collectAsStateWithLifecycle()
    val pluginUpdateState by repository.workspace.pluginUpdateState.collectAsStateWithLifecycle()

    val listDetailNavigator = rememberListDetailPaneScaffoldNavigator<String>()
    val selectedKey = listDetailNavigator.currentDestination?.contentKey
    val selectedRoomId = selectedKey?.takeIf { it.startsWith(ROOM_KEY_PREFIX) }?.removePrefix(ROOM_KEY_PREFIX)
    val selectedSessionId = selectedKey?.takeUnless { it.startsWith(ROOM_KEY_PREFIX) }
    val currentMessages by remember(selectedSessionId) {
        if (selectedSessionId.isNullOrBlank() || selectedSessionId == NEW_CHAT_KEY) {
            kotlinx.coroutines.flow.flowOf(emptyList())
        } else {
            repository.observeMessages(selectedSessionId)
        }
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val besideMessages by remember(besideSessionId) {
        val bid = besideSessionId
        if (bid.isNullOrBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else repository.observeMessages(bid)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(incomingShare?.id) {
        val share = incomingShare ?: return@LaunchedEffect
        currentDestination = ConduitDestination.Chats
        activeTitle = "New Chat"
        activeProfile = null
        if (!share.text.isNullOrBlank()) {
            repository.saveDraft(NEW_CHAT_KEY, share.text)
        }
        if (share.streamUri != null) {
            pendingShareUri = share.streamUri
        }
        listDetailNavigator.navigateTo(ListDetailPaneScaffoldRole.Detail, NEW_CHAT_KEY)
        onConsumeIncomingShare()
    }

    LaunchedEffect(selectedKey) {
        chatError = null
        if (selectedRoomId != null) {
            runCatching { repository.openGroupRoom(selectedRoomId) }
                .onFailure { err -> chatError = err.message ?: "Failed to load group room" }
        } else if (!selectedSessionId.isNullOrBlank() && selectedSessionId != NEW_CHAT_KEY) {
            runCatching {
                repository.openSession(selectedSessionId, profile = activeProfile)
            }.onFailure { err ->
                chatError = err.message ?: "Failed to load chat session"
            }
        }
    }

    val detailPaneVisible =
        listDetailNavigator.scaffoldValue[ListDetailPaneScaffoldRole.Detail] == PaneAdaptedValue.Expanded

    LaunchedEffect(detailPaneVisible, selectedSessionId, besideSessionId) {
        val visibleIds = buildSet {
            if (detailPaneVisible && !selectedSessionId.isNullOrBlank() && selectedSessionId != NEW_CHAT_KEY) {
                addAll(repository.equivalentSessionIds(selectedSessionId))
            }
            if (detailPaneVisible && !besideSessionId.isNullOrBlank()) {
                addAll(repository.equivalentSessionIds(besideSessionId!!))
            }
        }
        ActiveChatTracker.openSessionIds = visibleIds
    }

    DisposableEffect(Unit) {
        onDispose {
            ActiveChatTracker.openSessionIds = emptySet()
        }
    }

    val navColors = NavigationSuiteDefaults.colors(
        navigationBarContainerColor = palette.composerSurface,
        navigationRailContainerColor = palette.railSurface,
        navigationDrawerContainerColor = palette.railSurface,
    )

    val adaptiveInfo = currentWindowAdaptiveInfo()
    val defaultLayoutType = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(adaptiveInfo)
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val layoutType = if (defaultLayoutType == NavigationSuiteType.NavigationBar && isImeVisible) {
        NavigationSuiteType.None
    } else {
        defaultLayoutType
    }
    val hasBottomNavBar = layoutType == NavigationSuiteType.NavigationBar

    LivingCanvas {
        NavigationSuiteScaffold(
            layoutType = layoutType,
            containerColor = Color.Transparent,
            navigationSuiteColors = navColors,
            navigationSuiteItems = {
                ConduitDestination.entries.forEach { dest ->
                    item(
                        selected = currentDestination == dest,
                        onClick = {
                            currentDestination = dest
                            if (dest == ConduitDestination.Settings) {
                                scope.launch {
                                    runCatching { repository.refreshHostDiagnostics() }
                                    runCatching { repository.workspace.refreshPluginCapabilities() }
                                }
                            }
                            if (listDetailNavigator.scaffoldValue[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Hidden) {
                                scope.launch {
                                    listDetailNavigator.navigateTo(ListDetailPaneScaffoldRole.List)
                                }
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = dest.label,
                            )
                        },
                        label = { Text(dest.label) },
                        badge = {
                            if (dest == ConduitDestination.NeedsYou && pendingNeedsYou.isNotEmpty()) {
                                AttentionCountBadge(count = pendingNeedsYou.size)
                            }
                        },
                    )
                }
            },
        ) {
            NavigableListDetailPaneScaffold(
                navigator = listDetailNavigator,
                listPane = {
                    AnimatedPane {
                        when (currentDestination) {
                            ConduitDestination.Chats -> ChatsPane(
                                activeSessions = activeSessions,
                                archivedSessions = archivedSessions,
                                bots = bots,
                                selectedSessionId = selectedSessionId,
                                connectionState = connectionState,
                                loadAvatarBytes = { profile -> repository.loadBotAvatarBytes(profile) },
                                onSearchServer = { q -> repository.searchSessions(q) },
                                onSelectSession = { session ->
                                    activeTitle = session.title
                                    activeProfile = session.profile
                                    scope.launch {
                                        listDetailNavigator.navigateTo(
                                            ListDetailPaneScaffoldRole.Detail,
                                            session.id,
                                        )
                                    }
                                },
                                onSelectSearchResult = { result ->
                                    activeTitle = result.title?.takeIf { it.isNotBlank() } ?: "Chat"
                                    activeProfile = result.profile
                                    scope.launch {
                                        listDetailNavigator.navigateTo(
                                            ListDetailPaneScaffoldRole.Detail,
                                            result.resolvedId,
                                        )
                                    }
                                },
                                onNewChat = { chosenProfile, chosenDisplayName ->
                                    activeProfile = chosenProfile
                                    activeTitle = if (chosenDisplayName.isNullOrBlank()) {
                                        "New Chat"
                                    } else {
                                        "New Chat · $chosenDisplayName"
                                    }
                                    scope.launch {
                                        listDetailNavigator.navigateTo(
                                            ListDetailPaneScaffoldRole.Detail,
                                            NEW_CHAT_KEY,
                                        )
                                    }
                                },
                                onRefreshArchived = {
                                    scope.launch { runCatching { repository.refreshSessions(archived = true) } }
                                },
                                onTogglePin = { session ->
                                    scope.launch {
                                        runCatching {
                                            repository.togglePinSession(session.id, !session.pinned, session.profile)
                                        }
                                    }
                                },
                                onRenameSession = { session, newTitle ->
                                    scope.launch {
                                        runCatching {
                                            repository.renameSession(session.id, newTitle, session.profile)
                                            if (selectedSessionId == session.id) activeTitle = newTitle
                                        }
                                    }
                                },
                                onToggleArchive = { session ->
                                    scope.launch {
                                        runCatching {
                                            repository.setSessionArchived(session.id, !session.archived, session.profile)
                                        }
                                    }
                                },
                                onDeleteSession = { session ->
                                    scope.launch {
                                        runCatching {
                                            repository.deleteSession(session.id, session.profile)
                                            if (selectedSessionId == session.id && listDetailNavigator.canNavigateBack()) {
                                                listDetailNavigator.navigateBack()
                                            }
                                        }
                                    }
                                },
                                projectFolders = preferences.projectFolders,
                                sessionProjects = preferences.sessionProjects,
                                onCreateProjectFolder = { name, icon ->
                                    scope.launch { runCatching { repository.createProjectFolder(name, icon) } }
                                },
                                onDeleteProjectFolder = { projectId ->
                                    scope.launch { runCatching { repository.deleteProjectFolder(projectId) } }
                                },
                                onAssignSessionProject = { sid, projectId ->
                                    scope.launch { runCatching { repository.assignSessionProject(sid, projectId) } }
                                },
                            )

                            ConduitDestination.Bots -> BotsPane(
                                bots = bots,
                                groupsSupported = groupsSupported,
                                groupRooms = groupRooms,
                                modelProviders = modelProviders,
                                loadAvatarBytes = { profile -> repository.loadBotAvatarBytes(profile) },
                                onSelectBot = { bot ->
                                    activeTitle = bot.displayName
                                    activeProfile = bot.name
                                    val targetKey = bot.canonicalSessionId ?: NEW_CHAT_KEY
                                    scope.launch {
                                        listDetailNavigator.navigateTo(
                                            ListDetailPaneScaffoldRole.Detail,
                                            targetKey,
                                        )
                                    }
                                },
                                onCreateBot = { slug, displayName, desc, model, provider, faceIndex, avatarDataUrl ->
                                    scope.launch {
                                        runCatching {
                                            repository.createBot(
                                                slugName = slug,
                                                displayName = displayName,
                                                description = desc,
                                                model = model,
                                                provider = provider,
                                                faceIndex = faceIndex,
                                                avatarDataUrl = avatarDataUrl,
                                            )
                                        }.onFailure { err ->
                                            chatError = err.message ?: "Failed to create bot"
                                        }
                                    }
                                },
                                onUpdateBot = { botName, displayName, desc, model, provider, faceIndex, avatarDataUrl, removeAvatar ->
                                    scope.launch {
                                        runCatching {
                                            repository.updateBot(
                                                botName = botName,
                                                displayName = displayName,
                                                description = desc,
                                                model = model,
                                                provider = provider,
                                                faceIndex = faceIndex,
                                                avatarDataUrl = avatarDataUrl,
                                                removeAvatar = removeAvatar,
                                            )
                                        }.onFailure { err ->
                                            chatError = err.message ?: "Failed to update bot"
                                        }
                                    }
                                },
                                onDuplicateBot = { bot ->
                                    scope.launch {
                                        runCatching { repository.duplicateBot(bot) }
                                    }
                                },
                                onDeleteBot = { bot ->
                                    scope.launch {
                                        runCatching { repository.deleteBot(bot.name) }
                                    }
                                },
                                onSelectGroupRoom = { room ->
                                    scope.launch {
                                        listDetailNavigator.navigateTo(
                                            ListDetailPaneScaffoldRole.Detail,
                                            "$ROOM_KEY_PREFIX${room.roomId}",
                                        )
                                    }
                                },
                                onCreateGroupRoom = { name, pickedBots ->
                                    scope.launch {
                                        runCatching {
                                            repository.createGroupRoom(name, pickedBots)
                                        }.onSuccess { createdRoom ->
                                            listDetailNavigator.navigateTo(
                                                ListDetailPaneScaffoldRole.Detail,
                                                "$ROOM_KEY_PREFIX${createdRoom.roomId}",
                                            )
                                        }
                                    }
                                },
                            )

                            ConduitDestination.Workspace -> WorkspacePane(
                                workspace = repository.workspace,
                                botNames = bots.map { it.name },
                                onOpenSession = { sessionId, title, profile ->
                                    activeTitle = title
                                    activeProfile = profile
                                    scope.launch {
                                        listDetailNavigator.navigateTo(
                                            ListDetailPaneScaffoldRole.Detail,
                                            sessionId,
                                        )
                                    }
                                },
                                onAskHermesFromBrowser = { prompt ->
                                    repository.saveDraft(NEW_CHAT_KEY, prompt)
                                    activeTitle = "New Chat"
                                    activeProfile = null
                                    currentDestination = ConduitDestination.Chats
                                    scope.launch {
                                        listDetailNavigator.navigateTo(
                                            ListDetailPaneScaffoldRole.Detail,
                                            NEW_CHAT_KEY,
                                        )
                                    }
                                },
                                onFollowUpInboxInChat = { item ->
                                    val followUpDraft = buildString {
                                        append("Following up on Inbox item \"")
                                        append(item.jobName)
                                        append("\":\n")
                                        if (item.preview.isNotBlank()) {
                                            append(item.preview.trim())
                                            append("\n\n")
                                        }
                                    }
                                    repository.saveDraft(NEW_CHAT_KEY, followUpDraft)
                                    activeProfile = item.profile?.takeIf { it.isNotBlank() && it != "default" }
                                    activeTitle = "Follow-up · ${item.jobName}"
                                    currentDestination = ConduitDestination.Chats
                                    scope.launch {
                                        listDetailNavigator.navigateTo(
                                            ListDetailPaneScaffoldRole.Detail,
                                            NEW_CHAT_KEY,
                                        )
                                    }
                                },
                            )

                            ConduitDestination.NeedsYou -> NeedsYouPane(
                                items = pendingNeedsYou,
                                onApprove = { item, choice ->
                                    scope.launch { runCatching { repository.respondToApproval(item, choice) } }
                                },
                                onAnswerClarifyQuestion = { item, qid, answer ->
                                    scope.launch {
                                        runCatching { repository.answerClarifyQuestion(item, qid, answer) }
                                    }
                                },
                                onSkipAllClarify = { item ->
                                    scope.launch { runCatching { repository.skipAllClarify(item) } }
                                },
                            )

                            ConduitDestination.Settings -> SettingsPane(
                                preferences = preferences,
                                connectionState = connectionState,
                                diagnostics = hostDiagnostics,
                                pluginCapabilities = pluginCapabilities,
                                pluginUpdateState = pluginUpdateState,
                                cachedSessionsCount = activeSessions.size + archivedSessions.size,
                                cachedBotsCount = bots.size,
                                onToggleBackgroundListener = { enabled ->
                                    scope.launch { runCatching { repository.setBackgroundListenerEnabled(enabled) } }
                                },
                                onToggleNotifyInbox = { enabled ->
                                    scope.launch { runCatching { repository.setNotifyInboxDeliveries(enabled) } }
                                },
                                onToggleAppLock = { enabled ->
                                    scope.launch { runCatching { repository.setAppLockEnabled(enabled) } }
                                },
                                onSelectThemeMode = { mode ->
                                    scope.launch { runCatching { repository.setThemeMode(mode) } }
                                },
                                onSelectAccentPreset = { preset ->
                                    scope.launch { runCatching { repository.setAccentPreset(preset) } }
                                },
                                onSelectChatTextScale = { scale ->
                                    scope.launch { runCatching { repository.setChatTextScale(scale) } }
                                },
                                onToggleAutoExpandThinking = { enabled ->
                                    scope.launch { runCatching { repository.setAutoExpandThinking(enabled) } }
                                },
                                onToggleAutoExpandTools = { enabled ->
                                    scope.launch { runCatching { repository.setAutoExpandTools(enabled) } }
                                },
                                onSelectReadAloudSpeed = { speed ->
                                    scope.launch { runCatching { repository.setReadAloudSpeed(speed) } }
                                },
                                onSelectLiveVoiceBackend = { backend ->
                                    scope.launch { runCatching { repository.setLiveVoiceBackendPref(backend) } }
                                },
                                onSaveCloudflareServiceToken = { token ->
                                    scope.launch { runCatching { repository.saveCloudflareServiceToken(token) } }
                                },
                                onReconnectNow = {
                                    scope.launch { runCatching { repository.reconnectFromSaved() } }
                                },
                                onSwitchHost = { host ->
                                    scope.launch { runCatching { repository.switchToSavedHost(host) } }
                                },
                                onAddHost = { cfg, label, headers ->
                                    scope.launch { runCatching { repository.connectAndSave(cfg, label = label, customHeaders = headers) } }
                                },
                                onRemoveHost = { hostId ->
                                    scope.launch { runCatching { repository.removeSavedHost(hostId) } }
                                },
                                onRefreshPluginCapabilities = {
                                    scope.launch { runCatching { repository.workspace.refreshPluginCapabilities() } }
                                },
                                onRunPluginUpdate = { acceptScan ->
                                    scope.launch { runCatching { repository.workspace.runPluginSelfUpdate(acceptScan) } }
                                },
                                onClearLocalCache = {
                                    scope.launch { runCatching { repository.clearLocalCache() } }
                                },
                                onDisconnect = {
                                    scope.launch { runCatching { repository.disconnectAndForget() } }
                                },
                            )
                        }
                    }
                },
                detailPane = {
                    AnimatedPane {
                        val currentRoomState = activeGroupRoom?.takeIf { it.room.roomId == selectedRoomId }
                        if (selectedRoomId != null && currentRoomState != null) {
                            GroupChatDetailPane(
                                roomState = currentRoomState,
                                showBackButton = listDetailNavigator.canNavigateBack(),
                                hasBottomNavBar = hasBottomNavBar,
                                loadAvatarBytes = { profile -> repository.loadBotAvatarBytes(profile) },
                                onBack = { scope.launch { listDetailNavigator.navigateBack() } },
                                onRefresh = {
                                    scope.launch { runCatching { repository.openGroupRoom(selectedRoomId) } }
                                },
                                onSendMessage = { text ->
                                    scope.launch {
                                        runCatching { repository.sendGroupMessage(selectedRoomId, text) }
                                    }
                                },
                                onStopRoom = {
                                    scope.launch {
                                        runCatching { repository.stopGroupRoom(selectedRoomId) }
                                    }
                                },
                                onApproveAction = { appr, choice ->
                                    scope.launch {
                                        runCatching { repository.approveGroupAction(selectedRoomId, appr, choice) }
                                    }
                                },
                            )
                        } else if (selectedSessionId == null) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Select a chat, bot, or group room to begin",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = palette.textTertiary,
                                )
                            }
                        } else {
                            val resolvedSessionId = selectedSessionId.takeUnless { it == NEW_CHAT_KEY }
                            val draftKey = resolvedSessionId ?: NEW_CHAT_KEY
                            val isTabletExpanded = defaultLayoutType != NavigationSuiteType.NavigationBar
                            val showBesidePane = isTabletExpanded && !besideSessionId.isNullOrBlank() && besideSessionId != resolvedSessionId

                            Row(modifier = Modifier.fillMaxSize()) {
                            ChatDetailPane(
                                sessionKey = draftKey,
                                initialDraft = repository.getDraft(draftKey),
                                title = activeTitle,
                                profileName = activeProfile,
                                bots = bots,
                                botHandles = bots.map { if (it.isDefault || it.name == "default") "hermes" else it.name },
                                messages = currentMessages,
                                streamingTurn = streamingTurn?.takeIf { it.sessionId == resolvedSessionId },
                                chatMeta = activeChatMeta,
                                modelProviders = modelProviders,
                                chatTextScale = preferences.chatTextScale,
                                autoExpandThinking = preferences.autoExpandThinking,
                                autoExpandTools = preferences.autoExpandTools,
                                errorBanner = chatError,
                                showBackButton = listDetailNavigator.canNavigateBack(),
                                hasBottomNavBar = hasBottomNavBar,
                                loadAvatarBytes = { profile -> repository.loadBotAvatarBytes(profile) },
                                loadImageBytes = { path -> repository.loadHostImageBytes(path, profile = activeProfile) },
                                onChangeNewChatProfile = if (resolvedSessionId == null) {
                                    { chosenProfile, chosenDisplayName ->
                                        activeProfile = chosenProfile
                                        activeTitle = if (chosenDisplayName.isNullOrBlank()) {
                                            "New Chat"
                                        } else {
                                            "New Chat · $chosenDisplayName"
                                        }
                                    }
                                } else null,
                                onDraftChanged = { text -> repository.saveDraft(draftKey, text) },
                                onNewChatRequested = {
                                    activeTitle = "New Chat"
                                    activeProfile = null
                                    scope.launch {
                                        listDetailNavigator.navigateTo(
                                            ListDetailPaneScaffoldRole.Detail,
                                            NEW_CHAT_KEY,
                                        )
                                    }
                                },
                                onBack = {
                                    scope.launch { listDetailNavigator.navigateBack() }
                                },
                                onDismissError = { chatError = null },
                                onRefreshModels = {
                                    scope.launch {
                                        runCatching {
                                            repository.refreshModelOptions(profile = activeProfile, forceRefresh = true)
                                        }
                                    }
                                },
                                onSelectModel = { model, provider, confirmed ->
                                    try {
                                        repository.switchChatModel(
                                            sessionId = resolvedSessionId,
                                            model = model,
                                            provider = provider,
                                            profile = activeProfile,
                                            confirmed = confirmed,
                                        )
                                    } catch (t: Throwable) {
                                        chatError = t.message ?: "Failed to switch model"
                                        null
                                    }
                                },
                                onSelectReasoning = { effort ->
                                    scope.launch {
                                        runCatching {
                                            repository.switchChatReasoning(
                                                sessionId = resolvedSessionId,
                                                effort = effort,
                                                profile = activeProfile,
                                            )
                                        }.onFailure { err ->
                                            chatError = err.message ?: "Failed to change reasoning level"
                                        }
                                    }
                                },
                                onToggleYolo = { enabled ->
                                    scope.launch {
                                        runCatching {
                                            repository.toggleChatYolo(
                                                sessionId = resolvedSessionId,
                                                enabled = enabled,
                                                profile = activeProfile,
                                            )
                                        }.onFailure { err ->
                                            chatError = err.message ?: "Failed to update YOLO mode"
                                        }
                                    }
                                },
                                onCompressNow = { focus ->
                                    resolvedSessionId?.let { sid ->
                                        scope.launch {
                                            runCatching {
                                                repository.compressSession(
                                                    sessionId = sid,
                                                    focus = focus,
                                                    profile = activeProfile,
                                                )
                                            }.onFailure { err ->
                                                chatError = err.message ?: "Failed to compress chat"
                                            }
                                        }
                                    }
                                },
                                onSteerMessage = { steerText ->
                                    resolvedSessionId?.let { sid ->
                                        scope.launch {
                                            runCatching {
                                                repository.steerActiveTurn(
                                                    sessionId = sid,
                                                    text = steerText,
                                                    profile = activeProfile,
                                                )
                                            }.onFailure { err ->
                                                chatError = err.message ?: "Failed to steer active turn"
                                            }
                                        }
                                    }
                                },
                                onSendMessage = { text, attachments ->
                                    scope.launch {
                                        chatError = null
                                        try {
                                            val createdId = repository.sendMessage(
                                                sessionId = resolvedSessionId,
                                                text = text,
                                                profile = activeProfile,
                                                attachments = attachments,
                                            )
                                            if (resolvedSessionId == null && createdId.isNotBlank()) {
                                                listDetailNavigator.navigateTo(
                                                    ListDetailPaneScaffoldRole.Detail,
                                                    createdId,
                                                )
                                            }
                                        } catch (t: Throwable) {
                                            chatError = "${t::class.simpleName}: ${t.message ?: "Could not send message"}"
                                        }
                                    }
                                },
                                onStopStreaming = {
                                    resolvedSessionId?.let { sid ->
                                        scope.launch {
                                            runCatching {
                                                repository.stopStreaming(sid, profile = activeProfile)
                                            }
                                        }
                                    }
                                },
                                authClient = repository.authClient,
                                onTranscribeAudio = { b64, mime ->
                                    repository.transcribeVoiceAudio(b64, mime, profile = activeProfile)
                                },
                                onProbeGeminiLive = { repository.probeGeminiLiveModel() },
                                onMintGeminiLive = { repository.mintGeminiLiveSession() },
                                onProbeLocalLive = { repository.probeLocalLiveAvailable() },
                                localLiveWsUrl = repository.buildLocalLiveWsUrl(),
                                readAloudSpeed = preferences.readAloudSpeed,
                                liveVoiceBackendPref = preferences.liveVoiceBackendPref,
                                vaultPrompts = preferences.promptVault,
                                onSaveVaultPrompt = { t, b ->
                                    scope.launch { runCatching { repository.saveVaultPrompt(t, b) } }
                                },
                                onDeleteVaultPrompt = { id ->
                                    scope.launch { runCatching { repository.deleteVaultPrompt(id) } }
                                },
                                pinnedMessageIds = preferences.pinnedMessageIds,
                                onTogglePinMessage = { msgId ->
                                    scope.launch { runCatching { repository.togglePinnedMessage(msgId) } }
                                },
                                incomingShareUri = if (resolvedSessionId == null) pendingShareUri else null,
                                onConsumedShareUri = { pendingShareUri = null },
                                onOpenBeside = if (isTabletExpanded && resolvedSessionId != null) {
                                    {
                                        besideSessionId = resolvedSessionId
                                        besideTitle = activeTitle
                                        besideProfile = activeProfile
                                    }
                                } else null,
                                modifier = Modifier.weight(1f),
                            )

                            if (showBesidePane) {
                                val bid = besideSessionId!!
                                VerticalDivider(color = palette.line, modifier = Modifier.fillMaxHeight().width(1.dp))
                                ChatDetailPane(
                                    sessionKey = bid,
                                    initialDraft = repository.getDraft(bid),
                                    title = besideTitle,
                                    profileName = besideProfile,
                                    bots = bots,
                                    botHandles = bots.map { if (it.isDefault || it.name == "default") "hermes" else it.name },
                                    messages = besideMessages,
                                    streamingTurn = streamingTurn?.takeIf { it.sessionId == bid },
                                    chatMeta = activeChatMeta,
                                    modelProviders = modelProviders,
                                    chatTextScale = preferences.chatTextScale,
                                    autoExpandThinking = preferences.autoExpandThinking,
                                    autoExpandTools = preferences.autoExpandTools,
                                    errorBanner = null,
                                    showBackButton = true,
                                    hasBottomNavBar = false,
                                    loadAvatarBytes = { profile -> repository.loadBotAvatarBytes(profile) },
                                    loadImageBytes = { path -> repository.loadHostImageBytes(path, profile = besideProfile) },
                                    onDraftChanged = { text -> repository.saveDraft(bid, text) },
                                    onNewChatRequested = { besideSessionId = null },
                                    onBack = { besideSessionId = null },
                                    onDismissError = {},
                                    onRefreshModels = {},
                                    onSelectModel = { _, _, _ -> null },
                                    onSelectReasoning = {},
                                    onToggleYolo = {},
                                    onCompressNow = {},
                                    onSteerMessage = { steerText ->
                                        scope.launch { runCatching { repository.steerActiveTurn(bid, steerText, besideProfile) } }
                                    },
                                    onSendMessage = { text, attachments ->
                                        scope.launch {
                                            runCatching { repository.sendMessage(bid, text, besideProfile, attachments) }
                                        }
                                    },
                                    onStopStreaming = {
                                        scope.launch { runCatching { repository.stopStreaming(bid, besideProfile) } }
                                    },
                                    vaultPrompts = preferences.promptVault,
                                    onSaveVaultPrompt = { t, b ->
                                        scope.launch { runCatching { repository.saveVaultPrompt(t, b) } }
                                    },
                                    onDeleteVaultPrompt = { id ->
                                        scope.launch { runCatching { repository.deleteVaultPrompt(id) } }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            }
                        }
                    }
                },
            )
        }
    }
}

private const val NEW_CHAT_KEY = "__conduit_new_chat__"
private const val ROOM_KEY_PREFIX = "room:"
