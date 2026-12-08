package io.github.hasid111.conduit.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.hasid111.conduit.data.network.HermesAuthMode
import io.github.hasid111.conduit.data.network.HermesConnectionConfig
import io.github.hasid111.conduit.data.network.HermesProbeResult
import io.github.hasid111.conduit.data.network.HermesUrlNormalizer
import io.github.hasid111.conduit.data.repository.ConduitRepository
import io.github.hasid111.conduit.ui.components.LivingCanvas
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlinx.coroutines.launch

@Composable
fun ConnectionScreen(
    repository: ConduitRepository,
) {
    val palette = LocalConduitPalette.current
    val scope = rememberCoroutineScope()

    var rawUrl by remember { mutableStateOf("") }
    var probeResult by remember { mutableStateOf<HermesProbeResult?>(null) }
    var selectedMode by remember { mutableStateOf(HermesAuthMode.Open) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var sessionToken by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LivingCanvas {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ConduitRadii.Card))
                    .background(palette.glassStrong)
                    .border(1.dp, palette.lineStrong, RoundedCornerShape(ConduitRadii.Card))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Connect to Hermes",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Enter your Hermes dashboard address over Tailscale or LAN (default port 9119).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }

                OutlinedTextField(
                    value = rawUrl,
                    onValueChange = {
                        rawUrl = it
                        errorMessage = null
                    },
                    label = { Text("Hermes dashboard URL") },
                    placeholder = { Text("192.168.1.20:9119 or hermes.tailnet.ts.net:9119") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isBusy = true
                                errorMessage = null
                                runCatching { repository.probeHost(rawUrl) }
                                    .onSuccess { result ->
                                        probeResult = result
                                        selectedMode = result.supportedModes.firstOrNull() ?: HermesAuthMode.Open
                                    }
                                    .onFailure { err ->
                                        errorMessage = err.message ?: "Could not reach Hermes dashboard."
                                    }
                                isBusy = false
                            }
                        },
                        enabled = rawUrl.isNotBlank() && !isBusy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Check Host")
                    }
                }

                probeResult?.let { result ->
                    Text(
                        text = buildString {
                            append("Detected Hermes ")
                            append(result.version ?: "dashboard")
                            append(if (result.authRequired) " · Sign-in required" else " · Open dashboard")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.success,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    HermesAuthMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = {
                                Text(
                                    when (mode) {
                                        HermesAuthMode.Open -> "No Auth"
                                        HermesAuthMode.Password -> "Password"
                                        HermesAuthMode.Token -> "Token"
                                    }
                                )
                            },
                        )
                    }
                }

                when (selectedMode) {
                    HermesAuthMode.Open -> {
                        Text(
                            text = "Connects directly using the dashboard's open session token.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary,
                        )
                    }

                    HermesAuthMode.Password -> {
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
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    HermesAuthMode.Token -> {
                        OutlinedTextField(
                            value = sessionToken,
                            onValueChange = { sessionToken = it },
                            label = { Text("Session token") },
                            placeholder = { Text("HERMES_DASHBOARD_SESSION_TOKEN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.danger,
                    )
                }

                Spacer(Modifier.height(4.dp))

                Button(
                    onClick = {
                        scope.launch {
                            isBusy = true
                            errorMessage = null
                            runCatching {
                                val normalized = HermesUrlNormalizer.normalizeBaseUrl(rawUrl)
                                repository.connectAndSave(
                                    HermesConnectionConfig(
                                        baseUrl = normalized,
                                        authMode = selectedMode,
                                        token = sessionToken.takeIf { selectedMode == HermesAuthMode.Token },
                                        username = username.takeIf { selectedMode == HermesAuthMode.Password },
                                        password = password.takeIf { selectedMode == HermesAuthMode.Password },
                                    )
                                )
                            }.onFailure { err ->
                                errorMessage = err.message ?: "Failed to connect to Hermes."
                            }
                            isBusy = false
                        }
                    },
                    enabled = rawUrl.isNotBlank() && !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.bubbleTop,
                        contentColor = palette.bubbleInk,
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = palette.bubbleInk,
                        )
                    } else {
                        Text("Connect")
                    }
                }
            }
        }
    }
}
