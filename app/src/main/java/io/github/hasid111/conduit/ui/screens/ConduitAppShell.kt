package io.github.hasid111.conduit.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hasid111.conduit.data.local.ConduitPreferences
import io.github.hasid111.conduit.data.repository.ConduitRepository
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
) {
    val palette = LocalConduitPalette.current
    val scope = rememberCoroutineScope()

    var currentDestination by rememberSaveable { mutableStateOf(ConduitDestination.Chats) }
    var activeProfile by rememberSaveable { mutableStateOf<String?>(null) }
    var activeTitle by rememberSaveable { mutableStateOf("New Chat") }
    var chatError by remember { mutableStateOf<String?>(null) }

    val connectionState by repository.connectionState.collectAsStateWithLifecycle()
    val activeSessions by repository.activeSessions.collectAsStateWithLifecycle(initialValue = emptyList())
    val archivedSessions by repository.archivedSessions.collectAsStateWithLifecycle(initialValue = emptyList())
    val bots by repository.bots.collectAsStateWithLifecycle(initialValue = emptyList())
    val pendingNeedsYou by repository.pendingNeedsYou.collectAsStateWithLifecycle()
    val streamingTurn by repository.streamingTurn.collectAsStateWithLifecycle()

    val listDetailNavigator = rememberListDetailPaneScaffoldNavigator<String>()
    val selectedSessionId = listDetailNavigator.currentDestination?.contentKey
    val currentMessages by remember(selectedSessionId) {
        if (selectedSessionId.isNullOrBlank() || selectedSessionId == NEW_CHAT_KEY) {
            kotlinx.coroutines.flow.flowOf(emptyList())
        } else {
            repository.observeMessages(selectedSessionId)
        }
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(selectedSessionId) {
        chatError = null
        if (!selectedSessionId.isNullOrBlank() && selectedSessionId != NEW_CHAT_KEY) {
            runCatching {
                repository.openSession(selectedSessionId, profile = activeProfile)
            }.onFailure { err ->
                chatError = err.message ?: "Failed to load chat session"
            }
        }
    }

    val navColors = NavigationSuiteDefaults.colors(
        navigationBarContainerColor = palette.composerSurface,
        navigationRailContainerColor = palette.railSurface,
        navigationDrawerContainerColor = palette.railSurface,
    )

    LivingCanvas {
        NavigationSuiteScaffold(
            containerColor = Color.Transparent,
            navigationSuiteColors = navColors,
            navigationSuiteItems = {
                ConduitDestination.entries.forEach { dest ->
                    item(
                        selected = currentDestination == dest,
                        onClick = { currentDestination = dest },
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
                                selectedSessionId = selectedSessionId,
                                connectionState = connectionState,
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
                                onNewChat = {
                                    activeTitle = "New Chat"
                                    activeProfile = null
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
                            )

                            ConduitDestination.Bots -> BotsPane(
                                bots = bots,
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
                            )

                            ConduitDestination.NeedsYou -> NeedsYouPane(
                                items = pendingNeedsYou,
                                onApprove = { item, choice ->
                                    scope.launch { runCatching { repository.respondToApproval(item, choice) } }
                                },
                                onAnswerClarify = { item, answer ->
                                    scope.launch { runCatching { repository.answerClarify(item, answer) } }
                                },
                            )

                            ConduitDestination.Settings -> SettingsPane(
                                preferences = preferences,
                                connectionState = connectionState,
                                onToggleBackgroundListener = { enabled ->
                                    scope.launch { runCatching { repository.setBackgroundListenerEnabled(enabled) } }
                                },
                                onSelectThemeMode = { mode ->
                                    scope.launch { runCatching { repository.setThemeMode(mode) } }
                                },
                                onSelectAccentPreset = { preset ->
                                    scope.launch { runCatching { repository.setAccentPreset(preset) } }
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
                        if (selectedSessionId == null) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Select a chat or start a new conversation",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = palette.textTertiary,
                                )
                            }
                        } else {
                            val resolvedSessionId = selectedSessionId.takeUnless { it == NEW_CHAT_KEY }
                            ChatDetailPane(
                                title = activeTitle,
                                profileName = activeProfile,
                                messages = currentMessages,
                                streamingTurn = streamingTurn?.takeIf { it.sessionId == resolvedSessionId },
                                errorBanner = chatError,
                                showBackButton = listDetailNavigator.canNavigateBack(),
                                onBack = {
                                    scope.launch { listDetailNavigator.navigateBack() }
                                },
                                onDismissError = { chatError = null },
                                onSendMessage = { text ->
                                    scope.launch {
                                        chatError = null
                                        runCatching {
                                            repository.sendMessage(
                                                sessionId = resolvedSessionId,
                                                text = text,
                                                profile = activeProfile,
                                            )
                                        }.onSuccess { createdId ->
                                            if (resolvedSessionId == null) {
                                                listDetailNavigator.navigateTo(
                                                    ListDetailPaneScaffoldRole.Detail,
                                                    createdId,
                                                )
                                            }
                                        }.onFailure { err ->
                                            chatError = err.message ?: "Could not send message"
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
                            )
                        }
                    }
                },
            )
        }
    }
}

private const val NEW_CHAT_KEY = "__conduit_new_chat__"
