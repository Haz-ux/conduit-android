package io.github.hasid111.conduit.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.hasid111.conduit.BuildConfig
import io.github.hasid111.conduit.data.local.ConduitPreferences
import io.github.hasid111.conduit.data.local.SavedHostProfile
import io.github.hasid111.conduit.data.network.GatewayConnectionState
import io.github.hasid111.conduit.data.network.HermesAuthMode
import io.github.hasid111.conduit.data.network.HermesConnectionConfig
import io.github.hasid111.conduit.data.network.HermesUrlNormalizer
import io.github.hasid111.conduit.data.network.HostDiagnostics
import io.github.hasid111.conduit.data.network.PluginCapabilitiesState
import io.github.hasid111.conduit.data.network.PluginUpdateUiState
import io.github.hasid111.conduit.service.ConduitListenerService
import io.github.hasid111.conduit.ui.components.ConnectionStatusPill
import io.github.hasid111.conduit.ui.theme.ConduitAccentPreset
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import io.github.hasid111.conduit.ui.theme.ThemeMode
import kotlinx.coroutines.launch

private val TEXT_SCALE_OPTIONS = listOf(
    0.85f to "Compact",
    0.925f to "Small",
    1.0f to "Default",
    1.125f to "Large",
    1.25f to "XL",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsPane(
    preferences: ConduitPreferences,
    connectionState: GatewayConnectionState,
    diagnostics: HostDiagnostics,
    pluginCapabilities: PluginCapabilitiesState = PluginCapabilitiesState(),
    pluginUpdateState: PluginUpdateUiState = PluginUpdateUiState.Idle,
    cachedSessionsCount: Int,
    cachedBotsCount: Int,
    onToggleBackgroundListener: (Boolean) -> Unit,
    onToggleNotifyInbox: (Boolean) -> Unit = {},
    onToggleAppLock: (Boolean) -> Unit = {},
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAccentPreset: (ConduitAccentPreset) -> Unit,
    onSelectChatTextScale: (Float) -> Unit,
    onToggleAutoExpandThinking: (Boolean) -> Unit,
    onToggleAutoExpandTools: (Boolean) -> Unit = {},
    onSelectReadAloudSpeed: (Float) -> Unit = {},
    onSelectLiveVoiceBackend: (String) -> Unit = {},
    onSaveCloudflareServiceToken: (String?) -> Unit = {},
    onReconnectNow: () -> Unit,
    onSwitchHost: (SavedHostProfile) -> Unit = {},
    onAddHost: (config: HermesConnectionConfig, label: String, headers: Map<String, String>) -> Unit = { _, _, _ -> },
    onRemoveHost: (String) -> Unit = {},
    onRefreshPluginCapabilities: () -> Unit = {},
    onRunPluginUpdate: (acceptScan: Boolean) -> Unit = {},
    onClearLocalCache: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onToggleBackgroundListener(true)
            ConduitListenerService.start(context)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.listSurface)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary,
        )

        statusNotice?.let { notice ->
            Text(
                text = notice,
                style = MaterialTheme.typography.bodySmall,
                color = palette.success,
            )
        }

        // 1. Connection & Host Diagnostics
        SettingsCard(title = "Hermes Connection & Host") {
            ConnectionStatusPill(state = connectionState)
            SettingsInfoRow("Host URL", preferences.hostUrl ?: "Not connected")
            SettingsInfoRow("Auth Mode", preferences.authMode.wireName)
            SettingsInfoRow("Hermes Version", diagnostics.hermesVersion ?: "Unknown")
            SettingsInfoRow(
                "Gateway Mode",
                if (diagnostics.sessionAuthority) "Canonical Session Authority" else "Classic Dashboard",
            )
            SettingsInfoRow(
                "Conduit Plugin",
                if (diagnostics.pluginInstalled) {
                    "Installed (${diagnostics.pluginVersion ?: "active"})"
                } else {
                    "Not detected"
                },
            )
            SettingsInfoRow(
                "Group Rooms",
                if (diagnostics.groupsSupported) "Supported" else "Unavailable on host",
            )

            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onReconnectNow()
                        statusNotice = "Reconnecting to Hermes…"
                    },
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text("Reconnect Now")
                }
                OutlinedButton(
                    onClick = {
                        ConduitListenerService.stop(context)
                        onDisconnect()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.danger),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text("Disconnect & Forget")
                }
            }
        }

        // 2. Background Notifications
        SettingsCard(title = "Background Notifications") {
            SettingsToggleRow(
                title = "Live WebSocket Listener",
                subtitle = "Runs a direct Tailscale/LAN foreground service for instant approvals & reply alerts with zero cloud relay.",
                checked = preferences.backgroundListenerEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onToggleBackgroundListener(true)
                            ConduitListenerService.start(context)
                        }
                    } else {
                        onToggleBackgroundListener(false)
                        ConduitListenerService.stop(context)
                    }
                },
            )
            HorizontalDivider(color = palette.line)
            SettingsToggleRow(
                title = "Inbox & Scheduled Job Alerts",
                subtitle = if (preferences.backgroundListenerEnabled) {
                    "Notify when scheduled jobs deliver new items to your Inbox across all agents."
                } else {
                    "Turn on Live WebSocket Listener above to receive Android alerts for Inbox deliveries."
                },
                checked = preferences.notifyInboxDeliveries,
                onCheckedChange = onToggleNotifyInbox,
            )
            HorizontalDivider(color = palette.line)
            SettingsToggleRow(
                title = "Biometric App Lock",
                subtitle = "Require fingerprint, face unlock, or device PIN when opening Conduit.",
                checked = preferences.appLockEnabled,
                onCheckedChange = onToggleAppLock,
            )
            OutlinedButton(
                onClick = {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                    val notif = androidx.core.app.NotificationCompat.Builder(
                        context,
                        io.github.hasid111.conduit.ConduitApplication.CHANNEL_REPLIES,
                    )
                        .setSmallIcon(io.github.hasid111.conduit.R.drawable.ic_launcher_monochrome)
                        .setContentTitle("Conduit Test Alert")
                        .setContentText("Chat & Inbox notifications are working!")
                        .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true)
                        .build()
                    runCatching { nm.notify("test-alert", 9999, notif) }
                    statusNotice = "Test notification sent."
                },
                shape = RoundedCornerShape(999.dp),
            ) {
                Text("Send Test Notification")
            }
        }

        // 2b. Cloudflare Access Service Token
        SettingsCard(title = "Cloudflare Access") {
            var cfToken by remember {
                mutableStateOf(preferences.cloudflareServiceToken.orEmpty())
            }
            OutlinedTextField(
                value = cfToken,
                onValueChange = { new ->
                    cfToken = new
                    scope.launch { onSaveCloudflareServiceToken(new.takeIf { it.isNotBlank() }) }
                },
                label = { Text("Service Token") },
                placeholder = { Text("Enter Cloudflare service token (plain text)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "Applied as CF-Access-Client-Id header on all outbound Hermes connections.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
            )
        }

        // 3. Appearance & Typography
        SettingsCard(title = "Appearance & Typography") {
            Text(
                text = "Theme",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = preferences.themeMode == mode,
                        onClick = { onSelectThemeMode(mode) },
                        label = { Text(mode.name) },
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = "Conduit Accent",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConduitAccentPreset.entries.forEach { preset ->
                    val swatchColor = if (palette.isDark) preset.darkAccent else preset.lightAccent
                    val selected = preferences.accentPreset == preset
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) palette.textPrimary else palette.lineStrong,
                                shape = CircleShape,
                            )
                            .clickable { onSelectAccentPreset(preset) },
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = "Chat Text Size",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TEXT_SCALE_OPTIONS.forEach { (scale, label) ->
                    val isSelected = kotlin.math.abs(preferences.chatTextScale - scale) < 0.02f
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectChatTextScale(scale) },
                        label = { Text(label) },
                    )
                }
            }
        }

        // 4. Chat Behavior
        SettingsCard(title = "Chat Display Behavior") {
            SettingsToggleRow(
                title = "Auto-expand Thinking",
                subtitle = "Show reasoning blocks expanded by default instead of collapsed.",
                checked = preferences.autoExpandThinking,
                onCheckedChange = onToggleAutoExpandThinking,
            )
            HorizontalDivider(color = palette.line)
            SettingsToggleRow(
                title = "Auto-expand Tool Calls",
                subtitle = "Automatically expand tool output boxes inside chat transcripts.",
                checked = preferences.autoExpandTools,
                onCheckedChange = onToggleAutoExpandTools,
            )
        }

        // 4b. Voice & Live Calls
        SettingsCard(title = "Voice & Live Calls") {
            Text(
                text = "Read Aloud Speed",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(1.0f to "1.0×", 1.25f to "1.25×", 1.5f to "1.5×", 1.75f to "1.75×", 2.0f to "2.0×")
                    .forEach { (speed, label) ->
                        val isSelected = kotlin.math.abs(preferences.readAloudSpeed - speed) < 0.05f
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectReadAloudSpeed(speed) },
                            label = { Text(label) },
                        )
                    }
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = "Live Voice Backend",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            Text(
                text = "Auto prefers Gemini Live when configured, then Local Live (host 24 kHz PCM), then Classic voice.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "auto" to "Auto",
                    "gemini" to "Gemini Live",
                    "local" to "Local Live",
                    "classic" to "Classic",
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = preferences.liveVoiceBackendPref.equals(key, ignoreCase = true),
                        onClick = { onSelectLiveVoiceBackend(key) },
                        label = { Text(label) },
                    )
                }
            }
        }

        // 5. Local Storage & Cache
        SettingsCard(title = "Local Storage & Cache") {
            SettingsInfoRow("Cached Chats", cachedSessionsCount.toString())
            SettingsInfoRow("Cached Bots", cachedBotsCount.toString())
            OutlinedButton(
                onClick = {
                    onClearLocalCache()
                    statusNotice = "Local cache cleared and refreshed from Hermes."
                },
                shape = RoundedCornerShape(999.dp),
            ) {
                Text("Clear Local Cache")
            }
        }

        // 6. Multi-Host Switching, Proxy Headers & Pairing
        var showAddHostDialog by remember { mutableStateOf(false) }
        SettingsCard(title = "Saved Hermes Hosts & Pairing") {
            if (preferences.savedHosts.isEmpty()) {
                Text(
                    text = "Add multiple Hermes machines (LAN, Tailscale, or Cloudflare Access) to switch with one tap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                )
            } else {
                preferences.savedHosts.forEach { host ->
                    val isCurrent = host.baseUrl.equals(preferences.hostUrl, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isCurrent) palette.accentContainer else palette.glassSurface)
                            .border(
                                width = 1.dp,
                                color = if (isCurrent) palette.accentBorder else palette.line,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable(enabled = !isCurrent) {
                                onSwitchHost(host)
                                statusNotice = "Switched to ${host.label}."
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = host.label + if (isCurrent) " (Active)" else "",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isCurrent) palette.accent else palette.textPrimary,
                            )
                            Text(
                                text = host.baseUrl + if (host.customHeaders.isNotEmpty()) " · ${host.customHeaders.size} header(s)" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textTertiary,
                            )
                        }
                        if (!isCurrent) {
                            TextButton(onClick = { onRemoveHost(host.id) }) {
                                Text("Remove", color = palette.danger)
                            }
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = { showAddHostDialog = true },
                    shape = RoundedCornerShape(999.dp),
                ) { Text("Add Host / Headers") }

                OutlinedButton(
                    onClick = {
                        runCatching {
                            val scanner = com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(context)
                            scanner.startScan()
                                .addOnSuccessListener { barcode ->
                                    val raw = barcode.rawValue?.trim().orEmpty()
                                    if (raw.isNotBlank()) {
                                        val parsedUrl = if (raw.startsWith("conduit://pair", ignoreCase = true)) {
                                            android.net.Uri.parse(raw).getQueryParameter("url").orEmpty()
                                        } else raw
                                        val normalized = runCatching { HermesUrlNormalizer.normalizeBaseUrl(parsedUrl) }.getOrNull()
                                        if (!normalized.isNullOrBlank()) {
                                            val cfg = HermesConnectionConfig(
                                                baseUrl = normalized,
                                                authMode = HermesAuthMode.Open,
                                            )
                                            onAddHost(
                                                cfg,
                                                normalized.removePrefix("https://").removePrefix("http://").substringBefore('/'),
                                                emptyMap(),
                                            )
                                            statusNotice = "Paired with $normalized via QR."
                                        } else {
                                            statusNotice = "QR did not contain a valid Hermes URL."
                                        }
                                    }
                                }
                                .addOnFailureListener { err ->
                                    statusNotice = "QR scanner unavailable: ${err.message}"
                                }
                        }.onFailure { err ->
                            statusNotice = "QR scanner unavailable: ${err.message}"
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                ) { Text("Scan QR") }

                OutlinedButton(
                    onClick = {
                        val url = preferences.hostUrl.orEmpty()
                        val pairLink = "conduit://pair?url=${android.net.Uri.encode(url)}&mode=${preferences.authMode.wireName}"
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Conduit Pairing Link", pairLink))
                        statusNotice = "Pairing link copied to clipboard."
                    },
                    shape = RoundedCornerShape(999.dp),
                ) { Text("Copy Pair Link") }
            }
        }

        if (showAddHostDialog) {
            var label by remember { mutableStateOf("") }
            var rawUrl by remember { mutableStateOf("") }
            var authMode by remember { mutableStateOf(HermesAuthMode.Open) }
            var token by remember { mutableStateOf("") }
            var username by remember { mutableStateOf("") }
            var password by remember { mutableStateOf("") }
            var headersText by remember { mutableStateOf("") }

            AlertDialog(
                onDismissRequest = { showAddHostDialog = false },
                title = { Text("Add Hermes Host") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = { Text("Label (e.g. Home Mac, Cloud VPS)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = rawUrl,
                            onValueChange = { rawUrl = it },
                            label = { Text("Host URL or conduit://pair link") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HermesAuthMode.entries.forEach { m ->
                                FilterChip(
                                    selected = authMode == m,
                                    onClick = { authMode = m },
                                    label = { Text(m.name) },
                                )
                            }
                        }
                        if (authMode == HermesAuthMode.Token) {
                            OutlinedTextField(
                                value = token,
                                onValueChange = { token = it },
                                label = { Text("Session Token") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else if (authMode == HermesAuthMode.Password) {
                            OutlinedTextField(
                                value = username,
                                onValueChange = { username = it },
                                label = { Text("Username") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Password") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        OutlinedTextField(
                            value = headersText,
                            onValueChange = { headersText = it },
                            label = { Text("Proxy / Cloudflare Access Headers (Key: Value per line)") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = rawUrl.isNotBlank(),
                        onClick = {
                            val trimmed = rawUrl.trim()
                            val parsedUrl = if (trimmed.startsWith("conduit://pair", ignoreCase = true)) {
                                android.net.Uri.parse(trimmed).getQueryParameter("url").orEmpty()
                            } else trimmed
                            val normalized = runCatching { HermesUrlNormalizer.normalizeBaseUrl(parsedUrl) }.getOrNull()
                            if (!normalized.isNullOrBlank()) {
                                val headers = headersText.lines()
                                    .mapNotNull { line ->
                                        val idx = line.indexOf(':')
                                        if (idx <= 0) null
                                        else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
                                    }
                                    .filter { it.first.isNotEmpty() && it.second.isNotEmpty() }
                                    .toMap()
                                val cfg = HermesConnectionConfig(
                                    baseUrl = normalized,
                                    authMode = authMode,
                                    token = token.takeIf { it.isNotBlank() },
                                    username = username.takeIf { it.isNotBlank() },
                                    password = password.takeIf { it.isNotBlank() },
                                )
                                onAddHost(cfg, label.ifBlank { normalized.removePrefix("https://").removePrefix("http://") }, headers)
                                showAddHostDialog = false
                            }
                        },
                    ) { Text("Connect & Save") }
                },
                dismissButton = {
                    TextButton(onClick = { showAddHostDialog = false }) { Text("Cancel") }
                },
            )
        }

        // 7. Conduit Plugin & 1-Tap Updater
        SettingsCard(title = "Conduit Plugin") {
            val verText = when (pluginCapabilities.state) {
                "reported" -> pluginCapabilities.loadedVersion ?: pluginCapabilities.version ?: "Installed"
                "missing" -> "Not installed"
                else -> "Unknown"
            }
            SettingsInfoRow("Plugin Status", verText)
            if (pluginCapabilities.restartNeeded) {
                Text(
                    text = "Dashboard restart required to load the updated plugin version (${pluginCapabilities.version ?: "new"}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.warning,
                )
            }
            if (pluginCapabilities.managedBy != null) {
                SettingsInfoRow("Managed By", pluginCapabilities.managedBy)
            }
            if (pluginCapabilities.degraded.isNotEmpty()) {
                Text(
                    text = "Degraded: ${pluginCapabilities.degraded.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.warning,
                )
            }

            when (val u = pluginUpdateState) {
                is PluginUpdateUiState.Updating -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accent)
                        Text(u.label, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                    }
                }
                is PluginUpdateUiState.Updated -> {
                    Text(
                        text = "Updated Conduit plugin${u.version?.let { " to $it" } ?: ""}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.success,
                    )
                }
                is PluginUpdateUiState.NeedsRestart -> {
                    Text(
                        text = u.detail ?: "Update installed. Restart your Hermes dashboard to finish loading.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.warning,
                    )
                }
                is PluginUpdateUiState.ScanHeld -> {
                    Text(
                        text = "Install scan flagged ${u.findings.size} caution finding(s): ${u.findings.take(2).joinToString("; ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.warning,
                    )
                    OutlinedButton(
                        onClick = { onRunPluginUpdate(true) },
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text("Update Anyway")
                    }
                }
                is PluginUpdateUiState.Failed -> {
                    Text(
                        text = u.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.danger,
                    )
                }
                PluginUpdateUiState.Idle -> Unit
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pluginCapabilities.canSelfUpdate) {
                    Button(
                        onClick = { onRunPluginUpdate(false) },
                        enabled = pluginUpdateState !is PluginUpdateUiState.Updating,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.bubbleTop,
                            contentColor = palette.bubbleInk,
                        ),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text("Update Plugin")
                    }
                }
                OutlinedButton(
                    onClick = onRefreshPluginCapabilities,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text("Check Status")
                }
            }
        }

        // 7. About & Diagnostics
        SettingsCard(title = "About Conduit Android") {
            SettingsInfoRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            SettingsInfoRow("Package", BuildConfig.APPLICATION_ID)
            SettingsInfoRow("Android SDK", "API ${Build.VERSION.SDK_INT} (Android ${Build.VERSION.RELEASE})")
            Text(
                text = "Unofficial community Android client (MIT License), inspired by and protocol-compatible with Hermes Conduit by kaishi00.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
            )
            OutlinedButton(
                onClick = {
                    val summary = buildString {
                        appendLine("Conduit Android ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                        appendLine("Host: ${preferences.hostUrl ?: "none"} (${preferences.authMode.wireName})")
                        appendLine("Connection: $connectionState")
                        appendLine("Hermes: ${diagnostics.hermesVersion ?: "unknown"} · Authority=${diagnostics.sessionAuthority}")
                        appendLine("Plugin: ${diagnostics.pluginInstalled} (${diagnostics.pluginVersion ?: "n/a"}) · Groups=${diagnostics.groupsSupported}")
                    }
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Conduit Diagnostics", summary))
                    statusNotice = "Diagnostics copied to clipboard."
                },
                shape = RoundedCornerShape(999.dp),
            ) {
                Text("Copy Diagnostics")
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsInfoRow(
    label: String,
    value: String,
) {
    val palette = LocalConduitPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textPrimary,
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalConduitPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val palette = LocalConduitPalette.current
    val shape = RoundedCornerShape(ConduitRadii.Card)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardSurface)
            .border(1.dp, palette.line, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
        )
        content()
    }
}
