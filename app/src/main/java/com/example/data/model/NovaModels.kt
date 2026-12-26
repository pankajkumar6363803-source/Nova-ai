package com.example.data.model

import androidx.compose.ui.graphics.Color

enum class AppTab {
    ASSISTANT,
    CODE_STUDIO,
    CONTROL,
    CUSTOMIZE
}

enum class AvatarState(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    EXECUTING("Executing"),
    CODING("Coding")
}

enum class NeonAccent(
    val id: String,
    val displayName: String,
    val primary: Color,
    val secondary: Color,
    val glow: Color
) {
    CYAN(
        id = "cyan",
        displayName = "Cyber Cyan",
        primary = Color(0xFF00F0FF),
        secondary = Color(0xFF7C4DFF),
        glow = Color(0xFF00C8FF)
    ),
    VIOLET(
        id = "violet",
        displayName = "Quantum Violet",
        primary = Color(0xFFA855F7),
        secondary = Color(0xFF38BDF8),
        glow = Color(0xFF8B5CF6)
    ),
    EMERALD(
        id = "emerald",
        displayName = "Emerald Pulse",
        primary = Color(0xFF00FFA3),
        secondary = Color(0xFF00D4FF),
        glow = Color(0xFF10B981)
    ),
    AMBER(
        id = "amber",
        displayName = "Solar Amber",
        primary = Color(0xFFFFB703),
        secondary = Color(0xFFFF4D8D),
        glow = Color(0xFFF59E0B)
    ),
    ROSE(
        id = "rose",
        displayName = "Hyper Rose",
        primary = Color(0xFFFF3D8B),
        secondary = Color(0xFF7C4DFF),
        glow = Color(0xFFF43F5E)
    );

    companion object {
        fun fromId(id: String): NeonAccent = entries.find { it.id == id } ?: CYAN
    }
}

enum class HologramStyle(val id: String, val displayName: String, val subtitle: String) {
    ORBITAL_CORE("orbital", "Orbital Core", "3D sphere with gyro rings"),
    NEURAL_LATTICE("lattice", "Neural Lattice", "Interconnected quantum nodes"),
    CYBER_PRISM("prism", "Cyber Prism", "Rotating wireframe octahedron");

    companion object {
        fun fromId(id: String): HologramStyle = entries.find { it.id == id } ?: ORBITAL_CORE
    }
}

enum class LanguageMode(val id: String, val displayName: String, val ttsLocale: String) {
    HINGLISH("hinglish", "Hinglish", "en-IN"),
    HINDI("hindi", "Hindi", "hi-IN"),
    ENGLISH("english", "English", "en-US");

    companion object {
        fun fromId(id: String): LanguageMode = entries.find { it.id == id } ?: HINGLISH
    }
}

enum class PersonaStyle(val id: String, val displayName: String, val instructionHint: String) {
    HUMAN_FRIENDLY(
        "friendly",
        "Human Friendly",
        "Talk warmly, naturally, like a super-smart real human friend who deeply cares, uses natural conversational phrasing, and stays crisp and accurate."
    ),
    JARVIS_PRO(
        "jarvis",
        "Executive",
        "Talk sharply, calmly, respectfully, and concisely like a futuristic command intelligence addressing its owner."
    ),
    CODING_GENIUS(
        "coder",
        "Senior Coder",
        "Think like a principal software engineer: direct, technically exact, clean production-ready code, zero fluff."
    ),
    ENERGETIC(
        "energetic",
        "Hyper Companion",
        "Be upbeat, ultra-responsive, encouraging, and quick-witted while keeping every fact 100% accurate."
    );

    companion object {
        fun fromId(id: String): PersonaStyle = entries.find { it.id == id } ?: HUMAN_FRIENDLY
    }
}

enum class VoiceEngineMode(val id: String, val displayName: String) {
    SYSTEM_TTS("system", "Device Voice"),
    CUSTOM_LINK_API("custom_api", "Voice Link / API"),
    AUDIO_SAMPLE("audio_sample", "My Voice Clip");

    companion object {
        fun fromId(id: String): VoiceEngineMode = entries.find { it.id == id } ?: SYSTEM_TTS
    }
}

enum class VoicePreset(
    val id: String,
    val label: String,
    val pitch: Float,
    val speed: Float
) {
    NATURAL("natural", "Natural", 1.0f, 1.04f),
    DEEP_MALE("deep", "Deep", 0.78f, 0.96f),
    WARM_FEMALE("warm", "Warm", 1.20f, 1.02f),
    CYBER_AI("cyber", "Cyber", 0.90f, 1.12f),
    HYPER_FAST("fast", "Turbo", 1.05f, 1.32f);

    companion object {
        fun fromId(id: String): VoicePreset = entries.find { it.id == id } ?: NATURAL
    }
}

enum class CodingMode(val id: String, val label: String, val instruction: String) {
    GENERATE("generate", "Build", "Deliver complete, compile-ready, production-grade code with exact imports, full error handling, and concise setup notes. Zero TODOs or omissions."),
    DEBUG("debug", "Fix Bug", "Diagnose every root cause (syntax, types, null-safety, state, edge cases), explain briefly, and output the complete fixed code."),
    EXPLAIN("explain", "Explain", "Give a crisp, accurate step-by-step walkthrough covering flow, edge cases, and time/space complexity."),
    OPTIMIZE("optimize", "Optimize", "Refactor for speed, memory, readability, and clean architecture while keeping behavior 100% intact. Output full updated code."),
    CONVERT("convert", "Convert", "Port the complete logic idiomatically into the target language preserving every edge case and behavior.")
}

data class AssistantSettings(
    val assistantName: String = "Nova",
    val userTitle: String = "Boss",
    val languageMode: LanguageMode = LanguageMode.HINGLISH,
    val personaStyle: PersonaStyle = PersonaStyle.HUMAN_FRIENDLY,
    val neonAccent: NeonAccent = NeonAccent.CYAN,
    val hologramStyle: HologramStyle = HologramStyle.ORBITAL_CORE,
    val voiceEngineMode: VoiceEngineMode = VoiceEngineMode.SYSTEM_TTS,
    val voicePreset: VoicePreset = VoicePreset.NATURAL,
    val voiceName: String = "",
    val voicePitch: Float = 1.0f,
    val voiceSpeed: Float = 1.05f,
    val customVoiceLink: String = "",
    val customVoiceApiUrl: String = "",
    val customVoiceApiKey: String = "",
    val customGreetingUri: String = "",
    val customVoiceLabel: String = "",
    val playClipBeforeReply: Boolean = true,
    val autoSpeak: Boolean = true,
    val backgroundServiceEnabled: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val hapticFeedback: Boolean = true,
    val customAiEnabled: Boolean = false,
    val customAiEndpoint: String = "",
    val customAiApiKey: String = "",
    val customAiModel: String = "",
    val customAiFallbackToCloud: Boolean = true
)

data class VoiceOption(
    val name: String,
    val label: String,
    val locale: String
)

data class CodeBlock(
    val language: String,
    val code: String
)

data class DeviceActionResult(
    val success: Boolean,
    val actionType: String,
    val summary: String,
    val spokenReply: String
)

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(val text: String) : AiStreamState
    data class Error(val message: String) : AiStreamState
}

data class DeviceTelemetry(
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val flashlightOn: Boolean = false,
    val mediaVolume: Int = 0,
    val maxVolume: Int = 15,
    val wifiEnabled: Boolean = true
)
