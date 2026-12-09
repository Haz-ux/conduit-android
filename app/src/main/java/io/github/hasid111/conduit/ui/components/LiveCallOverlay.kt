package io.github.hasid111.conduit.ui.components

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.hasid111.conduit.data.network.AttachmentHelper
import io.github.hasid111.conduit.data.network.HermesAuthClient
import io.github.hasid111.conduit.data.network.PreparedAttachmentUpload
import io.github.hasid111.conduit.data.voice.GeminiLiveCallController
import io.github.hasid111.conduit.data.voice.LiveCallBackend
import io.github.hasid111.conduit.data.voice.LiveCallPhase
import io.github.hasid111.conduit.data.voice.LiveTranscriptLine
import io.github.hasid111.conduit.data.voice.LocalLiveCallController
import io.github.hasid111.conduit.data.voice.MintedGeminiLiveSession
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun LiveCallOverlay(
    botName: String,
    authClient: HermesAuthClient,
    latestAssistantMessage: String?,
    isChatStreaming: Boolean,
    backendPref: String = "auto",
    onProbeGeminiLive: suspend () -> String?,
    onMintGeminiLive: suspend () -> MintedGeminiLiveSession,
    onProbeLocalLive: suspend () -> Boolean = { false },
    localLiveWsUrl: String? = null,
    onSendChatTurn: (text: String, attachments: List<PreparedAttachmentUpload>) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalConduitPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var backend by remember { mutableStateOf(LiveCallBackend.Probing) }
    var classicPhase by remember { mutableStateOf(LiveCallPhase.Connecting) }
    var classicMicLevel by remember { mutableFloatStateOf(0f) }
    var isMuted by remember { mutableStateOf(false) }
    var isSpeakerOn by remember { mutableStateOf(true) }
    var statusError by remember { mutableStateOf<String?>(null) }
    val classicTranscript = remember { mutableStateListOf<LiveTranscriptLine>() }
    var classicLineSeq by remember { mutableStateOf(0) }
    var waitingForReply by remember { mutableStateOf(false) }
    var lastSpokenText by remember { mutableStateOf(latestAssistantMessage) }
    var pendingPhotoForClassic by remember { mutableStateOf<PreparedAttachmentUpload?>(null) }

    val geminiController = remember {
        GeminiLiveCallController(
            authClient = authClient,
            onAskHermesThread = { reqText ->
                onSendChatTurn(reqText, emptyList())
                "Sent your request to Hermes in the active chat."
            },
            onRequestHangup = onDismiss,
        )
    }
    val geminiState by geminiController.state.collectAsState()

    val localController = remember {
        LocalLiveCallController(
            authClient = authClient,
            onForwardTurn = { text -> onSendChatTurn(text, emptyList()) },
        )
    }
    val localState by localController.state.collectAsState()

    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.getDefault()
            }
        }
        engine
    }

    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    fun startClassicListening() {
        if (backend != LiveCallBackend.ClassicHermes || isMuted) return
        val sr = speechRecognizer ?: return
        classicPhase = LiveCallPhase.Listening
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { sr.startListening(intent) }
    }

    // Configure speakerphone route
    LaunchedEffect(isSpeakerOn) {
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = isSpeakerOn
        }
    }

    // Probe preferred Live backend (Auto -> Gemini -> Local -> Classic)
    LaunchedEffect(Unit) {
        if (backendPref == "classic") {
            backend = LiveCallBackend.ClassicHermes
            return@LaunchedEffect
        }
        if (backendPref == "local" && !localLiveWsUrl.isNullOrBlank()) {
            val ok = runCatching { onProbeLocalLive() }.getOrDefault(false)
            if (ok) {
                backend = LiveCallBackend.LocalLive
                localController.start(localLiveWsUrl)
                return@LaunchedEffect
            }
        }
        if (backendPref == "auto" || backendPref == "gemini") {
            val geminiModel = runCatching { onProbeGeminiLive() }.getOrNull()
            if (geminiModel != null) {
                val started = runCatching { onMintGeminiLive() }
                    .onSuccess { minted ->
                        backend = LiveCallBackend.GeminiLive
                        geminiController.start(minted, botName)
                    }.isSuccess
                if (started) return@LaunchedEffect
            }
        }
        if (backendPref == "auto" && !localLiveWsUrl.isNullOrBlank()) {
            val ok = runCatching { onProbeLocalLive() }.getOrDefault(false)
            if (ok) {
                backend = LiveCallBackend.LocalLive
                localController.start(localLiveWsUrl)
                return@LaunchedEffect
            }
        }
        backend = LiveCallBackend.ClassicHermes
    }

    // Set up Classic Hermes SpeechRecognizer + TTS loop when in Classic mode
    LaunchedEffect(backend) {
        if (backend != LiveCallBackend.ClassicHermes) return@LaunchedEffect
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            statusError = "On-device speech recognition is unavailable on this device."
            classicPhase = LiveCallPhase.Error
            return@LaunchedEffect
        }
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                classicPhase = LiveCallPhase.Listening
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                classicMicLevel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                classicMicLevel = 0f
            }

            override fun onError(error: Int) {
                classicMicLevel = 0f
                if (!isMuted && !waitingForReply && classicPhase != LiveCallPhase.Speaking) {
                    scope.launch {
                        delay(600)
                        startClassicListening()
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                classicMicLevel = 0f
                val spoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!spoken.isNullOrBlank()) {
                    classicTranscript.add(LiveTranscriptLine("c-${++classicLineSeq}", "user", spoken))
                    val photo = pendingPhotoForClassic
                    pendingPhotoForClassic = null
                    waitingForReply = true
                    classicPhase = LiveCallPhase.Thinking
                    onSendChatTurn(spoken, listOfNotNull(photo))
                } else if (!isMuted && !waitingForReply) {
                    startClassicListening()
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        speechRecognizer = sr
        startClassicListening()
    }

    // Speak Hermes' completed reply in Classic voice call mode
    LaunchedEffect(backend, waitingForReply, isChatStreaming, latestAssistantMessage) {
        if (backend != LiveCallBackend.ClassicHermes || !waitingForReply || isChatStreaming) return@LaunchedEffect
        val reply = latestAssistantMessage?.trim()
        if (!reply.isNullOrBlank() && reply != lastSpokenText) {
            lastSpokenText = reply
            waitingForReply = false
            classicTranscript.add(LiveTranscriptLine("c-${++classicLineSeq}", "assistant", reply))
            classicPhase = LiveCallPhase.Speaking
            val utteranceId = "call-${System.currentTimeMillis()}"
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    scope.launch {
                        classicPhase = LiveCallPhase.Listening
                        startClassicListening()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    scope.launch {
                        classicPhase = LiveCallPhase.Listening
                        startClassicListening()
                    }
                }
            })
            tts.speak(reply.take(1500), TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            geminiController.close()
            localController.close()
            runCatching { speechRecognizer?.destroy() }
            runCatching {
                tts.stop()
                tts.shutdown()
            }
            runCatching {
                audioManager.mode = AudioManager.MODE_NORMAL
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val inspected = runCatching { AttachmentHelper.inspectUri(context, uri) }.getOrNull() ?: return@launch
                val prepared = runCatching { AttachmentHelper.prepareUpload(context, inspected) }.getOrNull() ?: return@launch
                if (backend == LiveCallBackend.GeminiLive) {
                    geminiController.sendPhotoJpeg(prepared.base64Content)
                } else {
                    pendingPhotoForClassic = prepared
                    classicTranscript.add(
                        LiveTranscriptLine("c-${++classicLineSeq}", "system", "Photo attached to your next spoken turn"),
                    )
                }
            }
        }
    }

    val activePhase = when (backend) {
        LiveCallBackend.GeminiLive -> geminiState.phase
        LiveCallBackend.LocalLive -> localState.phase
        else -> classicPhase
    }
    val activeMic = when (backend) {
        LiveCallBackend.GeminiLive -> geminiState.micLevel
        LiveCallBackend.LocalLive -> localState.micLevel
        else -> classicMicLevel
    }
    val activeOut = when (backend) {
        LiveCallBackend.GeminiLive -> geminiState.assistantLevel
        LiveCallBackend.LocalLive -> localState.assistantLevel
        else -> if (classicPhase == LiveCallPhase.Speaking) 0.55f else 0f
    }
    val activeTranscript = when (backend) {
        LiveCallBackend.GeminiLive -> geminiState.transcript
        LiveCallBackend.LocalLive -> localState.transcript
        else -> classicTranscript
    }
    val activeError = when (backend) {
        LiveCallBackend.GeminiLive -> geminiState.errorMessage
        LiveCallBackend.LocalLive -> localState.errorMessage
        else -> statusError
    }
    val listState = rememberLazyListState()

    LaunchedEffect(activeTranscript.size) {
        if (activeTranscript.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(activeTranscript.lastIndex) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = palette.listSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = botName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                val modeSubtitle = when (backend) {
                    LiveCallBackend.Probing -> "Connecting live voice…"
                    LiveCallBackend.GeminiLive -> "Gemini Live · ${geminiState.modelLabel}"
                    LiveCallBackend.LocalLive -> "Local Live · ${localState.modelLabel}"
                    LiveCallBackend.ClassicHermes -> "Hermes Voice Call"
                }
                Text(
                    text = "$modeSubtitle · ${activePhase.name}",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.accent,
                )

                Spacer(Modifier.height(20.dp))

                val orbMode = when (activePhase) {
                    LiveCallPhase.Thinking, LiveCallPhase.Connecting -> ThinkingOrbMode.Reasoning
                    LiveCallPhase.Speaking -> ThinkingOrbMode.Braid
                    else -> ThinkingOrbMode.Working
                }
                ThinkingOrb(mode = orbMode, size = 76.dp)

                Spacer(Modifier.height(14.dp))

                AudioLevelBars(
                    level = maxOf(activeMic, activeOut),
                    color = if (activePhase == LiveCallPhase.Speaking) palette.accent else palette.working,
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(28.dp),
                )

                if (!activeError.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = activeError,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.danger,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Live scrolling transcript
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.cardSurface)
                        .border(1.dp, palette.line, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (activeTranscript.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                text = "Speak naturally — live captions appear here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textTertiary,
                            )
                        }
                    } else {
                        items(activeTranscript, key = { it.id }) { line ->
                            val roleLabel = when (line.role) {
                                "user" -> "You"
                                "assistant" -> botName
                                else -> "Call"
                            }
                            val roleColor = when (line.role) {
                                "user" -> palette.accent
                                "assistant" -> palette.textPrimary
                                else -> palette.textTertiary
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(roleLabel, style = MaterialTheme.typography.labelSmall, color = roleColor)
                                Text(line.text, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Call controls row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Mute / Unmute
                    IconButton(
                        onClick = {
                            isMuted = !isMuted
                            when (backend) {
                                LiveCallBackend.GeminiLive -> geminiController.setMuted(isMuted)
                                LiveCallBackend.LocalLive -> localController.setMuted(isMuted)
                                else -> {
                                    if (isMuted) runCatching { speechRecognizer?.stopListening() }
                                    else startClassicListening()
                                }
                            }
                        },
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(if (isMuted) palette.danger.copy(alpha = 0.2f) else palette.cardSurface)
                            .border(1.dp, palette.lineStrong, CircleShape),
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = if (isMuted) palette.danger else palette.textPrimary,
                        )
                    }

                    // Speakerphone toggle
                    IconButton(
                        onClick = { isSpeakerOn = !isSpeakerOn },
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(if (isSpeakerOn) palette.accentContainer else palette.cardSurface)
                            .border(1.dp, palette.lineStrong, CircleShape),
                    ) {
                        Icon(
                            imageVector = if (isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            contentDescription = "Toggle speaker",
                            tint = if (isSpeakerOn) palette.accent else palette.textPrimary,
                        )
                    }

                    // Share Photo mid-call
                    IconButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(palette.cardSurface)
                            .border(1.dp, palette.lineStrong, CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "Share photo in call",
                            tint = palette.textPrimary,
                        )
                    }

                    // Barge-in / Interrupt assistant
                    if (activePhase == LiveCallPhase.Speaking) {
                        IconButton(
                            onClick = {
                                when (backend) {
                                    LiveCallBackend.GeminiLive -> geminiController.interruptAssistant()
                                    LiveCallBackend.LocalLive -> localController.interruptAssistant()
                                    else -> {
                                        tts.stop()
                                        classicPhase = LiveCallPhase.Listening
                                        startClassicListening()
                                    }
                                }
                            },
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(palette.warning.copy(alpha = 0.2f))
                                .border(1.dp, palette.warning, CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Interrupt",
                                tint = palette.warning,
                            )
                        }
                    }

                    // Hang up
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(palette.danger),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "End call",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioLevelBars(
    level: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val barCount = 15
        val gap = 6f
        val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(4f)
        val center = barCount / 2f
        for (i in 0 until barCount) {
            val dist = kotlin.math.abs(i - center) / center
            val shapeWeight = (1f - dist * 0.65f).coerceIn(0.2f, 1f)
            val barH = (size.height * (0.18f + 0.82f * level * shapeWeight)).coerceIn(4f, size.height)
            val x = i * (barW + gap)
            val y = (size.height - barH) / 2f
            drawRoundRect(
                color = color.copy(alpha = 0.45f + 0.55f * level),
                topLeft = Offset(x, y),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}
