package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.autonomy.AutoHealReport
import com.example.data.autonomy.OtaReleaseInfo
import com.example.data.autonomy.SelfHealingManager
import com.example.data.model.AssistantSettings
import com.example.data.model.AvatarState
import com.example.data.model.HologramStyle
import com.example.data.model.LanguageMode
import com.example.data.model.NeonAccent
import com.example.data.model.PersonaStyle
import com.example.data.model.VoiceEngineMode
import com.example.data.model.VoiceOption
import com.example.data.model.VoicePreset
import com.example.ui.components.CustomAiEndpointCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.HologramAvatar
import com.example.ui.components.SectionHeader
import com.example.ui.components.SelfEvolutionCard
import com.example.ui.theme.ErrorNeon
import com.example.ui.theme.LocalNeonAccent
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CustomizeScreen(
    settings: AssistantSettings,
    avatarState: AvatarState,
    audioAmplitude: Float,
    availableVoices: List<VoiceOption>,
    isRecordingVoice: Boolean,
    customVoiceStatus: String?,
    onUpdateSettings: ((AssistantSettings) -> AssistantSettings) -> Unit,
    onApplyVoicePreset: (VoicePreset) -> Unit,
    onApplyCustomVoiceLink: (link: String, apiUrl: String, apiKey: String) -> Unit,
    onPickAudioFile: () -> Unit,
    onToggleRecordVoice: () -> Unit,
    onPreviewClip: () -> Unit,
    onClearCustomVoice: () -> Unit,
    onToggleBackgroundService: (Boolean) -> Unit,
    onTestVoice: () -> Unit,
    customAiStatus: String? = null,
    isTestingCustomAi: Boolean = false,
    onSaveCustomAiEndpoint: (endpoint: String, apiKey: String, model: String, enabled: Boolean, fallbackToCloud: Boolean) -> Unit = { _, _, _, _, _ -> },
    onTestCustomAiEndpoint: (endpoint: String, apiKey: String, model: String) -> Unit = { _, _, _ -> },
    onClearCustomAiEndpoint: () -> Unit = {},
    diagnosticsStatus: String? = null,
    isRunningDiagnostics: Boolean = false,
    onRunDiagnostics: () -> Unit = {},
    lastCrash: Pair<String, String>? = null,
    recentIssues: List<String> = emptyList(),
    autoHealReport: AutoHealReport? = null,
    isAutoHealing: Boolean = false,
    githubRepoSlug: String = SelfHealingManager.DEFAULT_GITHUB_REPO,
    otaRelease: OtaReleaseInfo? = null,
    otaError: String? = null,
    isCheckingOta: Boolean = false,
    onRunAutoHeal: () -> Unit = {},
    onDiagnoseCrashInStudio: () -> Unit = {},
    onDismissCrash: () -> Unit = {},
    onClearIssues: () -> Unit = {},
    onCheckOtaUpgrade: (String) -> Unit = {},
    onOpenOtaUrl: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = LocalNeonAccent.current
    var nameDraft by remember(settings.assistantName) { mutableStateOf(settings.assistantName) }
    var titleDraft by remember(settings.userTitle) { mutableStateOf(settings.userTitle) }
    var voiceLinkDraft by remember(settings.customVoiceLink) { mutableStateOf(settings.customVoiceLink) }
    var apiUrlDraft by remember(settings.customVoiceApiUrl) { mutableStateOf(settings.customVoiceApiUrl) }
    var apiKeyDraft by remember(settings.customVoiceApiKey) { mutableStateOf(settings.customVoiceApiKey) }
    var showAdvancedApi by remember { mutableStateOf(settings.customVoiceApiUrl.isNotBlank() || settings.customVoiceApiKey.isNotBlank()) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent.primary,
        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = accent.primary,
        unfocusedLabelColor = TextSecondary
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                Text(
                    text = "Studio Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Custom name, voice link / my voice, hologram & neon theme",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Live Hologram & Voice Preview Card
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                highlighted = true
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    HologramAvatar(
                        state = avatarState,
                        style = settings.hologramStyle,
                        audioAmplitude = audioAmplitude,
                        onClick = onTestVoice,
                        modifier = Modifier.size(104.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = settings.assistantName,
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "${settings.voiceEngineMode.displayName} · ${settings.languageMode.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        GlassPill(
                            selected = true,
                            accentColor = NeonEmerald,
                            onClick = onTestVoice,
                            modifier = Modifier.testTag("test_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_test_voice),
                                tint = NeonEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Test Voice",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // Custom API Endpoint Studio (OpenRouter / Groq / DeepSeek / Ollama / Self-hosted)
        item {
            CustomAiEndpointCard(
                settings = settings,
                statusMessage = customAiStatus,
                isTesting = isTestingCustomAi,
                onSave = onSaveCustomAiEndpoint,
                onTest = onTestCustomAiEndpoint,
                onClear = onClearCustomAiEndpoint,
                diagnosticsStatus = diagnosticsStatus,
                isRunningDiagnostics = isRunningDiagnostics,
                onRunDiagnostics = onRunDiagnostics
            )
        }

        // Autonomous Self-Heal, Crash Studio Patcher & OTA APK Upgrade
        item {
            SelfEvolutionCard(
                lastCrash = lastCrash,
                recentIssues = recentIssues,
                autoHealReport = autoHealReport,
                isAutoHealing = isAutoHealing,
                githubRepoSlug = githubRepoSlug,
                otaRelease = otaRelease,
                otaError = otaError,
                isCheckingOta = isCheckingOta,
                onRunAutoHeal = onRunAutoHeal,
                onDiagnoseCrashInStudio = onDiagnoseCrashInStudio,
                onDismissCrash = onDismissCrash,
                onClearIssues = onClearIssues,
                onCheckOtaUpgrade = onCheckOtaUpgrade,
                onOpenOtaUrl = onOpenOtaUrl
            )
        }

        // MY VOICE & CUSTOM VOICE LINK STUDIO
        item {
            SectionHeader(
                title = "Apna Voice / Voice Link Studio",
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            )
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                accentBorder = if (settings.voiceEngineMode != VoiceEngineMode.SYSTEM_TTS) NeonEmerald else accent.primary
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Engine Mode Pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoiceEngineMode.entries.forEach { mode ->
                            GlassPill(
                                selected = settings.voiceEngineMode == mode,
                                accentColor = if (mode == VoiceEngineMode.SYSTEM_TTS) accent.primary else NeonEmerald,
                                onClick = { onUpdateSettings { it.copy(voiceEngineMode = mode) } }
                            ) {
                                Text(
                                    text = mode.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (settings.voiceEngineMode == mode) TextPrimary else TextSecondary
                                )
                            }
                        }
                    }

                    // Voice Link / Audio URL / Voice ID Input
                    OutlinedTextField(
                        value = voiceLinkDraft,
                        onValueChange = { voiceLinkDraft = it },
                        label = { Text("Paste Voice Link, Audio URL (.mp3/.wav) or Voice ID") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = accent.primary)
                        },
                        trailingIcon = {
                            if (voiceLinkDraft.isNotBlank() || settings.customGreetingUri.isNotBlank()) {
                                IconButton(onClick = {
                                    voiceLinkDraft = ""
                                    apiUrlDraft = ""
                                    apiKeyDraft = ""
                                    onClearCustomVoice()
                                }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Clear custom voice",
                                        tint = TextSecondary
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_voice_link_input")
                    )

                    // Apply Voice Link + Advanced API Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                onApplyCustomVoiceLink(voiceLinkDraft, apiUrlDraft, apiKeyDraft)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent.primary,
                                contentColor = ObsidianDeep
                            ),
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("apply_voice_link_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Apply & Test Link", style = MaterialTheme.typography.labelLarge)
                        }

                        GlassPill(
                            selected = showAdvancedApi,
                            accentColor = accent.secondary,
                            onClick = { showAdvancedApi = !showAdvancedApi }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Voice API settings",
                                tint = if (showAdvancedApi) accent.secondary else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("API", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                    }

                    // Advanced Voice Clone API settings (ElevenLabs / OpenAI / XTTS compatible)
                    if (showAdvancedApi) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Live Voice Clone API (Optional)",
                                style = MaterialTheme.typography.titleSmall,
                                color = accent.secondary
                            )
                            Text(
                                text = "For full live speech in any cloned voice (like ElevenLabs Voice ID or custom XTTS/OpenAI server), enter your own API key below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            OutlinedTextField(
                                value = apiUrlDraft,
                                onValueChange = { apiUrlDraft = it },
                                label = { Text("Custom TTS API URL (leave blank for ElevenLabs)") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = apiKeyDraft,
                                onValueChange = { apiKeyDraft = it },
                                label = { Text("Your Voice API Key (stored locally on phone)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_api_key_input")
                            )
                        }
                    }

                    // Record My Voice / Pick Local Audio File Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassPill(
                            selected = isRecordingVoice,
                            accentColor = if (isRecordingVoice) ErrorNeon else NeonEmerald,
                            onClick = onToggleRecordVoice,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("record_my_voice_button")
                        ) {
                            Icon(
                                imageVector = if (isRecordingVoice) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = if (isRecordingVoice) ErrorNeon else NeonEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isRecordingVoice) "Stop Rec" else "Record Voice",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                maxLines = 1
                            )
                        }

                        GlassPill(
                            onClick = onPickAudioFile,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_audio_file_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = accent.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Pick Audio",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    if (settings.customGreetingUri.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(NeonEmerald.copy(alpha = 0.12f))
                                .border(1.dp, NeonEmerald.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = settings.customVoiceLabel.ifBlank { "My Voice Clip" },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NeonEmerald,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Ready · Plays on wake/reply",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            IconButton(onClick = onPreviewClip) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Preview voice clip",
                                    tint = NeonEmerald
                                )
                            }
                        }

                        ToggleRow(
                            title = "Play My Clip Before Replies",
                            subtitle = "Plays your saved voice clip before speaking dynamic answers",
                            checked = settings.playClipBeforeReply,
                            onCheckedChange = { onUpdateSettings { s -> s.copy(playClipBeforeReply = it) } }
                        )
                    }

                    if (!customVoiceStatus.isNullOrBlank()) {
                        Text(
                            text = customVoiceStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = accent.primary
                        )
                    }
                }
            }
        }

        // Identity (Custom Name & User Title)
        item {
            SectionHeader(
                title = "Identity & Wake Name",
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            )
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = {
                            nameDraft = it
                            if (it.isNotBlank()) {
                                onUpdateSettings { s -> s.copy(assistantName = it.take(40)) }
                            }
                        },
                        label = { Text("Assistant Name") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("assistant_name_input")
                    )

                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = {
                            titleDraft = it
                            if (it.isNotBlank()) {
                                onUpdateSettings { s -> s.copy(userTitle = it.take(30)) }
                            }
                        },
                        label = { Text("How should it call you? (e.g. Boss, Sir, Dost)") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Language & Personality
        item {
            SectionHeader(
                title = "Language & Personality",
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            )
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LanguageMode.entries.forEach { lang ->
                            GlassPill(
                                selected = settings.languageMode == lang,
                                onClick = { onUpdateSettings { it.copy(languageMode = lang) } }
                            ) {
                                Text(
                                    text = lang.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (settings.languageMode == lang) TextPrimary else TextSecondary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PersonaStyle.entries.forEach { persona ->
                            GlassPill(
                                selected = settings.personaStyle == persona,
                                accentColor = accent.secondary,
                                onClick = { onUpdateSettings { it.copy(personaStyle = persona) } }
                            ) {
                                Text(
                                    text = persona.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (settings.personaStyle == persona) TextPrimary else TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Voice Engine Studio & Quick Presets
        item {
            SectionHeader(
                title = "Voice Tuning & Presets",
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            )
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoicePreset.entries.forEach { preset ->
                            GlassPill(
                                selected = settings.voicePreset == preset,
                                accentColor = accent.secondary,
                                onClick = { onApplyVoicePreset(preset) }
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (settings.voicePreset == preset) TextPrimary else TextSecondary
                                )
                            }
                        }
                    }

                    ToggleRow(
                        title = "Auto-Speak Full Replies",
                        subtitle = "Speaks complete answers with no character cutoff",
                        checked = settings.autoSpeak,
                        onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoSpeak = enabled) } }
                    )

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Voice Pitch", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = String.format("%.2fx", settings.voicePitch),
                                style = MaterialTheme.typography.labelMedium,
                                color = accent.primary
                            )
                        }
                        Slider(
                            value = settings.voicePitch,
                            onValueChange = { p -> onUpdateSettings { it.copy(voicePitch = p) } },
                            valueRange = 0.65f..1.55f,
                            colors = SliderDefaults.colors(
                                thumbColor = accent.primary,
                                activeTrackColor = accent.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                            )
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Speech Speed", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = String.format("%.2fx", settings.voiceSpeed),
                                style = MaterialTheme.typography.labelMedium,
                                color = accent.primary
                            )
                        }
                        Slider(
                            value = settings.voiceSpeed,
                            onValueChange = { sp -> onUpdateSettings { it.copy(voiceSpeed = sp) } },
                            valueRange = 0.65f..1.65f,
                            colors = SliderDefaults.colors(
                                thumbColor = accent.primary,
                                activeTrackColor = accent.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                            )
                        )
                    }

                    if (availableVoices.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = accent.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Installed Device Voices (${availableVoices.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassPill(
                                selected = settings.voiceName.isBlank(),
                                onClick = { onUpdateSettings { it.copy(voiceName = "") } }
                            ) {
                                Text("System Default", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            }
                            availableVoices.forEach { voice ->
                                GlassPill(
                                    selected = settings.voiceName == voice.name,
                                    onClick = { onUpdateSettings { it.copy(voiceName = voice.name) } }
                                ) {
                                    Text(
                                        text = voice.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (settings.voiceName == voice.name) accent.primary else TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Background Active Mode
        item {
            SectionHeader(
                title = "Background & Feedback",
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            )
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToggleRow(
                        title = "Keep Active in Background",
                        subtitle = "Persistent notification with instant Speak & Stop actions",
                        checked = settings.backgroundServiceEnabled,
                        onCheckedChange = onToggleBackgroundService
                    )
                    ToggleRow(
                        title = "Haptic Touch Feedback",
                        subtitle = "Subtle vibration pulses on voice commands",
                        checked = settings.hapticFeedback,
                        onCheckedChange = { onUpdateSettings { s -> s.copy(hapticFeedback = it) } }
                    )
                }
            }
        }

        // Neon Accent Palette
        item {
            SectionHeader(
                title = "Neon Accent Theme",
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            )
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    NeonAccent.entries.forEach { swatch ->
                        val selected = settings.neonAccent == swatch
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onUpdateSettings { it.copy(neonAccent = swatch) } }
                                .padding(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(swatch.primary)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = swatch.displayName,
                                        tint = ObsidianDeep,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = swatch.displayName.substringBefore(" "),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) TextPrimary else TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // 3D Hologram Avatar Style
        item {
            SectionHeader(
                title = "3D Hologram Geometry",
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HologramStyle.entries.forEach { style ->
                    val selected = settings.hologramStyle == style
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        highlighted = selected,
                        accentBorder = if (selected) accent.primary else null,
                        contentPadding = 12.dp,
                        onClick = { onUpdateSettings { it.copy(hologramStyle = style) } }
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = if (selected) accent.primary else TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = style.displayName.substringBefore(" "),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) TextPrimary else TextSecondary
                            )
                            Text(
                                text = style.displayName.substringAfter(" "),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val accent = LocalNeonAccent.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianDeep,
                checkedTrackColor = accent.primary,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = Color.White.copy(alpha = 0.12f)
            )
        )
    }
}
