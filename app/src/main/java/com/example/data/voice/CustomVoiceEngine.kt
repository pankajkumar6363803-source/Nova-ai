package com.example.data.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.data.model.AssistantSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

private const val TAG = "CustomVoiceEngine"

sealed interface ParsedVoiceLink {
    data class DirectAudio(val url: String) : ParsedVoiceLink
    data class ElevenLabsVoice(val voiceId: String, val endpointUrl: String) : ParsedVoiceLink
    data class CustomTtsEndpoint(val endpointUrl: String, val voiceId: String?) : ParsedVoiceLink
    data class Invalid(val reason: String) : ParsedVoiceLink
}

data class CustomVoiceResult(
    val success: Boolean,
    val message: String,
    val audioFile: File? = null
)

/**
 * Handles real custom voice sources:
 * 1) Direct audio URLs (.mp3, .wav, .ogg, .m4a, .aac, etc.) played via MediaPlayer
 * 2) Local recorded or picked voice clips played via MediaPlayer
 * 3) Live custom TTS HTTP synthesis from pasted ElevenLabs Voice Links/IDs
 *    or custom OpenAI/XTTS-compatible TTS endpoints using the user's own API key.
 */
class CustomVoiceEngine(private val context: Context) {

    private val appContext = context.applicationContext
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private var mediaPlayer: MediaPlayer? = null
    private var mediaRecorder: MediaRecorder? = null
    private var recordingFile: File? = null

    fun parseVoiceLink(rawLink: String, apiUrlOverride: String = ""): ParsedVoiceLink {
        val link = rawLink.trim()
        val apiOverride = apiUrlOverride.trim()

        if (link.isEmpty() && apiOverride.isEmpty()) {
            return ParsedVoiceLink.Invalid("Enter a voice audio URL, ElevenLabs voice link/ID, or TTS API endpoint.")
        }

        // Explicit custom API URL override takes precedence
        if (apiOverride.startsWith("https://") || apiOverride.startsWith("http://")) {
            val extractedId = extractElevenLabsVoiceId(link) ?: link.takeIf { it.isNotBlank() && !it.startsWith("http") }
            return ParsedVoiceLink.CustomTtsEndpoint(
                endpointUrl = apiOverride,
                voiceId = extractedId
            )
        }

        val lower = link.lowercase()

        // 1. Direct audio URLs
        if ((lower.startsWith("https://") || lower.startsWith("http://")) &&
            (AUDIO_EXT_REGEX.containsMatchIn(lower) || lower.contains("audio") && !lower.contains("elevenlabs.io"))
        ) {
            return ParsedVoiceLink.DirectAudio(link)
        }

        // 2. ElevenLabs share / library / voice URL or raw Voice ID
        val elId = extractElevenLabsVoiceId(link)
        if (elId != null) {
            return ParsedVoiceLink.ElevenLabsVoice(
                voiceId = elId,
                endpointUrl = "https://api.elevenlabs.io/v1/text-to-speech/$elId"
            )
        }

        // 3. Any other HTTP(S) URL: treat direct audio first if not clearly an API endpoint
        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            return if (lower.contains("/tts") || lower.contains("/speech") || lower.contains("/synthesize")) {
                ParsedVoiceLink.CustomTtsEndpoint(endpointUrl = link, voiceId = null)
            } else {
                ParsedVoiceLink.DirectAudio(link)
            }
        }

