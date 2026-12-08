package io.github.hasid111.conduit

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = (application as ConduitApplication).repository

        setContent {
            val prefs by repository.preferences.collectAsStateWithLifecycle(
                initialValue = ConduitPreferences()
            )
            var lastCrashLog by remember { mutableStateOf(CrashLogStore.readLastCrash(this)) }

            LaunchedEffect(prefs.hostUrl) {
                if (!prefs.hostUrl.isNullOrBlank()) {
                    runCatching { repository.reconnectFromSaved() }
                }
            }

            ConduitTheme(
                themeMode = prefs.themeMode,
                accentPreset = prefs.accentPreset,
            ) {
                if (prefs.hostUrl.isNullOrBlank()) {
                    ConnectionScreen(repository = repository)
                } else {
                    ConduitAppShell(
                        repository = repository,
                        preferences = prefs,
                    )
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
}
