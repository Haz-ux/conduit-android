package io.github.hasid111.conduit.data.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID

data class PendingAttachment(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val isImage: Boolean,
    val sizeBytes: Long,
)

data class PreparedAttachmentUpload(
    val displayName: String,
    val mimeType: String,
    val isImage: Boolean,
    val base64Content: String,
    val rawSizeBytes: Int,
)

/**
 * Prepares Android content URIs for Hermes JSON-RPC uploads (`image.attach_bytes` & `file.attach`).
 * Matches desktop's `picture.ts` policy: resize images with long edge > 2048px, JPEG 85% (or PNG if alpha),
 * keep GIFs intact, and enforce the 16 MB default upload cap.
 */
object AttachmentHelper {
    private const val MAX_IMAGE_EDGE_PX = 2048
    private const val MAX_FILE_BYTES = 16 * 1024 * 1024 // 16 MB
    private val PROVIDER_IMAGE_MIMES = setOf("image/png", "image/jpeg", "image/gif", "image/webp")

    // Executable/script magic bytes that must never be uploaded.
    private val BLOCKED_MAGIC_BYTES = listOf(
        Pair("PE executable", byteArrayOf(0x4D.toByte(), 0x5A.toByte())),
        Pair("ELF executable", byteArrayOf(0x7F.toByte(), 0x45.toByte(), 0x4C.toByte(), 0x46.toByte())),
        Pair("Shell script", byteArrayOf(0x23.toByte(), 0x21.toByte())),
        Pair("Zip archive", byteArrayOf(0x50.toByte(), 0x4B.toByte(), 0x03.toByte(), 0x04.toByte())),
        Pair("PDF document", byteArrayOf(0x25.toByte(), 0x50.toByte(), 0x44.toByte(), 0x46.toByte())),
    )

    // Allowed image magic bytes — anything not matching these or a safe document type is rejected.
    private val IMAGE_MAGIC_BYTES = mapOf(
        "image/png" to byteArrayOf(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte(), 0x0D.toByte(), 0x0A.toByte(), 0x1A.toByte(), 0x0A.toByte()),
        "image/jpeg" to byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()),
        "image/gif" to byteArrayOf(0x47.toByte(), 0x49.toByte(), 0x46.toByte(), 0x38.toByte()),
        "image/webp" to byteArrayOf(0x52.toByte(), 0x49.toByte(), 0x46.toByte(), 0x46.toByte()),
    )

    private fun startsWith(bytes: ByteArray, prefix: ByteArray): Boolean {
        if (bytes.size < prefix.size) return false
        for (i in prefix.indices) {
            if (bytes[i] != prefix[i]) return false
        }
        return true
    }

    /**
     * Detects MIME type from file magic bytes (first bytes of the file).
     * Returns null if the type cannot be determined or is not a safe type.
     */
    private fun detectMimeTypeFromBytes(bytes: ByteArray): String? {
        // Reject blocked executable/script types first
        for ((label, magic) in BLOCKED_MAGIC_BYTES) {
            if (startsWith(bytes, magic)) {
                return null // Blocked type
            }
        }

        // Check WebP specifically (RIFF header + WEBP at offset 8)
        if (startsWith(bytes, byteArrayOf(0x52, 0x49, 0x46, 0x46)) &&
            bytes.size >= 12 &&
            startsWith(bytes.copyOfRange(8, 12), byteArrayOf(0x57, 0x45, 0x42, 0x50))) {
            return "image/webp"
        }

        // Check known image magic bytes
        for ((mime, magic) in IMAGE_MAGIC_BYTES) {
            if (startsWith(bytes, magic)) return mime
        }

        return null
    }

    /**
     * Verifies that the actual file content matches the declared MIME type using magic bytes.
     * Rejects files where the magic bytes don't match the claimed type, or that are
     * executables/scripts disguised as other file types.
     */
    private fun verifyMagicBytes(bytes: ByteArray, declaredMime: String): Boolean {
        val detected = detectMimeTypeFromBytes(bytes)
        if (detected == null) return false // Unknown or blocked type

        // Image MIME types must match detected image type
        if (declaredMime.startsWith("image/")) {
            return detected == declaredMime
        }

        // Non-image types: only allow if detection found nothing suspicious
        return true
    }
    fun createCameraCaptureUri(context: Context): Uri {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }

    suspend fun inspectUri(context: Context, uri: Uri): PendingAttachment = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        var name = "attachment"
        var size = -1L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }

        PendingAttachment(
            uri = uri,
            displayName = name,
            mimeType = mime,
            isImage = mime.startsWith("image/"),
            sizeBytes = size,
        )
    }

    suspend fun prepareUpload(
        context: Context,
        attachment: PendingAttachment,
    ): PreparedAttachmentUpload = withContext(Dispatchers.IO) {
        val rawBytes = context.contentResolver.openInputStream(attachment.uri)?.use { it.readBytes() }
            ?: throw IOException("Could not read ${attachment.displayName}")

        // Reject files whose magic bytes don't match the declared MIME type,
        // or that are executables/scripts disguised as safe files.
        if (!verifyMagicBytes(rawBytes, attachment.mimeType)) {
            throw IOException("${attachment.displayName} file type does not match content (possible spoofed or blocked file).")
        }

        if (rawBytes.size > MAX_FILE_BYTES && !attachment.isImage) {
            throw IOException("${attachment.displayName} exceeds the 16 MB limit.")
        }

        if (!attachment.isImage || attachment.mimeType == "image/gif") {
            return@withContext PreparedAttachmentUpload(
                displayName = attachment.displayName,
                mimeType = attachment.mimeType,
                isImage = attachment.isImage && attachment.mimeType in PROVIDER_IMAGE_MIMES,
                base64Content = Base64.encodeToString(rawBytes, Base64.NO_WRAP),
                rawSizeBytes = rawBytes.size,
            )
        }

        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
        if (bitmap == null) {
            return@withContext PreparedAttachmentUpload(
                displayName = attachment.displayName,
                mimeType = attachment.mimeType,
                isImage = false,
                base64Content = Base64.encodeToString(rawBytes, Base64.NO_WRAP),
                rawSizeBytes = rawBytes.size,
            )
        }

        val maxEdge = maxOf(bitmap.width, bitmap.height)
        val scaled = if (maxEdge > MAX_IMAGE_EDGE_PX) {
            val scale = MAX_IMAGE_EDGE_PX.toFloat() / maxEdge.toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }

        val usePng = scaled.hasAlpha() && attachment.mimeType == "image/png"
        val outMime = if (usePng) "image/png" else "image/jpeg"
        val outFormat = if (usePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val encoded = ByteArrayOutputStream().use { bos ->
            scaled.compress(outFormat, 85, bos)
            bos.toByteArray()
        }

        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()

        // Keep original if it was already supported, within bounds, and smaller
        val finalBytes: ByteArray
        val finalMime: String
        if (maxEdge <= MAX_IMAGE_EDGE_PX &&
            attachment.mimeType in PROVIDER_IMAGE_MIMES &&
            rawBytes.size <= encoded.size
        ) {
            finalBytes = rawBytes
            finalMime = attachment.mimeType
        } else {
            finalBytes = encoded
            finalMime = outMime
        }

        if (finalBytes.size > MAX_FILE_BYTES) {
            throw IOException("Image ${attachment.displayName} is too large even after compression.")
        }

        PreparedAttachmentUpload(
            displayName = attachment.displayName,
            mimeType = finalMime,
            isImage = true,
            base64Content = Base64.encodeToString(finalBytes, Base64.NO_WRAP),
            rawSizeBytes = finalBytes.size,
        )
    }
}
