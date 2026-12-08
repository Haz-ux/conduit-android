package io.github.hasid111.conduit.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.hasid111.conduit.data.local.ConduitPreferences
import io.github.hasid111.conduit.data.network.GatewayConnectionState
import io.github.hasid111.conduit.service.ConduitListenerService
import io.github.hasid111.conduit.ui.components.ConnectionStatusPill
import io.github.hasid111.conduit.ui.theme.ConduitAccentPreset
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import io.github.hasid111.conduit.ui.theme.ThemeMode

@Composable
fun SettingsPane(
    preferences: ConduitPreferences,
    connectionState: GatewayConnectionState,
    onToggleBackgroundListener: (Boolean) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAccentPreset: (ConduitAccentPreset) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val context = LocalContext.current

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

        // Connection card
        SettingsCard(title = "Hermes Connection") {
            ConnectionStatusPill(state = connectionState)
            Text(
                text = preferences.hostUrl ?: "Not connected",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
            )
            Text(
                text = "Auth mode: ${preferences.authMode.wireName}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
            )
            OutlinedButton(
                onClick = {
                    ConduitListenerService.stop(context)
                    onDisconnect()
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.danger),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text("Disconnect & Forget Host")
            }
        }

        // Background notifications card
        SettingsCard(title = "Background Notifications") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Live WebSocket Listener",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Instant alerts for approvals & finished replies over Tailscale/LAN with no cloud relay.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary,
                    )
                }
                Switch(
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
            }
        }

        // Appearance card
        SettingsCard(title = "Appearance") {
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
        }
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
