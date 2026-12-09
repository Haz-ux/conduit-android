package io.github.hasid111.conduit.data.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import io.github.hasid111.conduit.data.network.PreparedAttachmentUpload
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RecordedVoiceClip(
    val file: File,
    val displayName: String,
    val durationSeconds: Int,
    val mimeType: String = "audio/mp4",
) {
    fun toBase64(): String = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)

    fun toPreparedAttachment(): PreparedAttachmentUpload {
        val bytes = file.readBytes()
        return PreparedAttachmentUpload(
            displayName = displayName,
            mimeType = mimeType,
            base64Content = Base64.encodeToString(bytes, Base64.NO_WRAP),
            isImage = false,
            rawSizeBytes = bytes.size.toLong(),
        )
    }
}

/**
 * Records M4A/AAC voice messages for Hermes chat uploads (`voice-message-YYYYMMDD-HHMMSS.m4a`)
 * and provides upstream-compatible voice message formatting/parsing helpers.
 */
class VoiceClipRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMillis: Long = 0L

    fun start(): File {
        stopAndDiscard()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val dir = File(context.cacheDir, "voice_clips").apply { mkdirs() }
        val file = File(dir, "voice-message-$stamp.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.setAudioSource(MediaRecorder.AudioSource.MIC)
        mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mr.setAudioSamplingRate(24_000)
        mr.setAudioEncodingBitRate(64_000)
        mr.setOutputFile(file.absolutePath)
        mr.prepare()
        mr.start()

        recorder = mr
        outputFile = file
        startedAtMillis = System.currentTimeMillis()
        return file
    }

    fun maxAmplitudeNormalized(): Float {
        val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (amp / 16_000f).coerceIn(0f, 1f)
    }

    fun stopAndFinish(): RecordedVoiceClip? {
        val mr = recorder ?: return null
        val file = outputFile
        val elapsedSec = ((System.currentTimeMillis() - startedAtMillis) / 1000L).toInt().coerceAtLeast(1)
        recorder = null
        outputFile = null
        runCatching { mr.stop() }
        runCatching { mr.release() }
        if (file == null || !file.exists() || file.length() == 0L) return null
        return RecordedVoiceClip(
            file = file,
            displayName = file.name,
            durationSeconds = elapsedSec,
        )
    }

    fun stopAndDiscard() {
        val mr = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.release() }
        }
        runCatching { file?.delete() }
    }
}

object VoiceMessageFormat {
    private val VOICE_HEADER_REGEX = Regex(
        """^\[Voice message,\s*(\d+:\d{2}(?::\d{2})?)(?:\.[^\]\n]*)?\][ \t]*(?:\r?\n|$)"""
    )

    fun durationLabel(seconds: Int): String {
        val total = seconds.coerceAtLeast(0)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val rem = total % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, rem)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, rem)
        }
    }

    fun buildPromptText(durationSeconds: Int, transcript: String): String {
        val len = durationLabel(durationSeconds)
        val trimmed = transcript.trim()
        return if (trimmed.isNotEmpty()) {
            "[Voice message, $len. Transcript:]\n$trimmed"
        } else {
            "[Voice message, $len. No transcript: listen to the attached audio file if you can.]"
        }
    }

    data class ParsedVoiceMessage(val duration: String, val transcript: String)

    fun parse(text: String): ParsedVoiceMessage? {
        val m = VOICE_HEADER_REGEX.find(text) ?: return null
        val duration = m.groupValues.getOrNull(1) ?: return null
        val transcript = text.substring(m.range.last + 1).trim()
        return ParsedVoiceMessage(duration = duration, transcript = transcript)
    }
}
