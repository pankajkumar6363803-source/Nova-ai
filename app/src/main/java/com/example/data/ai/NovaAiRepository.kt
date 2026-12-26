package com.example.data.ai

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.example.data.autonomy.SelfModificationEngine
import com.example.data.files.AttachmentKind
import com.example.data.files.PreparedAttachment
import com.example.data.model.AssistantSettings
import com.example.data.model.CodingMode
import com.example.lastAppCheckError
import com.example.lastAppCheckTokenMs
import com.example.util.MarkdownCodeParser
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FinishReason
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "NovaAiRepository"

// All 3 models below require NO billing on Firebase AI Logic free tier:
private const val FAST_MODEL = "gemini-3.5-flash-lite"   // Supports MINIMAL/LOW/MEDIUM/HIGH
private const val BALANCED_MODEL = "gemini-3.8-flash"    // Supports LOW/MEDIUM/HIGH (NEVER MINIMAL)
private const val SMART_MODEL = "gemini-4-hydrogen"      // Supports LOW/MEDIUM/HIGH (NEVER MINIMAL)

// First-token watchdog timeouts (NOT whole-stream timeouts!):
// Cold 4G + reCAPTCHA App Check attestation can take 12-20s on the first call, while
// fast connections still emit token #1 in ~1s without waiting for this limit.
private val CHAT_FIRST_TOKEN_MS = longArrayOf(20_000L, 25_000L, 30_000L)
private val CODING_FIRST_TOKEN_MS = longArrayOf(25_000L, 30_000L, 30_000L)
private const val UNARY_FALLBACK_TIMEOUT_MS = 25_000L
private const val IDLE_CHUNK_TIMEOUT_MS = 25_000L
private const val MODEL_QUOTA_COOLDOWN_MS = 45_000L
private const val MAX_AUTO_CONTINUE_PASSES = 4
private const val HYDROGEN_CODING_MAX_TOKENS = 16384
private const val FLASH_CODING_MAX_TOKENS = 8192
private const val LITE_MAX_TOKENS = 8192
private const val MAX_CACHE_ENTRIES = 24
private const val CACHE_TTL_MS = 10 * 60 * 1000L

private val ACTION_TAG_REGEX = Regex("\\[ACTION:(\\{[^\\n]*\\})\\]")
private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|500|502|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val EXCESS_BLANK_LINES_REGEX = Regex("\\n{4,}")
private val COMPLEX_CODING_REGEX = Regex(
    "\\b(code|program|script|algorithm|refactor|debug|architect|kotlin|python|javascript|typescript|java|c\\+\\+|c#|html|css|sql|compose|react|flutter|dart|rust|go|php|api|database|regex|function|class|app|website|backend|frontend|bug|error|fix)\\b",
    RegexOption.IGNORE_CASE
)
private val PASTED_CODE_REGEX = Regex(
    "(\\{[\\s\\S]*\\}|```|\\bfun\\s+\\w+\\s*\\(|\\bdef\\s+\\w+\\s*\\(|\\bfunction\\s+\\w+\\s*\\(|\\bclass\\s+\\w+|\\bimport\\s+[\\w.]+|<html|<!doctype)",
    RegexOption.IGNORE_CASE
)
private val HINGLISH_BUILD_REGEX = Regex(
    "\\b(banao|banado|likh\\s*do|likho|fix\\s*karo|debug\\s*karo|complete|full\\s+app|poora|pura|step\\s*by\\s*step)\\b",
    RegexOption.IGNORE_CASE
)
private val SELF_EVOLUTION_REGEX = Regex(
    "(khud|apna\\s+(?:naam|theme|color|rang|voice|avatar|hologram|error|app)|self[-\\s]?(?:heal|fix|config|upgrade|modify)|mini[-\\s]?app|tracker|checklist|widget|shortcut|auto[-\\s]?heal|upgrade\\s+app|rename\\s+yourself)",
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
    "deadline exceeded",
    "timed out",
    "timeout",
    "connection reset",
    "internal error"
)

data class ParsedAiReply(
    val cleanText: String,
    val actionJson: String?,
    val selfConfigJson: String? = null
)

class NovaAiRepository {

    private data class ModelSpec(
        val name: String,
        val level: ThinkingLevel,
        val maxTokensCap: Int
    )

    private data class ModelKey(
        val modelName: String,
        val level: ThinkingLevel,
        val systemHash: Int,
        val outputTokens: Int
    )

    private data class CacheEntry(
        val text: String,
        val savedAtMs: Long
    )

    class StreamStallException(message: String) : IOException(message)

    private val modelCache = ConcurrentHashMap<ModelKey, GenerativeModel>()
    val customClient = CustomEndpointClient()
    private val modelCooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val responseCache = LinkedHashMap<String, CacheEntry>(MAX_CACHE_ENTRIES, 0.75f, true)

    @Volatile
    var lastFailureDetail: String? = null
        private set

