package com.example.data.autonomy

import com.example.data.local.MiniAppEntity
import com.example.data.model.AssistantSettings
import com.example.data.model.DeviceActionResult
import com.example.data.model.HologramStyle
import com.example.data.model.LanguageMode
import com.example.data.model.NeonAccent
import com.example.data.model.PersonaStyle
import com.example.data.model.VoicePreset
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class SelfConfigOutcome(
    val updatedSettings: AssistantSettings? = null,
    val newShortcut: Pair<String, String>? = null,
    val newMiniApp: MiniAppEntity? = null,
    val triggerAutoHeal: Boolean = false,
    val triggerUpdateCheck: Boolean = false,
    val triggerClearChat: Boolean = false,
    val toggleBackground: Boolean? = null,
    val summary: String = "",
    val spokenReply: String = ""
)

sealed interface InstantSelfCommand {
    data class ApplyConfig(val outcome: SelfConfigOutcome) : InstantSelfCommand
    data object RunAutoHeal : InstantSelfCommand
    data object CheckOtaUpgrade : InstantSelfCommand
}

/**
 * Autonomous self-reconfiguration engine.
 * Allows Nova to safely reconfigure its own name, user title, theme, hologram geometry,
 * language, persona, voice speed/pitch, persistent shortcuts, and declarative Mini-Apps
 * from natural commands — zero manual settings clicks or prohibited DCL required.
 */
object SelfModificationEngine {

    private val SELF_CONFIG_TAG_REGEX = Regex("\\[SELF_CONFIG:(\\{[^\\n]*\\})\\]")
    private val RENAME_SELF_REGEX = Regex(
        "(?:apna\\s+naam|tera\\s+naam|change\\s+your\\s+name\\s+to|rename\\s+(?:yourself|app)\\s+to)\\s+([a-zA-Z0-9 _-]{2,24})(?:\\s+(?:rakho|rakh\\s*lo|karo|kar\\s*lo|kardo|set\\s*karo))?",
        RegexOption.IGNORE_CASE
    )
    private val USER_TITLE_REGEX = Regex(
        "(?:mujhe|call\\s+me)\\s+([a-zA-Z0-9 _-]{2,20})\\s*(?:bolo|bulao|kaho)?$",
        RegexOption.IGNORE_CASE
    )

    fun extractSelfConfigJson(raw: String): Pair<String, String?> {
        if (!raw.contains("[SELF_CONFIG:")) {
            return raw.trim() to null
        }
        val match = SELF_CONFIG_TAG_REGEX.find(raw)
        val json = match?.groupValues?.getOrNull(1)
        val clean = raw.replace(SELF_CONFIG_TAG_REGEX, "").trim()
        return clean to json
    }

