package io.github.hasid111.conduit.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.hasid111.conduit.data.network.HermesAuthMode
import io.github.hasid111.conduit.data.network.HermesConnectionConfig
import io.github.hasid111.conduit.ui.theme.ConduitAccentPreset
import io.github.hasid111.conduit.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.conduitDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "conduit_settings"
)

data class ConduitPreferences(
    val hostUrl: String? = null,
    val authMode: HermesAuthMode = HermesAuthMode.Open,
    val username: String? = null,
    val backgroundListenerEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.System,
    val accentPreset: ConduitAccentPreset = ConduitAccentPreset.Amber,
    val chatTextScale: Float = 1.0f,
    val autoExpandThinking: Boolean = false,
    val autoExpandTools: Boolean = false,
)

/**
 * Stores app preferences in DataStore and encrypts Hermes tokens/passwords with
 * an Android Keystore AES-256-GCM key before persisting.
 */
class SecureCredentialStore(private val context: Context) {

    private val dataStore = context.conduitDataStore

    val preferences: Flow<ConduitPreferences> = dataStore.data.map { prefs ->
        ConduitPreferences(
            hostUrl = prefs[KEY_HOST_URL],
            authMode = HermesAuthMode.fromWire(prefs[KEY_AUTH_MODE]),
            username = prefs[KEY_USERNAME],
            backgroundListenerEnabled = prefs[KEY_BG_LISTENER] ?: false,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[KEY_THEME_MODE] ?: ThemeMode.System.name)
            }.getOrDefault(ThemeMode.System),
            accentPreset = runCatching {
                ConduitAccentPreset.valueOf(prefs[KEY_ACCENT_PRESET] ?: ConduitAccentPreset.Amber.name)
            }.getOrDefault(ConduitAccentPreset.Amber),
            chatTextScale = prefs[KEY_CHAT_TEXT_SCALE] ?: 1.0f,
            autoExpandThinking = prefs[KEY_AUTO_EXPAND_THINKING] ?: false,
            autoExpandTools = prefs[KEY_AUTO_EXPAND_TOOLS] ?: false,
        )
    }

    suspend fun saveConnection(config: HermesConnectionConfig) {
        dataStore.edit { prefs ->
            prefs[KEY_HOST_URL] = config.baseUrl
            prefs[KEY_AUTH_MODE] = config.authMode.wireName

            if (config.username.isNullOrBlank()) {
                prefs.remove(KEY_USERNAME)
            } else {
                prefs[KEY_USERNAME] = config.username
            }

            if (config.token.isNullOrBlank()) {
                prefs.remove(KEY_ENC_TOKEN)
            } else {
                prefs[KEY_ENC_TOKEN] = encrypt(config.token)
            }

            if (config.password.isNullOrBlank()) {
                prefs.remove(KEY_ENC_PASSWORD)
            } else {
                prefs[KEY_ENC_PASSWORD] = encrypt(config.password)
            }
        }
    }

    suspend fun loadSavedConnection(): HermesConnectionConfig? {
        val prefs = dataStore.data.first()
        val hostUrl = prefs[KEY_HOST_URL] ?: return null
        val mode = HermesAuthMode.fromWire(prefs[KEY_AUTH_MODE])
        return HermesConnectionConfig(
            baseUrl = hostUrl,
            authMode = mode,
            token = prefs[KEY_ENC_TOKEN]?.let { decrypt(it) },
            username = prefs[KEY_USERNAME],
            password = prefs[KEY_ENC_PASSWORD]?.let { decrypt(it) },
        )
    }

    suspend fun clearConnection() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_HOST_URL)
            prefs.remove(KEY_AUTH_MODE)
            prefs.remove(KEY_USERNAME)
            prefs.remove(KEY_ENC_TOKEN)
            prefs.remove(KEY_ENC_PASSWORD)
        }
    }

    suspend fun setBackgroundListenerEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_BG_LISTENER] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setAccentPreset(preset: ConduitAccentPreset) {
        dataStore.edit { it[KEY_ACCENT_PRESET] = preset.name }
    }

    suspend fun setChatTextScale(scale: Float) {
        dataStore.edit { it[KEY_CHAT_TEXT_SCALE] = scale.coerceIn(0.85f, 1.25f) }
    }

    suspend fun setAutoExpandThinking(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_EXPAND_THINKING] = enabled }
    }

    suspend fun setAutoExpandTools(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_EXPAND_TOOLS] = enabled }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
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

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? = runCatching {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
        val ciphertext = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "conduit_hermes_credentials_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128

        private val KEY_HOST_URL = stringPreferencesKey("host_url")
        private val KEY_AUTH_MODE = stringPreferencesKey("auth_mode")
        private val KEY_USERNAME = stringPreferencesKey("username")
        private val KEY_ENC_TOKEN = stringPreferencesKey("enc_token")
        private val KEY_ENC_PASSWORD = stringPreferencesKey("enc_password")
        private val KEY_BG_LISTENER = booleanPreferencesKey("bg_listener_enabled")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_ACCENT_PRESET = stringPreferencesKey("accent_preset")
        private val KEY_CHAT_TEXT_SCALE = floatPreferencesKey("chat_text_scale")
        private val KEY_AUTO_EXPAND_THINKING = booleanPreferencesKey("auto_expand_thinking")
        private val KEY_AUTO_EXPAND_TOOLS = booleanPreferencesKey("auto_expand_tools")
    }
}
