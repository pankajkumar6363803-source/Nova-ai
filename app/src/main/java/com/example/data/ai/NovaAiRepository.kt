package com.example.data.ai

import android.util.Log
import com.example.data.model.AssistantSettings
import com.example.data.model.CodingMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "NovaAiRepository"
private const val FAST_MODEL = "gemini-3.5-flash-lite"
private const val SMART_MODEL = "gemini-4-hydrogen"

// Split timeout budget (<= 60s total) prevents premature timeouts on slow mobile networks
// while keeping failover fast. Fast models still return in ~1s when the network is healthy.
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val ACTION_TAG_REGEX = Regex("\\[ACTION:(\\{[^\\n]*\\})\\]")
private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val COMPLEX_CODING_REGEX = Regex(
    "\\b(code|program|script|algorithm|refactor|debug|architect|kotlin|python|javascript|typescript|java|c\\+\\+|html|css|sql|compose|react|api|database|regex|function|class)\\b",
    RegexOption.IGNORE_CASE
)
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class ParsedAiReply(
    val cleanText: String,
    val actionJson: String?
)

class NovaAiRepository {

    private data class ModelKey(
        val modelName: String,
        val level: ThinkingLevel,
        val systemHash: Int,
        val outputTokens: Int
    )

    // Reuse initialized GenerativeModel instances across turns to avoid per-request setup overhead.
    private val modelCache = ConcurrentHashMap<ModelKey, GenerativeModel>()

