package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.autonomy.SelfHealingManager
import com.example.service.NovaAssistantService
import com.example.ui.MainScreen
import com.example.ui.NovaViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: NovaViewModel by viewModels()
    private var autoStartVoice by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        SelfHealingManager.installCrashHandler(applicationContext)

        // Configure Firebase App Check factory before UI/ViewModel access, then defer network token
        // warm-up until after the first frame draws so SurfaceSyncGroup finishes fast.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        if (intent?.getBooleanExtra(NovaAssistantService.EXTRA_START_VOICE, false) == true) {
            autoStartVoice = true
        }

        setContent {
            MainScreen(
                viewModel = viewModel,
                autoStartVoice = autoStartVoice,
                onAutoStartVoiceConsumed = { autoStartVoice = false }
            )
        }

        window.decorView.post {
            prefetchAppCheckToken(applicationContext)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
        if (intent.getBooleanExtra(NovaAssistantService.EXTRA_START_VOICE, false)) {
            autoStartVoice = true
        }
    }
}
