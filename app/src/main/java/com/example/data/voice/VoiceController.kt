package com.example.data.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.AssistantSettings
import com.example.data.model.VoiceEngineMode
import com.example.data.model.VoiceOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.sin

private const val TAG = "VoiceController"
private val CODE_BLOCK_SPEECH_REGEX = Regex("```[\\s\\S]*?```")
private val ACTION_TAG_SPEECH_REGEX = Regex("\\[ACTION:[^]]*]")
private val MARKDOWN_SYMBOLS_REGEX = Regex("[*_`#~>]")
private val MULTI_SPACE_REGEX = Regex("\\s+")

class VoiceController(private val context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val customVoiceEngine = CustomVoiceEngine(appContext)

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speakingPulseJob: Job? = null
    private var customSynthJob: Job? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isRecordingVoice = MutableStateFlow(false)
    val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _audioAmplitude = MutableStateFlow(0f)
    val audioAmplitude: StateFlow<Float> = _audioAmplitude.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _customVoiceStatus = MutableStateFlow<String?>(null)
    val customVoiceStatus: StateFlow<String?> = _customVoiceStatus.asStateFlow()

    private var currentOnResult: ((String) -> Unit)? = null
    private var currentOnError: ((String) -> Unit)? = null

    init {
        // Defer TTS service IPC binding past first frame so startup sync completes well under 1000ms.
        scope.launch {
            delay(400L)
            if (tts == null) initTts()
        }
    }

    private fun initTts() {
        if (tts != null) return
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    loadVoices()
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                            startSpeakingPulse()
                        }

                        override fun onDone(utteranceId: String?) {
                            if (utteranceId?.endsWith("_LAST") == true) {
                                _isSpeaking.value = false
                                stopSpeakingPulse()
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                            stopSpeakingPulse()
                        }
                    })
                } else {
                    Log.e(TAG, "TTS initialization failed with status $status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create TextToSpeech", e)
        }
    }

    private fun loadVoices() {
        val engine = tts ?: return
        val list = try {
            engine.voices
                ?.filter { !it.isNetworkConnectionRequired }
                ?.sortedWith(
                    compareBy<android.speech.tts.Voice>(
                        {
                            when (it.locale.language) {
                                "hi" -> 0
                                "en" -> 1
                                else -> 2
                            }
                        },
                        { it.locale.country },
                        { it.name }
                    )
                )
                ?.map { voice ->
                    val displayLocale = "${voice.locale.displayLanguage} (${voice.locale.country.ifBlank { "Global" }})"
                    val shortId = voice.name.substringAfterLast("-").take(14)
                    VoiceOption(
                        name = voice.name,
                        label = "$displayLocale · $shortId",
                        locale = voice.locale.toLanguageTag()
                    )
                }
                .orEmpty()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to list TTS voices", e)
            emptyList()
        }
        _availableVoices.value = list
    }

    private fun startSpeakingPulse() {
        speakingPulseJob?.cancel()
        speakingPulseJob = scope.launch {
            var t = 0f
            while (isActive && _isSpeaking.value) {
                t += 0.28f
                val wave = (0.45f + 0.35f * sin(t) + 0.18f * sin(t * 2.3f)).coerceIn(0.15f, 1f)
                _audioAmplitude.value = wave
                delay(40L)
            }
            if (!_isListening.value) _audioAmplitude.value = 0f
        }
    }

    private fun stopSpeakingPulse() {
        speakingPulseJob?.cancel()
        speakingPulseJob = null
        if (!_isListening.value) {
            _audioAmplitude.value = 0f
        }
    }

    fun applySettings(settings: AssistantSettings) {
        val engine = tts ?: return
        if (!ttsReady) return
        try {
            engine.setPitch(settings.voicePitch.coerceIn(0.6f, 1.6f))
            engine.setSpeechRate(settings.voiceSpeed.coerceIn(0.6f, 1.8f))

            if (settings.voiceName.isNotBlank()) {
                val chosen = engine.voices?.firstOrNull { it.name == settings.voiceName }
                if (chosen != null) {
                    engine.voice = chosen
                    return
                }
            }

            val localeParts = settings.languageMode.ttsLocale.split("-")
            val targetLocale = if (localeParts.size == 2) {
                Locale(localeParts[0], localeParts[1])
            } else {
                Locale(settings.languageMode.ttsLocale)
            }
            val result = engine.setLanguage(targetLocale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.language = Locale.US
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error applying TTS settings", e)
        }
    }

    fun speak(
        text: String,
        settings: AssistantSettings,
        forceSpeak: Boolean = false,
        onStatus: ((String) -> Unit)? = null
    ) {
        if (!forceSpeak && !settings.autoSpeak) return
        val cleanText = cleanForSpeech(text)
        if (cleanText.isBlank()) return

        stopSpeaking()

        when (settings.voiceEngineMode) {
            VoiceEngineMode.CUSTOM_LINK_API -> {
                if (settings.customVoiceLink.isBlank() && settings.customVoiceApiUrl.isBlank()) {
                    _customVoiceStatus.value = "Paste a voice link or audio URL in Voice Studio."
                    speakWithSystemTts(cleanText, settings)
                    return
                }
                val parsed = customVoiceEngine.parseVoiceLink(
                    settings.customVoiceLink,
                    settings.customVoiceApiUrl
                )
                customSynthJob = scope.launch {
                    _customVoiceStatus.value = "Applying custom voice…"
                    val result = customVoiceEngine.synthesizeToAudioFile(cleanText, settings)
                    if (result.success && result.audioFile != null) {
                        _customVoiceStatus.value = result.message
                        onStatus?.invoke(result.message)
                        customVoiceEngine.playSource(
                            sourcePathOrUri = result.audioFile.absolutePath,
                            playbackSpeed = settings.voiceSpeed,
                            playbackPitch = settings.voicePitch,
                            onStart = {
                                _isSpeaking.value = true
                                startSpeakingPulse()
                            },
                            onComplete = {
                                _isSpeaking.value = false
                                stopSpeakingPulse()
                            },
                            onError = { err ->
                                _isSpeaking.value = false
                                stopSpeakingPulse()
                                _customVoiceStatus.value = err
                                onStatus?.invoke(err)
                            }
                        )
                        // For direct audio clip URLs (not TTS API), also speak dynamic answer after if requested
                        if (parsed is ParsedVoiceLink.DirectAudio && !forceSpeak && cleanText.length > 2) {
                            onStatus?.invoke("Direct clip played · Add Voice API key for live cloned replies")
                        }
                    } else {
                        _customVoiceStatus.value = result.message
                        onStatus?.invoke(result.message)
                        // Transparent fallback to customized device voice so user always gets spoken response
                        speakWithSystemTts(cleanText, settings)
                    }
                }
            }

            VoiceEngineMode.AUDIO_SAMPLE -> {
                val clipUri = settings.customGreetingUri
                if (clipUri.isNotBlank() && (forceSpeak || settings.playClipBeforeReply)) {
                    customVoiceEngine.playSource(
                        sourcePathOrUri = clipUri,
                        playbackSpeed = settings.voiceSpeed,
                        playbackPitch = settings.voicePitch,
                        onStart = {
                            _isSpeaking.value = true
                            startSpeakingPulse()
                        },
                        onComplete = {
                            _isSpeaking.value = false
                            stopSpeakingPulse()
                            if (!forceSpeak) {
                                speakWithSystemTts(cleanText, settings)
                            }
                        },
                        onError = { err ->
                            _isSpeaking.value = false
                            stopSpeakingPulse()
                            _customVoiceStatus.value = err
                            speakWithSystemTts(cleanText, settings)
                        }
                    )
                } else {
                    speakWithSystemTts(cleanText, settings)
                }
            }

            VoiceEngineMode.SYSTEM_TTS -> {
                speakWithSystemTts(cleanText, settings)
            }
        }
    }

    /**
     * Plays a saved/recorded custom voice clip directly for instant preview.
     */
    fun playClipDirect(
        pathOrUri: String,
        settings: AssistantSettings,
        onError: (String) -> Unit = {}
    ) {
        stopSpeaking()
        customVoiceEngine.playSource(
            sourcePathOrUri = pathOrUri,
            playbackSpeed = settings.voiceSpeed,
            playbackPitch = settings.voicePitch,
            onStart = {
                _isSpeaking.value = true
                startSpeakingPulse()
            },
            onComplete = {
                _isSpeaking.value = false
                stopSpeakingPulse()
            },
            onError = { err ->
                _isSpeaking.value = false
                stopSpeakingPulse()
                _customVoiceStatus.value = err
                onError(err)
            }
        )
    }

    fun startRecordingSample(): Boolean {
        stopSpeaking()
        stopListening()
        val file = customVoiceEngine.startRecordingMyVoice()
        val started = file != null
        _isRecordingVoice.value = started
        if (started) {
            _customVoiceStatus.value = "Recording your voice sample…"
        } else {
            _customVoiceStatus.value = "Could not start microphone recorder."
        }
        return started
    }

    fun stopRecordingSample(): File? {
        val recorded = customVoiceEngine.stopRecordingMyVoice()
        _isRecordingVoice.value = false
        if (recorded != null) {
            _customVoiceStatus.value = "Voice sample saved!"
        } else {
            _customVoiceStatus.value = "Recording was too short. Try again."
        }
        return recorded
    }

    /**
     * Streams a single sentence immediately into Android TTS while the reply is still
     * arriving from the backend so the user hears speech within ~1 second.
     */
    fun speakStreamingChunk(
        sentence: String,
        settings: AssistantSettings,
        isFirst: Boolean,
        isLast: Boolean
    ) {
        if (!settings.autoSpeak || settings.voiceEngineMode != VoiceEngineMode.SYSTEM_TTS) return
        val engine = tts ?: run {
            initTts()
            return
        }
        if (!ttsReady) return
        val clean = cleanForSpeech(sentence)
        if (clean.isBlank() && !isLast) return
        if (isFirst) applySettings(settings)
        val queueMode = if (isFirst) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val suffix = if (isLast) "_LAST" else "_STREAM"
        val utterance = if (clean.isBlank()) " " else clean
        engine.speak(utterance, queueMode, null, "${UUID.randomUUID()}$suffix")
    }

    /**
     * Speaks full text without artificial character truncation by splitting long answers
     * into smooth sentence-aware sequential TTS utterances.
     */
    private fun speakWithSystemTts(cleanText: String, settings: AssistantSettings) {
        val engine = tts ?: run {
            initTts()
            return
        }
        if (!ttsReady) return

        applySettings(settings)
        val chunks = chunkSpeechText(cleanText, maxChunkSize = 1800)
        val baseId = UUID.randomUUID().toString()
        chunks.forEachIndexed { idx, chunk ->
            val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val suffix = if (idx == chunks.lastIndex) "_LAST" else "_$idx"
            engine.speak(chunk, queueMode, null, "$baseId$suffix")
        }
    }

    private fun chunkSpeechText(text: String, maxChunkSize: Int): List<String> {
        if (text.length <= maxChunkSize) return listOf(text)
        val chunks = mutableListOf<String>()
        var remaining = text
        while (remaining.length > maxChunkSize) {
            val window = remaining.substring(0, maxChunkSize)
            val splitAt = listOf(
                window.lastIndexOf(". "),
                window.lastIndexOf("। "),
                window.lastIndexOf("! "),
                window.lastIndexOf("? "),
                window.lastIndexOf(" ")
            ).firstOrNull { it > maxChunkSize / 2 } ?: maxChunkSize
            chunks.add(remaining.substring(0, splitAt + 1).trim())
            remaining = remaining.substring(splitAt + 1).trim()
        }
        if (remaining.isNotBlank()) chunks.add(remaining)
        return chunks
    }

    fun stopSpeaking() {
        customSynthJob?.cancel()
        customSynthJob = null
        customVoiceEngine.stopPlayback()
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _isSpeaking.value = false
        stopSpeakingPulse()
    }

    fun startListening(
        settings: AssistantSettings,
        onResult: (String) -> Unit,
        onError: (String) -> Unit = {}
    ) {
        stopSpeaking()
        _voiceError.value = null
        currentOnResult = onResult
        currentOnError = onError

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            val msg = "Speech recognition service is unavailable on this device."
            _voiceError.value = msg
            onError(msg)
            return
        }

        scope.launch {
            try {
                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                speechRecognizer = recognizer

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _partialText.value = ""
                    }

                    override fun onBeginningOfSpeech() {
                        _isListening.value = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _audioAmplitude.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _isListening.value = false
                        _audioAmplitude.value = 0f
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _audioAmplitude.value = 0f
                        val message = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "No speech detected. Try speaking again."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out. Tap to speak."
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during voice capture."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                            else -> "Voice recognition interrupted (code $error)."
                        }
                        if (error != SpeechRecognizer.ERROR_CLIENT) {
                            _voiceError.value = message
                            currentOnError?.invoke(message)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _audioAmplitude.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val spoken = matches?.firstOrNull()?.trim().orEmpty()
                        _partialText.value = ""
                        if (spoken.isNotBlank()) {
                            currentOnResult?.invoke(spoken)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        _partialText.value = partial
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, settings.languageMode.ttsLocale)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 850L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 600L)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to ${settings.assistantName}")
                }
                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SpeechRecognizer", e)
                _isListening.value = false
                val msg = e.localizedMessage ?: "Could not start microphone."
                _voiceError.value = msg
                onError(msg)
            }
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
        _isListening.value = false
        _partialText.value = ""
        if (!_isSpeaking.value) {
            _audioAmplitude.value = 0f
        }
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun setStatusMessage(msg: String?) {
        _customVoiceStatus.value = msg
    }

    private fun cleanForSpeech(raw: String): String {
        return raw
            .replace(CODE_BLOCK_SPEECH_REGEX, "Code block shown on screen. ")
            .replace(ACTION_TAG_SPEECH_REGEX, "")
            .replace(MARKDOWN_SYMBOLS_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun release() {
        stopSpeaking()
        stopListening()
        customVoiceEngine.release()
        try {
            speechRecognizer?.destroy()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        tts = null
    }
}
