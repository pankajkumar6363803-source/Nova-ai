package com.example.data.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream

const val MAX_ATTACHMENT_BYTES = 200L * 1024L * 1024L // 200 MB
const val MAX_INLINE_CLOUD_BYTES = 18L * 1024L * 1024L // Safe under 20 MB inline payload cap
private const val MAX_TEXT_PREVIEW_CHARS = 100_000
private const val MAX_IMAGE_EDGE_PX = 1600
private const val MAX_ZIP_ENTRIES_LISTED = 80

enum class AttachmentKind(val label: String) {
    IMAGE("Image"),
    PDF("PDF"),
    AUDIO("Audio"),
    VIDEO("Video"),
    TEXT_CODE("Text/Code"),
    ARCHIVE("Archive"),
    BINARY("File")
}

data class PendingAttachment(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val kind: AttachmentKind
) {
    val sizeLabel: String get() = formatBytes(sizeBytes)
}

class PreparedAttachment(
    val meta: PendingAttachment,
    val inlineBitmap: Bitmap? = null,
    val inlineBytes: ByteArray? = null,
    val inlineMimeType: String? = null,
    val extractedTextContext: String = ""
)

fun formatBytes(bytes: Long): String {
    if (bytes < 0L) return "Unknown size"
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}

/**
 * Zero-permission SAF file processor supporting any file up to 200 MB without OutOfMemoryError.
 * - Images (up to 200 MB source): safely downscaled & compressed for live multimodal analysis.
 * - Text/code/logs (up to 200 MB): streamed cleanly up to 100K chars + total line/byte stats.
 * - PDF/Audio/Video <= 18 MB: passed directly as inline binary bytes for multimodal analysis.
 * - Archives (ZIP/APK/DOCX/JAR up to 200 MB): streamed entry listing via ZipInputStream.
 * - Larger binaries (18 MB–200 MB): streamed metadata, SHA-256 fingerprint & header summary.
 */
