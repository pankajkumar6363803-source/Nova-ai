package com.example.data.ai

import com.example.data.model.AssistantSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Real OpenAI-compatible custom endpoint client supporting SSE streaming and standard JSON responses.
 * Works with OpenRouter, Groq, DeepSeek, Mistral, Together, OpenAI, Ollama, LM Studio, or any
 * self-hosted REST chat completions endpoint.
 */
class CustomEndpointClient {

    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(6, 3, TimeUnit.MINUTES))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * Validates and normalizes user-entered endpoint URLs.
     * - Only allows http:// or https://
     * - Appends /chat/completions if user pasted a base URL ending in /v1 or /openai/v1
     */
    fun normalizeEndpointUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        require(trimmed.isNotBlank()) { "Please enter an API endpoint URL." }

        val parsed = try {
            URI(trimmed)
        } catch (_: Exception) {
            throw IllegalArgumentException("Invalid URL format. Example: https://openrouter.ai/api/v1/chat/completions")
        }

        val scheme = parsed.scheme?.lowercase().orEmpty()
        require(scheme == "https" || scheme == "http") {
            "URL must start with https:// or http://"
        }
        require(!parsed.host.isNullOrBlank()) {
            "URL is missing a valid host/domain."
        }

        val path = parsed.path.orEmpty().trimEnd('/')
        return when {
            path.endsWith("/chat/completions", ignoreCase = true) -> trimmed
            path.endsWith("/v1", ignoreCase = true) -> "$trimmed/chat/completions"
            path.endsWith("/api", ignoreCase = true) -> "$trimmed/v1/chat/completions"
            path.isEmpty() -> "$trimmed/v1/chat/completions"
            else -> trimmed
        }
    }

    fun isInsecureRemoteHttp(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true)) return false
        val host = try {
            URI(trimmed).host?.lowercase().orEmpty()
        } catch (_: Exception) {
            ""
        }
        return host != "localhost" &&
            host != "127.0.0.1" &&
            !host.startsWith("192.168.") &&
            !host.startsWith("10.")
    }

    fun streamChat(
        settings: AssistantSettings,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userPrompt: String,
        maxTokens: Int
    ): Flow<String> = flow {
        val url = normalizeEndpointUrl(settings.customAiEndpoint)
        val apiKey = settings.customAiApiKey.trim()
        val modelName = settings.customAiModel.trim()

        val messages = JSONArray().apply {
            if (systemPrompt.isNotBlank()) {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
            }
            history.forEach { (role, text) ->
                val clean = text.trim()
                if (clean.isNotEmpty()) {
                    val mappedRole = if (role == "user") "user" else "assistant"
                    put(JSONObject().put("role", mappedRole).put("content", clean))
                }
            }
            put(JSONObject().put("role", "user").put("content", userPrompt))
        }

        val payload = JSONObject().apply {
            if (modelName.isNotEmpty()) {
                put("model", modelName)
            }
            put("messages", messages)
            put("stream", true)
            put("max_tokens", maxTokens.coerceIn(256, 16384))
        }

        val requestBuilder = Request.Builder()
            .url(url)
            .header("Accept", "text/event-stream, application/json")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))

        if (apiKey.isNotEmpty()) {
            requestBuilder.header("Authorization", "Bearer $apiKey")
        }

        val call = client.newCall(requestBuilder.build())
        call.execute().use { response ->
            val contentType = response.header("Content-Type").orEmpty().lowercase()
            if (!response.isSuccessful) {
                val bodyText = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                throw IOException(formatHttpError(response.code, bodyText, apiKey))
            }

            val body = response.body ?: throw IOException("Empty response from custom endpoint.")
            val accumulated = StringBuilder()

            if (contentType.contains("text/event-stream")) {
                BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val line = reader.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty()) continue
                        if (data == "[DONE]") break

                        val delta = extractStreamingDelta(data)
                        if (!delta.isNullOrEmpty()) {
                            accumulated.append(delta)
                            emit(accumulated.toString())
                        }
                    }
                }
            } else {
                val rawJson = body.string()
                val text = extractNonStreamingText(rawJson)
                if (text.isNotBlank()) {
                    accumulated.append(text)
                    emit(text)
                }
            }

            if (accumulated.isEmpty()) {
                throw IOException("Custom endpoint returned an empty reply. Check model name and endpoint format.")
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun testConnection(
        rawUrl: String,
        apiKey: String,
        modelName: String
    ): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
        try {
            val url = normalizeEndpointUrl(rawUrl)
            val startMs = System.currentTimeMillis()
            val payload = JSONObject().apply {
                if (modelName.trim().isNotEmpty()) {
                    put("model", modelName.trim())
                }
                put(
                    "messages",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", "Reply with only: OK")
                    )
                )
                put("stream", false)
                put("max_tokens", 16)
            }

            val builder = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))

            val cleanKey = apiKey.trim()
            if (cleanKey.isNotEmpty()) {
                builder.header("Authorization", "Bearer $cleanKey")
            }

            client.newCall(builder.build()).execute().use { response ->
                val rawBody = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(formatHttpError(response.code, rawBody, cleanKey)))
                }
                val reply = extractNonStreamingText(rawBody).trim().ifBlank { "OK" }.take(40)
                val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                Result.success(reply to latencyMs)
            }
        } catch (e: Exception) {
            val safeMsg = sanitizeSecret(e.localizedMessage.orEmpty(), apiKey)
                .ifBlank { "Could not reach endpoint. Verify URL and internet." }
            Result.failure(IOException(safeMsg))
        }
    }

    private fun extractStreamingDelta(dataJson: String): String? {
        return try {
            val obj = JSONObject(dataJson)
            val choices = obj.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val first = choices.optJSONObject(0) ?: return null
                val delta = first.optJSONObject("delta")
                val deltaContent = delta?.optString("content", "")
                if (!deltaContent.isNullOrEmpty()) return deltaContent
                val messageContent = first.optJSONObject("message")?.optString("content", "")
                if (!messageContent.isNullOrEmpty()) return messageContent
                val textChoice = first.optString("text", "")
                if (textChoice.isNotEmpty()) return textChoice
            }
            // Support Ollama NDJSON streaming format too.
            obj.optJSONObject("message")?.optString("content", "")?.takeIf { it.isNotEmpty() }
                ?: obj.optString("response", "").takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractNonStreamingText(rawBody: String): String {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return ""
        return try {
            val obj = JSONObject(trimmed)
            val choices = obj.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val first = choices.optJSONObject(0)
                val msg = first?.optJSONObject("message")
                val content = msg?.opt("content")
                when (content) {
                    is String -> if (content.isNotBlank()) return content
                    is JSONArray -> {
                        val sb = StringBuilder()
                        for (i in 0 until content.length()) {
                            val item = content.optJSONObject(i)
                            sb.append(item?.optString("text", "").orEmpty())
                        }
                        if (sb.isNotBlank()) return sb.toString()
                    }
                }
                val textChoice = first?.optString("text", "").orEmpty()
                if (textChoice.isNotBlank()) return textChoice
            }
            listOf("response", "output", "reply", "text", "content", "result").forEach { key ->
                val v = obj.optString(key, "")
                if (v.isNotBlank()) return v
            }
            obj.optJSONObject("message")?.optString("content", "").orEmpty()
        } catch (_: Exception) {
            // If server returned plain text directly, show it cleanly.
            if (!trimmed.startsWith("<")) trimmed else ""
        }
    }

    private fun formatHttpError(code: Int, rawBody: String, secretKey: String): String {
        val detail = try {
            val obj = JSONObject(rawBody)
            obj.optJSONObject("error")?.optString("message", "").orEmpty()
                .ifBlank { obj.optString("message", "") }
                .ifBlank { obj.optString("error", "") }
        } catch (_: Exception) {
            rawBody.take(180)
        }
        val cleanDetail = sanitizeSecret(detail, secretKey).trim()
        return when (code) {
            401, 403 -> "Custom API key invalid ya permission denied (HTTP $code)."
            404 -> "Endpoint URL ya model name galat hai (HTTP 404). URL check karein."
            429 -> "Custom API par rate limit / quota khatam ho gaya (HTTP 429)."
            in 500..599 -> "Custom API server abhi busy hai (HTTP $code)."
            else -> "Custom API error (HTTP $code)${if (cleanDetail.isNotBlank()) ": $cleanDetail" else "."}"
        }
    }

    private fun sanitizeSecret(message: String, secret: String): String {
        val cleanKey = secret.trim()
        return if (cleanKey.length >= 6) message.replace(cleanKey, "***") else message
    }
}
