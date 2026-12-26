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
import com.example.service.NovaAssistantService
import com.example.ui.MainScreen
import com.example.ui.NovaViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: NovaViewModel by viewModels()
    private var autoStartVoice by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModel operations
        configureAppCheck(this, intent)
        prefetchAppCheckToken(this)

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
