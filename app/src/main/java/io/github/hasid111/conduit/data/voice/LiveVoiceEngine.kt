package io.github.hasid111.conduit.data.voice

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.util.Base64
import io.github.hasid111.conduit.data.network.ConduitJson
import io.github.hasid111.conduit.data.network.HermesAuthClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlin.math.sqrt

enum class LiveCallBackend {
    Probing,
    GeminiLive,
    LocalLive,
    ClassicHermes,
}

enum class LiveCallPhase {
    Connecting,
    Listening,
    Thinking,
    Speaking,
    Ended,
    Error,
}

data class LiveTranscriptLine(
    val id: String,
    val role: String, // "user" | "assistant" | "system"
    val text: String,
)

data class LiveCallUiState(
    val backend: LiveCallBackend = LiveCallBackend.Probing,
    val phase: LiveCallPhase = LiveCallPhase.Connecting,
    val modelLabel: String = "",
    val micLevel: Float = 0f,
    val assistantLevel: Float = 0f,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val transcript: List<LiveTranscriptLine> = emptyList(),
    val errorMessage: String? = null,
)

data class MintedGeminiLiveSession(
    val websocketUrl: String,
    val model: String,
    val voice: String?,
)

/**
 * Host voice helpers + real-time Gemini Live PCM WebSocket session engine.
 */
object HermesVoiceApi {
    suspend fun transcribeAudio(
        authClient: HermesAuthClient,
        baseUrl: String,
        base64Audio: String,
        mimeType: String,
        profile: String?,
    ): String = withContext(Dispatchers.IO) {
        val suffix = if (!profile.isNullOrBlank() && profile != "default") {
            "?profile=${URLEncoder.encode(profile, StandardCharsets.UTF_8.name())}"
        } else ""
        val body = buildJsonObject {
            put("data_url", "data:$mimeType;base64,$base64Audio")
            put("mime_type", mimeType)
        }
        val raw = authClient.postJson(baseUrl, "/api/audio/transcribe$suffix", body.toString())
        val obj = ConduitJson.parseToJsonElement(raw) as? JsonObject ?: return@withContext ""
        val err = (obj["error"] as? JsonPrimitive)?.contentOrNull
        if (!err.isNullOrBlank()) throw IOException(err)
        val text = (obj["transcript"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["text"] as? JsonPrimitive)?.contentOrNull
            ?: ""
        text.trim()
    }

    suspend fun probeLocalLive(
        authClient: HermesAuthClient,
        baseUrl: String,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val raw = authClient.getString(baseUrl, "/api/plugins/conduit_push/local-live/status")
            val obj = ConduitJson.parseToJsonElement(raw) as? JsonObject ?: return@runCatching false
            (obj["available"] as? JsonPrimitive)?.booleanOrNull == true
        }.getOrDefault(false)
    }

