package com.nexora.learning

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.core.datastore.UserPreferences
import com.nexora.learning.core.designsystem.NexoraAppTheme
import com.nexora.learning.ui.navigation.NexoraApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as NexoraApplication).container
        setContent {
            val prefs by container.preferences.preferences.collectAsStateWithLifecycle(
                initialValue = UserPreferences(),
            )
            NexoraAppTheme(themeMode = prefs.themeMode) {
                NexoraApp(container = container, prefs = prefs)
            }
        }
    }
}