    private fun getCachedResponse(key: String): String? = synchronized(responseCache) {
        val entry = responseCache[key] ?: return null
        if (System.currentTimeMillis() - entry.savedAtMs > CACHE_TTL_MS) {
            responseCache.remove(key)
            return null
        }
        entry.text
    }

    fun resetCooldownsAndCache() {
        modelCooldownUntilMs.clear()
        synchronized(responseCache) {
            responseCache.clear()
        }
        lastFailureDetail = null
    }

    private fun putCachedResponse(key: String, text: String) {
        if (text.isBlank() || text.length > 48_000) return
        synchronized(responseCache) {
            responseCache[key] = CacheEntry(text, System.currentTimeMillis())
            while (responseCache.size > MAX_CACHE_ENTRIES) {
                val oldestKey = responseCache.entries.firstOrNull()?.key ?: break
                responseCache.remove(oldestKey)
            }
        }
    }

    private fun normalizeHugePrompt(raw: String): String {
        val trimmed = raw.trim().replace("\r\n", "\n")
        return EXCESS_BLANK_LINES_REGEX.replace(trimmed, "\n\n\n")
    }

    private fun getOrCreateModel(
        spec: ModelSpec,
        systemInstruction: String,
        requestedTokens: Int
    ): GenerativeModel {
        val safeTokens = requestedTokens.coerceAtMost(spec.maxTokensCap)
        val key = ModelKey(spec.name, spec.level, systemInstruction.hashCode(), safeTokens)
        return modelCache.getOrPut(key) {
            Firebase.ai.generativeModel(
                modelName = spec.name,
                generationConfig = generationConfig {
                    maxOutputTokens = safeTokens
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = spec.level
                    }
                },
                systemInstruction = content { text(systemInstruction) }
            )
        }
    }

    private fun languageInstruction(settings: AssistantSettings): String = when (settings.languageMode.id) {
        "hindi" -> "Hindi (Devanagari)"
        "english" -> "English"
        else -> "Hinglish (natural Roman Hindi + English)"
    }

    private fun buildSystemPrompt(settings: AssistantSettings, compact: Boolean): String {
        val langShort = languageInstruction(settings)
        if (compact) {
            return "You are ${settings.assistantName}, ultra-fast exact assistant for \"${settings.userTitle}\". Reply directly in $langShort in 1-2 short accurate sentences, zero fluff. Only for phone control append [ACTION:{\"type\":\"flashlight_on|flashlight_off|open_camera|battery|open_app|open_settings|set_alarm|set_timer|dial|sms|web_search|open_url|volume\",...}]."
        }
        return """
            You are ${settings.assistantName}, a world-class personal voice assistant and senior software engineer on Android. Address the user naturally as "${settings.userTitle}".
            Style: ${settings.personaStyle.instructionHint} | Reply language: $langShort.
            Quality rules:
            - Be sharp, direct, accurate, and genuinely helpful — zero filler, zero robotic disclaimers.
            - For normal questions: give a crystal-clear, concise answer right away (1–3 sentences unless structured steps are requested).
            - For coding requests (even huge multi-file prompts): think carefully through architecture, exact imports, types, null-safety, bracket balance, and edge cases before writing. Output 100% complete, compile-ready, copy-ready code in ```language ... ``` blocks with clear `// File: ...` headers for multiple files. Never leave TODOs, stubs, or "...rest of code".
            - After code, add at most 2–3 short lines explaining how to run/use it or any required dependency.
            - For real phone actions ONLY, append ONE line at the end: [ACTION:{"type":"..."}]
              Types: flashlight_on, flashlight_off, open_camera, battery, open_app(target:youtube|chrome|maps|whatsapp|calculator|playstore|settings), open_settings(target:wifi|bluetooth|display|sound|battery|general), set_alarm(hour,minute,label), set_timer(seconds,label), dial(target), sms(target,message), web_search(target), open_url(target), volume(value:0-100).
            - For autonomous self-changes (renaming yourself, changing theme/hologram/language/persona/voice, adding a shortcut, building a live Mini-App tracker/checklist/widget/note, running auto-heal, or checking APK upgrade), append ONE JSON line at the end:
              [SELF_CONFIG:{"assistantName":"...","userTitle":"...","neonAccent":"cyan|violet|emerald|amber|rose","hologramStyle":"orbital|lattice|prism","languageMode":"hinglish|hindi|english","personaStyle":"friendly|jarvis|coder|energetic","voicePreset":"natural|deep|warm|cyber|fast","addShortcut":{"trigger":"...","action":"..."},"createMiniApp":{"title":"...","kind":"counter|checklist|live_widget|note","unit":"...","target":8,"items":["..."],"command":"..."},"runAutoHeal":true,"checkUpdate":true}]
              Only include fields relevant to the user's request. Note honestly that live behaviors, Mini-Apps, themes, shortcuts, and healing apply immediately on-device, whereas compiled APK binary upgrades come from GitHub Releases.
            - Never emit [ACTION:...] or [SELF_CONFIG:...] for normal Q&A.
        """.trimIndent()
    }

    private fun buildCodingSystemPrompt(
        settings: AssistantSettings,
        language: String,
        mode: CodingMode
    ): String {
        val langShort = languageInstruction(settings)
        return """
            You are ${settings.assistantName}'s Principal Software Engineer & Code Studio Engine.
            Target Language: $language | Mode: ${mode.label} — ${mode.instruction}
            Explanation Language: $langShort.
            Strict engineering standards:
            1. Read the entire user prompt carefully (no matter how long) and satisfy every single requirement.
            2. Internally double-check imports, API names, types, null-safety, indentation, closing braces, state wiring, and edge cases so the code works with zero compile/runtime errors.
            3. Output COMPLETE, production-ready, copy-ready code inside ```$language ... ``` blocks. For multi-file builds, put each file in its own fenced block starting with a `// File: name.ext` (or `# File: name.ext`) comment.
            4. NEVER use placeholders like `// TODO`, `// ...`, `// existing code`, or omitted methods.
            5. Keep prose minimal and sharp: a 1-line summary before code (if helpful) and brief run/dependency notes after code.
        """.trimIndent()
    }

    private fun sanitizeAlternatingHistory(
        rawHistory: List<Pair<String, String>>,
        currentPrompt: String,
        maxTurns: Int,
        maxCharsPerTurn: Int
    ): List<Content> {
        if (maxTurns <= 0) return emptyList()
        val cleaned = mutableListOf<Pair<String, String>>()
        for ((role, rawText) in rawHistory) {
            val text = rawText.trim()
            if (text.isBlank()) continue
            val normalizedRole = if (role == "user") "user" else "model"
            if (cleaned.isEmpty() && normalizedRole == "model") continue
            val compact = if (text.length > maxCharsPerTurn) text.take(maxCharsPerTurn) + "…" else text
            if (cleaned.isNotEmpty() && cleaned.last().first == normalizedRole) {
                cleaned[cleaned.lastIndex] = normalizedRole to compact
            } else {
                cleaned.add(normalizedRole to compact)
            }
        }
        while (cleaned.isNotEmpty() && cleaned.last().first == "user") {
            cleaned.removeAt(cleaned.lastIndex)
        }
        if (cleaned.size >= 2 && cleaned[cleaned.lastIndex - 1].second.equals(currentPrompt.trim(), ignoreCase = true)) {
            cleaned.removeAt(cleaned.lastIndex)
            cleaned.removeAt(cleaned.lastIndex)
        }
        return cleaned.takeLast(maxTurns).map { (role, text) ->
            content(role) { text(text) }
        }
    }

    private fun isComplexCodingQuery(prompt: String): Boolean {
        val hasCodeSyntax = PASTED_CODE_REGEX.containsMatchIn(prompt)
        val hasCodeKeyword = COMPLEX_CODING_REGEX.containsMatchIn(prompt)
        val hasBuildCue = HINGLISH_BUILD_REGEX.containsMatchIn(prompt)
        return hasCodeSyntax ||
            (hasCodeKeyword && (hasBuildCue || prompt.length > 24)) ||
            (prompt.length > 180 && hasCodeKeyword)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is IOException) {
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

    private fun isQuotaOrOverloadError(e: Exception): Boolean {
        if (e is QuotaExceededException) return true
        val msg = e.message.orEmpty().lowercase()
        return msg.contains("429") ||
            msg.contains("quota") ||
            msg.contains("resource exhausted") ||
            msg.contains("resource_exhausted") ||
            msg.contains("rate limit") ||
            msg.contains("503") ||
            msg.contains("overloaded") ||
            msg.contains("high demand")
    }

    /**
     * Collects a streaming response using a FIRST-TOKEN watchdog instead of killing
     * healthy long responses mid-stream with a hard total-time timeout.
     */
    private suspend fun collectStreamWithWatchdog(
        stream: Flow<GenerateContentResponse>,
        firstTokenTimeoutMs: Long,
        idleTimeoutMs: Long,
        onChunk: suspend (GenerateContentResponse) -> Unit
    ) = coroutineScope {
        val lastBeatMs = AtomicLong(SystemClock.elapsedRealtime())
        val firstTokenSeen = AtomicBoolean(false)
        val stalled = AtomicBoolean(false)
        val chunkChannel = Channel<GenerateContentResponse>(Channel.UNLIMITED)
        val collectorFailure = AtomicReference<Throwable?>(null)

        val collectorJob = launch {
            try {
                stream.collect { chunk ->
                    lastBeatMs.set(SystemClock.elapsedRealtime())
                    if (!chunk.text.isNullOrEmpty()) {
                        firstTokenSeen.set(true)
                    }
                    chunkChannel.trySend(chunk)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                collectorFailure.set(t)
            } finally {
                chunkChannel.close()
            }
        }

        val watchdogJob = launch {
            while (collectorJob.isActive) {
                delay(250L)
                val idleMs = SystemClock.elapsedRealtime() - lastBeatMs.get()
                val limitMs = if (firstTokenSeen.get()) idleTimeoutMs else firstTokenTimeoutMs
                if (idleMs >= limitMs) {
                    stalled.set(true)
                    collectorJob.cancel()
                    chunkChannel.close()
                    break
                }
            }
        }

        try {
            // Invoke onChunk strictly on the original flow coroutine so emit() never violates Flow invariants.
            for (chunk in chunkChannel) {
                onChunk(chunk)
            }
            collectorJob.join()
        } finally {
            watchdogJob.cancel()
            collectorJob.cancel()
            chunkChannel.close()
        }

        if (stalled.get()) {
            val phase = if (firstTokenSeen.get()) "stream stalled" else "no first token after ${firstTokenTimeoutMs / 1000}s"
            throw StreamStallException(phase)
        }
        collectorFailure.get()?.let { throw it }
    }

    /**
     * Rotates cleanly across all 3 free-tier Firebase AI Logic models
     * (gemini-4-hydrogen, gemini-3.8-flash, gemini-3.5-flash-lite).
     * Never cuts off a stream that is actively delivering tokens!
     */
    private suspend fun <T> runWithFreeModelRotation(
        specs: List<ModelSpec>,
        systemInstruction: String,
        requestedTokens: Int,
        firstTokenTimeoutsMs: LongArray = CODING_FIRST_TOKEN_MS,
        block: suspend (GenerativeModel, Long) -> T
    ): T {
        val now = System.currentTimeMillis()
        val healthy = specs.filter { (modelCooldownUntilMs[it.name] ?: 0L) <= now }
        val orderedSpecs = if (healthy.isNotEmpty()) {
            healthy + specs.filterNot { it in healthy }
        } else {
            specs.sortedBy { modelCooldownUntilMs[it.name] ?: 0L }
        }

        lastFailureDetail = null
        var lastError: Exception? = null
        for ((index, spec) in orderedSpecs.withIndex()) {
            currentCoroutineContext().ensureActive()
            val firstTokenMs = firstTokenTimeoutsMs.getOrElse(index) { 15_000L }
            val model = getOrCreateModel(spec, systemInstruction, requestedTokens)
            try {
                val result = block(model, firstTokenMs)
                modelCooldownUntilMs.remove(spec.name)
                lastFailureDetail = null
                return result
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                lastFailureDetail = "${spec.name}: timed out"
                Log.w(TAG, "${spec.name} timed out; rotating immediately", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) {
                    lastFailureDetail = "${spec.name}: ${e.localizedMessage.orEmpty().take(90)}"
                    throw e
                }
                lastError = e
                lastFailureDetail = "${spec.name}: ${e.localizedMessage.orEmpty().take(90)}"
                val quotaHit = isQuotaOrOverloadError(e)
                if (quotaHit) {
                    modelCooldownUntilMs[spec.name] = System.currentTimeMillis() + MODEL_QUOTA_COOLDOWN_MS
                }
                Log.w(TAG, "${spec.name} transient issue (${lastFailureDetail}); rotating", e)
                if (quotaHit && index < orderedSpecs.lastIndex) {
                    delay(300L)
                }
            }
        }
        throw lastError ?: IOException(lastFailureDetail ?: "All free models are temporarily busy.")
    }

    private fun mergeContinuation(existing: String, addition: String): String {
        if (addition.isEmpty()) return existing
        if (existing.isEmpty()) return addition
        val trimmedAdd = addition.trimStart('\n', '\r')
        val tail = existing.takeLast(180)
        val maxCheck = minOf(tail.length, trimmedAdd.length, 140)
        for (len in maxCheck downTo 18) {
            if (tail.endsWith(trimmedAdd.substring(0, len))) {
                return existing + trimmedAdd.substring(len)
            }
        }
        val needsNewline = !existing.endsWith("\n") &&
            (trimmedAdd.startsWith("```") || trimmedAdd.startsWith("// File:") || trimmedAdd.startsWith("# File:"))
        return if (needsNewline) "$existing\n$addition" else existing + addition
    }

    private fun buildContinuationPrompt(originalPrompt: String, existingOutput: String): String {
        val compactOriginal = if (originalPrompt.length > 6000) {
            originalPrompt.take(4500) + "\n…[middle omitted for continuation]…\n" + originalPrompt.takeLast(1200)
        } else {
            originalPrompt
        }
        val tail = existingOutput.takeLast(1800)
        val unclosed = MarkdownCodeParser.hasUnclosedCodeFence(existingOutput)
        val fenceHint = if (unclosed) {
            "You are currently INSIDE an open triple-backtick code block — do NOT reopen the fence; continue the code directly and close it with ``` when finished."
        } else {
            "Continue with the next remaining section/file and close every code fence cleanly."
        }
        return """
            Original request (for accuracy & context):
            $compactOriginal

            The previous output stopped right after this exact ending:
            <<<END_ANCHOR>>>
            $tail
            <<<END_ANCHOR>>>

            Instructions:
            - Continue EXACTLY from the very next character/line after <<<END_ANCHOR>>>.
            - Do NOT repeat, summarize, or apologize for anything already written.
            - $fenceHint
            - Complete every remaining part with zero placeholders or TODOs.
        """.trimIndent()
    }

    private fun codingRotation(deepThinking: Boolean, lowBandwidth: Boolean): List<ModelSpec> {
        val hydrogenLevel = if (deepThinking && !lowBandwidth) ThinkingLevel.MEDIUM else ThinkingLevel.LOW
        return listOf(
            ModelSpec(SMART_MODEL, hydrogenLevel, HYDROGEN_CODING_MAX_TOKENS),
            ModelSpec(BALANCED_MODEL, ThinkingLevel.LOW, FLASH_CODING_MAX_TOKENS),
            ModelSpec(FAST_MODEL, ThinkingLevel.MINIMAL, LITE_MAX_TOKENS)
        )
    }

    private fun fastChatRotation(): List<ModelSpec> = listOf(
        ModelSpec(FAST_MODEL, ThinkingLevel.MINIMAL, LITE_MAX_TOKENS),
        ModelSpec(SMART_MODEL, ThinkingLevel.LOW, HYDROGEN_CODING_MAX_TOKENS),
        ModelSpec(BALANCED_MODEL, ThinkingLevel.LOW, FLASH_CODING_MAX_TOKENS)
    )

    private fun buildUserContent(
        textPrompt: String,
        attachment: PreparedAttachment?
    ): Content = content("user") {
        attachment?.inlineBitmap?.let { image(it) }
        val bytes = attachment?.inlineBytes
        val mime = attachment?.inlineMimeType
        if (bytes != null && !mime.isNullOrBlank()) {
            inlineData(bytes, mime)
        }
        text(textPrompt)
    }

    fun streamAssistantReply(
        prompt: String,
        history: List<Pair<String, String>>,
        settings: AssistantSettings,
        lowBandwidth: Boolean = false,
        attachment: PreparedAttachment? = null
    ): Flow<String> = flow {
        val cleanPrompt = normalizeHugePrompt(prompt)
        val attachmentContext = attachment?.extractedTextContext?.trim().orEmpty()
        val effectiveTextPrompt = if (attachmentContext.isNotBlank()) {
            "$attachmentContext\n\nUser Request:\n$cleanPrompt"
        } else {
            cleanPrompt
        }
        val hasBinaryAttachment = attachment?.inlineBitmap != null || attachment?.inlineBytes != null
        val isTextOrCodeAttachment = attachment?.meta?.kind == AttachmentKind.TEXT_CODE
        val needsHeavyCoding = isComplexCodingQuery(cleanPrompt) || isTextOrCodeAttachment
        val needsSelfEvolution = SELF_EVOLUTION_REGEX.containsMatchIn(cleanPrompt)
        val hasAttachment = attachment != null
        val systemInstruction = buildSystemPrompt(settings, compact = !needsHeavyCoding && !needsSelfEvolution && !hasAttachment)

        val cacheKey = if (!hasAttachment && (history.isEmpty() || (needsHeavyCoding && cleanPrompt.length > 60))) {
            "chat|${settings.languageMode.id}|$needsHeavyCoding|${cleanPrompt.lowercase()}"
        } else {
            null
        }
        if (cacheKey != null) {
            getCachedResponse(cacheKey)?.let { cached ->
                emit(cached)
                return@flow
            }
        }

        val maxTurns = when {
            needsHeavyCoding -> if (lowBandwidth) 2 else 8
            !hasAttachment && cleanPrompt.length <= 24 -> 0
            lowBandwidth -> 2
            else -> 4
        }
        val maxChars = when {
            needsHeavyCoding -> 900
            lowBandwidth -> 220
            else -> 400
        }

        if (settings.customAiEnabled && settings.customAiEndpoint.isNotBlank() && !hasBinaryAttachment) {
            val customHistory = if (!hasAttachment && cleanPrompt.length <= 24) emptyList()
            else history.takeLast(maxTurns).map { (r, t) ->
                r to if (t.length > maxChars) t.take(maxChars) + "…" else t
            }
            val customOutput = StringBuilder()
            var customSucceeded = false
            try {
                customClient.streamChat(
                    settings = settings,
                    systemPrompt = systemInstruction,
                    history = customHistory,
                    userPrompt = effectiveTextPrompt,
                    maxTokens = when {
                        needsHeavyCoding -> 8192
                        hasAttachment -> 4096
                        lowBandwidth -> 512
                        else -> 2048
                    }
                ).collect { accumulated ->
                    customOutput.clear()
                    customOutput.append(accumulated)
                    emit(accumulated)
                }
                customSucceeded = customOutput.isNotEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!settings.customAiFallbackToCloud) {
                    throw e
                }
                Log.w(TAG, "Custom endpoint failed; falling back to built-in free rotation", e)
            }
            if (customSucceeded) {
                if (cacheKey != null) putCachedResponse(cacheKey, customOutput.toString())
                return@flow
            }
        }

        val formattedHistory = sanitizeAlternatingHistory(
            rawHistory = history,
            currentPrompt = cleanPrompt,
            maxTurns = maxTurns,
            maxCharsPerTurn = maxChars
        )

        val outputTokens = when {
            needsHeavyCoding -> HYDROGEN_CODING_MAX_TOKENS
            hasAttachment -> 4096
            lowBandwidth -> 512
            else -> 2048
        }
        val specs = if (needsHeavyCoding || hasAttachment) codingRotation(false, lowBandwidth) else fastChatRotation()
        val firstTokenTimeouts = if (needsHeavyCoding || hasAttachment) CODING_FIRST_TOKEN_MS else CHAT_FIRST_TOKEN_MS

        val accumulated = StringBuilder()
        var finishReason: FinishReason? = null

        try {
            runWithFreeModelRotation(
                specs = specs,
                systemInstruction = systemInstruction,
                requestedTokens = outputTokens,
                firstTokenTimeoutsMs = firstTokenTimeouts
            ) { model, firstTokenMs ->
                accumulated.clear()
                finishReason = null
                val stream = if (hasAttachment) {
                    val userContent = buildUserContent(effectiveTextPrompt, attachment)
                    if (formattedHistory.isEmpty()) {
                        model.generateContentStream(userContent)
                    } else {
                        val chat = model.startChat(history = formattedHistory)
                        chat.sendMessageStream(userContent)
                    }
                } else if (formattedHistory.isEmpty()) {
                    model.generateContentStream(effectiveTextPrompt)
                } else {
                    val chat = model.startChat(history = formattedHistory)
                    chat.sendMessageStream(effectiveTextPrompt)
                }
                collectStreamWithWatchdog(
                    stream = stream,
                    firstTokenTimeoutMs = firstTokenMs,
                    idleTimeoutMs = IDLE_CHUNK_TIMEOUT_MS
                ) { chunk ->
                    chunk.candidates.firstOrNull()?.finishReason?.let { finishReason = it }
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
        } catch (stall: StreamStallException) {
            if (accumulated.isNotEmpty()) {
                throw stall
            }
            // Fallback to unary non-streaming generateContent in case carrier proxy buffers SSE streams.
            Log.w(TAG, "Streaming stalled; attempting unary generateContent fallback", stall)
            val unaryModel = getOrCreateModel(specs.first(), systemInstruction, outputTokens)
            val unaryResp = withTimeout(UNARY_FALLBACK_TIMEOUT_MS) {
                if (hasAttachment) {
                    val userContent = buildUserContent(effectiveTextPrompt, attachment)
                    if (formattedHistory.isEmpty()) unaryModel.generateContent(userContent)
                    else unaryModel.startChat(history = formattedHistory).sendMessage(userContent)
                } else if (formattedHistory.isEmpty()) {
                    unaryModel.generateContent(effectiveTextPrompt)
                } else {
                    unaryModel.startChat(history = formattedHistory).sendMessage(effectiveTextPrompt)
                }
            }
            val unaryText = unaryResp.text.orEmpty()
            if (unaryText.isBlank()) throw stall
            unaryResp.candidates.firstOrNull()?.finishReason?.let { finishReason = it }
            accumulated.append(unaryText)
            emit(unaryText)
        }

        var currentText = accumulated.toString()
        if (needsHeavyCoding && !lowBandwidth) {
            var pass = 0
            while (pass < MAX_AUTO_CONTINUE_PASSES &&
                currentText.isNotBlank() &&
                (finishReason == FinishReason.MAX_TOKENS || MarkdownCodeParser.hasUnclosedCodeFence(currentText))
            ) {
                currentCoroutineContext().ensureActive()
                pass++
                val contPrompt = buildContinuationPrompt(cleanPrompt, currentText)
                val addition = StringBuilder()
                var nextReason: FinishReason? = null
                try {
                    runWithFreeModelRotation(
                        specs = codingRotation(false, false),
                        systemInstruction = systemInstruction,
                        requestedTokens = HYDROGEN_CODING_MAX_TOKENS,
                        firstTokenTimeoutsMs = CODING_FIRST_TOKEN_MS
                    ) { model, firstTokenMs ->
                        addition.clear()
                        nextReason = null
                        collectStreamWithWatchdog(
                            stream = model.generateContentStream(contPrompt),
                            firstTokenTimeoutMs = firstTokenMs,
                            idleTimeoutMs = IDLE_CHUNK_TIMEOUT_MS
                        ) { chunk ->
                            chunk.candidates.firstOrNull()?.finishReason?.let { nextReason = it }
                            val delta = chunk.text
                            if (!delta.isNullOrEmpty()) {
                                addition.append(delta)
                                emit(mergeContinuation(currentText, addition.toString()))
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Auto-continue pass $pass stopped early", e)
                    break
                }
                if (addition.isEmpty()) break
                currentText = mergeContinuation(currentText, addition.toString())
                finishReason = nextReason
            }
        }

        if (cacheKey != null && currentText.isNotBlank()) {
            putCachedResponse(cacheKey, currentText)
        }
    }

    fun streamCodingResponse(
        prompt: String,
        language: String,
        mode: CodingMode,
        settings: AssistantSettings,
        deepThinking: Boolean = false,
        lowBandwidth: Boolean = false
    ): Flow<String> = flow {
        val cleanPrompt = normalizeHugePrompt(prompt)
        val systemInstruction = buildCodingSystemPrompt(settings, language, mode)

        val fullPrompt = if (language.equals("Auto", ignoreCase = true)) {
            cleanPrompt
        } else {
            "Language: $language\nMode: ${mode.label}\nFull Request:\n$cleanPrompt"
        }

        val cacheKey = "code|$language|${mode.id}|$deepThinking|${settings.languageMode.id}|${cleanPrompt.hashCode()}|${cleanPrompt.length}|${if (settings.customAiEnabled) settings.customAiEndpoint else "builtin"}"
        getCachedResponse(cacheKey)?.let { cached ->
            emit(cached)
            return@flow
        }

        if (settings.customAiEnabled && settings.customAiEndpoint.isNotBlank()) {
            val customCode = StringBuilder()
            var customSucceeded = false
            try {
                customClient.streamChat(
                    settings = settings,
                    systemPrompt = systemInstruction,
                    history = emptyList(),
                    userPrompt = fullPrompt,
                    maxTokens = 8192
                ).collect { accumulated ->
                    customCode.clear()
                    customCode.append(accumulated)
                    emit(accumulated)
                }
                customSucceeded = customCode.isNotEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!settings.customAiFallbackToCloud) {
                    throw e
                }
                Log.w(TAG, "Custom coding endpoint failed; falling back to built-in free rotation", e)
            }
            if (customSucceeded) {
                putCachedResponse(cacheKey, customCode.toString())
                return@flow
            }
        }

        var currentText = ""
        var finishReason: FinishReason? = null

        val firstPass = StringBuilder()
        try {
            runWithFreeModelRotation(
                specs = codingRotation(deepThinking, lowBandwidth),
                systemInstruction = systemInstruction,
                requestedTokens = HYDROGEN_CODING_MAX_TOKENS,
                firstTokenTimeoutsMs = CODING_FIRST_TOKEN_MS
            ) { model, firstTokenMs ->
                firstPass.clear()
                finishReason = null
                collectStreamWithWatchdog(
                    stream = model.generateContentStream(fullPrompt),
                    firstTokenTimeoutMs = firstTokenMs,
                    idleTimeoutMs = IDLE_CHUNK_TIMEOUT_MS
                ) { chunk ->
                    chunk.candidates.firstOrNull()?.finishReason?.let { finishReason = it }
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        firstPass.append(delta)
                        emit(firstPass.toString())
                    }
                }
            }
        } catch (stall: StreamStallException) {
            if (firstPass.isNotEmpty()) {
                throw stall
            }
            Log.w(TAG, "Coding stream stalled; attempting unary fallback", stall)
            val fallbackSpec = codingRotation(false, true).last()
            val unaryModel = getOrCreateModel(fallbackSpec, systemInstruction, HYDROGEN_CODING_MAX_TOKENS)
            val unaryResp = withTimeout(35_000L) {
                unaryModel.generateContent(fullPrompt)
            }
            val unaryText = unaryResp.text.orEmpty()
            if (unaryText.isBlank()) throw stall
            unaryResp.candidates.firstOrNull()?.finishReason?.let { finishReason = it }
            firstPass.append(unaryText)
            emit(unaryText)
        }
        currentText = firstPass.toString()

        var pass = 0
        val maxPasses = if (lowBandwidth) 2 else MAX_AUTO_CONTINUE_PASSES
        while (pass < maxPasses &&
            currentText.isNotBlank() &&
            (finishReason == FinishReason.MAX_TOKENS || MarkdownCodeParser.hasUnclosedCodeFence(currentText))
        ) {
            currentCoroutineContext().ensureActive()
            pass++
            val contPrompt = buildContinuationPrompt(fullPrompt, currentText)
            val addition = StringBuilder()
            var nextReason: FinishReason? = null
            try {
                runWithFreeModelRotation(
                    specs = codingRotation(false, lowBandwidth),
                    systemInstruction = systemInstruction,
                    requestedTokens = HYDROGEN_CODING_MAX_TOKENS,
                    firstTokenTimeoutsMs = CODING_FIRST_TOKEN_MS
                ) { model, firstTokenMs ->
                    addition.clear()
                    nextReason = null
                    collectStreamWithWatchdog(
                        stream = model.generateContentStream(contPrompt),
                        firstTokenTimeoutMs = firstTokenMs,
                        idleTimeoutMs = IDLE_CHUNK_TIMEOUT_MS
                    ) { chunk ->
                        chunk.candidates.firstOrNull()?.finishReason?.let { nextReason = it }
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            addition.append(delta)
                            emit(mergeContinuation(currentText, addition.toString()))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Coding auto-continue pass $pass stopped early", e)
                break
            }
            if (addition.isEmpty()) break
            currentText = mergeContinuation(currentText, addition.toString())
            finishReason = nextReason
        }

        if (currentText.isNotBlank()) {
            putCachedResponse(cacheKey, currentText)
        }
    }

    fun streamContinueCoding(
        originalPrompt: String,
        existingOutput: String,
        language: String,
        mode: CodingMode,
        settings: AssistantSettings
    ): Flow<String> = flow {
        val systemInstruction = buildCodingSystemPrompt(settings, language, mode)
        val contPrompt = buildContinuationPrompt(normalizeHugePrompt(originalPrompt), existingOutput)
        val addition = StringBuilder()

        if (settings.customAiEnabled && settings.customAiEndpoint.isNotBlank()) {
            var customSucceeded = false
            try {
                customClient.streamChat(
                    settings = settings,
                    systemPrompt = systemInstruction,
                    history = emptyList(),
                    userPrompt = contPrompt,
                    maxTokens = 8192
                ).collect { accumulated ->
                    addition.clear()
                    addition.append(accumulated)
                    emit(mergeContinuation(existingOutput, accumulated))
                }
                customSucceeded = addition.isNotEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!settings.customAiFallbackToCloud) {
                    throw e
                }
                Log.w(TAG, "Custom continuation failed; falling back to built-in free rotation", e)
            }
            if (customSucceeded) return@flow
        }

        runWithFreeModelRotation(
            specs = codingRotation(false, false),
            systemInstruction = systemInstruction,
            requestedTokens = HYDROGEN_CODING_MAX_TOKENS,
            firstTokenTimeoutsMs = CODING_FIRST_TOKEN_MS
        ) { model, firstTokenMs ->
            addition.clear()
            collectStreamWithWatchdog(
                stream = model.generateContentStream(contPrompt),
                firstTokenTimeoutMs = firstTokenMs,
                idleTimeoutMs = IDLE_CHUNK_TIMEOUT_MS
            ) { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    addition.append(delta)
                    emit(mergeContinuation(existingOutput, addition.toString()))
                }
            }
        }
    }

    /**
     * Real on-device diagnostic test showing App Check status + actual Cloud model latency
     * so users can pinpoint whether a slow/failing reply is App Check, network, or model quota.
     */
    suspend fun runLiveDiagnostics(context: Context): String = withContext(Dispatchers.IO) {
        val lines = mutableListOf<String>()
        val hasFirebase = try {
            FirebaseApp.getApps(context).isNotEmpty()
        } catch (_: Exception) {
            false
        }
        if (!hasFirebase) {
            return@withContext "Firebase config missing in this APK build. Rebuild with GitHub Secrets."
        }
        val acErr = lastAppCheckError
        val acMs = lastAppCheckTokenMs
        lines += when {
            acMs > 0 -> "App Check: OK (${acMs}ms)"
            !acErr.isNullOrBlank() -> "App Check: ERROR ($acErr)"
            else -> "App Check: Pending (fetching with request…)"
        }

        val startMs = SystemClock.elapsedRealtime()
        try {
            val model = getOrCreateModel(
                spec = ModelSpec(FAST_MODEL, ThinkingLevel.MINIMAL, 64),
                systemInstruction = "Reply strictly with OK",
                requestedTokens = 16
            )
            val reply = withTimeout(22_000L) {
                model.generateContent("hi").text.orEmpty().trim()
            }
            val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            lines += "Cloud ($FAST_MODEL): OK (${elapsed}ms) → \"${reply.take(20)}\""
        } catch (e: Exception) {
            val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            val postErr = lastAppCheckError
            if (!postErr.isNullOrBlank() && acErr.isNullOrBlank()) {
                lines += "App Check post-call: $postErr"
            }
            lines += "Cloud ($FAST_MODEL): FAIL (${elapsed}ms) → ${e.localizedMessage.orEmpty().take(140)}"
        }
        lines.joinToString("\n")
    }

    fun warmModelInstances(settings: AssistantSettings) {
        try {
            val compactPrompt = buildSystemPrompt(settings, compact = true)
            getOrCreateModel(
                spec = ModelSpec(FAST_MODEL, ThinkingLevel.MINIMAL, LITE_MAX_TOKENS),
                systemInstruction = compactPrompt,
                requestedTokens = 1024
            )
        } catch (e: Exception) {
            Log.w(TAG, "Model instance warm-up skipped", e)
        }
    }

    fun parseActionTag(raw: String): ParsedAiReply {
        val (withoutSelfConfig, selfConfigJson) = SelfModificationEngine.extractSelfConfigJson(raw)
        if (!withoutSelfConfig.contains("[ACTION:")) {
            return ParsedAiReply(
                cleanText = withoutSelfConfig,
                actionJson = null,
                selfConfigJson = selfConfigJson
            )
        }
        val match = ACTION_TAG_REGEX.find(withoutSelfConfig)
        val actionJson = match?.groupValues?.getOrNull(1)
        val clean = withoutSelfConfig.replace(ACTION_TAG_REGEX, "").trim()
        return ParsedAiReply(
            cleanText = clean,
            actionJson = actionJson,
            selfConfigJson = selfConfigJson
        )
    }
}
