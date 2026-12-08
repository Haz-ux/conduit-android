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