    fun applySelfConfigJson(
        jsonStr: String,
        current: AssistantSettings
    ): SelfConfigOutcome? {
        return try {
            val obj = JSONObject(jsonStr)
            var next = current
            var changedSettings = false
            val notes = mutableListOf<String>()

            obj.optString("assistantName", "").trim().takeIf { it.isNotEmpty() }?.let {
                next = next.copy(assistantName = it.take(40))
                changedSettings = true
                notes.add("Name → ${next.assistantName}")
            }
            obj.optString("userTitle", "").trim().takeIf { it.isNotEmpty() }?.let {
                next = next.copy(userTitle = it.take(30))
                changedSettings = true
                notes.add("Title → ${next.userTitle}")
            }
            obj.optString("languageMode", "").trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }?.let { id ->
                val lang = LanguageMode.fromId(id)
                next = next.copy(languageMode = lang)
                changedSettings = true
                notes.add("Language → ${lang.displayName}")
            }
            obj.optString("personaStyle", "").trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }?.let { id ->
                val persona = PersonaStyle.fromId(id)
                next = next.copy(personaStyle = persona)
                changedSettings = true
                notes.add("Persona → ${persona.displayName}")
            }
            obj.optString("neonAccent", "").trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }?.let { id ->
                val accent = NeonAccent.fromId(id)
                next = next.copy(neonAccent = accent)
                changedSettings = true
                notes.add("Theme → ${accent.displayName}")
            }
            obj.optString("hologramStyle", "").trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }?.let { id ->
                val holo = HologramStyle.fromId(id)
                next = next.copy(hologramStyle = holo)
                changedSettings = true
                notes.add("Hologram → ${holo.displayName}")
            }
            obj.optString("voicePreset", "").trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }?.let { id ->
                val preset = VoicePreset.fromId(id)
                next = next.copy(voicePreset = preset, voicePitch = preset.pitch, voiceSpeed = preset.speed)
                changedSettings = true
                notes.add("Voice → ${preset.label}")
            }
            if (obj.has("voicePitch")) {
                val p = obj.optDouble("voicePitch", next.voicePitch.toDouble()).toFloat().coerceIn(0.6f, 1.6f)
                next = next.copy(voicePitch = p)
                changedSettings = true
            }
            if (obj.has("voiceSpeed")) {
                val sp = obj.optDouble("voiceSpeed", next.voiceSpeed.toDouble()).toFloat().coerceIn(0.6f, 1.8f)
                next = next.copy(voiceSpeed = sp)
                changedSettings = true
            }
            if (obj.has("autoSpeak")) {
                next = next.copy(autoSpeak = obj.optBoolean("autoSpeak", next.autoSpeak))
                changedSettings = true
            }

            var shortcut: Pair<String, String>? = null
            obj.optJSONObject("addShortcut")?.let { sc ->
                val trigger = sc.optString("trigger", "").trim()
                val action = sc.optString("action", "").trim()
                if (trigger.isNotEmpty() && action.isNotEmpty()) {
                    shortcut = trigger to action
                    notes.add("Shortcut: \"$trigger\"")
                }
            }

            var miniApp: MiniAppEntity? = null
            obj.optJSONObject("createMiniApp")?.let { ma ->
                val title = ma.optString("title", "").trim()
                val rawKind = ma.optString("kind", "counter").trim().lowercase(Locale.ROOT)
                val kind = when (rawKind) {
                    "checklist", "live_widget", "note" -> rawKind
                    else -> "counter"
                }
                if (title.isNotEmpty()) {
                    val stateObj = JSONObject().apply {
                        when (kind) {
                            "counter" -> {
                                put("count", ma.optInt("count", 0))
                                put("target", ma.optInt("target", 8).coerceAtLeast(1))
                                put("unit", ma.optString("unit", "times").ifBlank { "times" })
                            }
                            "checklist" -> {
                                val srcItems = ma.optJSONArray("items") ?: JSONArray()
                                val normalized = JSONArray()
                                for (i in 0 until srcItems.length()) {
                                    val label = srcItems.optString(i, "").trim()
                                    if (label.isNotEmpty()) {
                                        normalized.put(JSONObject().put("text", label).put("done", false))
                                    }
                                }
                                if (normalized.length() == 0) {
                                    normalized.put(JSONObject().put("text", "First task").put("done", false))
                                }
                                put("items", normalized)
                            }
                            "live_widget" -> {
                                put("command", ma.optString("command", title).ifBlank { title })
                                put("subtitle", ma.optString("unit", "1-Tap Live Run"))
                            }
                            "note" -> {
                                put("text", ma.optString("text", ma.optString("unit", "")))
                            }
                        }
                    }
                    miniApp = MiniAppEntity(
                        title = title.take(50),
                        kind = kind,
                        stateJson = stateObj.toString()
                    )
                    notes.add("Mini-App: $title")
                }
            }

            val autoHeal = obj.optBoolean("runAutoHeal", false)
            val checkUpdate = obj.optBoolean("checkUpdate", false)
            val clearChat = obj.optBoolean("clearChat", false)
            val toggleBg = if (obj.has("backgroundService")) obj.optBoolean("backgroundService") else null

            val summary = notes.joinToString(" · ").ifBlank { "Self-configuration updated" }
            SelfConfigOutcome(
                updatedSettings = if (changedSettings) next else null,
                newShortcut = shortcut,
                newMiniApp = miniApp,
                triggerAutoHeal = autoHeal,
                triggerUpdateCheck = checkUpdate,
                triggerClearChat = clearChat,
                toggleBackground = toggleBg,
                summary = summary,
                spokenReply = "Ho gaya Boss: $summary."
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Zero-latency offline self-modification parser for direct UI/theme/identity/healing commands
     * so basic self-changes succeed even with slow or zero internet.
     */
    fun tryParseInstantSelfCommand(
        rawInput: String,
        current: AssistantSettings
    ): InstantSelfCommand? {
        val q = rawInput.trim()
        val lower = q.lowercase(Locale.ROOT)
        if (q.length > 140 || lower.contains("```") || lower.contains("code") || lower.contains("kotlin")) {
            return null
        }

        if (lower in setOf("auto heal", "self heal", "khud ko fix karo", "fix yourself", "auto repair", "health check")) {
            return InstantSelfCommand.RunAutoHeal
        }

        if (lower.contains("check update") || lower.contains("check upgrade") ||
            lower.contains("update check") || lower.contains("self upgrade") ||
            lower.contains("khud upgrade") || lower.contains("naya version")
        ) {
            return InstantSelfCommand.CheckOtaUpgrade
        }

        RENAME_SELF_REGEX.find(q)?.let { match ->
            val candidate = match.groupValues[1]
                .replace(Regex("\\s+(?:rakho|rakh\\s*lo|karo|kar\\s*lo|kardo|set\\s*karo)$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (candidate.length in 2..24) {
                val updated = current.copy(assistantName = candidate)
                return InstantSelfCommand.ApplyConfig(
                    SelfConfigOutcome(
                        updatedSettings = updated,
                        summary = "Name changed to $candidate",
                        spokenReply = "Ab se mera naam $candidate hai, ${current.userTitle}."
                    )
                )
            }
        }

        if (lower.startsWith("mujhe ") || lower.startsWith("call me ")) {
            USER_TITLE_REGEX.find(q)?.let { m ->
                val title = m.groupValues[1].trim()
                if (title.length in 2..20) {
                    val updated = current.copy(userTitle = title)
                    return InstantSelfCommand.ApplyConfig(
                        SelfConfigOutcome(
                            updatedSettings = updated,
                            summary = "User title → $title",
                            spokenReply = "Theek hai, ab main aapko $title kahunga."
                        )
                    )
                }
            }
        }

        val themeWord = lower.contains("theme") || lower.contains("color") || lower.contains("rang")
        if (themeWord) {
            val accent = when {
                lower.contains("violet") || lower.contains("purple") -> NeonAccent.VIOLET
                lower.contains("emerald") || lower.contains("green") -> NeonAccent.EMERALD
                lower.contains("amber") || lower.contains("gold") || lower.contains("yellow") -> NeonAccent.AMBER
                lower.contains("rose") || lower.contains("pink") || lower.contains("red") -> NeonAccent.ROSE
                lower.contains("cyan") || lower.contains("blue") -> NeonAccent.CYAN
                else -> null
            }
            if (accent != null) {
                return InstantSelfCommand.ApplyConfig(
                    SelfConfigOutcome(
                        updatedSettings = current.copy(neonAccent = accent),
                        summary = "Theme → ${accent.displayName}",
                        spokenReply = "Theme ${accent.displayName} par update ho gayi hai."
                    )
                )
            }
        }

        if (lower.contains("hologram") || lower.contains("avatar")) {
            val holo = when {
                lower.contains("prism") -> HologramStyle.CYBER_PRISM
                lower.contains("lattice") || lower.contains("neural") -> HologramStyle.NEURAL_LATTICE
                lower.contains("orbital") || lower.contains("sphere") -> HologramStyle.ORBITAL_CORE
                else -> null
            }
            if (holo != null) {
                return InstantSelfCommand.ApplyConfig(
                    SelfConfigOutcome(
                        updatedSettings = current.copy(hologramStyle = holo),
                        summary = "Hologram → ${holo.displayName}",
                        spokenReply = "3D hologram ${holo.displayName} me badal diya hai."
                    )
                )
            }
        }

        if (lower.contains("mein bolo") || lower.contains("me bolo") || lower.contains("speak in ") || lower.contains("language ")) {
            val lang = when {
                lower.contains("hinglish") -> LanguageMode.HINGLISH
                lower.contains("hindi") -> LanguageMode.HINDI
                lower.contains("english") -> LanguageMode.ENGLISH
                else -> null
            }
            if (lang != null) {
                return InstantSelfCommand.ApplyConfig(
                    SelfConfigOutcome(
                        updatedSettings = current.copy(languageMode = lang),
                        summary = "Language → ${lang.displayName}",
                        spokenReply = "Language ${lang.displayName} par set kar di hai."
                    )
                )
            }
        }

        return null
    }

    fun toActionResult(outcome: SelfConfigOutcome): DeviceActionResult = DeviceActionResult(
        success = true,
        actionType = "self_upgrade",
        summary = "Self-Modified · ${outcome.summary}",
        spokenReply = outcome.spokenReply
    )
}
