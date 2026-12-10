package io.github.hasid111.conduit

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import io.github.hasid111.conduit.service.ActiveChatTracker
import io.github.hasid111.conduit.service.ConduitListenerService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hasid111.conduit.data.local.ConduitPreferences
import io.github.hasid111.conduit.data.local.CrashLogStore
import io.github.hasid111.conduit.ui.screens.ConduitAppShell
import io.github.hasid111.conduit.ui.screens.ConnectionScreen
import io.github.hasid111.conduit.ui.theme.ConduitCodeTextStyle
import io.github.hasid111.conduit.ui.theme.ConduitTheme
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette

data class IncomingSharePayload(
    val id: Long = System.currentTimeMillis(),
    val text: String? = null,
    val streamUri: Uri? = null,
    val openNewChatOnly: Boolean = false,
)

class MainActivity : ComponentActivity() {

    private val incomingShareState = mutableStateOf<IncomingSharePayload?>(null)
    private val unlockedState = mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        ActiveChatTracker.isAppInForeground = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        parseIncomingIntent(intent)

        val repository = (application as ConduitApplication).repository

        setContent {
            val prefs by repository.preferences.collectAsStateWithLifecycle(
                initialValue = ConduitPreferences()
            )
            var lastCrashLog by remember { mutableStateOf(CrashLogStore.readLastCrash(this)) }
            val pendingShare by incomingShareState
            val isUnlocked by unlockedState

            LaunchedEffect(prefs.hostUrl, prefs.backgroundListenerEnabled) {
                if (!prefs.hostUrl.isNullOrBlank()) {
                    runCatching { repository.reconnectFromSaved() }
                    if (prefs.backgroundListenerEnabled) {
                        val hasNotifPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                            ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                        if (hasNotifPerm) {
                            runCatching { ConduitListenerService.start(this@MainActivity) }
                        }
                    }
                }
            }

            LaunchedEffect(prefs.appLockEnabled, isUnlocked) {
                if (prefs.appLockEnabled && !isUnlocked) {
                    promptBiometricUnlock()
                }
            }

            ConduitTheme(
                themeMode = prefs.themeMode,
                accentPreset = prefs.accentPreset,
            ) {
                val palette = LocalConduitPalette.current
                Box(modifier = Modifier.fillMaxSize()) {
                    if (prefs.hostUrl.isNullOrBlank()) {
                        ConnectionScreen(repository = repository)
                    } else {
                        ConduitAppShell(
                            repository = repository,
                            preferences = prefs,
                            incomingShare = pendingShare,
                            onConsumeIncomingShare = { incomingShareState.value = null },
                        )
                    }

                    if (prefs.appLockEnabled && !isUnlocked) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(palette.listSurface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Locked",
                                    tint = palette.accent,
                                    modifier = Modifier.size(48.dp),
                                )
                                Text(
                                    text = "Conduit is Locked",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = palette.textPrimary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = { promptBiometricUnlock() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.bubbleTop,
                                        contentColor = palette.bubbleInk,
                                    ),
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text("Unlock")
                                }
                            }
                        }
                    }
                }

                lastCrashLog?.let { crashText ->
                    AlertDialog(
                        onDismissRequest = {
                            CrashLogStore.clearLastCrash(this)
                            lastCrashLog = null
                        },
                        title = { Text("Previous Crash Log") },
                        text = {
                            Text(
                                text = crashText.take(4000),
                                style = ConduitCodeTextStyle,
                                modifier = Modifier
                                    .heightIn(max = 360.dp)
                                    .verticalScroll(rememberScrollState()),
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Conduit Crash Log", crashText))
                                    CrashLogStore.clearLastCrash(this)
                                    lastCrashLog = null
                                }
                            ) {
                                Text("Copy & Dismiss")
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    CrashLogStore.clearLastCrash(this)
                                    lastCrashLog = null
                                }
                            ) {
                                Text("Dismiss")
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseIncomingIntent(intent)
    }

    override fun onStop() {
        ActiveChatTracker.isAppInForeground = false
        super.onStop()
        // Re-lock on backgrounding so biometric prompt runs when returning
        if (!isChangingConfigurations) {
            unlockedState.value = false
        }
    }

    private fun parseIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() }
            val sharedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (sharedText != null || sharedUri != null) {
                incomingShareState.value = IncomingSharePayload(
                    text = sharedText,
                    streamUri = sharedUri,
                )
            }
        } else if (intent.getStringExtra("conduit_action") == "new_chat") {
            incomingShareState.value = IncomingSharePayload(openNewChatOnly = true)
        }
    }

    private fun promptBiometricUnlock() {
        val biometricManager = getSystemService(Context.BIOMETRIC_SERVICE) as BiometricManager
        val canAuthenticate = when {
            biometricManager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            ) == BiometricManager.BIOMETRIC_SUCCESS -> true
            else -> false
        }

        if (!canAuthenticate) {
            // No biometric hardware or no credentials enrolled: do not auto-unlock.
            // Present the lock screen and let Haz explicitly choose to bypass.
            unlockedState.value = false
            return
        }

        val prompt = BiometricPrompt.Builder(this)
            .setTitle("Unlock Conduit")
            .setSubtitle("Authenticate to access your Hermes chats")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()

        prompt.authenticate(
            CancellationSignal(),
            mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult?
                ) {
                    unlockedState.value = true
                }

                override fun onAuthenticationFailed() {
                    // Authentication failed — keep the app locked.
                    unlockedState.value = false
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    // Recoverable or permanent error — keep the app locked.
                    unlockedState.value = false
                }
            },
        )
    }
}