        return ParsedVoiceLink.Invalid("Link format not recognized. Use a direct audio URL (.mp3/.wav/.m4a), ElevenLabs voice link/ID, or HTTPS TTS endpoint.")
    }

    private fun extractElevenLabsVoiceId(input: String): String? {
        val clean = input.trim()
        if (clean.isEmpty()) return null

        // Raw ElevenLabs voice ID (typically 20 alphanumeric chars)
        if (RAW_VOICE_ID_REGEX.matches(clean)) {
            return clean
        }

        // URLs like https://elevenlabs.io/app/voice-lab/share/.../VOICE_ID or /voices/VOICE_ID
        if (clean.contains("elevenlabs.io", ignoreCase = true)) {
            val voicesMatch = Regex("/voices?/([A-Za-z0-9]{16,32})").find(clean)
            if (voicesMatch != null) return voicesMatch.groupValues[1]

            val queryMatch = Regex("[?&]voice_?id=([A-Za-z0-9]{16,32})").find(clean)
            if (queryMatch != null) return queryMatch.groupValues[1]

            val lastSeg = clean.substringBefore("?").substringAfterLast("/")
            if (RAW_VOICE_ID_REGEX.matches(lastSeg)) return lastSeg
        }
        return null
    }

    suspend fun synthesizeToAudioFile(
        text: String,
        settings: AssistantSettings
    ): CustomVoiceResult = withContext(Dispatchers.IO) {
        val parsed = parseVoiceLink(settings.customVoiceLink, settings.customVoiceApiUrl)
        when (parsed) {
            is ParsedVoiceLink.Invalid -> CustomVoiceResult(false, parsed.reason)
            is ParsedVoiceLink.DirectAudio -> downloadDirectAudio(parsed.url)
            is ParsedVoiceLink.ElevenLabsVoice -> callElevenLabsTts(
                text = text,
                endpointUrl = parsed.endpointUrl,
                apiKey = settings.customVoiceApiKey
            )
            is ParsedVoiceLink.CustomTtsEndpoint -> callCustomTtsEndpoint(
                text = text,
                endpointUrl = parsed.endpointUrl,
                voiceId = parsed.voiceId,
                apiKey = settings.customVoiceApiKey,
                settings = settings
            )
        }
    }

    private fun downloadDirectAudio(url: String): CustomVoiceResult {
        return try {
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return CustomVoiceResult(false, "Audio link returned HTTP ${resp.code}.")
                }
                val bytes = resp.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    return CustomVoiceResult(false, "Audio link returned empty data.")
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("text/html")) {
                    return CustomVoiceResult(false, "This link is a webpage, not a direct audio file (.mp3/.wav/.m4a). Paste a direct audio URL or Voice API link.")
                }
                val ext = when {
                    contentType.contains("wav") || url.lowercase().contains(".wav") -> "wav"
                    contentType.contains("ogg") || url.lowercase().contains(".ogg") -> "ogg"
                    contentType.contains("mp4") || url.lowercase().contains(".m4a") -> "m4a"
                    else -> "mp3"
                }
                val out = File(appContext.cacheDir, "nova_custom_link.$ext")
                out.writeBytes(bytes)
                CustomVoiceResult(true, "Audio loaded from link!", out)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Direct audio download failed", e)
            CustomVoiceResult(false, e.localizedMessage ?: "Failed to load audio URL.")
        }
    }

    private fun callElevenLabsTts(
        text: String,
        endpointUrl: String,
        apiKey: String
    ): CustomVoiceResult {
        if (apiKey.isBlank()) {
            return CustomVoiceResult(
                false,
                "ElevenLabs Voice ID detected! Enter your ElevenLabs API key below to speak live in this voice."
            )
        }
        return try {
            val payload = JSONObject().apply {
                put("text", text.take(2500))
                put("model_id", "eleven_multilingual_v2")
                put(
                    "voice_settings",
                    JSONObject().apply {
                        put("stability", 0.5)
                        put("similarity_boost", 0.8)
                    }
                )
            }
            val body = payload.toString().toRequestBody("application/json".toMediaType())
            val req = Request.Builder()
                .url(endpointUrl)
                .addHeader("xi-api-key", apiKey.trim())
                .addHeader("Accept", "audio/mpeg")
                .post(body)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errText = resp.body?.string().orEmpty().take(160)
                    return CustomVoiceResult(
                        false,
                        "Voice API HTTP ${resp.code}: ${errText.ifBlank { "Check Voice ID & API key." }}"
                    )
                }
                val bytes = resp.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    return CustomVoiceResult(false, "Voice API returned empty audio.")
                }
                val out = File(appContext.cacheDir, "nova_tts_${System.currentTimeMillis()}.mp3")
                out.writeBytes(bytes)
                CustomVoiceResult(true, "Synthesized via custom voice!", out)
            }
        } catch (e: Exception) {
            Log.e(TAG, "ElevenLabs TTS request failed", e)
            CustomVoiceResult(false, e.localizedMessage ?: "Custom voice API failed.")
        }
    }

    private fun callCustomTtsEndpoint(
        text: String,
        endpointUrl: String,
        voiceId: String?,
        apiKey: String,
        settings: AssistantSettings
    ): CustomVoiceResult {
        return try {
            val payload = JSONObject().apply {
                put("input", text.take(3000))
                put("text", text.take(3000))
                put("model", "tts-1")
                put("speed", settings.voiceSpeed.toDouble())
                if (!voiceId.isNullOrBlank()) {
                    put("voice", voiceId)
                    put("voice_id", voiceId)
                }
            }
            val body = payload.toString().toRequestBody("application/json".toMediaType())
            val builder = Request.Builder()
                .url(endpointUrl)
                .addHeader("Accept", "audio/*")
                .post(body)
            if (apiKey.isNotBlank()) {
                builder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
                builder.addHeader("xi-api-key", apiKey.trim())
            }

            httpClient.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errText = resp.body?.string().orEmpty().take(160)
                    return CustomVoiceResult(false, "Endpoint HTTP ${resp.code}: $errText")
                }
                val bytes = resp.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    return CustomVoiceResult(false, "Endpoint returned empty audio.")
                }
                val out = File(appContext.cacheDir, "nova_custom_tts_${System.currentTimeMillis()}.mp3")
                out.writeBytes(bytes)
                CustomVoiceResult(true, "Playing custom voice API audio", out)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Custom TTS endpoint error", e)
            CustomVoiceResult(false, e.localizedMessage ?: "Could not reach custom voice endpoint.")
        }
    }

    fun playSource(
        sourcePathOrUri: String,
        playbackSpeed: Float = 1.0f,
        playbackPitch: Float = 1.0f,
        onStart: () -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        stopPlayback()
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                if (sourcePathOrUri.startsWith("content://")) {
                    setDataSource(appContext, Uri.parse(sourcePathOrUri))
                } else {
                    setDataSource(sourcePathOrUri)
                }
                setOnPreparedListener { mp ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        try {
                            val params = mp.playbackParams
                                .setSpeed(playbackSpeed.coerceIn(0.6f, 1.8f))
                                .setPitch(playbackPitch.coerceIn(0.65f, 1.55f))
                            mp.playbackParams = params
                        } catch (e: Exception) {
                            Log.w(TAG, "PlaybackParams unsupported on this codec", e)
                        }
                    }
                    onStart()
                    mp.start()
                }
                setOnCompletionListener {
                    stopPlayback()
                    onComplete()
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    stopPlayback()
                    onError("Could not play audio source (code $what).")
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e(TAG, "MediaPlayer setup failed", e)
            onError(e.localizedMessage ?: "Unable to play audio.")
        }
    }

    fun stopPlayback() {
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    fun startRecordingMyVoice(): File? {
        stopRecordingMyVoice()
        return try {
            val outFile = File(appContext.filesDir, "my_custom_voice.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96000)
                setAudioSamplingRate(44100)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            mediaRecorder = recorder
            recordingFile = outFile
            outFile
        } catch (e: Exception) {
            Log.e(TAG, "Recording start failed", e)
            null
        }
    }

    fun stopRecordingMyVoice(): File? {
        val file = recordingFile
        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Recording stop issue", e)
        }
        mediaRecorder = null
        recordingFile = null
        return file?.takeIf { it.exists() && it.length() > 0L }
    }

    fun describeLink(rawLink: String, apiUrlOverride: String): String {
        return when (val parsed = parseVoiceLink(rawLink, apiUrlOverride)) {
            is ParsedVoiceLink.DirectAudio -> "Direct audio URL ready"
            is ParsedVoiceLink.ElevenLabsVoice -> "ElevenLabs Voice ID: ${parsed.voiceId}"
            is ParsedVoiceLink.CustomTtsEndpoint -> "Custom TTS endpoint active"
            is ParsedVoiceLink.Invalid -> parsed.reason
        }
    }

    fun release() {
        stopPlayback()
        stopRecordingMyVoice()
    }

    companion object {
        private val AUDIO_EXT_REGEX = Regex("\\.(mp3|wav|ogg|m4a|aac|flac|opus)(\\?.*)?$")
        private val RAW_VOICE_ID_REGEX = Regex("^[A-Za-z0-9]{18,28}$")
    }
}
