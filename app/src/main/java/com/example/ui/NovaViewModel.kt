package com.example.ui

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.NovaAiRepository
import com.example.data.api.LiveApiHub
import com.example.data.autonomy.AutoHealReport
import com.example.data.autonomy.InstantSelfCommand
import com.example.data.autonomy.OtaReleaseInfo
import com.example.data.autonomy.SelfConfigOutcome
import com.example.data.autonomy.SelfHealingManager
import com.example.data.autonomy.SelfModificationEngine
import com.example.data.device.DeviceActionExecutor
import com.example.data.device.NetworkStatusHelper
import com.example.data.files.FileAttachmentProcessor
import com.example.data.files.PendingAttachment
import com.example.data.files.PreparedAttachment
import com.example.data.local.ChatMessageEntity
import com.example.data.local.CodeSnippetEntity
import com.example.data.local.MiniAppEntity
import com.example.data.local.NovaDatabase
import com.example.data.local.NovaLocalRepository
import com.example.data.local.QuickCommandEntity
import com.example.data.model.AiStreamState
import com.example.data.model.AppTab
import com.example.data.model.AssistantSettings
import com.example.data.model.AvatarState
import com.example.data.model.CodingMode
import com.example.data.model.DeviceActionResult
import com.example.data.model.DeviceTelemetry
import com.example.data.model.VoiceEngineMode
import com.example.data.model.VoiceOption
import com.example.data.prefs.AssistantPreferences
import com.example.data.voice.VoiceController
import com.example.service.NovaAssistantService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

private const val TAG = "NovaViewModel"

class NovaViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AssistantPreferences(application)
    private val localRepo = NovaLocalRepository(NovaDatabase.getInstance(application))
    private val aiRepo = NovaAiRepository()
    private val liveApiHub = LiveApiHub()
    private val deviceExecutor = DeviceActionExecutor(application)
    val voiceController = VoiceController(application)

    val settings: StateFlow<AssistantSettings> = prefs.settings

    val messages: StateFlow<List<ChatMessageEntity>> = localRepo.messages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedSnippets: StateFlow<List<CodeSnippetEntity>> = localRepo.snippets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val quickCommands: StateFlow<List<QuickCommandEntity>> = localRepo.quickCommands
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val miniApps: StateFlow<List<MiniAppEntity>> = localRepo.miniApps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isListening: StateFlow<Boolean> = voiceController.isListening
    val isSpeaking: StateFlow<Boolean> = voiceController.isSpeaking
    val isRecordingVoice: StateFlow<Boolean> = voiceController.isRecordingVoice
    val partialTranscript: StateFlow<String> = voiceController.partialText
    val audioAmplitude: StateFlow<Float> = voiceController.audioAmplitude
    val availableVoices: StateFlow<List<VoiceOption>> = voiceController.availableVoices
    val voiceError: StateFlow<String?> = voiceController.voiceError
    val customVoiceStatus: StateFlow<String?> = voiceController.customVoiceStatus

    private val _selectedTab = MutableStateFlow(AppTab.ASSISTANT)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _aiState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val aiState: StateFlow<AiStreamState> = _aiState.asStateFlow()

    private val _codeState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val codeState: StateFlow<AiStreamState> = _codeState.asStateFlow()

    private val _lastCodeResult = MutableStateFlow("")
    val lastCodeResult: StateFlow<String> = _lastCodeResult.asStateFlow()

    private val _telemetry = MutableStateFlow(DeviceTelemetry())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _lastActionBanner = MutableStateFlow<DeviceActionResult?>(null)
    val lastActionBanner: StateFlow<DeviceActionResult?> = _lastActionBanner.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _networkLabel = MutableStateFlow<String?>(null)
    val networkLabel: StateFlow<String?> = _networkLabel.asStateFlow()

    private val _customAiTestStatus = MutableStateFlow<String?>(null)
    val customAiTestStatus: StateFlow<String?> = _customAiTestStatus.asStateFlow()

    private val _isTestingCustomAi = MutableStateFlow(false)
    val isTestingCustomAi: StateFlow<Boolean> = _isTestingCustomAi.asStateFlow()

    private val _diagnosticsStatus = MutableStateFlow<String?>(null)
    val diagnosticsStatus: StateFlow<String?> = _diagnosticsStatus.asStateFlow()

    private val _isRunningDiagnostics = MutableStateFlow(false)
    val isRunningDiagnostics: StateFlow<Boolean> = _isRunningDiagnostics.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<PendingAttachment?>(null)
    val pendingAttachment: StateFlow<PendingAttachment?> = _pendingAttachment.asStateFlow()

    private val _lastCrashInfo = MutableStateFlow<Pair<String, String>?>(null)
    val lastCrashInfo: StateFlow<Pair<String, String>?> = _lastCrashInfo.asStateFlow()

    private val _recentIssues = MutableStateFlow<List<String>>(emptyList())
    val recentIssues: StateFlow<List<String>> = _recentIssues.asStateFlow()

    private val _autoHealReport = MutableStateFlow<AutoHealReport?>(null)
    val autoHealReport: StateFlow<AutoHealReport?> = _autoHealReport.asStateFlow()

    private val _isAutoHealing = MutableStateFlow(false)
    val isAutoHealing: StateFlow<Boolean> = _isAutoHealing.asStateFlow()

    private val _githubRepoSlug = MutableStateFlow(SelfHealingManager.DEFAULT_GITHUB_REPO)
    val githubRepoSlug: StateFlow<String> = _githubRepoSlug.asStateFlow()

    private val _otaRelease = MutableStateFlow<OtaReleaseInfo?>(null)
    val otaRelease: StateFlow<OtaReleaseInfo?> = _otaRelease.asStateFlow()

    private val _otaError = MutableStateFlow<String?>(null)
    val otaError: StateFlow<String?> = _otaError.asStateFlow()

    private val _isCheckingOta = MutableStateFlow(false)
    val isCheckingOta: StateFlow<Boolean> = _isCheckingOta.asStateFlow()

    private var activeAiJob: Job? = null
    private var activeCodeJob: Job? = null
    private var lastCommandSent: String? = null
    private var lastAttachmentSent: PendingAttachment? = null
    private var lastObservedSlowMs: Long = 0L
    private var lastCodePrompt: String = ""
    private var lastCodeLanguage: String = "Kotlin"
    private var lastCodeMode: CodingMode = CodingMode.GENERATE
    private var lastCodeDeep: Boolean = false

    val avatarState: StateFlow<AvatarState> = combine(
        isListening,
        isSpeaking,
        _aiState,
        _codeState,
        _lastActionBanner
    ) { listening, speaking, ai, code, _ ->
        when {
            listening -> AvatarState.LISTENING
            code is AiStreamState.Loading || code is AiStreamState.Streaming -> AvatarState.CODING
            ai is AiStreamState.Loading -> AvatarState.THINKING
            speaking -> AvatarState.SPEAKING
            ai is AiStreamState.Streaming -> AvatarState.SPEAKING
            else -> AvatarState.IDLE
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AvatarState.IDLE)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _telemetry.value = deviceExecutor.getTelemetry()
            refreshNetworkLabel()
            _lastCrashInfo.value = SelfHealingManager.getLastCrash(getApplication())
            _recentIssues.value = SelfHealingManager.getRecentIssues(getApplication())
            _githubRepoSlug.value = SelfHealingManager.getGitHubRepo(getApplication())
            aiRepo.warmModelInstances(settings.value)
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        if (tab == AppTab.CONTROL) {
            refreshTelemetry()
        }
    }

    fun updateSettings(transform: (AssistantSettings) -> AssistantSettings) {
        prefs.update(transform)
        voiceController.applySettings(prefs.settings.value)
    }

    fun refreshTelemetry() {
        _telemetry.value = deviceExecutor.getTelemetry()
    }

    private fun isRecentlySlow(): Boolean {
        val elapsed = SystemClock.elapsedRealtime() - lastObservedSlowMs
        return lastObservedSlowMs > 0L && elapsed in 0L..180_000L
    }

    fun refreshNetworkLabel() {
        val net = NetworkStatusHelper.snapshot(getApplication())
        _networkLabel.value = when {
            !net.isOnline -> "Offline"
            net.isSlowConnection || isRecentlySlow() -> "Weak Net"
            else -> null
        }
    }

    fun retryLastCommand() {
        val cmd = lastCommandSent ?: return
        sendAssistantCommand(rawInput = cmd, overrideAttachment = lastAttachmentSent)
    }

    fun onAttachmentPicked(uri: Uri) {
        viewModelScope.launch {
            val result = FileAttachmentProcessor.inspectUri(getApplication(), uri)
            result.onSuccess { meta ->
                _pendingAttachment.value = meta
                _toastMessage.value = "Attached: ${meta.displayName} (${meta.sizeLabel})"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "File select nahi ho saki."
            }
        }
    }

    fun clearPendingAttachment() {
        _pendingAttachment.value = null
    }

    fun startVoiceCommand() {
        voiceController.clearError()
        voiceController.startListening(
            settings = settings.value,
            onResult = { spoken ->
                sendAssistantCommand(spoken)
            },
            onError = { err ->
                _toastMessage.value = err
            }
        )
    }

    fun startVoiceToCode(onRecognized: (String) -> Unit) {
        voiceController.clearError()
        voiceController.startListening(
            settings = settings.value,
            onResult = { spoken ->
                onRecognized(spoken)
            },
            onError = { err ->
                _toastMessage.value = err
            }
        )
    }

    fun stopVoice() {
        voiceController.stopListening()
        voiceController.stopSpeaking()
    }

    fun cancelActiveReply() {
        activeAiJob?.cancel()
        activeAiJob = null
        voiceController.stopSpeaking()
        _aiState.value = AiStreamState.Idle
    }

    fun sendAssistantCommand(
        rawInput: String,
        overrideAttachment: PendingAttachment? = null
    ) {
        val text = rawInput.trim()
        val attachment = overrideAttachment ?: _pendingAttachment.value
        if (text.isBlank() && attachment == null) return
        if (overrideAttachment == null && attachment != null) {
            _pendingAttachment.value = null
        }

        val displayPrompt = text.ifBlank { "Is attached file ko clearly analyze aur summarize karo." }
        val userBubbleText = if (attachment != null) {
            "📎 ${attachment.displayName} (${attachment.sizeLabel})\n$displayPrompt"
        } else {
            text
        }
        lastCommandSent = displayPrompt
        lastAttachmentSent = attachment
        refreshNetworkLabel()

        voiceController.stopListening()
        voiceController.stopSpeaking()
        voiceController.clearError()

        val currentSettings = settings.value
        val wakePrefix = currentSettings.assistantName.lowercase()
        val stripped = if (attachment == null && displayPrompt.lowercase().startsWith("$wakePrefix ")) {
            displayPrompt.substring(wakePrefix.length).trim()
        } else if (attachment == null && displayPrompt.lowercase().startsWith("hey $wakePrefix ")) {
            displayPrompt.substring(wakePrefix.length + 4).trim()
        } else {
            displayPrompt
        }
        val effectiveCommand = stripped.ifBlank { displayPrompt }

        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            val startedAtMs = SystemClock.elapsedRealtime()
            // Persist user message asynchronously so disk I/O never delays command execution.
            launch(Dispatchers.IO) {
                localRepo.addMessage(role = "user", content = userBubbleText)
            }

            val finalInput: String
            if (attachment == null) {
                // 1. Check custom user quick shortcuts first
                val customMatch = quickCommands.value.firstOrNull { cmd ->
                    effectiveCommand.contains(cmd.triggerPhrase, ignoreCase = true)
                }
                finalInput = customMatch?.actionInstruction ?: effectiveCommand

                // 2. Instant offline device control & exact math check (zero-latency)
                val instantAction = deviceExecutor.tryExecuteInstantCommand(finalInput)
                if (instantAction != null) {
                    refreshTelemetry()
                    val speedLabel = formatLatency(SystemClock.elapsedRealtime() - startedAtMs)
                    _lastActionBanner.value = instantAction
                    launch(Dispatchers.IO) {
                        localRepo.addMessage(
                            role = "assistant",
                            content = instantAction.spokenReply,
                            actionTag = "${instantAction.summary} · $speedLabel",
                            actionSuccess = instantAction.success
                        )
                    }
                    _aiState.value = AiStreamState.Idle
                    voiceController.speak(instantAction.spokenReply, currentSettings)
                    return@launch
                }

                // 2.2. Instant autonomous self-modification / self-heal / OTA check
                when (val selfCmd = SelfModificationEngine.tryParseInstantSelfCommand(finalInput, currentSettings)) {
                    is InstantSelfCommand.ApplyConfig -> {
                        applySelfOutcome(selfCmd.outcome)
                        val speedLabel = formatLatency(SystemClock.elapsedRealtime() - startedAtMs)
                        val banner = SelfModificationEngine.toActionResult(selfCmd.outcome)
                        _lastActionBanner.value = banner
                        launch(Dispatchers.IO) {
                            localRepo.addMessage(
                                role = "assistant",
                                content = selfCmd.outcome.spokenReply,
                                actionTag = "${banner.summary} · $speedLabel",
                                actionSuccess = true
                            )
                        }
                        _aiState.value = AiStreamState.Idle
                        voiceController.speak(selfCmd.outcome.spokenReply, settings.value)
                        return@launch
                    }
                    InstantSelfCommand.RunAutoHeal -> {
                        runAutoHeal(replyInChat = true)
                        return@launch
                    }
                    InstantSelfCommand.CheckOtaUpgrade -> {
                        checkOtaUpgrade(replyInChat = true)
                        return@launch
                    }
                    null -> Unit
                }
            } else {
                finalInput = effectiveCommand
            }

            // 2.4. Check real-time connectivity before any network call so offline mode replies in 0ms.
            val net = NetworkStatusHelper.snapshot(getApplication())
            val useLowBandwidth = net.isSlowConnection || isRecentlySlow()
            _networkLabel.value = when {
                !net.isOnline -> "Offline"
                useLowBandwidth -> "Weak Net"
                else -> null
            }
            if (!net.isOnline) {
                val offlineMsg = if (attachment != null) {
                    val preparedLocal = FileAttachmentProcessor.prepareForCloud(getApplication(), attachment)
                    val summary = preparedLocal.extractedTextContext.take(1200)
                    preparedLocal.inlineBitmap?.recycle()
                    "Internet band hai, lekin file locally safely read ho gayi:\n\n$summary\n\nAI analysis ke liye internet on karke Retry dabayein."
                } else {
                    "Abhi internet band hai. Bina internet ke torch, battery, storage/RAM, network check, math, unit convert, alarm/timer, apps aur Quick Tools turant kaam karenge."
                }
                _aiState.value = AiStreamState.Error(offlineMsg)
                launch(Dispatchers.IO) {
                    localRepo.addMessage(role = "assistant", content = offlineMsg, isError = true)
                }
                return@launch
            }

            // 2.5. Live free no-key public API hub (cached, stale fallback & fast timeouts)
            _aiState.value = AiStreamState.Loading
            if (attachment == null) {
                val liveApiAction = liveApiHub.tryHandleCommand(finalInput)
                if (liveApiAction != null) {
                    val speedLabel = formatLatency(SystemClock.elapsedRealtime() - startedAtMs)
                    _lastActionBanner.value = liveApiAction
                    launch(Dispatchers.IO) {
                        localRepo.addMessage(
                            role = "assistant",
                            content = liveApiAction.spokenReply,
                            actionTag = "${liveApiAction.summary} · $speedLabel",
                            actionSuccess = true
                        )
                    }
                    _aiState.value = AiStreamState.Idle
                    voiceController.speak(liveApiAction.spokenReply, currentSettings)
                    return@launch
                }
            }

            // 3. Stream live reply from fastest matching backend model with real-time sentence TTS
            var preparedAttachment: PreparedAttachment? = null
            try {
                if (attachment != null) {
                    preparedAttachment = FileAttachmentProcessor.prepareForCloud(getApplication(), attachment)
                }

                val historyPairs = messages.value
                    .filter { !it.isError }
                    .takeLast(14)
                    .map { it.role to it.content }

                var latestRaw = ""
                var spokenCursor = 0
                var streamedAnySpeech = false
                val canStreamTts = currentSettings.autoSpeak &&
                    currentSettings.voiceEngineMode == VoiceEngineMode.SYSTEM_TTS

                aiRepo.streamAssistantReply(
                    prompt = finalInput,
                    history = historyPairs,
                    settings = currentSettings,
                    lowBandwidth = useLowBandwidth,
                    attachment = preparedAttachment
                ).collect { accumulated ->
                    latestRaw = accumulated
                    val preview = aiRepo.parseActionTag(accumulated).cleanText
                    if (preview.isNotBlank()) {
                        _aiState.value = AiStreamState.Streaming(preview)

                        // Speak completed sentences as soon as they arrive for ultra-fast voice feel.
                        if (canStreamTts && !accumulated.contains("[ACTION") && !accumulated.contains("[SELF_CONFIG") && !accumulated.contains("```")) {
                            val remaining = preview.substring(spokenCursor.coerceAtMost(preview.length))
                            val boundary = findFirstSentenceEnd(remaining)
                            if (boundary > 0) {
                                val sentence = remaining.substring(0, boundary).trim()
                                if (sentence.length >= 16) {
                                    voiceController.speakStreamingChunk(
                                        sentence = sentence,
                                        settings = currentSettings,
                                        isFirst = !streamedAnySpeech,
                                        isLast = false
                                    )
                                    streamedAnySpeech = true
                                    spokenCursor += boundary
                                }
                            }
                        }
                    }
                }

                val parsed = aiRepo.parseActionTag(latestRaw)
                val selfOutcome = parsed.selfConfigJson?.let { json ->
                    SelfModificationEngine.applySelfConfigJson(json, settings.value)
                }
                if (selfOutcome != null) {
                    applySelfOutcome(selfOutcome)
                }

                val deviceResult = parsed.actionJson?.let { json ->
                    deviceExecutor.executeActionJson(json)
                }
                val actionResult = deviceResult ?: selfOutcome?.let { SelfModificationEngine.toActionResult(it) }
                if (actionResult != null) {
                    refreshTelemetry()
                    _lastActionBanner.value = actionResult
                }

                if (parsed.cleanText.isBlank() && actionResult == null) {
                    val emptyMsg = "No response received. Please check your connection and try again."
                    _aiState.value = AiStreamState.Error(emptyMsg)
                    launch(Dispatchers.IO) {
                        localRepo.addMessage(role = "assistant", content = emptyMsg, isError = true)
                    }
                    return@launch
                }

                val finalReply = parsed.cleanText.ifBlank {
                    actionResult!!.spokenReply
                }
                val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
                if (elapsedMs > 10_000L) {
                    lastObservedSlowMs = SystemClock.elapsedRealtime()
                    _networkLabel.value = "Weak Net"
                } else if (elapsedMs < 4_000L) {
                    lastObservedSlowMs = 0L
                    if (!net.isSlowConnection) _networkLabel.value = null
                }
                val speedLabel = formatLatency(elapsedMs)
                val tag = if (actionResult != null) "${actionResult.summary} · $speedLabel" else speedLabel

                launch(Dispatchers.IO) {
                    localRepo.addMessage(
                        role = "assistant",
                        content = finalReply,
                        actionTag = tag,
                        actionSuccess = actionResult?.success ?: true
                    )
                }
                _aiState.value = AiStreamState.Idle

                if (streamedAnySpeech && canStreamTts) {
                    val tail = finalReply.substring(spokenCursor.coerceAtMost(finalReply.length)).trim()
                    voiceController.speakStreamingChunk(
                        sentence = tail,
                        settings = currentSettings,
                        isFirst = false,
                        isLast = true
                    )
                } else {
                    voiceController.speak(finalReply, currentSettings)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI reply timed out", e)
                recordIssue("ChatTimeout", e.localizedMessage ?: "Cloud reply timed out")
                lastObservedSlowMs = SystemClock.elapsedRealtime()
                _networkLabel.value = "Weak Net"
                val detail = buildDiagnosticSuffix()
                val msg = "Cloud reply time out ho gaya$detail. Retry dabayein, ya Studio tab me 'Auto-Heal' / apna fast Groq-OpenRouter API link add karein."
                _aiState.value = AiStreamState.Error(msg)
                launch(Dispatchers.IO) {
                    localRepo.addMessage(role = "assistant", content = msg, isError = true)
                }
            } catch (e: NovaAiRepository.StreamStallException) {
                Log.e(TAG, "AI stream stalled", e)
                recordIssue("StreamStall", e.localizedMessage ?: "No first token")
                lastObservedSlowMs = SystemClock.elapsedRealtime()
                _networkLabel.value = "Weak Net"
                val detail = buildDiagnosticSuffix()
                val msg = "Cloud se fast response nahi aaya$detail. Retry dabayein, ya Studio tab me 'Auto-Heal' chalayein / apna fast Groq-OpenRouter endpoint add karein."
                _aiState.value = AiStreamState.Error(msg)
                launch(Dispatchers.IO) {
                    localRepo.addMessage(role = "assistant", content = msg, isError = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Reply failed", e)
                recordIssue("ChatError", e.localizedMessage ?: "Unknown reply failure")
                val msg = formatUserFacingError(e)
                _aiState.value = AiStreamState.Error(msg)
                launch(Dispatchers.IO) {
                    localRepo.addMessage(role = "assistant", content = msg, isError = true)
                }
            } finally {
                preparedAttachment?.inlineBitmap?.let { bmp ->
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }
    }

    fun runCodingStudio(
        prompt: String,
        language: String,
        mode: CodingMode,
        deepThinking: Boolean = false
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return

        lastCodePrompt = cleanPrompt
        lastCodeLanguage = language
        lastCodeMode = mode
        lastCodeDeep = deepThinking
        refreshNetworkLabel()

        val net = NetworkStatusHelper.snapshot(getApplication())
        val useLowBandwidth = net.isSlowConnection || isRecentlySlow()
        if (!net.isOnline) {
            _networkLabel.value = "Offline"
            _codeState.value = AiStreamState.Error("Abhi internet band hai. Code generate karne ke liye internet on karein.")
            return
        }

        activeCodeJob?.cancel()
        activeCodeJob = viewModelScope.launch {
            val startedAtMs = SystemClock.elapsedRealtime()
            _codeState.value = AiStreamState.Loading
            _lastCodeResult.value = ""
            try {
                var full = ""
                aiRepo.streamCodingResponse(
                    prompt = cleanPrompt,
                    language = language,
                    mode = mode,
                    settings = settings.value,
                    deepThinking = deepThinking,
                    lowBandwidth = useLowBandwidth
                ).collect { accumulated ->
                    full = accumulated
                    _lastCodeResult.value = accumulated
                    _codeState.value = AiStreamState.Streaming(accumulated)
                }
                if (full.isBlank()) {
                    _codeState.value = AiStreamState.Error("No code returned. Please refine your prompt.")
                } else {
                    val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
                    if (elapsedMs > 20_000L) lastObservedSlowMs = SystemClock.elapsedRealtime()
                    _codeState.value = AiStreamState.Idle
                    val summary = "${mode.label} complete for $language (${formatLatency(elapsedMs)})."
                    _toastMessage.value = summary
                    if (settings.value.autoSpeak) {
                        voiceController.speak("${mode.label} complete for $language.", settings.value)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Coding request timed out", e)
                recordIssue("CodeTimeout", e.localizedMessage ?: "Code Studio timed out")
                lastObservedSlowMs = SystemClock.elapsedRealtime()
                _networkLabel.value = "Weak Net"
                val partialHint = if (_lastCodeResult.value.isNotBlank()) " Continue button dabakar aage ka code complete karein." else " Retry dabayein."
                _codeState.value = AiStreamState.Error("Response slow hone se ruk gaya.$partialHint")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Coding request failed", e)
                recordIssue("CodeError", e.localizedMessage ?: "Code Studio failure")
                _codeState.value = AiStreamState.Error(formatUserFacingError(e))
            }
        }
    }

    fun continueCodingStudio() {
        val existing = _lastCodeResult.value
        if (existing.isBlank() || lastCodePrompt.isBlank()) return
        val net = NetworkStatusHelper.snapshot(getApplication())
        if (!net.isOnline) {
            _networkLabel.value = "Offline"
            _codeState.value = AiStreamState.Error("Internet band hai. Continue karne ke liye internet on karein.")
            return
        }

        activeCodeJob?.cancel()
        activeCodeJob = viewModelScope.launch {
            _codeState.value = AiStreamState.Streaming(existing)
            try {
                var full = existing
                aiRepo.streamContinueCoding(
                    originalPrompt = lastCodePrompt,
                    existingOutput = existing,
                    language = lastCodeLanguage,
                    mode = lastCodeMode,
                    settings = settings.value
                ).collect { accumulated ->
                    full = accumulated
                    _lastCodeResult.value = accumulated
                    _codeState.value = AiStreamState.Streaming(accumulated)
                }
                _codeState.value = AiStreamState.Idle
                _toastMessage.value = "Code extended (${full.count { it == '\n' } + 1} lines)"
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Coding continuation timed out", e)
                _codeState.value = AiStreamState.Error("Continue karte waqt timeout hua. Dobara Continue dabayein.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Coding continuation failed", e)
                _codeState.value = AiStreamState.Error(formatUserFacingError(e))
            }
        }
    }

    fun retryCodingStudio() {
        if (lastCodePrompt.isNotBlank()) {
            runCodingStudio(lastCodePrompt, lastCodeLanguage, lastCodeMode, lastCodeDeep)
        }
    }

    fun stopCodingStudio() {
        activeCodeJob?.cancel()
        activeCodeJob = null
        _codeState.value = AiStreamState.Idle
    }

    fun saveCodeSnippet(title: String, language: String, code: String, prompt: String = "") {
        viewModelScope.launch {
            localRepo.saveSnippet(
                title = title.ifBlank { "${language.uppercase()} Snippet" },
                language = language,
                code = code,
                prompt = prompt
            )
            _toastMessage.value = "Saved to Code Vault"
        }
    }

    fun deleteSnippet(id: Long) {
        viewModelScope.launch { localRepo.deleteSnippet(id) }
    }

    fun addQuickCommand(triggerPhrase: String, actionInstruction: String) {
        if (triggerPhrase.isBlank() || actionInstruction.isBlank()) return
        viewModelScope.launch {
            localRepo.addQuickCommand(triggerPhrase, actionInstruction)
            _toastMessage.value = "Shortcut \"$triggerPhrase\" added"
        }
    }

    fun deleteQuickCommand(id: Long) {
        viewModelScope.launch { localRepo.deleteQuickCommand(id) }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            localRepo.clearChat()
            _aiState.value = AiStreamState.Idle
            _lastActionBanner.value = null
            _toastMessage.value = "Conversation cleared"
        }
    }

    fun executeDirectAction(action: () -> DeviceActionResult) {
        val result = action()
        refreshTelemetry()
        _lastActionBanner.value = result
        _toastMessage.value = result.summary
    }

    fun toggleFlashlight() = executeDirectAction {
        deviceExecutor.toggleFlashlight(!_telemetry.value.flashlightOn)
    }

    fun setVolumePercent(percent: Int) = executeDirectAction {
        deviceExecutor.setVolumePercent(percent)
    }

    fun openApp(name: String) = executeDirectAction {
        deviceExecutor.openAppByName(name)
    }

    fun openSettings(action: String, label: String) = executeDirectAction {
        deviceExecutor.openSystemSettings(action, label)
    }

    fun dial(number: String) = executeDirectAction {
        deviceExecutor.dialNumber(number)
    }

    fun sms(number: String, body: String) = executeDirectAction {
        deviceExecutor.composeSms(number, body)
    }

    fun searchWeb(query: String) = executeDirectAction {
        deviceExecutor.webSearch(query)
    }

    fun setQuickAlarm(hour: Int, minute: Int, label: String) = executeDirectAction {
        deviceExecutor.setAlarm(hour, minute, label)
    }

    fun setQuickTimer(seconds: Int, label: String) = executeDirectAction {
        deviceExecutor.setTimer(seconds, label)
    }

    fun copyText(label: String, text: String) {
        deviceExecutor.copyToClipboard(label, text)
        _toastMessage.value = "Copied to clipboard"
    }

    fun shareText(title: String, text: String) {
        deviceExecutor.shareText(title, text)
    }

    fun speakTestGreeting() {
        val s = settings.value
        val greeting = when (s.languageMode.id) {
            "hindi" -> "नमस्ते ${s.userTitle}, मैं ${s.assistantName} हूँ। आपका हुक्म सिर आँखों पर, बताइए क्या करना है?"
            "english" -> "Hello ${s.userTitle}, I am ${s.assistantName}. Systems are online and ready for your command."
            else -> "Hello ${s.userTitle}, main ${s.assistantName} hoon. Sab kuch ready hai, bataiye kya kaam karna hai?"
        }
        voiceController.speak(greeting, s, forceSpeak = true) { status ->
            _toastMessage.value = status
        }
    }

    fun applyVoicePreset(preset: com.example.data.model.VoicePreset) {
        updateSettings {
            it.copy(
                voicePreset = preset,
                voicePitch = preset.pitch,
                voiceSpeed = preset.speed
            )
        }
        _toastMessage.value = "${preset.label} voice preset applied"
    }

    fun applyCustomVoiceLink(link: String, apiUrl: String, apiKey: String) {
        val trimmedLink = link.trim()
        val trimmedApi = apiUrl.trim()
        val trimmedKey = apiKey.trim()
        val description = voiceController.customVoiceEngine.describeLink(trimmedLink, trimmedApi)
        updateSettings {
            it.copy(
                customVoiceLink = trimmedLink,
                customVoiceApiUrl = trimmedApi,
                customVoiceApiKey = trimmedKey,
                voiceEngineMode = com.example.data.model.VoiceEngineMode.CUSTOM_LINK_API,
                customVoiceLabel = description
            )
        }
        voiceController.setStatusMessage(description)
        _toastMessage.value = description
        speakTestGreeting()
    }

    fun onCustomAudioPicked(uriString: String, displayName: String) {
        updateSettings {
            it.copy(
                customGreetingUri = uriString,
                customVoiceLabel = displayName.ifBlank { "Selected Audio Clip" },
                voiceEngineMode = com.example.data.model.VoiceEngineMode.AUDIO_SAMPLE
            )
        }
        voiceController.setStatusMessage("Audio clip applied: ${displayName.ifBlank { "Custom Audio" }}")
        _toastMessage.value = "My Voice Clip applied!"
        voiceController.playClipDirect(uriString, settings.value) { err ->
            _toastMessage.value = err
        }
    }

    fun toggleRecordMyVoice() {
        if (isRecordingVoice.value) {
            val file = voiceController.stopRecordingSample()
            if (file != null) {
                updateSettings {
                    it.copy(
                        customGreetingUri = file.absolutePath,
                        customVoiceLabel = "Recorded Voice Sample",
                        voiceEngineMode = com.example.data.model.VoiceEngineMode.AUDIO_SAMPLE
                    )
                }
                _toastMessage.value = "Your voice sample is saved & applied!"
                voiceController.playClipDirect(file.absolutePath, settings.value)
            } else {
                _toastMessage.value = "Recording too short. Hold/record a few seconds."
            }
        } else {
            val started = voiceController.startRecordingSample()
            if (!started) {
                _toastMessage.value = "Microphone busy or permission missing."
            }
        }
    }

    fun previewCustomVoiceClip() {
        val uri = settings.value.customGreetingUri
        if (uri.isNotBlank()) {
            voiceController.playClipDirect(uri, settings.value) { err ->
                _toastMessage.value = err
            }
        } else {
            _toastMessage.value = "Record or pick an audio file first."
        }
    }

    fun clearCustomVoice() {
        updateSettings {
            it.copy(
                voiceEngineMode = com.example.data.model.VoiceEngineMode.SYSTEM_TTS,
                customVoiceLink = "",
                customVoiceApiUrl = "",
                customVoiceApiKey = "",
                customGreetingUri = "",
                customVoiceLabel = ""
            )
        }
        voiceController.setStatusMessage(null)
        _toastMessage.value = "Reset to device voice"
    }

    fun applyCustomAiEndpoint(
        endpoint: String,
        apiKey: String,
        model: String,
        enabled: Boolean,
        fallbackToCloud: Boolean
    ) {
        val rawUrl = endpoint.trim()
        if (enabled && rawUrl.isBlank()) {
            _customAiTestStatus.value = "Endpoint URL enter karein."
            _toastMessage.value = "Please enter an API endpoint URL"
            return
        }
        val normalized = if (rawUrl.isBlank()) {
            ""
        } else {
            try {
                aiRepo.customClient.normalizeEndpointUrl(rawUrl)
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Invalid endpoint URL."
                _customAiTestStatus.value = msg
                _toastMessage.value = msg
                return
            }
        }
        updateSettings {
            it.copy(
                customAiEnabled = enabled && normalized.isNotBlank(),
                customAiEndpoint = normalized,
                customAiApiKey = apiKey.trim(),
                customAiModel = model.trim(),
                customAiFallbackToCloud = fallbackToCloud
            )
        }
        val insecureHint = if (normalized.isNotBlank() && aiRepo.customClient.isInsecureRemoteHttp(normalized)) {
            " (Warning: https:// safer hai)"
        } else ""
        val status = if (enabled && normalized.isNotBlank()) {
            "Saved & active$insecureHint"
        } else {
            "Saved (built-in engine active)"
        }
        _customAiTestStatus.value = status
        _toastMessage.value = status
    }

    fun testCustomAiEndpoint(endpoint: String, apiKey: String, model: String) {
        val rawUrl = endpoint.trim()
        if (rawUrl.isBlank()) {
            _customAiTestStatus.value = "Pehle API endpoint URL dalein."
            return
        }
        if (_isTestingCustomAi.value) return
        viewModelScope.launch {
            _isTestingCustomAi.value = true
            _customAiTestStatus.value = "Testing connection…"
            val result = aiRepo.customClient.testConnection(rawUrl, apiKey, model)
            result.onSuccess { (reply, latencyMs) ->
                val normalized = runCatching { aiRepo.customClient.normalizeEndpointUrl(rawUrl) }.getOrDefault(rawUrl)
                updateSettings {
                    it.copy(
                        customAiEnabled = true,
                        customAiEndpoint = normalized,
                        customAiApiKey = apiKey.trim(),
                        customAiModel = model.trim()
                    )
                }
                val msg = "Connected! Reply: \"$reply\" · ${formatLatency(latencyMs)}"
                _customAiTestStatus.value = msg
                _toastMessage.value = "Custom endpoint connected (${formatLatency(latencyMs)})"
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Connection failed."
                _customAiTestStatus.value = msg
                _toastMessage.value = "Endpoint test failed"
            }
            _isTestingCustomAi.value = false
        }
    }

    fun clearCustomAiEndpoint() {
        updateSettings {
            it.copy(
                customAiEnabled = false,
                customAiEndpoint = "",
                customAiApiKey = "",
                customAiModel = ""
            )
        }
        _customAiTestStatus.value = "Cleared — built-in engine active"
        _toastMessage.value = "Custom endpoint removed"
    }

    fun runSpeedDiagnostics() {
        if (_isRunningDiagnostics.value) return
        viewModelScope.launch {
            _isRunningDiagnostics.value = true
            _diagnosticsStatus.value = "Checking App Check & cloud speed…"
            val result = aiRepo.runLiveDiagnostics(getApplication())
            _diagnosticsStatus.value = result
            _isRunningDiagnostics.value = false
        }
    }

    private fun recordIssue(source: String, detail: String) {
        SelfHealingManager.recordRuntimeIssue(getApplication(), source, detail)
        _recentIssues.value = SelfHealingManager.getRecentIssues(getApplication())
    }

    private fun applySelfOutcome(outcome: SelfConfigOutcome) {
        outcome.updatedSettings?.let { next ->
            updateSettings { next }
        }
        outcome.newShortcut?.let { (trigger, action) ->
            addQuickCommand(trigger, action)
        }
        outcome.newMiniApp?.let { app ->
            upsertMiniApp(app)
            _toastMessage.value = "Mini-App '${app.title}' ready in Control tab"
        }
        outcome.toggleBackground?.let { enabled ->
            setBackgroundServiceEnabled(enabled)
        }
        if (outcome.triggerClearChat) {
            clearChatHistory()
        }
        if (outcome.triggerAutoHeal) {
            runAutoHeal(replyInChat = false)
        }
        if (outcome.triggerUpdateCheck) {
            checkOtaUpgrade(replyInChat = false)
        }
    }

    fun upsertMiniApp(app: MiniAppEntity) {
        viewModelScope.launch {
            localRepo.upsertMiniApp(app)
        }
    }

    fun deleteMiniApp(id: Long) {
        viewModelScope.launch {
            localRepo.deleteMiniApp(id)
            _toastMessage.value = "Mini-App deleted"
        }
    }

    fun runAutoHeal(replyInChat: Boolean = false) {
        if (_isAutoHealing.value) return
        viewModelScope.launch {
            _isAutoHealing.value = true
            _aiState.value = AiStreamState.Loading
            val report = SelfHealingManager.runAutoHeal(
                context = getApplication(),
                aiRepo = aiRepo,
                prefs = prefs,
                onSettingsFixed = { repaired ->
                    prefs.update { repaired }
                    voiceController.applySettings(repaired)
                }
            )
            _autoHealReport.value = report
            refreshNetworkLabel()
            _isAutoHealing.value = false
            _toastMessage.value = "Auto-Heal done (${report.fixedCount} repaired)"
            if (replyInChat) {
                val replyText = "Auto-Heal complete (${report.fixedCount} repairs):\n${report.summary}"
                launch(Dispatchers.IO) {
                    localRepo.addMessage(
                        role = "assistant",
                        content = replyText,
                        actionTag = "Self-Heal · ${report.fixedCount} fixes",
                        actionSuccess = true
                    )
                }
                _aiState.value = AiStreamState.Idle
                voiceController.speak("Auto-heal complete. Sab cache aur AI settings repair ho gayi hain.", settings.value)
            } else {
                _aiState.value = AiStreamState.Idle
            }
        }
    }

    fun diagnoseCrashInCodeStudio() {
        val crash = _lastCrashInfo.value ?: return
        _selectedTab.value = AppTab.CODE_STUDIO
        runCodingStudio(
            prompt = "Analyze this Android Kotlin runtime crash trace and provide the exact root cause plus fixed Kotlin code:\n\nTime: ${crash.first}\n${crash.second}",
            language = "Kotlin",
            mode = CodingMode.DEBUG,
            deepThinking = false
        )
    }

    fun dismissRecordedCrash() {
        SelfHealingManager.clearLastCrash(getApplication())
        _lastCrashInfo.value = null
    }

    fun clearRecentIssues() {
        SelfHealingManager.clearRecentIssues(getApplication())
        _recentIssues.value = emptyList()
    }

    fun checkOtaUpgrade(
        repoSlug: String = _githubRepoSlug.value,
        replyInChat: Boolean = false
    ) {
        if (_isCheckingOta.value) return
        val cleanRepo = repoSlug.trim().ifBlank { SelfHealingManager.DEFAULT_GITHUB_REPO }
        SelfHealingManager.setGitHubRepo(getApplication(), cleanRepo)
        _githubRepoSlug.value = SelfHealingManager.getGitHubRepo(getApplication())

        viewModelScope.launch {
            _isCheckingOta.value = true
            _otaError.value = null
            val res = SelfHealingManager.checkGitHubUpgrade(_githubRepoSlug.value)
            res.onSuccess { rel ->
                _otaRelease.value = rel
                val msg = "Latest APK release: ${rel.releaseTitle} (${rel.tagName}) on ${rel.publishedAt}. Studio tab me 'Get APK' se install karein."
                _toastMessage.value = "Found ${rel.tagName}"
                if (replyInChat) {
                    launch(Dispatchers.IO) {
                        localRepo.addMessage(
                            role = "assistant",
                            content = msg,
                            actionTag = "OTA Release · ${rel.tagName}",
                            actionSuccess = true
                        )
                    }
                    _aiState.value = AiStreamState.Idle
                    voiceController.speak(msg, settings.value)
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Upgrade check failed."
                _otaError.value = msg
                if (replyInChat) {
                    launch(Dispatchers.IO) {
                        localRepo.addMessage(role = "assistant", content = msg, isError = true)
                    }
                    _aiState.value = AiStreamState.Idle
                }
            }
            _isCheckingOta.value = false
        }
    }

    fun openOtaDownloadUrl(url: String) {
        val result = deviceExecutor.openUrl(url, "Opening GitHub APK release")
        _toastMessage.value = result.summary
    }

    fun setBackgroundServiceEnabled(enabled: Boolean) {
        val context = getApplication<Application>()
        updateSettings { it.copy(backgroundServiceEnabled = enabled) }
        try {
            if (enabled) {
                NovaAssistantService.start(context, settings.value.assistantName)
                _toastMessage.value = "${settings.value.assistantName} active in background"
            } else {
                NovaAssistantService.stop(context)
                _toastMessage.value = "Background service stopped"
            }
        } catch (e: Exception) {
            Log.e(TAG, "Background service toggle failed", e)
            updateSettings { it.copy(backgroundServiceEnabled = false) }
            _toastMessage.value = "Allow microphone & notification permissions first."
        }
    }

    fun dismissToast() {
        _toastMessage.value = null
    }

    fun dismissActionBanner() {
        _lastActionBanner.value = null
    }

    private fun buildDiagnosticSuffix(): String {
        val acErr = com.example.lastAppCheckError?.takeIf { it.isNotBlank() }
        val failDetail = aiRepo.lastFailureDetail?.takeIf { it.isNotBlank() }
        return when {
            acErr != null -> " (App Check: $acErr)"
            failDetail != null -> " ($failDetail)"
            else -> ""
        }
    }

    private fun formatUserFacingError(e: Exception): String {
        val raw = e.localizedMessage.orEmpty()
        return when {
            e is NovaAiRepository.StreamStallException ||
                raw.contains("no first token", ignoreCase = true) ||
                raw.contains("stream stalled", ignoreCase = true) -> {
                lastObservedSlowMs = SystemClock.elapsedRealtime()
                _networkLabel.value = "Weak Net"
                "Network slow hone se response time par nahi aaya${buildDiagnosticSuffix()}. Retry dabayein ya Studio tab me 'Speed Check' test karein."
            }
            raw.contains("Default FirebaseApp is not initialized", ignoreCase = true) ||
                raw.contains("initializeApp", ignoreCase = true) ->
                "Is APK build me Firebase config (google-services.json) missing hai. GitHub Secrets me GOOGLE_SERVICES_JSON aur FIREBASE_APPLET_CONFIG_XML add karke Build Nova APK dobara run karein. Tab tak phone controls, math, Quick Tools, aur 168 live APIs turant kaam kar rahe hain."
            raw.contains("App Check", ignoreCase = true) || raw.contains("403") ->
                "Firebase App Check token reject hua${buildDiagnosticSuffix()}. Release APK ko valid FIREBASE_APPLET_CONFIG_XML secret ke sath build karein ya Studio tab me apna Custom API add karein."
            raw.contains("429") || raw.contains("quota", ignoreCase = true) || raw.contains("resource exhausted", ignoreCase = true) ->
                "Teeno free cloud models par abhi minute limit poori ho gayi hai. 30–60 second rukkar Retry dabayein — koi paisa nahi lagega."
            raw.contains("413") || raw.contains("too large", ignoreCase = true) || raw.contains("token limit", ignoreCase = true) ->
                "Prompt ek baar ke liye bahut bada hai. Ise 2 parts me bhejkar Continue button se poora code banayein."
            raw.contains("503") || raw.contains("overloaded", ignoreCase = true) || raw.contains("unavailable", ignoreCase = true) ->
                "Server par abhi zyada traffic hai. Retry dabayein, app automatically doosre free model par switch kar dega."
            else -> raw.ifBlank { "Request failed. Check connection and try again." }
        }
    }

    private fun formatLatency(elapsedMs: Long): String {
        return if (elapsedMs < 1000L) {
            "${elapsedMs.coerceAtLeast(1L)}ms"
        } else {
            String.format(Locale.US, "%.1fs", elapsedMs / 1000.0)
        }
    }

    private fun findFirstSentenceEnd(text: String): Int {
        val terminators = listOf(". ", "! ", "? ", "। ", "\n")
        var best = -1
        for (term in terminators) {
            val idx = text.indexOf(term)
            if (idx >= 0) {
                val end = idx + term.length
                if (best == -1 || end < best) best = end
            }
        }
        return best
    }

    override fun onCleared() {
        super.onCleared()
        voiceController.release()
    }
}
