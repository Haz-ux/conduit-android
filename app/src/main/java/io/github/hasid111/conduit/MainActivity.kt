package io.github.hasid111.conduit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hasid111.conduit.data.local.ConduitPreferences
import io.github.hasid111.conduit.ui.screens.ConduitAppShell
import io.github.hasid111.conduit.ui.screens.ConnectionScreen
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

            LaunchedEffect(prefs.hostUrl) {
                if (!prefs.hostUrl.isNullOrBlank()) {
                    repository.reconnectFromSaved()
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
            }
        }
    }
}
