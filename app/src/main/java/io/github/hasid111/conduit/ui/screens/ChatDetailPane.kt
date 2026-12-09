package io.github.hasid111.conduit.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import io.github.hasid111.conduit.data.local.BotProfileEntity
import io.github.hasid111.conduit.data.local.ChatMessageEntity
import io.github.hasid111.conduit.data.local.SavedPromptItem
import io.github.hasid111.conduit.data.network.ActiveChatMeta
import io.github.hasid111.conduit.data.network.AttachmentHelper
import io.github.hasid111.conduit.data.network.HermesAuthClient
import io.github.hasid111.conduit.data.network.MediaExtractor
import io.github.hasid111.conduit.data.network.ModelProviderDto
import io.github.hasid111.conduit.data.network.PendingAttachment
import io.github.hasid111.conduit.data.network.PreparedAttachmentUpload
import io.github.hasid111.conduit.data.repository.StreamingTurnState
import io.github.hasid111.conduit.data.voice.MintedGeminiLiveSession
import io.github.hasid111.conduit.data.voice.VoiceClipRecorder
import io.github.hasid111.conduit.data.voice.VoiceMessageFormat
import io.github.hasid111.conduit.ui.components.BotSquircleAvatar
import io.github.hasid111.conduit.ui.components.ConduitPhotoMosaic
import io.github.hasid111.conduit.ui.components.FileAttachmentChips
import io.github.hasid111.conduit.ui.components.LiveCallOverlay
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

