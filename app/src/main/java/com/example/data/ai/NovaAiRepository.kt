package com.example.data.ai

import android.util.Log
import com.example.data.model.AssistantSettings
import com.example.data.model.CodingMode
import com.example.util.MarkdownCodeParser
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FinishReason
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
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "NovaAiRepository"
private const val FAST_MODEL = "gemini-3.5-flash-lite"
private const val SMART_MODEL = "gemini-4-hydrogen"

// Split timeout budget per generation pass (<= 60s total per pass).
// Auto-continuation uses fresh passes so huge multi-file code completes cleanly.
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_AUTO_CONTINUE_PASSES = 2
private const val HYDROGEN_CODING_MAX_TOKENS = 16384
private const val LITE_MAX_TOKENS = 8192

private val ACTION_TAG_REGEX = Regex("\\[ACTION:(\\{[^\\n]*\\})\\]")
private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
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
    "connection reset"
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

    private val modelCache = ConcurrentHashMap<ModelKey, GenerativeModel>()

    private fun getOrCreateModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: String,
        outputTokens: Int
    ): GenerativeModel {
        val safeTokens = if (modelName == FAST_MODEL) {
            outputTokens.coerceAtMost(LITE_MAX_TOKENS)
        } else {
            outputTokens
        }
        val key = ModelKey(modelName, level, systemInstruction.hashCode(), safeTokens)
        return modelCache.getOrPut(key) {
            Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    maxOutputTokens = safeTokens
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = level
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

    private fun buildSystemPrompt(settings: AssistantSettings, lowBandwidth: Boolean): String {
        val langShort = languageInstruction(settings)

        // Ultra-compact prompt on slow mobile data cuts upload bytes dramatically.
        if (lowBandwidth) {
            return "You are ${settings.assistantName}, fast exact assistant for \"${settings.userTitle}\". Reply in $langShort, crisp and accurate, zero fluff. For phone action end with [ACTION:{\"type\":\"flashlight_on|flashlight_off|open_camera|battery|open_app|open_settings|set_alarm|set_timer|dial|sms|web_search|open_url|volume\",...}]."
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
            - Never emit [ACTION:...] for Q&A or coding requests.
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

    private fun mergeContinuation(existing: String, addition: String): String {
        if (addition.isEmpty()) return existing
        if (existing.isEmpty()) return addition
        val trimmedAdd = addition.trimStart('\n', '\r')
        // Prevent repeating a tiny overlap window from the end of existing text.
        val tail = existing.takeLast(160)
        val maxCheck = minOf(tail.length, trimmedAdd.length, 120)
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
        val tail = existingOutput.takeLast(1800)
        val unclosed = MarkdownCodeParser.hasUnclosedCodeFence(existingOutput)
        val fenceHint = if (unclosed) {
            "You are currently INSIDE an open triple-backtick code block — do NOT reopen the fence; continue the code directly and close it with ``` when finished."
        } else {
            "Continue with the next remaining section/file and close every code fence cleanly."
        }
        return """
            Original request (for accuracy & context):
            $originalPrompt

            The previous output reached the length limit right after this exact ending:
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

    fun streamAssistantReply(
        prompt: String,
        history: List<Pair<String, String>>,
        settings: AssistantSettings,
        lowBandwidth: Boolean = false
    ): Flow<String> = flow {
        val needsHeavyCoding = isComplexCodingQuery(prompt)
        val systemInstruction = buildSystemPrompt(settings, lowBandwidth && !needsHeavyCoding)

        // Preserve full coding prompts; shrink history only on weak mobile data for short non-coding queries.
        val maxTurns = when {
            needsHeavyCoding -> if (lowBandwidth) 2 else 8
            lowBandwidth && prompt.length <= 24 -> 0
            lowBandwidth -> 2
            else -> 6
        }
        val maxChars = when {
            needsHeavyCoding -> 900
            lowBandwidth -> 220
            else -> 400
        }
        val formattedHistory = sanitizeAlternatingHistory(
            rawHistory = history,
            currentPrompt = prompt,
            maxTurns = maxTurns,
            maxCharsPerTurn = maxChars
        )

        val outputTokens = when {
            needsHeavyCoding -> HYDROGEN_CODING_MAX_TOKENS
            lowBandwidth -> 512
            else -> 2048
        }

        val primaryName = if (needsHeavyCoding) SMART_MODEL else FAST_MODEL
        val primaryLevel = if (needsHeavyCoding) ThinkingLevel.LOW else ThinkingLevel.MINIMAL
        val fallbackName = if (needsHeavyCoding) FAST_MODEL else SMART_MODEL
        val fallbackLevel = if (needsHeavyCoding) ThinkingLevel.MINIMAL else ThinkingLevel.LOW

        val accumulated = StringBuilder()
        var finishReason: FinishReason? = null

        runWithFallback(
            primaryName = primaryName,
            primaryLevel = primaryLevel,
            fallbackName = fallbackName,
            fallbackLevel = fallbackLevel,
            systemInstruction = systemInstruction,
            outputTokens = outputTokens
        ) { model ->
            accumulated.clear()
            finishReason = null
            val stream = if (formattedHistory.isEmpty()) {
                model.generateContentStream(prompt)
            } else {
                val chat = model.startChat(history = formattedHistory)
                chat.sendMessageStream(prompt)
            }
            stream.collect { chunk ->
                chunk.candidates.firstOrNull()?.finishReason?.let { finishReason = it }
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
        }

        // Auto-continue massive coding replies inside Core chat if truncated.
        if (needsHeavyCoding && !lowBandwidth) {
            var currentText = accumulated.toString()
            var pass = 0
            while (pass < MAX_AUTO_CONTINUE_PASSES &&
                (finishReason == FinishReason.MAX_TOKENS || MarkdownCodeParser.hasUnclosedCodeFence(currentText))
            ) {
                currentCoroutineContext().ensureActive()
                pass++
                val contPrompt = buildContinuationPrompt(prompt, currentText)
                val addition = StringBuilder()
                var nextReason: FinishReason? = null
                try {
                    runWithFallback(
                        primaryName = SMART_MODEL,
                        primaryLevel = ThinkingLevel.LOW,
                        fallbackName = FAST_MODEL,
                        fallbackLevel = ThinkingLevel.MINIMAL,
                        systemInstruction = systemInstruction,
                        outputTokens = HYDROGEN_CODING_MAX_TOKENS
                    ) { model ->
                        addition.clear()
                        nextReason = null
                        model.generateContentStream(contPrompt).collect { chunk ->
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
    }

    fun streamCodingResponse(
        prompt: String,
        language: String,
        mode: CodingMode,
        settings: AssistantSettings,
        deepThinking: Boolean = false,
        lowBandwidth: Boolean = false
    ): Flow<String> = flow {
        val systemInstruction = buildCodingSystemPrompt(settings, language, mode)

        val fullPrompt = if (language.equals("Auto", ignoreCase = true)) {
            prompt
        } else {
            "Language: $language\nMode: ${mode.label}\nFull Request:\n$prompt"
        }

        // gemini-4-hydrogen supports LOW, MEDIUM, HIGH (NEVER MINIMAL).
        val hydrogenLevel = if (deepThinking && !lowBandwidth) ThinkingLevel.MEDIUM else ThinkingLevel.LOW
        var currentText = ""
        var finishReason: FinishReason? = null

        val firstPass = StringBuilder()
        runWithFallback(
            primaryName = SMART_MODEL,
            primaryLevel = hydrogenLevel,
            fallbackName = FAST_MODEL,
            fallbackLevel = ThinkingLevel.MINIMAL,
            systemInstruction = systemInstruction,
            outputTokens = HYDROGEN_CODING_MAX_TOKENS
        ) { model ->
            firstPass.clear()
            finishReason = null
            model.generateContentStream(fullPrompt).collect { chunk ->
                chunk.candidates.firstOrNull()?.finishReason?.let { finishReason = it }
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    firstPass.append(delta)
                    emit(firstPass.toString())
                }
            }
        }
        currentText = firstPass.toString()

        // Seamlessly continue huge multi-file code generations if cut off by max tokens or unclosed fence.
        var pass = 0
        val maxPasses = if (lowBandwidth) 1 else MAX_AUTO_CONTINUE_PASSES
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
                runWithFallback(
                    primaryName = SMART_MODEL,
                    primaryLevel = ThinkingLevel.LOW,
                    fallbackName = FAST_MODEL,
                    fallbackLevel = ThinkingLevel.MINIMAL,
                    systemInstruction = systemInstruction,
                    outputTokens = HYDROGEN_CODING_MAX_TOKENS
                ) { model ->
                    addition.clear()
                    nextReason = null
                    model.generateContentStream(contPrompt).collect { chunk ->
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
    }

    fun streamContinueCoding(
        originalPrompt: String,
        existingOutput: String,
        language: String,
        mode: CodingMode,
        settings: AssistantSettings
    ): Flow<String> = flow {
        val systemInstruction = buildCodingSystemPrompt(settings, language, mode)
        val contPrompt = buildContinuationPrompt(originalPrompt, existingOutput)
        val addition = StringBuilder()
        runWithFallback(
            primaryName = SMART_MODEL,
            primaryLevel = ThinkingLevel.LOW,
            fallbackName = FAST_MODEL,
            fallbackLevel = ThinkingLevel.MINIMAL,
            systemInstruction = systemInstruction,
            outputTokens = HYDROGEN_CODING_MAX_TOKENS
        ) { model ->
            addition.clear()
            model.generateContentStream(contPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    addition.append(delta)
                    emit(mergeContinuation(existingOutput, addition.toString()))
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
