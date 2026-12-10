package io.github.hasid111.conduit.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Captures uncaught crash stack traces to internal storage so they can be viewed
 * and copied directly inside the app on the next launch without needing ADB logcat.
 *
 * Crash logs are encrypted at rest with an Android Keystore AES-256-GCM key so
 * stack traces (which may include session IDs, URLs, usernames, and internal
 * Hermes endpoints) are not stored in plaintext on the device.
 */
object CrashLogStore {
    private const val FILE_NAME = "last_crash.txt.enc"
    private const val KEY_ALIAS = "conduit_crash_log_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128

    private fun getOrCreateSecretKey(context: Context): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plaintext: String, context: Context): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey(context))
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return combined
    }

    private fun decrypt(ciphertext: ByteArray, context: Context): String? = runCatching {
        val iv = ciphertext.copyOfRange(0, GCM_IV_LENGTH)
        val enc = ciphertext.copyOfRange(GCM_IV_LENGTH, ciphertext.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(context), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(enc), StandardCharsets.UTF_8)
    }.getOrNull()

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                val pw = PrintWriter(sw)
                val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                pw.println("Timestamp: $ts")
                pw.println("Thread: ${thread.name}")
                pw.println("Exception: ${throwable::class.java.name}: ${throwable.message}")
                pw.println()
                throwable.printStackTrace(pw)
                pw.flush()
                val encrypted = encrypt(sw.toString(), appContext)
                File(appContext.filesDir, FILE_NAME).writeBytes(encrypted)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun readLastCrash(context: Context): String? = runCatching {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        if (!file.exists()) return@runCatching null
        val encrypted = file.readBytes()
        decrypt(encrypted, context)?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching {
            File(context.applicationContext.filesDir, FILE_NAME).delete()
        }
    }
}
