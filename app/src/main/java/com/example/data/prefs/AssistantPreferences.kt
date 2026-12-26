package com.example.data.prefs

import android.content.Context
import com.example.data.model.AssistantSettings
import com.example.data.model.HologramStyle
import com.example.data.model.LanguageMode
import com.example.data.model.NeonAccent
import com.example.data.model.PersonaStyle
import com.example.data.model.VoiceEngineMode
import com.example.data.model.VoicePreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AssistantPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AssistantSettings> = _settings.asStateFlow()

    private fun loadSettings(): AssistantSettings = AssistantSettings(
        assistantName = prefs.getString(KEY_NAME, "Nova")?.takeIf { it.isNotBlank() } ?: "Nova",
        userTitle = prefs.getString(KEY_USER_TITLE, "Boss")?.takeIf { it.isNotBlank() } ?: "Boss",
        languageMode = LanguageMode.fromId(prefs.getString(KEY_LANGUAGE, LanguageMode.HINGLISH.id).orEmpty()),
        personaStyle = PersonaStyle.fromId(prefs.getString(KEY_PERSONA, PersonaStyle.HUMAN_FRIENDLY.id).orEmpty()),
        neonAccent = NeonAccent.fromId(prefs.getString(KEY_ACCENT, NeonAccent.CYAN.id).orEmpty()),
        hologramStyle = HologramStyle.fromId(prefs.getString(KEY_HOLO_STYLE, HologramStyle.ORBITAL_CORE.id).orEmpty()),
        voiceEngineMode = VoiceEngineMode.fromId(prefs.getString(KEY_VOICE_ENGINE, VoiceEngineMode.SYSTEM_TTS.id).orEmpty()),
        voicePreset = VoicePreset.fromId(prefs.getString(KEY_VOICE_PRESET, VoicePreset.NATURAL.id).orEmpty()),
        voiceName = prefs.getString(KEY_VOICE_NAME, "").orEmpty(),
        voicePitch = prefs.getFloat(KEY_VOICE_PITCH, 1.0f).coerceIn(0.6f, 1.6f),
        voiceSpeed = prefs.getFloat(KEY_VOICE_SPEED, 1.05f).coerceIn(0.6f, 1.8f),
        customVoiceLink = prefs.getString(KEY_CUSTOM_VOICE_LINK, "").orEmpty(),
        customVoiceApiUrl = prefs.getString(KEY_CUSTOM_VOICE_API_URL, "").orEmpty(),
        customVoiceApiKey = prefs.getString(KEY_CUSTOM_VOICE_API_KEY, "").orEmpty(),
        customGreetingUri = prefs.getString(KEY_CUSTOM_GREETING_URI, "").orEmpty(),
        customVoiceLabel = prefs.getString(KEY_CUSTOM_VOICE_LABEL, "").orEmpty(),
        playClipBeforeReply = prefs.getBoolean(KEY_PLAY_CLIP_BEFORE_REPLY, true),
        autoSpeak = prefs.getBoolean(KEY_AUTO_SPEAK, true),
        backgroundServiceEnabled = prefs.getBoolean(KEY_BG_SERVICE, false),
        wakeWordEnabled = prefs.getBoolean(KEY_WAKE_WORD, false),
        hapticFeedback = prefs.getBoolean(KEY_HAPTICS, true),
        customAiEnabled = prefs.getBoolean(KEY_CUSTOM_AI_ENABLED, false),
        customAiEndpoint = prefs.getString(KEY_CUSTOM_AI_ENDPOINT, "").orEmpty(),
        customAiApiKey = prefs.getString(KEY_CUSTOM_AI_API_KEY, "").orEmpty(),
        customAiModel = prefs.getString(KEY_CUSTOM_AI_MODEL, "").orEmpty(),
        customAiFallbackToCloud = prefs.getBoolean(KEY_CUSTOM_AI_FALLBACK, true)
    )

    fun update(transform: (AssistantSettings) -> AssistantSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString(KEY_NAME, next.assistantName.trim().ifEmpty { "Nova" })
            .putString(KEY_USER_TITLE, next.userTitle.trim().ifEmpty { "Boss" })
            .putString(KEY_LANGUAGE, next.languageMode.id)
            .putString(KEY_PERSONA, next.personaStyle.id)
            .putString(KEY_ACCENT, next.neonAccent.id)
            .putString(KEY_HOLO_STYLE, next.hologramStyle.id)
            .putString(KEY_VOICE_ENGINE, next.voiceEngineMode.id)
            .putString(KEY_VOICE_PRESET, next.voicePreset.id)
            .putString(KEY_VOICE_NAME, next.voiceName)
            .putFloat(KEY_VOICE_PITCH, next.voicePitch)
            .putFloat(KEY_VOICE_SPEED, next.voiceSpeed)
            .putString(KEY_CUSTOM_VOICE_LINK, next.customVoiceLink.trim())
            .putString(KEY_CUSTOM_VOICE_API_URL, next.customVoiceApiUrl.trim())
            .putString(KEY_CUSTOM_VOICE_API_KEY, next.customVoiceApiKey.trim())
            .putString(KEY_CUSTOM_GREETING_URI, next.customGreetingUri.trim())
            .putString(KEY_CUSTOM_VOICE_LABEL, next.customVoiceLabel.trim())
            .putBoolean(KEY_PLAY_CLIP_BEFORE_REPLY, next.playClipBeforeReply)
            .putBoolean(KEY_AUTO_SPEAK, next.autoSpeak)
            .putBoolean(KEY_BG_SERVICE, next.backgroundServiceEnabled)
            .putBoolean(KEY_WAKE_WORD, next.wakeWordEnabled)
            .putBoolean(KEY_HAPTICS, next.hapticFeedback)
            .putBoolean(KEY_CUSTOM_AI_ENABLED, next.customAiEnabled)
            .putString(KEY_CUSTOM_AI_ENDPOINT, next.customAiEndpoint.trim())
            .putString(KEY_CUSTOM_AI_API_KEY, next.customAiApiKey.trim())
            .putString(KEY_CUSTOM_AI_MODEL, next.customAiModel.trim())
            .putBoolean(KEY_CUSTOM_AI_FALLBACK, next.customAiFallbackToCloud)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "nova_assistant_prefs"
        private const val KEY_NAME = "assistant_name"
        private const val KEY_USER_TITLE = "user_title"
        private const val KEY_LANGUAGE = "language_mode"
        private const val KEY_PERSONA = "persona_style"
        private const val KEY_ACCENT = "neon_accent"
        private const val KEY_HOLO_STYLE = "hologram_style"
        private const val KEY_VOICE_ENGINE = "voice_engine_mode"
        private const val KEY_VOICE_PRESET = "voice_preset"
        private const val KEY_VOICE_NAME = "voice_name"
        private const val KEY_VOICE_PITCH = "voice_pitch"
        private const val KEY_VOICE_SPEED = "voice_speed"
        private const val KEY_CUSTOM_VOICE_LINK = "custom_voice_link"
        private const val KEY_CUSTOM_VOICE_API_URL = "custom_voice_api_url"
        private const val KEY_CUSTOM_VOICE_API_KEY = "custom_voice_api_key"
        private const val KEY_CUSTOM_GREETING_URI = "custom_greeting_uri"
        private const val KEY_CUSTOM_VOICE_LABEL = "custom_voice_label"
        private const val KEY_PLAY_CLIP_BEFORE_REPLY = "play_clip_before_reply"
        private const val KEY_AUTO_SPEAK = "auto_speak"
        private const val KEY_BG_SERVICE = "bg_service_enabled"
        private const val KEY_WAKE_WORD = "wake_word_enabled"
        private const val KEY_HAPTICS = "haptic_feedback"
        private const val KEY_CUSTOM_AI_ENABLED = "custom_ai_enabled"
        private const val KEY_CUSTOM_AI_ENDPOINT = "custom_ai_endpoint"
        private const val KEY_CUSTOM_AI_API_KEY = "custom_ai_api_key"
        private const val KEY_CUSTOM_AI_MODEL = "custom_ai_model"
        private const val KEY_CUSTOM_AI_FALLBACK = "custom_ai_fallback"
    }
}