object FileAttachmentProcessor {

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx",
        "html", "htm", "css", "scss", "json", "xml", "yaml", "yml", "toml",
        "csv", "tsv", "sql", "sh", "bash", "c", "cpp", "h", "hpp", "cs",
        "go", "rs", "php", "rb", "dart", "swift", "log", "ini", "cfg",
        "properties", "gradle", "env", "svg"
    )

    private val ARCHIVE_EXTENSIONS = setOf("zip", "apk", "jar", "aar", "docx", "xlsx", "pptx", "epub")

    fun inspectUri(context: Context, uri: Uri): Result<PendingAttachment> {
        return try {
            var name = "attachment"
            var size = -1L
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        val n = cursor.getString(nameIdx)
                        if (!n.isNullOrBlank()) name = n
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }

            if (size < 0L) {
                runCatching {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        if (afd.length >= 0L) size = afd.length
                    }
                }
            }

            if (size > MAX_ATTACHMENT_BYTES) {
                return Result.failure(
                    IllegalArgumentException(
                        "Ye file 200 MB limit se badi hai (${formatBytes(size)}). Please 200 MB tak ki file chunein."
                    )
                )
            }

            val rawMime = context.contentResolver.getType(uri).orEmpty().ifBlank { guessMimeFromName(name) }
            val kind = classifyKind(name, rawMime)

            Result.success(
                PendingAttachment(
                    uriString = uri.toString(),
                    displayName = name,
                    mimeType = rawMime,
                    sizeBytes = size.coerceAtLeast(0L),
                    kind = kind
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(e.localizedMessage ?: "File read nahi ho saki. Dobara select karein.")
            )
        }
    }

    suspend fun prepareForCloud(
        context: Context,
        attachment: PendingAttachment
    ): PreparedAttachment = withContext(Dispatchers.IO) {
        val uri = Uri.parse(attachment.uriString)
        when (attachment.kind) {
            AttachmentKind.IMAGE -> prepareImage(context, uri, attachment)
            AttachmentKind.TEXT_CODE -> prepareTextFile(context, uri, attachment)
            AttachmentKind.PDF,
            AttachmentKind.AUDIO,
            AttachmentKind.VIDEO -> prepareMultimodalMedia(context, uri, attachment)
            AttachmentKind.ARCHIVE -> prepareArchive(context, uri, attachment)
            AttachmentKind.BINARY -> prepareBinarySummary(context, uri, attachment)
        }
    }

    private fun prepareImage(
        context: Context,
        uri: Uri,
        meta: PendingAttachment
    ): PreparedAttachment {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val origW = bounds.outWidth
            val origH = bounds.outHeight
            var sample = 1
            while ((origW / sample) > MAX_IMAGE_EDGE_PX || (origH / sample) > MAX_IMAGE_EDGE_PX) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
            val note = buildString {
                appendLine("[Attached Image: ${meta.displayName} | ${meta.sizeLabel} | Original: ${origW}x${origH}px]")
                if (decoded != null) {
                    append("Image has been safely resized for fast visual analysis.")
                } else {
                    append("Could not decode image preview; format may be unsupported.")
                }
            }
            PreparedAttachment(
                meta = meta,
                inlineBitmap = decoded,
                extractedTextContext = note
            )
        } catch (e: OutOfMemoryError) {
            PreparedAttachment(
                meta = meta,
                extractedTextContext = "[Attached Image: ${meta.displayName} | ${meta.sizeLabel}] Image dimensions were too huge to decode in memory."
            )
        } catch (e: Exception) {
            PreparedAttachment(
                meta = meta,
                extractedTextContext = "[Attached Image: ${meta.displayName} | ${meta.sizeLabel}] Error reading image: ${e.localizedMessage.orEmpty()}"
            )
        }
    }

    private fun prepareTextFile(
        context: Context,
        uri: Uri,
        meta: PendingAttachment
    ): PreparedAttachment {
        val sb = StringBuilder()
        var totalLines = 0L
        var truncated = false
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8), 16 * 1024).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        totalLines++
                        if (sb.length < MAX_TEXT_PREVIEW_CHARS) {
                            val remaining = MAX_TEXT_PREVIEW_CHARS - sb.length
                            if (line.length + 1 <= remaining) {
                                sb.append(line).append('\n')
                            } else {
                                sb.append(line.take(remaining))
                                truncated = true
                            }
                        } else {
                            truncated = true
                        }
                    }
                }
            }
        } catch (e: Exception) {
            return PreparedAttachment(
                meta = meta,
                extractedTextContext = "[Attached File: ${meta.displayName} | ${meta.sizeLabel}] Read error: ${e.localizedMessage.orEmpty()}"
            )
        }

        val header = buildString {
            appendLine("[Attached Text/Code File: ${meta.displayName} | ${meta.sizeLabel} | $totalLines lines]")
            if (truncated) {
                appendLine("(Showing first ${MAX_TEXT_PREVIEW_CHARS} characters of large file.)")
            }
            appendLine("```")
            append(sb.toString().trimEnd())
            append("\n```")
        }
        return PreparedAttachment(
            meta = meta,
            extractedTextContext = header
        )
    }

    private fun prepareMultimodalMedia(
        context: Context,
        uri: Uri,
        meta: PendingAttachment
    ): PreparedAttachment {
        if (meta.sizeBytes in 1..MAX_INLINE_CLOUD_BYTES) {
            return try {
                val bytes = readBytesCapped(context, uri, MAX_INLINE_CLOUD_BYTES.toInt())
                if (bytes != null && bytes.size <= MAX_INLINE_CLOUD_BYTES) {
                    PreparedAttachment(
                        meta = meta,
                        inlineBytes = bytes,
                        inlineMimeType = meta.mimeType.ifBlank { defaultMimeForKind(meta.kind) },
                        extractedTextContext = "[Attached ${meta.kind.label}: ${meta.displayName} | ${formatBytes(bytes.size.toLong())}]"
                    )
                } else {
                    prepareLargeBinaryFallback(context, uri, meta)
                }
            } catch (_: OutOfMemoryError) {
                prepareLargeBinaryFallback(context, uri, meta)
            } catch (e: Exception) {
                PreparedAttachment(
                    meta = meta,
                    extractedTextContext = "[Attached ${meta.kind.label}: ${meta.displayName} | ${meta.sizeLabel}] Could not read file: ${e.localizedMessage.orEmpty()}"
                )
            }
        }
        return prepareLargeBinaryFallback(context, uri, meta)
    }

    private fun prepareLargeBinaryFallback(
        context: Context,
        uri: Uri,
        meta: PendingAttachment
    ): PreparedAttachment {
        val base = prepareBinarySummary(context, uri, meta)
        val note = buildString {
            appendLine(base.extractedTextContext)
            appendLine("Note: File is ${meta.sizeLabel} (accepted up to 200 MB safely on device). Cloud inline upload supports binary ${meta.kind.label} files up to ~18 MB directly, so full file metadata and SHA-256 fingerprint were analyzed locally without crashing.")
        }
        return PreparedAttachment(meta = meta, extractedTextContext = note)
    }

    private fun prepareArchive(
        context: Context,
        uri: Uri,
        meta: PendingAttachment
    ): PreparedAttachment {
        val entries = mutableListOf<String>()
        var totalEntries = 0
        var totalUncompressed = 0L
        var parseError: String? = null
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(BufferedInputStream(input, 16 * 1024)).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        totalEntries++
                        if (entry.size > 0) totalUncompressed += entry.size
                        if (entries.size < MAX_ZIP_ENTRIES_LISTED) {
                            val sz = if (entry.size >= 0) " (${formatBytes(entry.size)})" else ""
                            entries.add("- ${entry.name}$sz")
                        }
                        zis.closeEntry()
                        if (totalEntries >= 5000) break
                    }
                }
            }
        } catch (e: Exception) {
            parseError = e.localizedMessage
        }

        val summary = buildString {
            appendLine("[Attached Archive: ${meta.displayName} | ${meta.sizeLabel} | Type: ${meta.mimeType}]")
            if (entries.isNotEmpty()) {
                appendLine("Entries scanned: $totalEntries (uncompressed known size: ${formatBytes(totalUncompressed)})")
                entries.forEach { appendLine(it) }
                if (totalEntries > entries.size) {
                    appendLine("…and ${totalEntries - entries.size} more entries.")
                }
            } else {
                appendLine("Could not list archive contents${if (!parseError.isNullOrBlank()) ": $parseError" else "."}")
            }
        }
        return PreparedAttachment(meta = meta, extractedTextContext = summary)
    }

    private fun prepareBinarySummary(
        context: Context,
        uri: Uri,
        meta: PendingAttachment
    ): PreparedAttachment {
        var bytesCounted = 0L
        val digest = MessageDigest.getInstance("SHA-256")
        val headerBuf = ByteArray(64)
        var headerLen = 0
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    if (headerLen < headerBuf.size) {
                        val copyLen = minOf(read, headerBuf.size - headerLen)
                        System.arraycopy(buf, 0, headerBuf, headerLen, copyLen)
                        headerLen += copyLen
                    }
                    digest.update(buf, 0, read)
                    bytesCounted += read
                }
            }
        } catch (e: Exception) {
            return PreparedAttachment(
                meta = meta,
                extractedTextContext = "[Attached File: ${meta.displayName} | ${meta.sizeLabel}] Stream error: ${e.localizedMessage.orEmpty()}"
            )
        }

        val shaShort = digest.digest().joinToString("") { "%02x".format(it) }.take(24)
        val asciiHeader = headerBuf.take(headerLen)
            .map { b -> val c = b.toInt() and 0xFF; if (c in 32..126) c.toChar() else '.' }
            .joinToString("")

        val note = buildString {
            appendLine("[Attached File: ${meta.displayName}]")
            appendLine("Exact Size: ${formatBytes(bytesCounted)} | MIME: ${meta.mimeType}")
            appendLine("SHA-256 (prefix): $shaShort…")
            if (asciiHeader.isNotBlank()) {
                appendLine("Header Preview: $asciiHeader")
            }
        }
        return PreparedAttachment(meta = meta, extractedTextContext = note)
    }

    private fun readBytesCapped(context: Context, uri: Uri, maxBytes: Int): ByteArray? {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return null
                out.write(buf, 0, read)
            }
            return out.toByteArray()
        }
        return null
    }

    private fun classifyKind(name: String, mime: String): AttachmentKind {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val m = mime.lowercase(Locale.ROOT)
        return when {
            m.startsWith("image/") -> AttachmentKind.IMAGE
            m == "application/pdf" || ext == "pdf" -> AttachmentKind.PDF
            m.startsWith("audio/") -> AttachmentKind.AUDIO
            m.startsWith("video/") -> AttachmentKind.VIDEO
            ext in ARCHIVE_EXTENSIONS || m.contains("zip") || m.contains("package-archive") -> AttachmentKind.ARCHIVE
            m.startsWith("text/") || m.contains("json") || m.contains("xml") ||
                m.contains("javascript") || ext in TEXT_EXTENSIONS -> AttachmentKind.TEXT_CODE
            else -> AttachmentKind.BINARY
        }
    }

    private fun guessMimeFromName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "pdf" -> "application/pdf"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "m4a" -> "audio/mp4"
            "mp4" -> "video/mp4"
            "zip", "apk" -> "application/zip"
            "json" -> "application/json"
            in TEXT_EXTENSIONS -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    private fun defaultMimeForKind(kind: AttachmentKind): String = when (kind) {
        AttachmentKind.PDF -> "application/pdf"
        AttachmentKind.AUDIO -> "audio/mpeg"
        AttachmentKind.VIDEO -> "video/mp4"
        AttachmentKind.IMAGE -> "image/jpeg"
        else -> "application/octet-stream"
    }
}
