package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AssistantSettings
import com.example.ui.theme.ErrorNeon
import com.example.ui.theme.LocalNeonAccent
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private data class EndpointPreset(
    val label: String,
    val url: String,
    val model: String
)

private val ENDPOINT_PRESETS = listOf(
    EndpointPreset(
        label = "OpenRouter",
        url = "https://openrouter.ai/api/v1/chat/completions",
        model = "meta-llama/llama-3.3-70b-instruct:free"
    ),
    EndpointPreset(
        label = "Groq",
        url = "https://api.groq.com/openai/v1/chat/completions",
        model = "llama-3.3-70b-versatile"
    ),
    EndpointPreset(
        label = "DeepSeek",
        url = "https://api.deepseek.com/v1/chat/completions",
        model = "deepseek-chat"
    ),
    EndpointPreset(
        label = "Ollama",
        url = "http://192.168.1.100:11434/v1/chat/completions",
        model = "llama3.2"
    )
)

@Composable
fun CustomAiEndpointCard(
    settings: AssistantSettings,
    statusMessage: String?,
    isTesting: Boolean,
    onSave: (endpoint: String, apiKey: String, model: String, enabled: Boolean, fallbackToCloud: Boolean) -> Unit,
    onTest: (endpoint: String, apiKey: String, model: String) -> Unit,
    onClear: () -> Unit,
    diagnosticsStatus: String? = null,
    isRunningDiagnostics: Boolean = false,
    onRunDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = LocalNeonAccent.current
    var endpointDraft by remember(settings.customAiEndpoint) { mutableStateOf(settings.customAiEndpoint) }
    var modelDraft by remember(settings.customAiModel) { mutableStateOf(settings.customAiModel) }
    var apiKeyDraft by remember(settings.customAiApiKey) { mutableStateOf(settings.customAiApiKey) }
    var enabledDraft by remember(settings.customAiEnabled) { mutableStateOf(settings.customAiEnabled) }
    var fallbackDraft by remember(settings.customAiFallbackToCloud) { mutableStateOf(settings.customAiFallbackToCloud) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent.primary,
        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = accent.primary,
        unfocusedLabelColor = TextSecondary
    )

    Column(modifier = modifier.fillMaxWidth().widthIn(max = 680.dp)) {
        SectionHeader(
            title = stringResource(R.string.section_custom_endpoint),
            modifier = Modifier.fillMaxWidth()
        )
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            accentBorder = if (settings.customAiEnabled && settings.customAiEndpoint.isNotBlank()) NeonEmerald else accent.secondary
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hub,
                            contentDescription = null,
                            tint = if (enabledDraft) NeonEmerald else accent.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Use My Custom Endpoint",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "Works with OpenRouter, Groq, DeepSeek, Ollama & any OpenAI-style URL",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = enabledDraft,
                        onCheckedChange = { checked ->
                            enabledDraft = checked
                            if (endpointDraft.isNotBlank()) {
                                onSave(endpointDraft, apiKeyDraft, modelDraft, checked, fallbackDraft)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianDeep,
                            checkedTrackColor = NeonEmerald,
                            uncheckedThumbColor = TextSecondary,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier.testTag("toggle_custom_endpoint_switch")
                    )
                }

                // Quick public URL presets (no keys included)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ENDPOINT_PRESETS.forEach { preset ->
                        GlassPill(
                            selected = endpointDraft.contains(preset.url.substringBefore("/v1"), ignoreCase = true),
                            accentColor = accent.primary,
                            onClick = {
                                endpointDraft = preset.url
                                modelDraft = preset.model
                            }
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = endpointDraft,
                    onValueChange = { endpointDraft = it },
                    label = { Text("Endpoint URL (https://.../v1/chat/completions)") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Link, contentDescription = null, tint = accent.primary)
                    },
                    trailingIcon = {
                        if (endpointDraft.isNotBlank() || apiKeyDraft.isNotBlank() || modelDraft.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    endpointDraft = ""
                                    modelDraft = ""
                                    apiKeyDraft = ""
                                    enabledDraft = false
                                    onClear()
                                },
                                modifier = Modifier.testTag("clear_custom_endpoint_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_clear_endpoint),
                                    tint = TextSecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_endpoint_url_input")
                )

                OutlinedTextField(
                    value = modelDraft,
                    onValueChange = { modelDraft = it },
                    label = { Text("Model Name (optional for some servers)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_endpoint_model_input")
                )

                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text("API Key (optional · stored privately on phone)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_endpoint_key_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Auto-Fallback to Built-in Engine",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "If your endpoint is busy/down, switch back automatically",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = fallbackDraft,
                        onCheckedChange = { checked ->
                            fallbackDraft = checked
                            if (endpointDraft.isNotBlank()) {
                                onSave(endpointDraft, apiKeyDraft, modelDraft, enabledDraft, checked)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianDeep,
                            checkedTrackColor = accent.primary,
                            uncheckedThumbColor = TextSecondary,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.12f)
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            val shouldEnable = endpointDraft.isNotBlank()
                            enabledDraft = shouldEnable
                            onSave(endpointDraft, apiKeyDraft, modelDraft, shouldEnable, fallbackDraft)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent.primary,
                            contentColor = ObsidianDeep
                        ),
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_custom_endpoint_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Save & Use", style = MaterialTheme.typography.labelLarge)
                    }

                    GlassPill(
                        selected = isTesting,
                        accentColor = NeonEmerald,
                        onClick = {
                            if (!isTesting) {
                                onTest(endpointDraft, apiKeyDraft, modelDraft)
                            }
                        },
                        modifier = Modifier.testTag("test_custom_endpoint_button")
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = NeonEmerald
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.NetworkCheck,
                                contentDescription = stringResource(R.string.cd_test_endpoint),
                                tint = NeonEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = if (isTesting) "Testing…" else "Test Link",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                }

                if (!statusMessage.isNullOrBlank()) {
                    val isErr = statusMessage.contains("invalid", ignoreCase = true) ||
                        statusMessage.contains("failed", ignoreCase = true) ||
                        statusMessage.contains("error", ignoreCase = true) ||
                        statusMessage.contains("galat", ignoreCase = true) ||
                        statusMessage.contains("limit", ignoreCase = true)
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isErr) ErrorNeon else NeonEmerald
                    )
                }

                // Built-in App Check + Cloud Speed Diagnostic Check
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Built-in Cloud Check",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    GlassPill(
                        selected = isRunningDiagnostics,
                        accentColor = accent.secondary,
                        onClick = { if (!isRunningDiagnostics) onRunDiagnostics() },
                        modifier = Modifier.testTag("run_speed_diagnostics_button")
                    ) {
                        if (isRunningDiagnostics) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = accent.secondary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.NetworkCheck,
                                contentDescription = "Check built-in cloud speed",
                                tint = accent.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = if (isRunningDiagnostics) "Checking…" else "Speed Check",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary
                        )
                    }
                }
                if (!diagnosticsStatus.isNullOrBlank()) {
                    val hasFail = diagnosticsStatus.contains("ERROR", ignoreCase = true) ||
                        diagnosticsStatus.contains("FAIL", ignoreCase = true) ||
                        diagnosticsStatus.contains("missing", ignoreCase = true)
                    Text(
                        text = diagnosticsStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasFail) ErrorNeon else NeonEmerald
                    )
                }
            }
        }
    }
}