    suspend fun probeGeminiLive(
        authClient: HermesAuthClient,
        baseUrl: String,
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val raw = authClient.getString(baseUrl, "/api/plugins/conduit_push/gemini-live/status")
            val obj = ConduitJson.parseToJsonElement(raw) as? JsonObject ?: return@runCatching null
            val ok = (obj["ok"] as? JsonPrimitive)?.booleanOrNull == true
            val available = (obj["available"] as? JsonPrimitive)?.booleanOrNull == true
            if (!ok || !available) return@runCatching null
            (obj["model"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: "models/gemini-4-live"
        }.getOrNull()
    }

    suspend fun mintGeminiLive(
        authClient: HermesAuthClient,
        baseUrl: String,
    ): MintedGeminiLiveSession = withContext(Dispatchers.IO) {
        val raw = authClient.postJson(baseUrl, "/api/plugins/conduit_push/gemini-live/token", "{}")
        val obj = ConduitJson.parseToJsonElement(raw) as? JsonObject
            ?: throw IOException("Invalid Gemini Live token response")
        if ((obj["ok"] as? JsonPrimitive)?.booleanOrNull != true) {
            val reason = (obj["reason"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["error"] as? JsonPrimitive)?.contentOrNull
                ?: "Gemini Live unavailable"
            throw IOException(reason)
        }
        val token = (obj["token"] as? JsonPrimitive)?.contentOrNull
            ?: throw IOException("Missing Gemini Live token")
        val wsBase = (obj["websocket_url"] as? JsonPrimitive)?.contentOrNull
            ?: throw IOException("Missing Gemini Live websocket_url")
        val sep = if (wsBase.contains("?")) "&" else "?"
        val fullUrl = if (wsBase.contains("access_token=")) wsBase else "$wsBase${sep}access_token=${
            URLEncoder.encode(token, StandardCharsets.UTF_8.name())
        }"
        val model = (obj["model"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: "models/gemini-4-live"
        val voice = (obj["voice"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        MintedGeminiLiveSession(
            websocketUrl = fullUrl,
            model = if (model.startsWith("models/")) model else "models/$model",
            voice = voice,
        )
    }
}

/**
 * Bidirectional 16 kHz in / 24 kHz out PCM WebSocket engine for Gemini Live calls.
 */
class GeminiLiveCallController(
    private val authClient: HermesAuthClient,
    private val onAskHermesThread: suspend (String) -> String,
    private val onRequestHangup: () -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(LiveCallUiState(backend = LiveCallBackend.GeminiLive))
    val state: StateFlow<LiveCallUiState> = _state.asStateFlow()

    @Volatile
    private var socket: WebSocket? = null

    @Volatile
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var echoCanceler: AcousticEchoCanceler? = null

    @Volatile
    private var audioTrack: AudioTrack? = null

    private var recordJob: Job? = null
    private var lineCounter = 0

    fun start(session: MintedGeminiLiveSession, botName: String) {
        _state.update {
            it.copy(
                backend = LiveCallBackend.GeminiLive,
                phase = LiveCallPhase.Connecting,
                modelLabel = session.model.removePrefix("models/"),
                errorMessage = null,
            )
        }
        setupAudioTrack()

        val req = Request.Builder().url(session.websocketUrl).build()
        socket = authClient.httpClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    sendSetup(webSocket, session, botName)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleServerFrame(webSocket, text)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    _state.update {
                        it.copy(
                            phase = LiveCallPhase.Error,
                            errorMessage = t.message ?: "Live connection dropped",
                        )
                    }
                    stopAudio()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    _state.update { it.copy(phase = LiveCallPhase.Ended) }
                    stopAudio()
                }
            },
        )
    }

    private fun sendSetup(ws: WebSocket, session: MintedGeminiLiveSession, botName: String) {
        val setup = buildJsonObject {
            put("setup", buildJsonObject {
                put("model", session.model)
                put("generationConfig", buildJsonObject {
                    put("responseModalities", buildJsonArray { add(JsonPrimitive("AUDIO")) })
                    if (!session.voice.isNullOrBlank()) {
                        put("speechConfig", buildJsonObject {
                            put("voiceConfig", buildJsonObject {
                                put("prebuiltVoiceConfig", buildJsonObject {
                                    put("voiceName", session.voice)
                                })
                            })
                        })
                    }
                })
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(JsonPrimitive("You are $botName on a live voice call through Conduit Android. Speak naturally, concisely, and conversationally. Use ask_thread when the user asks you to run real work or tools in their Hermes chat."))
                    })
                })
                put("tools", buildJsonArray {
                    add(buildJsonObject {
                        put("functionDeclarations", buildJsonArray {
                            add(buildJsonObject {
                                put("name", "ask_thread")
                                put("description", "Send a request to Hermes in the active chat thread for real work, coding, or tool execution.")
                                put("parameters", buildJsonObject {
                                    put("type", "OBJECT")
                                    put("properties", buildJsonObject {
                                        put("request", buildJsonObject {
                                            put("type", "STRING")
                                            put("description", "The request to send to Hermes.")
                                        })
                                    })
                                    put("required", buildJsonArray { add(JsonPrimitive("request")) })
                                })
                            })
                            add(buildJsonObject {
                                put("name", "end_conversation")
                                put("description", "End the live voice call after saying goodbye.")
                                put("parameters", buildJsonObject { put("type", "OBJECT") })
                            })
                        })
                    })
                })
                put("realtimeInputConfig", buildJsonObject {
                    put("automaticActivityDetection", buildJsonObject { put("disabled", false) })
                    put("activityHandling", "START_OF_ACTIVITY_INTERRUPTS")
                })
                put("inputAudioTranscription", buildJsonObject {})
                put("outputAudioTranscription", buildJsonObject {})
            })
        }
        ws.send(setup.toString())
    }

    private fun handleServerFrame(ws: WebSocket, text: String) {
        val obj = runCatching { ConduitJson.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return

        if (obj.containsKey("setupComplete")) {
            _state.update { it.copy(phase = LiveCallPhase.Listening) }
            startMicCapture()
            return
        }

        val serverContent = obj["serverContent"] as? JsonObject
        if (serverContent != null) {
            if ((serverContent["interrupted"] as? JsonPrimitive)?.booleanOrNull == true) {
                flushPlayback()
                _state.update { it.copy(phase = LiveCallPhase.Listening, assistantLevel = 0f) }
            }

            val modelTurn = serverContent["modelTurn"] as? JsonObject
            val parts = modelTurn?.get("parts") as? JsonArray
            parts?.forEach { p ->
                val inline = (p as? JsonObject)?.get("inlineData") as? JsonObject ?: return@forEach
                val mime = (inline["mimeType"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val data = (inline["data"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                if (mime.startsWith("audio/pcm") && data.isNotBlank()) {
                    _state.update { it.copy(phase = LiveCallPhase.Speaking) }
                    playPcm24k(data)
                }
            }

            val inText = ((serverContent["inputTranscription"] as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull
            if (!inText.isNullOrBlank()) {
                appendTranscript("user", inText)
            }
            val outText = ((serverContent["outputTranscription"] as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull
            if (!outText.isNullOrBlank()) {
                appendTranscript("assistant", outText)
            }
            if ((serverContent["turnComplete"] as? JsonPrimitive)?.booleanOrNull == true) {
                _state.update { it.copy(phase = LiveCallPhase.Listening, assistantLevel = 0f) }
            }
        }

        val toolCall = obj["toolCall"] as? JsonObject
        val calls = toolCall?.get("functionCalls") as? JsonArray
        calls?.forEach { c ->
            val callObj = c as? JsonObject ?: return@forEach
            val id = (callObj["id"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
            val name = (callObj["name"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
            val args = callObj["args"] as? JsonObject
            if (name == "end_conversation") {
                sendToolResponse(ws, id, name, "ended")
                onRequestHangup()
            } else if (name == "ask_thread") {
                val requestText = (args?.get("request") as? JsonPrimitive)?.contentOrNull.orEmpty()
                if (requestText.isNotBlank()) {
                    appendTranscript("system", "Asked Hermes: $requestText")
                    scope.launch {
                        val reply = runCatching { onAskHermesThread(requestText) }
                            .getOrElse { "Error: ${it.message}" }
                        sendToolResponse(ws, id, name, reply)
                    }
                }
            }
        }
    }

    private fun sendToolResponse(ws: WebSocket, id: String, name: String, resultText: String) {
        val frame = buildJsonObject {
            put("toolResponse", buildJsonObject {
                put("functionResponses", buildJsonArray {
                    add(buildJsonObject {
                        put("id", id)
                        put("name", name)
                        put("response", buildJsonObject {
                            put("result", resultText.take(4000))
                        })
                    })
                })
            })
        }
        ws.send(frame.toString())
    }

    fun setMuted(muted: Boolean) {
        _state.update { it.copy(isMuted = muted, micLevel = if (muted) 0f else it.micLevel) }
        if (muted) {
            socket?.send("""{"realtimeInput":{"audioStreamEnd":true}}""")
        }
    }

    fun interruptAssistant() {
        flushPlayback()
        _state.update { it.copy(phase = LiveCallPhase.Listening, assistantLevel = 0f) }
    }

    fun sendPhotoJpeg(base64Jpeg: String) {
        val frame = buildJsonObject {
            put("realtimeInput", buildJsonObject {
                put("mediaChunks", buildJsonArray {
                    add(buildJsonObject {
                        put("mimeType", "image/jpeg")
                        put("data", base64Jpeg)
                    })
                })
            })
        }
        socket?.send(frame.toString())
        appendTranscript("system", "Shared a photo in the call")
    }

    private fun setupAudioTrack() {
        val minBuf = AudioTrack.getMinBufferSize(
            24_000,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4800)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(24_000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track.play()
        audioTrack = track
    }

    private fun playPcm24k(base64Pcm: String) {
        val bytes = runCatching { Base64.decode(base64Pcm, Base64.DEFAULT) }.getOrNull() ?: return
        val level = computePcm16Rms(bytes, bytes.size)
        _state.update { it.copy(assistantLevel = level) }
        runCatching { audioTrack?.write(bytes, 0, bytes.size) }
    }

    private fun flushPlayback() {
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.play()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startMicCapture() {
        recordJob?.cancel()
        recordJob = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                16_000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(3200)

            val rec = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                16_000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                _state.update {
                    it.copy(phase = LiveCallPhase.Error, errorMessage = "Microphone could not be initialized")
                }
                return@launch
            }
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = runCatching {
                    AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true }
                }.getOrNull()
            }
            audioRecord = rec
            rec.startRecording()

            val chunk = ByteArray(3200) // ~100ms at 16kHz 16-bit mono
            while (isActive) {
                val read = rec.read(chunk, 0, chunk.size)
                if (read > 0 && !_state.value.isMuted) {
                    val level = computePcm16Rms(chunk, read)
                    _state.update { it.copy(micLevel = level) }
                    val b64 = Base64.encodeToString(chunk, 0, read, Base64.NO_WRAP)
                    val frame = """{"realtimeInput":{"audio":{"mimeType":"audio/pcm;rate=16000","data":"$b64"}}}"""
                    socket?.send(frame)
                }
            }
        }
    }

    private fun appendTranscript(role: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        _state.update { current ->
            val list = current.transcript.toMutableList()
            val last = list.lastOrNull()
            if (last != null && last.role == role && role != "system") {
                list[list.lastIndex] = last.copy(text = (last.text + " " + trimmed).trim())
            } else {
                list.add(LiveTranscriptLine(id = "t-${++lineCounter}", role = role, text = trimmed))
            }
            current.copy(transcript = list.takeLast(40))
        }
    }

    private fun computePcm16Rms(bytes: ByteArray, length: Int): Float {
        var sumSq = 0.0
        var count = 0
        var i = 0
        while (i + 1 < length) {
            val sample = (bytes[i].toInt() and 0xFF) or (bytes[i + 1].toInt() shl 8)
            val signed = sample.toShort().toDouble() / 32768.0
            sumSq += signed * signed
            count++
            i += 2
        }
        if (count == 0) return 0f
        return (sqrt(sumSq / count).toFloat() * 4.5f).coerceIn(0f, 1f)
    }

    private fun stopAudio() {
        recordJob?.cancel()
        recordJob = null
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        runCatching {
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }

    fun close() {
        stopAudio()
        runCatching { socket?.close(1000, "Call ended") }
        socket = null
        scope.cancel()
    }
}

/**
 * Bidirectional 24 kHz PCM WebSocket engine for self-hosted Local Live speech servers
 * relayed via `/api/plugins/conduit_push/local-live/socket` (OpenAI Realtime dialect).
 */
class LocalLiveCallController(
    private val authClient: HermesAuthClient,
    private val onForwardTurn: suspend (String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(LiveCallUiState(backend = LiveCallBackend.LocalLive))
    val state: StateFlow<LiveCallUiState> = _state.asStateFlow()

    @Volatile private var socket: WebSocket? = null
    @Volatile private var audioRecord: AudioRecord? = null
    @Volatile private var echoCanceler: AcousticEchoCanceler? = null
    @Volatile private var audioTrack: AudioTrack? = null
    private var recordJob: Job? = null
    private var pingJob: Job? = null
    private var lineCounter = 0

    fun start(wsUrl: String) {
        _state.update {
            it.copy(
                backend = LiveCallBackend.LocalLive,
                phase = LiveCallPhase.Connecting,
                modelLabel = "Local Live 24kHz",
                errorMessage = null,
            )
        }
        setupAudioTrack()
        val req = authClient.buildWebSocketRequest(wsUrl)
        socket = authClient.httpClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val sessionUpdate = """{"type":"session.update","session":{"type":"realtime","output_modalities":["audio"],"audio":{"input":{"format":{"type":"audio/pcm","rate":24000},"turn_detection":{"type":"server_vad","create_response":true,"interrupt_response":true}},"output":{"format":{"type":"audio/pcm","rate":24000}}}}}"""
                    webSocket.send(sessionUpdate)
                    _state.update { it.copy(phase = LiveCallPhase.Listening) }
                    startMicCapture()
                    startKeepalive()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val obj = runCatching { ConduitJson.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return
                    when ((obj["type"] as? JsonPrimitive)?.contentOrNull) {
                        "response.output_audio.delta", "response.audio.delta" -> {
                            val b64 = (obj["delta"] as? JsonPrimitive)?.contentOrNull ?: return
                            _state.update { it.copy(phase = LiveCallPhase.Speaking) }
                            playPcm24k(b64)
                        }
                        "response.output_audio_transcript.delta", "response.audio_transcript.delta" -> {
                            val delta = (obj["delta"] as? JsonPrimitive)?.contentOrNull ?: return
                            appendTranscript("assistant", delta)
                        }
                        "conversation.item.input_audio_transcription.completed" -> {
                            val t = (obj["transcript"] as? JsonPrimitive)?.contentOrNull ?: return
                            appendTranscript("user", t)
                        }
                        "input_audio_buffer.speech_started", "output_audio_buffer.clear", "response.cancelled" -> {
                            flushPlayback()
                            _state.update { it.copy(phase = LiveCallPhase.Listening, assistantLevel = 0f) }
                        }
                        "response.done" -> {
                            _state.update { it.copy(phase = LiveCallPhase.Listening, assistantLevel = 0f) }
                        }
                        "conduit.turn" -> {
                            val turnText = (obj["text"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                            if (turnText.isNotBlank()) {
                                appendTranscript("user", turnText)
                                scope.launch { runCatching { onForwardTurn(turnText) } }
                            }
                        }
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    _state.update { it.copy(phase = LiveCallPhase.Error, errorMessage = t.message ?: "Local Live disconnected") }
                    stopAudio()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    _state.update { it.copy(phase = LiveCallPhase.Ended) }
                    stopAudio()
                }
            },
        )
    }

    fun setMuted(muted: Boolean) {
        _state.update { it.copy(isMuted = muted, micLevel = if (muted) 0f else it.micLevel) }
    }

    fun interruptAssistant() {
        flushPlayback()
        socket?.send("""{"type":"response.cancel"}""")
        _state.update { it.copy(phase = LiveCallPhase.Listening, assistantLevel = 0f) }
    }

    private fun startKeepalive() {
        pingJob?.cancel()
        pingJob = scope.launch {
            while (isActive) {
                kotlinx.coroutines.delay(20_000L)
                socket?.send("""{"type":"conduit.ping"}""")
            }
        }
    }

    private fun setupAudioTrack() {
        val minBuf = AudioTrack.getMinBufferSize(24_000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4800)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(24_000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track.play()
        audioTrack = track
    }

    private fun playPcm24k(base64Pcm: String) {
        val bytes = runCatching { Base64.decode(base64Pcm, Base64.DEFAULT) }.getOrNull() ?: return
        _state.update { it.copy(assistantLevel = computeRms(bytes, bytes.size)) }
        runCatching { audioTrack?.write(bytes, 0, bytes.size) }
    }

    private fun flushPlayback() {
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.play()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startMicCapture() {
        recordJob?.cancel()
        recordJob = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(24_000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4800)
            val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 24_000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
            if (rec.state != AudioRecord.STATE_INITIALIZED) return@launch
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = runCatching { AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true } }.getOrNull()
            }
            audioRecord = rec
            rec.startRecording()
            val chunk = ByteArray(4800) // ~100ms at 24kHz 16-bit mono
            while (isActive) {
                val read = rec.read(chunk, 0, chunk.size)
                if (read > 0 && !_state.value.isMuted) {
                    _state.update { it.copy(micLevel = computeRms(chunk, read)) }
                    val b64 = Base64.encodeToString(chunk, 0, read, Base64.NO_WRAP)
                    socket?.send("""{"type":"input_audio_buffer.append","audio":"$b64"}""")
                }
            }
        }
    }

    private fun appendTranscript(role: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        _state.update { cur ->
            val list = cur.transcript.toMutableList()
            val last = list.lastOrNull()
            if (last != null && last.role == role) {
                list[list.lastIndex] = last.copy(text = (last.text + " " + trimmed).trim())
            } else {
                list.add(LiveTranscriptLine("l-${++lineCounter}", role, trimmed))
            }
            cur.copy(transcript = list.takeLast(40))
        }
    }

    private fun computeRms(bytes: ByteArray, length: Int): Float {
        var sumSq = 0.0
        var count = 0
        var i = 0
        while (i + 1 < length) {
            val s = ((bytes[i].toInt() and 0xFF) or (bytes[i + 1].toInt() shl 8)).toShort().toDouble() / 32768.0
            sumSq += s * s
            count++
            i += 2
        }
        return if (count == 0) 0f else (sqrt(sumSq / count).toFloat() * 4.5f).coerceIn(0f, 1f)
    }

    private fun stopAudio() {
        recordJob?.cancel()
        pingJob?.cancel()
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { audioRecord?.stop(); audioRecord?.release() }
        audioRecord = null
        runCatching { audioTrack?.stop(); audioTrack?.release() }
        audioTrack = null
    }

    fun close() {
        stopAudio()
        runCatching { socket?.close(1000, "Call ended") }
        socket = null
        scope.cancel()
    }
}