private val SLASH_COMMANDS = listOf(
    "/new" to "Start a fresh chat",
    "/compress" to "Compress conversation context now",
    "/model" to "Open AI model & reasoning picker",
    "/yolo" to "Toggle YOLO approval bypass mode",
    "/vault" to "Open Saved Prompt Vault",
    "/stop" to "Stop the current reply",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatDetailPane(
    sessionKey: String,
    initialDraft: String,
    title: String,
    profileName: String?,
    bots: List<BotProfileEntity> = emptyList(),
    botHandles: List<String>,
    messages: List<ChatMessageEntity>,
    streamingTurn: StreamingTurnState?,
    chatMeta: ActiveChatMeta,
    modelProviders: List<ModelProviderDto>,
    chatTextScale: Float,
    autoExpandThinking: Boolean,
    autoExpandTools: Boolean,
    errorBanner: String?,
    showBackButton: Boolean,
    hasBottomNavBar: Boolean = false,
    loadAvatarBytes: (suspend (String) -> ByteArray?)? = null,
    loadImageBytes: suspend (String) -> ByteArray?,
    onChangeNewChatProfile: ((profile: String?, displayName: String?) -> Unit)? = null,
    onDraftChanged: (String) -> Unit,
    onNewChatRequested: () -> Unit,
    onBack: () -> Unit,
    onDismissError: () -> Unit,
    onRefreshModels: () -> Unit,
    onSelectModel: suspend (model: String, provider: String, confirmed: Boolean) -> String?,
    onSelectReasoning: (String) -> Unit,
    onToggleYolo: (Boolean) -> Unit,
    onCompressNow: (String?) -> Unit,
    onSteerMessage: (String) -> Unit,
    onSendMessage: (String, List<PreparedAttachmentUpload>) -> Unit,
    onStopStreaming: () -> Unit,
    authClient: HermesAuthClient? = null,
    readAloudSpeed: Float = 1.0f,
    liveVoiceBackendPref: String = "auto",
    onTranscribeAudio: (suspend (base64: String, mimeType: String) -> String)? = null,
    onProbeGeminiLive: (suspend () -> String?)? = null,
    onMintGeminiLive: (suspend () -> MintedGeminiLiveSession)? = null,
    onProbeLocalLive: (suspend () -> Boolean)? = null,
    localLiveWsUrl: String? = null,
    vaultPrompts: List<SavedPromptItem> = emptyList(),
    onSaveVaultPrompt: (title: String, body: String) -> Unit = { _, _ -> },
    onDeleteVaultPrompt: (String) -> Unit = {},
    pinnedMessageIds: Set<String> = emptySet(),
    onTogglePinMessage: (String) -> Unit = {},
    incomingShareUri: Uri? = null,
    onConsumedShareUri: () -> Unit = {},
    onOpenBeside: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var draft by remember(sessionKey) { mutableStateOf(initialDraft) }
    var pendingAttachments by remember { mutableStateOf<List<PendingAttachment>>(emptyList()) }
    var isPreparingSend by remember { mutableStateOf(false) }
    var isCompressing by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showModelSheet by remember { mutableStateOf(false) }
    var showVaultDialog by remember { mutableStateOf(false) }
    var showPinnedDialog by remember { mutableStateOf(false) }
    val queuedMessages = remember(sessionKey) { mutableStateListOf<String>() }
    var wasRunning by remember(sessionKey) { mutableStateOf(false) }

    LaunchedEffect(incomingShareUri) {
        val uri = incomingShareUri ?: return@LaunchedEffect
        val inspected = runCatching { AttachmentHelper.inspectUri(context, uri) }.getOrNull()
        if (inspected != null) {
            pendingAttachments = (pendingAttachments + inspected).take(8)
        }
        onConsumedShareUri()
    }
    var pendingModelConfirm by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var speakingMessageId by remember { mutableStateOf<String?>(null) }

    // Phase 7 Voice state: Dictation, Voice Message recording, and Live Call
    var isDictating by remember { mutableStateOf(false) }
    var isRecordingVoiceClip by remember { mutableStateOf(false) }
    var recordingElapsedSec by remember { mutableStateOf(0) }
    var showLiveCallOverlay by remember { mutableStateOf(false) }
    var pendingMicAction by remember { mutableStateOf<String?>(null) } // "dictate" | "clip" | "call"

    val voiceRecorder = remember { VoiceClipRecorder(context) }
    var dictationRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    fun startDictationNow() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return
        runCatching { dictationRecognizer?.destroy() }
        val baseDraft = draft.trimEnd()
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { isDictating = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isDictating = false }
            override fun onError(error: Int) { isDictating = false }
            override fun onPartialResults(partialResults: Bundle?) {
                val spoken = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                if (!spoken.isNullOrBlank()) {
                    val merged = if (baseDraft.isBlank()) spoken else "$baseDraft $spoken"
                    draft = merged
                    onDraftChanged(merged)
                }
            }
            override fun onResults(results: Bundle?) {
                isDictating = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                if (!spoken.isNullOrBlank()) {
                    val merged = if (baseDraft.isBlank()) spoken else "$baseDraft $spoken"
                    draft = merged
                    onDraftChanged(merged)
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        dictationRecognizer = sr
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        runCatching { sr.startListening(intent) }
    }

    fun startVoiceClipNow() {
        runCatching {
            voiceRecorder.start()
            recordingElapsedSec = 0
            isRecordingVoiceClip = true
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingMicAction
        pendingMicAction = null
        if (granted) {
            when (action) {
                "dictate" -> startDictationNow()
                "clip" -> startVoiceClipNow()
                "call" -> showLiveCallOverlay = true
            }
        }
    }

    fun requestMicThen(action: String) {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            when (action) {
                "dictate" -> startDictationNow()
                "clip" -> startVoiceClipNow()
                "call" -> showLiveCallOverlay = true
            }
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(isRecordingVoiceClip) {
        while (isRecordingVoiceClip) {
            kotlinx.coroutines.delay(1000L)
            recordingElapsedSec++
        }
    }

    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { /* ready */ }
        engine
    }
    LaunchedEffect(readAloudSpeed) {
        runCatching { tts.setSpeechRate(readAloudSpeed) }
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { dictationRecognizer?.destroy() }
            voiceRecorder.stopAndDiscard()
            runCatching {
                tts.stop()
                tts.shutdown()
            }
        }
    }

    val listState = rememberLazyListState()
    val isRunning = streamingTurn?.isRunning == true
    val pinnedInThisChat = remember(messages, pinnedMessageIds) {
        messages.filter { it.id in pinnedMessageIds }
    }
    val showJumpToLatest by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 3 && lastVisible < total - 2
        }
    }

    // Auto-dispatch next queued follow-up when the active turn completes
    LaunchedEffect(isRunning, queuedMessages.size) {
        if (wasRunning && !isRunning && queuedMessages.isNotEmpty()) {
            val next = queuedMessages.removeAt(0)
            onSendMessage(next, emptyList())
        }
        wasRunning = isRunning
    }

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
            .then(
                if (hasBottomNavBar) {
                    Modifier
                } else {
                    Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                }
            ),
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

            val currentProfileSlug = profileName?.trim()?.takeIf { it.isNotEmpty() } ?: "default"
            val matchedBot = remember(bots, currentProfileSlug) {
                bots.firstOrNull { (if (it.isDefault) "default" else it.name) == currentProfileSlug }
            }
            var profilePickerExpanded by remember { mutableStateOf(false) }

            Box(modifier = Modifier.weight(1f, fill = false)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.glassSurface)
                        .border(1.dp, palette.line, RoundedCornerShape(999.dp))
                        .then(
                            if (onChangeNewChatProfile != null) {
                                Modifier.clickable { profilePickerExpanded = true }
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BotSquircleAvatar(
                        name = matchedBot?.displayName ?: profileName ?: "Hermes",
                        size = 22.dp,
                        profileKey = currentProfileSlug,
                        faceIndex = matchedBot?.faceIndex,
                        loadAvatarBytes = loadAvatarBytes,
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (onChangeNewChatProfile != null) {
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Switch agent",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                if (onChangeNewChatProfile != null) {
                    DropdownMenu(
                        expanded = profilePickerExpanded,
                        onDismissRequest = { profilePickerExpanded = false },
                    ) {
                        val defaultBot = bots.firstOrNull { it.isDefault || it.name == "default" }
                        DropdownMenuItem(
                            text = { Text(defaultBot?.displayName?.takeIf { it.isNotBlank() } ?: "Hermes (Default)") },
                            leadingIcon = {
                                BotSquircleAvatar(
                                    name = defaultBot?.displayName ?: "Hermes",
                                    size = 22.dp,
                                    profileKey = "default",
                                    faceIndex = defaultBot?.faceIndex,
                                    loadAvatarBytes = loadAvatarBytes,
                                )
                            },
                            onClick = {
                                profilePickerExpanded = false
                                onChangeNewChatProfile(null, null)
                            },
                        )
                        bots.filterNot { it.isDefault || it.name == "default" }.forEach { bot ->
                            DropdownMenuItem(
                                text = { Text(bot.displayName.ifBlank { bot.name }) },
                                leadingIcon = {
                                    BotSquircleAvatar(
                                        name = bot.displayName.ifBlank { bot.name },
                                        size = 22.dp,
                                        profileKey = bot.name,
                                        faceIndex = bot.faceIndex,
                                        loadAvatarBytes = loadAvatarBytes,
                                    )
                                },
                                onClick = {
                                    profilePickerExpanded = false
                                    onChangeNewChatProfile(bot.name, bot.displayName.ifBlank { bot.name })
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            if (pinnedInThisChat.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.accentContainer)
                        .border(1.dp, palette.accentBorder, RoundedCornerShape(999.dp))
                        .clickable { showPinnedDialog = true }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = "Pinned replies",
                        tint = palette.accent,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = pinnedInThisChat.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent,
                    )
                }
            }

            if (onOpenBeside != null) {
                IconButton(
                    onClick = onOpenBeside,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.glassSurface)
                        .border(1.dp, palette.line, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Splitscreen,
                        contentDescription = "Open beside",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            if (authClient != null) {
                IconButton(
                    onClick = { requestMicThen("call") },
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.glassSurface)
                        .border(1.dp, palette.line, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Start Live Voice Call",
                        tint = palette.accent,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            if (chatMeta.yolo) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFFD9822B).copy(alpha = 0.20f))
                        .border(1.dp, Color(0xFFD9822B).copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                        .clickable { showModelSheet = true }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "YOLO mode active",
                        tint = Color(0xFFD9822B),
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "YOLO",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFD9822B),
                    )
                }
            }

            // Tappable AI Model, Reasoning & Context chip
            val shortModel = chatMeta.model
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?: "Model"
            val chipLabel = buildString {
                append(shortModel)
                if (!chatMeta.reasoning.isNullOrBlank() && chatMeta.reasoning != "none") {
                    append(" · ")
                    append(chatMeta.reasoning)
                }
                chatMeta.contextPercent?.let { pct ->
                    append(" · ")
                    append(pct)
                    append("%")
                }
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
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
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
                            messageId = msg.id,
                            botName = profileName ?: "Hermes",
                            rawContent = msg.content,
                            reasoning = msg.reasoning,
                            autoExpandThinking = autoExpandThinking,
                            isSpeaking = speakingMessageId == msg.id,
                            isPinned = msg.id in pinnedMessageIds,
                            showActions = true,
                            loadImageBytes = loadImageBytes,
                            onTogglePin = { onTogglePinMessage(msg.id) },
                            onToggleSpeak = { plainText ->
                                if (speakingMessageId == msg.id) {
                                    runCatching { tts.stop() }
                                    speakingMessageId = null
                                } else {
                                    speakingMessageId = msg.id
                                    runCatching {
                                        tts.speak(plainText, TextToSpeech.QUEUE_FLUSH, null, msg.id)
                                    }
                                }
                            },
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
                                    messageId = "live",
                                    botName = profileName ?: "Hermes",
                                    rawContent = streamingTurn.assistantBuffer,
                                    reasoning = null,
                                    autoExpandThinking = autoExpandThinking,
                                    isSpeaking = false,
                                    showActions = false,
                                    loadImageBytes = loadImageBytes,
                                    onToggleSpeak = {},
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

            if (showJumpToLatest) {
                IconButton(
                    onClick = {
                        scope.launch {
                            val total = listState.layoutInfo.totalItemsCount
                            if (total > 0) runCatching { listState.animateScrollToItem(total - 1) }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.composerSurface)
                        .border(1.dp, palette.accentBorder, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDownward,
                        contentDescription = "Jump to latest",
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        }

        // Queued follow-up messages dock
        if (queuedMessages.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.cardSurface)
                    .border(1.dp, palette.line, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Queued (${queuedMessages.size}) · sends automatically when reply finishes",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                )
                queuedMessages.forEachIndexed { idx, qText ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${idx + 1}. $qText",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { queuedMessages.removeAt(idx) },
                            modifier = Modifier.size(24.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove queued message",
                                tint = palette.textTertiary,
                                modifier = Modifier.size(14.dp),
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

        // Slash command & @bot mention autocomplete strip
        val trimmedDraft = draft.trimStart()
        val slashMatches = remember(trimmedDraft) {
            if (trimmedDraft.startsWith("/") && !trimmedDraft.contains(" ")) {
                SLASH_COMMANDS.filter { it.first.startsWith(trimmedDraft, ignoreCase = true) }
            } else {
                emptyList()
            }
        }
        val mentionToken = remember(draft) {
            val lastWord = draft.substringAfterLast(' ', draft)
            if (lastWord.startsWith("@") && lastWord.length >= 1) lastWord.drop(1) else null
        }
        val mentionMatches = remember(mentionToken, botHandles) {
            if (mentionToken != null) {
                botHandles.filter { it.contains(mentionToken, ignoreCase = true) }.take(6)
            } else {
                emptyList()
            }
        }

        if (slashMatches.isNotEmpty() || mentionMatches.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(slashMatches, key = { it.first }) { (cmd, desc) ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.glassStrong)
                            .border(1.dp, palette.accentBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                when (cmd) {
                                    "/new" -> {
                                        draft = ""
                                        onDraftChanged("")
                                        onNewChatRequested()
                                    }

                                    "/model" -> {
                                        draft = ""
                                        onDraftChanged("")
                                        onRefreshModels()
                                        showModelSheet = true
                                    }

                                    "/yolo" -> {
                                        draft = ""
                                        onDraftChanged("")
                                        onToggleYolo(!chatMeta.yolo)
                                    }

                                    "/stop" -> {
                                        draft = ""
                                        onDraftChanged("")
                                        onStopStreaming()
                                    }

                                    "/compress" -> {
                                        draft = ""
                                        onDraftChanged("")
                                        isCompressing = true
                                        onCompressNow(null)
                                        isCompressing = false
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(cmd, style = MaterialTheme.typography.labelLarge, color = palette.accent)
                        Text(desc, style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
                    }
                }
                items(mentionMatches, key = { "m-$it" }) { handle ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.glassStrong)
                            .border(1.dp, palette.lineStrong, RoundedCornerShape(999.dp))
                            .clickable {
                                val prefix = draft.substringBeforeLast('@', "")
                                val next = "$prefix@$handle "
                                draft = next
                                onDraftChanged(next)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text("@$handle", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                    }
                }
            }
        }

        // Active voice clip recorder bar
        if (isRecordingVoiceClip) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.danger.copy(alpha = 0.14f))
                    .border(1.dp, palette.danger.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = palette.danger,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Recording voice message · ${VoiceMessageFormat.durationLabel(recordingElapsedSec)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        isRecordingVoiceClip = false
                        voiceRecorder.stopAndDiscard()
                    },
                ) { Text("Cancel", color = palette.textSecondary) }
                TextButton(
                    onClick = {
                        isRecordingVoiceClip = false
                        val clip = voiceRecorder.stopAndFinish()
                        if (clip != null) {
                            scope.launch {
                                isPreparingSend = true
                                try {
                                    val transcript = if (onTranscribeAudio != null) {
                                        runCatching { onTranscribeAudio(clip.toBase64(), clip.mimeType) }.getOrDefault("")
                                    } else ""
                                    val promptText = VoiceMessageFormat.buildPromptText(clip.durationSeconds, transcript)
                                    val prepared = clip.toPreparedAttachment()
                                    onSendMessage(promptText, listOf(prepared))
                                } finally {
                                    isPreparingSend = false
                                    runCatching { clip.file.delete() }
                                }
                            }
                        }
                    },
                ) { Text("Send", color = palette.accent) }
            }
        }

        // Floating capsule composer bar (26.dp continuous radius)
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

                IconButton(
                    onClick = {
                        if (isDictating) {
                            isDictating = false
                            runCatching { dictationRecognizer?.stopListening() }
                        } else {
                            requestMicThen("dictate")
                        }
                    },
                    enabled = !isPreparingSend && !isRecordingVoiceClip,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = if (isDictating) "Stop dictation" else "Dictate message",
                        tint = if (isDictating) palette.danger else palette.textTertiary,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 7.dp),
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = if (isRunning) "Type to steer ${profileName ?: "Hermes"}…" else "Message ${profileName ?: "Hermes"}…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textQuaternary,
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            onDraftChanged(it)
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (isRunning) {
                    if (draft.isNotBlank()) {
                        IconButton(
                            onClick = {
                                val queuedText = draft.trim()
                                draft = ""
                                onDraftChanged("")
                                queuedMessages.add(queuedText)
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(palette.accentContainer)
                                .border(1.dp, palette.accentBorder, CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlaylistAdd,
                                contentDescription = "Queue follow-up message",
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                val steerText = draft.trim()
                                draft = ""
                                onDraftChanged("")
                                onSteerMessage(steerText)
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(palette.working),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = "Steer active turn",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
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
                            if (toSend == "/new") {
                                draft = ""
                                onDraftChanged("")
                                onNewChatRequested()
                                return@IconButton
                            }
                            if (toSend.startsWith("/compress")) {
                                val focus = toSend.removePrefix("/compress").trim().takeIf { it.isNotEmpty() }
                                draft = ""
                                onDraftChanged("")
                                onCompressNow(focus)
                                return@IconButton
                            }
                            if (toSend == "/model") {
                                draft = ""
                                onDraftChanged("")
                                onRefreshModels()
                                showModelSheet = true
                                return@IconButton
                            }
                            if (toSend == "/yolo") {
                                draft = ""
                                onDraftChanged("")
                                onToggleYolo(!chatMeta.yolo)
                                return@IconButton
                            }
                            if (toSend == "/vault") {
                                draft = ""
                                onDraftChanged("")
                                showVaultDialog = true
                                return@IconButton
                            }
                            if (toSend.isNotEmpty() || toAttach.isNotEmpty()) {
                                draft = ""
                                onDraftChanged("")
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

                // YOLO Mode & Context Compression Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "YOLO Mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "Auto-approve commands in this chat without prompting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary,
                        )
                    }
                    Switch(
                        checked = chatMeta.yolo,
                        onCheckedChange = onToggleYolo,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = chatMeta.contextPercent?.let { "Context window: $it% used" }
                            ?: "Context window compression",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    OutlinedButton(
                        onClick = {
                            showModelSheet = false
                            onCompressNow(null)
                        },
                        enabled = !isCompressing && chatMeta.sessionId != null,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Compress,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text("Compress Now")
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
                    headlineContent = { Text("Prompt Vault", color = palette.textPrimary) },
                    supportingContent = { Text("Insert or save reusable prompts", color = palette.textTertiary) },
                    leadingContent = {
                        Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = palette.accent)
                    },
                    modifier = Modifier.clickable {
                        showAttachSheet = false
                        showVaultDialog = true
                    },
                )
                ListItem(
                    headlineContent = { Text("Voice message", color = palette.textPrimary) },
                    supportingContent = { Text("Record and send an audio clip with transcription", color = palette.textTertiary) },
                    leadingContent = {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = palette.accent)
                    },
                    modifier = Modifier.clickable {
                        showAttachSheet = false
                        requestMicThen("clip")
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

    if (showPinnedDialog) {
        AlertDialog(
            onDismissRequest = { showPinnedDialog = false },
            title = { Text("Pinned Replies (${pinnedInThisChat.size})") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(pinnedInThisChat, key = { it.id }) { pinnedMsg ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.cardSurface)
                                    .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                                    .clickable {
                                        showPinnedDialog = false
                                        val idx = messages.indexOfFirst { it.id == pinnedMsg.id }
                                        if (idx >= 0) {
                                            scope.launch { runCatching { listState.animateScrollToItem(idx) } }
                                        }
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = pinnedMsg.content.trim(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { onTogglePinMessage(pinnedMsg.id) },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Unpin reply",
                                        tint = palette.textTertiary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPinnedDialog = false }) { Text("Close") }
            },
        )
    }

    if (showVaultDialog) {
        var newTitle by remember { mutableStateOf("") }
        var newBody by remember { mutableStateOf(draft) }
        AlertDialog(
            onDismissRequest = { showVaultDialog = false },
            title = { Text("Prompt Vault") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (vaultPrompts.isEmpty()) {
                        Text("No saved prompts yet. Save one below for 1-tap reuse.", style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(vaultPrompts, key = { it.id }) { p ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.cardSurface)
                                        .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                                        .clickable {
                                            val merged = if (draft.isBlank()) p.body else "$draft\n${p.body}"
                                            draft = merged
                                            onDraftChanged(merged)
                                            showVaultDialog = false
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(p.title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(p.body, style = MaterialTheme.typography.bodySmall, color = palette.textTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { onDeleteVaultPrompt(p.id) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete prompt", tint = palette.danger, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = palette.line)
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("New prompt title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newBody,
                        onValueChange = { newBody = it },
                        label = { Text("Prompt text") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (newTitle.isNotBlank() && newBody.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                onSaveVaultPrompt(newTitle, newBody)
                                newTitle = ""
                                newBody = ""
                            },
                            shape = RoundedCornerShape(999.dp),
                        ) { Text("Save to Vault") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVaultDialog = false }) { Text("Done") }
            },
        )
    }

    if (showLiveCallOverlay && authClient != null && onProbeGeminiLive != null && onMintGeminiLive != null) {
        val latestAssistant = remember(messages) {
            messages.lastOrNull { it.role.equals("assistant", ignoreCase = true) }?.content
        }
        val liveBotName = remember(bots, profileName) {
            val slug = profileName?.trim()?.takeIf { it.isNotEmpty() } ?: "default"
            bots.firstOrNull { (if (it.isDefault) "default" else it.name) == slug }?.displayName
                ?.takeIf { it.isNotBlank() }
                ?: profileName
                ?: "Hermes"
        }
        LiveCallOverlay(
            botName = liveBotName,
            authClient = authClient,
            latestAssistantMessage = latestAssistant,
            isChatStreaming = isRunning,
            backendPref = liveVoiceBackendPref,
            onProbeGeminiLive = onProbeGeminiLive,
            onMintGeminiLive = onMintGeminiLive,
            onProbeLocalLive = onProbeLocalLive ?: { false },
            localLiveWsUrl = localLiveWsUrl,
            onSendChatTurn = { text, atts -> onSendMessage(text, atts) },
            onDismiss = { showLiveCallOverlay = false },
        )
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
            val parsedVoice = remember(extracted.cleanedText) { VoiceMessageFormat.parse(extracted.cleanedText) }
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
                if (parsedVoice != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = palette.bubbleInk,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Voice message · ${parsedVoice.duration}",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.bubbleInk,
                            )
                        }
                        if (parsedVoice.transcript.isNotBlank()) {
                            Text(
                                text = parsedVoice.transcript,
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.bubbleInk,
                            )
                        }
                    }
                } else {
                    SelectionContainer {
                        Text(
                            text = extracted.cleanedText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.bubbleInk,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantEditorialMessage(
    messageId: String,
    botName: String,
    rawContent: String,
    reasoning: String?,
    autoExpandThinking: Boolean,
    isSpeaking: Boolean,
    isPinned: Boolean = false,
    showActions: Boolean,
    loadImageBytes: suspend (String) -> ByteArray?,
    onTogglePin: () -> Unit = {},
    onToggleSpeak: (String) -> Unit,
) {
    val palette = LocalConduitPalette.current
    val context = LocalContext.current
    val extracted = remember(rawContent) { MediaExtractor.extract(rawContent) }
    var copied by remember(messageId) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1500)
            copied = false
        }
    }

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

        if (showActions && extracted.cleanedText.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(top = 2.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Hermes Reply", extracted.cleanedText))
                            copied = true
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = "Copy reply",
                        tint = if (copied) palette.success else palette.textQuaternary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (copied) "Copied" else "Copy",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (copied) palette.success else palette.textQuaternary,
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, extracted.cleanedText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Share reply"))
                            }
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share reply",
                        tint = palette.textQuaternary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Share",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textQuaternary,
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleSpeak(extracted.cleanedText) }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (isSpeaking) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        contentDescription = if (isSpeaking) "Stop reading" else "Read aloud",
                        tint = if (isSpeaking) palette.accent else palette.textQuaternary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (isSpeaking) "Stop" else "Read",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSpeaking) palette.accent else palette.textQuaternary,
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onTogglePin)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (isPinned) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (isPinned) "Unpin reply" else "Pin reply",
                        tint = if (isPinned) palette.accent else palette.textQuaternary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (isPinned) "Pinned" else "Pin",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPinned) palette.accent else palette.textQuaternary,
                    )
                }
            }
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
