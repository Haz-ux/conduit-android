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
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.hasid111.conduit.data.network.ConduitJson
import io.github.hasid111.conduit.data.network.HermesAuthMode
import io.github.hasid111.conduit.data.network.HermesConnectionConfig
import io.github.hasid111.conduit.data.network.OAuthConfig
import io.github.hasid111.conduit.ui.theme.ConduitAccentPreset
import io.github.hasid111.conduit.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.conduitDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "conduit_settings"
)

@Serializable
data class SavedHostProfile(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val baseUrl: String,
    val authModeWire: String = "open",
    val username: String? = null,
    val encryptedToken: String? = null,
    val encryptedPassword: String? = null,
    val customHeaders: Map<String, String> = emptyMap(),
    val oauthClientId: String? = null,
    val oauthAuthorizationUrl: String? = null,
    val oauthTokenUrl: String? = null,
    val oauthRedirectUri: String? = null,
    val oauthScopes: String? = null,
)

@Serializable
data class SavedPromptItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val body: String,
)

@Serializable
data class ProjectFolder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val icon: String = "📁",
    val hostPath: String? = null,
)

data class ConduitPreferences(
    val hostUrl: String? = null,
    val authMode: HermesAuthMode = HermesAuthMode.Open,
    val username: String? = null,
    val fcmToken: String? = null,
    val oauthClientId: String? = null,
    val oauthAuthorizationUrl: String? = null,
    val oauthTokenUrl: String? = null,
    val oauthRedirectUri: String? = null,
    val oauthScopes: String? = null,
    val cloudflareServiceToken: String? = null,
    val backgroundListenerEnabled: Boolean = false,
    val notifyInboxDeliveries: Boolean = true,
    val appLockEnabled: Boolean = false,
    val pinnedMessageIds: Set<String> = emptySet(),
    val themeMode: ThemeMode = ThemeMode.System,
    val accentPreset: ConduitAccentPreset = ConduitAccentPreset.Amber,
    val chatTextScale: Float = 1.0f,
    val autoExpandThinking: Boolean = false,
    val autoExpandTools: Boolean = false,
    val readAloudSpeed: Float = 1.0f,
    val liveVoiceBackendPref: String = "auto",
    val savedHosts: List<SavedHostProfile> = emptyList(),
    val promptVault: List<SavedPromptItem> = emptyList(),
    val projectFolders: List<ProjectFolder> = emptyList(),
    val sessionProjects: Map<String, String> = emptyMap(),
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
            fcmToken = prefs[KEY_FCM_TOKEN],
            oauthClientId = prefs[KEY_OAUTH_CLIENT_ID],
            oauthAuthorizationUrl = prefs[KEY_OAUTH_AUTHORIZATION_URL],
            oauthTokenUrl = prefs[KEY_OAUTH_TOKEN_URL],
            oauthRedirectUri = prefs[KEY_OAUTH_REDIRECT_URI],
            oauthScopes = prefs[KEY_OAUTH_SCOPES],
            cloudflareServiceToken = prefs[KEY_CLOUDFLARE_SERVICE_TOKEN]?.let { decrypt(it) },
            backgroundListenerEnabled = prefs[KEY_BG_LISTENER] ?: false,
            notifyInboxDeliveries = prefs[KEY_NOTIFY_INBOX] ?: true,
            appLockEnabled = prefs[KEY_APP_LOCK] ?: false,
            pinnedMessageIds = prefs[KEY_PINNED_MESSAGES] ?: emptySet(),
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[KEY_THEME_MODE] ?: ThemeMode.System.name)
            }.getOrDefault(ThemeMode.System),
            accentPreset = runCatching {
                ConduitAccentPreset.valueOf(prefs[KEY_ACCENT_PRESET] ?: ConduitAccentPreset.Amber.name)
            }.getOrDefault(ConduitAccentPreset.Amber),
            chatTextScale = prefs[KEY_CHAT_TEXT_SCALE] ?: 1.0f,
            autoExpandThinking = prefs[KEY_AUTO_EXPAND_THINKING] ?: false,
            autoExpandTools = prefs[KEY_AUTO_EXPAND_TOOLS] ?: false,
            readAloudSpeed = prefs[KEY_READ_ALOUD_SPEED] ?: 1.0f,
            liveVoiceBackendPref = prefs[KEY_LIVE_VOICE_BACKEND] ?: "auto",
            savedHosts = decodeSavedHosts(prefs[KEY_SAVED_HOSTS]),
            promptVault = decodePrompts(prefs[KEY_PROMPT_VAULT]),
            projectFolders = decodeProjectFolders(prefs[KEY_PROJECT_FOLDERS]),
            sessionProjects = decodeSessionProjects(prefs[KEY_SESSION_PROJECTS]),
        )
    }

    suspend fun saveConnection(
        config: HermesConnectionConfig,
        label: String? = null,
        customHeaders: Map<String, String> = emptyMap(),
    ) {
        val encToken = config.token?.takeIf { it.isNotBlank() }?.let { encrypt(it) }
        val encPass = config.password?.takeIf { it.isNotBlank() }?.let { encrypt(it) }
        dataStore.edit { prefs ->
            prefs[KEY_HOST_URL] = config.baseUrl
            prefs[KEY_AUTH_MODE] = config.authMode.wireName

            if (config.username.isNullOrBlank()) prefs.remove(KEY_USERNAME) else prefs[KEY_USERNAME] = config.username
            if (encToken == null) prefs.remove(KEY_ENC_TOKEN) else prefs[KEY_ENC_TOKEN] = encToken
            if (encPass == null) prefs.remove(KEY_ENC_PASSWORD) else prefs[KEY_ENC_PASSWORD] = encPass

            val existing = decodeSavedHosts(prefs[KEY_SAVED_HOSTS]).toMutableList()
            val idx = existing.indexOfFirst { it.baseUrl.equals(config.baseUrl, ignoreCase = true) }
            val resolvedLabel = label?.takeIf { it.isNotBlank() }
                ?: existing.getOrNull(idx)?.label
                ?: config.baseUrl.removePrefix("https://").removePrefix("http://").substringBefore('/')
            val resolvedHeaders = customHeaders.ifEmpty { existing.getOrNull(idx)?.customHeaders ?: emptyMap() }
            val oauth = config.oauthConfig
            val entry = SavedHostProfile(
                id = existing.getOrNull(idx)?.id ?: UUID.randomUUID().toString(),
                label = resolvedLabel,
                baseUrl = config.baseUrl,
                authModeWire = config.authMode.wireName,
                username = config.username,
                encryptedToken = encToken,
                encryptedPassword = encPass,
                customHeaders = resolvedHeaders,
                oauthClientId = oauth?.clientId,
                oauthAuthorizationUrl = oauth?.authorizationUrl,
                oauthTokenUrl = oauth?.tokenUrl,
                oauthRedirectUri = oauth?.redirectUri,
                oauthScopes = if (oauth?.scopes?.isNotEmpty() == true) oauth.scopes.joinToString(" ") else null,
            )
            if (idx >= 0) existing[idx] = entry else existing.add(0, entry)
            prefs[KEY_SAVED_HOSTS] = ConduitJson.encodeToString(ListSerializer(SavedHostProfile.serializer()), existing)
        }
    }

    suspend fun saveFcmToken(token: String) {
        dataStore.edit { prefs ->
            prefs[KEY_FCM_TOKEN] = token
        }
    }

    suspend fun saveOAuthConfig(
        clientId: String?,
        authorizationUrl: String?,
        tokenUrl: String?,
        redirectUri: String?,
        scopes: String?,
    ) {
        dataStore.edit { prefs ->
            clientId?.let { prefs[KEY_OAUTH_CLIENT_ID] = it } ?: prefs.remove(KEY_OAUTH_CLIENT_ID)
            authorizationUrl?.let { prefs[KEY_OAUTH_AUTHORIZATION_URL] = it } ?: prefs.remove(KEY_OAUTH_AUTHORIZATION_URL)
            tokenUrl?.let { prefs[KEY_OAUTH_TOKEN_URL] = it } ?: prefs.remove(KEY_OAUTH_TOKEN_URL)
            redirectUri?.let { prefs[KEY_OAUTH_REDIRECT_URI] = it } ?: prefs.remove(KEY_OAUTH_REDIRECT_URI)
            scopes?.let { prefs[KEY_OAUTH_SCOPES] = it } ?: prefs.remove(KEY_OAUTH_SCOPES)
        }
    }

    suspend fun saveCloudflareServiceToken(token: String?) {
        dataStore.edit { prefs ->
            token?.let { encrypted ->
                prefs[KEY_CLOUDFLARE_SERVICE_TOKEN] = encrypt(encrypted)
            } ?: prefs.remove(KEY_CLOUDFLARE_SERVICE_TOKEN)
        }
    }

    suspend fun loadSavedHostConfig(host: SavedHostProfile): Pair<HermesConnectionConfig, Map<String, String>> {
        val oauthConfig = if (host.oauthAuthorizationUrl?.isNotBlank() == true && host.oauthClientId?.isNotBlank() == true && host.oauthTokenUrl?.isNotBlank() == true && host.oauthRedirectUri?.isNotBlank() == true) {
            OAuthConfig(
                authorizationUrl = host.oauthAuthorizationUrl ?: "",
                tokenUrl = host.oauthTokenUrl ?: "",
                clientId = host.oauthClientId ?: "",
                redirectUri = host.oauthRedirectUri ?: "",
                scopes = (host.oauthScopes ?: "").split(" ").filter { it.isNotEmpty() },
            )
        } else {
            null
        }
        val cfg = HermesConnectionConfig(
            baseUrl = host.baseUrl,
            authMode = HermesAuthMode.fromWire(host.authModeWire),
            token = host.encryptedToken?.let { decrypt(it) },
            username = host.username,
            password = host.encryptedPassword?.let { decrypt(it) },
            oauthConfig = oauthConfig,
        )
        return cfg to host.customHeaders
    }

    suspend fun removeSavedHost(hostId: String) {
        dataStore.edit { prefs ->
            val updated = decodeSavedHosts(prefs[KEY_SAVED_HOSTS]).filterNot { it.id == hostId }
            prefs[KEY_SAVED_HOSTS] = ConduitJson.encodeToString(ListSerializer(SavedHostProfile.serializer()), updated)
        }
    }

    suspend fun saveVaultPrompt(title: String, body: String) {
        dataStore.edit { prefs ->
            val list = decodePrompts(prefs[KEY_PROMPT_VAULT]).toMutableList()
            list.add(0, SavedPromptItem(title = title.trim(), body = body.trim()))
            prefs[KEY_PROMPT_VAULT] = ConduitJson.encodeToString(ListSerializer(SavedPromptItem.serializer()), list)
        }
    }

    suspend fun deleteVaultPrompt(promptId: String) {
        dataStore.edit { prefs ->
            val updated = decodePrompts(prefs[KEY_PROMPT_VAULT]).filterNot { it.id == promptId }
            prefs[KEY_PROMPT_VAULT] = ConduitJson.encodeToString(ListSerializer(SavedPromptItem.serializer()), updated)
        }
    }

    suspend fun loadActiveCustomHeaders(): Map<String, String> {
        val prefs = dataStore.data.first()
        val url = prefs[KEY_HOST_URL] ?: return emptyMap()
        return decodeSavedHosts(prefs[KEY_SAVED_HOSTS])
            .firstOrNull { it.baseUrl.equals(url, ignoreCase = true) }
            ?.customHeaders
            ?: emptyMap()
    }

    private fun decodeSavedHosts(raw: String?): List<SavedHostProfile> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { ConduitJson.decodeFromString(ListSerializer(SavedHostProfile.serializer()), raw) }.getOrDefault(emptyList())

    private fun decodePrompts(raw: String?): List<SavedPromptItem> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { ConduitJson.decodeFromString(ListSerializer(SavedPromptItem.serializer()), raw) }.getOrDefault(emptyList())

    suspend fun loadSavedConnection(): HermesConnectionConfig? {
        val prefs = dataStore.data.first()
        val hostUrl = prefs[KEY_HOST_URL] ?: return null
        val mode = HermesAuthMode.fromWire(prefs[KEY_AUTH_MODE])
        val host = decodeSavedHosts(prefs[KEY_SAVED_HOSTS])
            .firstOrNull { it.baseUrl.equals(hostUrl, ignoreCase = true) }
        val oauthConfig = if (host != null && host.oauthAuthorizationUrl?.isNotBlank() == true && host.oauthClientId?.isNotBlank() == true && host.oauthTokenUrl?.isNotBlank() == true && host.oauthRedirectUri?.isNotBlank() == true) {
            OAuthConfig(
                authorizationUrl = host.oauthAuthorizationUrl ?: "",
                tokenUrl = host.oauthTokenUrl ?: "",
                clientId = host.oauthClientId ?: "",
                redirectUri = host.oauthRedirectUri ?: "",
                scopes = (host.oauthScopes ?: "").split(" ").filter { it.isNotEmpty() },
            )
        } else {
            null
        }
        return HermesConnectionConfig(
            baseUrl = hostUrl,
            authMode = mode,
            token = prefs[KEY_ENC_TOKEN]?.let { decrypt(it) },
            username = prefs[KEY_USERNAME],
            password = prefs[KEY_ENC_PASSWORD]?.let { decrypt(it) },
            oauthConfig = oauthConfig,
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

    suspend fun setNotifyInboxDeliveries(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTIFY_INBOX] = enabled }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_APP_LOCK] = enabled }
    }

    suspend fun togglePinnedMessage(messageId: String) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_PINNED_MESSAGES]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(messageId)) current.remove(messageId)
            prefs[KEY_PINNED_MESSAGES] = current
        }
    }

    suspend fun setReadAloudSpeed(speed: Float) {
        dataStore.edit { it[KEY_READ_ALOUD_SPEED] = speed.coerceIn(0.75f, 2.0f) }
    }

    suspend fun setLiveVoiceBackendPref(pref: String) {
        dataStore.edit { it[KEY_LIVE_VOICE_BACKEND] = pref }
    }

    suspend fun createProjectFolder(name: String, icon: String = "📁", hostPath: String? = null) {
        dataStore.edit { prefs ->
            val list = decodeProjectFolders(prefs[KEY_PROJECT_FOLDERS]).toMutableList()
            list.add(
                ProjectFolder(
                    name = name.trim(),
                    icon = icon.ifBlank { "📁" },
                    hostPath = hostPath?.trim()?.takeIf { it.isNotEmpty() },
                )
            )
            prefs[KEY_PROJECT_FOLDERS] = ConduitJson.encodeToString(ListSerializer(ProjectFolder.serializer()), list)
        }
    }

    suspend fun deleteProjectFolder(projectId: String) {
        dataStore.edit { prefs ->
            val updated = decodeProjectFolders(prefs[KEY_PROJECT_FOLDERS]).filterNot { it.id == projectId }
            prefs[KEY_PROJECT_FOLDERS] = ConduitJson.encodeToString(ListSerializer(ProjectFolder.serializer()), updated)
            val map = decodeSessionProjects(prefs[KEY_SESSION_PROJECTS]).filterValues { it != projectId }
            prefs[KEY_SESSION_PROJECTS] = ConduitJson.encodeToString(map)
        }
    }

    suspend fun assignSessionProject(sessionId: String, projectId: String?) {
        dataStore.edit { prefs ->
            val map = decodeSessionProjects(prefs[KEY_SESSION_PROJECTS]).toMutableMap()
            if (projectId.isNullOrBlank()) map.remove(sessionId) else map[sessionId] = projectId
            prefs[KEY_SESSION_PROJECTS] = ConduitJson.encodeToString(map)
        }
    }

    private fun decodeProjectFolders(raw: String?): List<ProjectFolder> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { ConduitJson.decodeFromString(ListSerializer(ProjectFolder.serializer()), raw) }.getOrDefault(emptyList())

    private fun decodeSessionProjects(raw: String?): Map<String, String> =
        if (raw.isNullOrBlank()) emptyMap()
        else runCatching { ConduitJson.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())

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
        private val KEY_NOTIFY_INBOX = booleanPreferencesKey("notify_inbox_deliveries")
        private val KEY_APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        private val KEY_PINNED_MESSAGES = stringSetPreferencesKey("pinned_message_ids")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_ACCENT_PRESET = stringPreferencesKey("accent_preset")
        private val KEY_CHAT_TEXT_SCALE = floatPreferencesKey("chat_text_scale")
        private val KEY_AUTO_EXPAND_THINKING = booleanPreferencesKey("auto_expand_thinking")
        private val KEY_AUTO_EXPAND_TOOLS = booleanPreferencesKey("auto_expand_tools")
        private val KEY_READ_ALOUD_SPEED = floatPreferencesKey("read_aloud_speed")
        private val KEY_LIVE_VOICE_BACKEND = stringPreferencesKey("live_voice_backend_pref")
        private val KEY_SAVED_HOSTS = stringPreferencesKey("saved_hosts_json")
        private val KEY_PROMPT_VAULT = stringPreferencesKey("prompt_vault_json")
        private val KEY_PROJECT_FOLDERS = stringPreferencesKey("project_folders_json")
        private val KEY_SESSION_PROJECTS = stringPreferencesKey("session_projects_json")
        private val KEY_FCM_TOKEN = stringPreferencesKey("fcm_token")
        private val KEY_OAUTH_CLIENT_ID = stringPreferencesKey("oauth_client_id")
        private val KEY_OAUTH_AUTHORIZATION_URL = stringPreferencesKey("oauth_authorization_url")
        private val KEY_OAUTH_TOKEN_URL = stringPreferencesKey("oauth_token_url")
        private val KEY_OAUTH_REDIRECT_URI = stringPreferencesKey("oauth_redirect_uri")
        private val KEY_OAUTH_SCOPES = stringPreferencesKey("oauth_scopes")
        private val KEY_CLOUDFLARE_SERVICE_TOKEN = stringPreferencesKey("cloudflare_service_token")
    }
}