    private fun getOrCreateModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: String,
        outputTokens: Int
    ): GenerativeModel {
        val key = ModelKey(modelName, level, systemInstruction.hashCode(), outputTokens)
        return modelCache.getOrPut(key) {
            Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    maxOutputTokens = outputTokens
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = level
                    }
                },
                systemInstruction = content { text(systemInstruction) }
            )
        }
    }

    private fun buildSystemPrompt(settings: AssistantSettings): String {
        val langInstruction = when (settings.languageMode.id) {
            "hindi" -> "Reply in clear natural Hindi (Devanagari script)."
            "english" -> "Reply in crisp natural English."
            else -> "Reply in natural Hinglish (Roman Hindi + English)."
        }

        // Concise system prompt lowers input prefill latency while keeping accuracy high.
        return """
            You are ${settings.assistantName}, an ultra-fast, accurate personal voice assistant on Android. Call user "${settings.userTitle}" naturally.
            Style: ${settings.personaStyle.instructionHint} | $langInstruction
            Rules:
            - Be strictly accurate. Verify facts, math, and code carefully. Never guess fake info.
            - For normal questions/chat: answer directly in 1–3 concise sentences, zero fluff.
            - For coding requests: output complete, bug-free, copy-ready code in ```language ... ``` blocks.
            - For real phone actions, append ONE line at the end: [ACTION:{"type":"..."}]
              Types: flashlight_on, flashlight_off, open_camera, battery, open_app(target:youtube|chrome|maps|whatsapp|calculator|playstore|settings), open_settings(target:wifi|bluetooth|display|sound|battery|general), set_alarm(hour,minute,label), set_timer(seconds,label), dial(target), sms(target,message), web_search(target), open_url(target), volume(value:0-100).
            - Never emit [ACTION:...] for normal Q&A or coding.
        """.trimIndent()
    }

    /**
     * Ensures chat history strictly alternates user -> model -> ... -> model,
     * never starts with model, never ends with user, and never duplicates the current prompt.
     * Prevents malformed turn errors or stalls when prior messages failed.
     */
    private fun sanitizeAlternatingHistory(
        rawHistory: List<Pair<String, String>>,
        currentPrompt: String,
        maxTurns: Int
    ): List<Content> {
        val cleaned = mutableListOf<Pair<String, String>>()
        for ((role, rawText) in rawHistory) {
            val text = rawText.trim()
            if (text.isBlank()) continue
            val normalizedRole = if (role == "user") "user" else "model"
            if (cleaned.isEmpty() && normalizedRole == "model") continue
            val compact = if (text.length > 700) text.take(700) + "…" else text
            if (cleaned.isNotEmpty() && cleaned.last().first == normalizedRole) {
                cleaned[cleaned.lastIndex] = normalizedRole to compact
            } else {
                cleaned.add(normalizedRole to compact)
            }
        }
        // Remove any trailing user turn(s) so history ends with model before sending currentPrompt.
        while (cleaned.isNotEmpty() && cleaned.last().first == "user") {
            cleaned.removeAt(cleaned.lastIndex)
        }
        // Also avoid echoing exact last message if it somehow matched the prompt after error filtering.
        if (cleaned.size >= 2 && cleaned[cleaned.lastIndex - 1].second.equals(currentPrompt.trim(), ignoreCase = true)) {
            cleaned.removeAt(cleaned.lastIndex)
            cleaned.removeAt(cleaned.lastIndex)
        }
        return cleaned.takeLast(maxTurns).map { (role, text) ->
            content(role) { text(text) }
        }
    }

    private fun isComplexCodingQuery(prompt: String): Boolean {
        return (prompt.length > 90 && COMPLEX_CODING_REGEX.containsMatchIn(prompt)) ||
            (prompt.contains("code", ignoreCase = true) && prompt.length > 25) ||
            (prompt.contains("program", ignoreCase = true) && prompt.length > 25) ||
            (prompt.contains("banao", ignoreCase = true) && COMPLEX_CODING_REGEX.containsMatchIn(prompt))
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primaryName: String,
        primaryLevel: ThinkingLevel,
        fallbackName: String,
        fallbackLevel: ThinkingLevel,
        systemInstruction: String,
        outputTokens: Int,
        block: suspend (GenerativeModel) -> T
    ): T {
        val primary = getOrCreateModel(primaryName, primaryLevel, systemInstruction, outputTokens)
        val fallback = getOrCreateModel(fallbackName, fallbackLevel, systemInstruction, outputTokens)
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "$primaryName timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $fallbackName", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "$primaryName transient error; failing over to $fallbackName", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamAssistantReply(
        prompt: String,
        history: List<Pair<String, String>>,
        settings: AssistantSettings
    ): Flow<String> = flow {
        val systemInstruction = buildSystemPrompt(settings)
        val needsHeavyCoding = isComplexCodingQuery(prompt)
        val formattedHistory = sanitizeAlternatingHistory(
            rawHistory = history,
            currentPrompt = prompt,
            maxTurns = if (needsHeavyCoding) 6 else 8
        )

        val accumulated = StringBuilder()
        val outputTokens = if (needsHeavyCoding) 8192 else 2048

        val primaryName = if (needsHeavyCoding) SMART_MODEL else FAST_MODEL
        val primaryLevel = if (needsHeavyCoding) ThinkingLevel.LOW else ThinkingLevel.MINIMAL
        val fallbackName = if (needsHeavyCoding) FAST_MODEL else SMART_MODEL
        val fallbackLevel = if (needsHeavyCoding) ThinkingLevel.MINIMAL else ThinkingLevel.LOW

        runWithFallback(
            primaryName = primaryName,
            primaryLevel = primaryLevel,
            fallbackName = fallbackName,
            fallbackLevel = fallbackLevel,
            systemInstruction = systemInstruction,
            outputTokens = outputTokens
        ) { model ->
            accumulated.clear()
            val stream = if (formattedHistory.isEmpty()) {
                model.generateContentStream(prompt)
            } else {
                val chat = model.startChat(history = formattedHistory)
                chat.sendMessageStream(prompt)
            }
            stream.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
        }
    }

    fun streamCodingResponse(
        prompt: String,
        language: String,
        mode: CodingMode,
        settings: AssistantSettings
    ): Flow<String> = flow {
        val systemInstruction = """
            You are ${settings.assistantName}'s Elite Coding Studio engine.
            Mode: ${mode.label} — ${mode.instruction}. Language: $language.
            Return accurate, bug-free, COMPLETE copy-ready code in ```$language ... ``` blocks with a brief ${settings.languageMode.displayName} explanation. No placeholders or TODOs.
        """.trimIndent()

        val fullPrompt = if (language.equals("Auto", ignoreCase = true)) {
            prompt
        } else {
            "Language: $language\nMode: ${mode.label}\nRequest:\n$prompt"
        }

        val accumulated = StringBuilder()
        runWithFallback(
            primaryName = SMART_MODEL,
            primaryLevel = ThinkingLevel.LOW,
            fallbackName = FAST_MODEL,
            fallbackLevel = ThinkingLevel.MINIMAL,
            systemInstruction = systemInstruction,
            outputTokens = 8192
        ) { model ->
            accumulated.clear()
            model.generateContentStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
        }
    }

    fun parseActionTag(raw: String): ParsedAiReply {
        if (!raw.contains("[ACTION:")) {
            return ParsedAiReply(cleanText = raw.trim(), actionJson = null)
        }
        val match = ACTION_TAG_REGEX.find(raw)
        val actionJson = match?.groupValues?.getOrNull(1)
        val clean = raw.replace(ACTION_TAG_REGEX, "").trim()
        return ParsedAiReply(cleanText = clean, actionJson = actionJson)
    }
}
