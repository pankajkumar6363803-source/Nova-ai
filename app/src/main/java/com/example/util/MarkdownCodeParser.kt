package com.example.util

import com.example.data.model.CodeBlock

sealed interface MessageSegment {
    data class Text(val content: String) : MessageSegment
    data class Code(val block: CodeBlock) : MessageSegment
}

/**
 * Splits markdown responses into clean prose and fenced code block segments.
 * Also supports unclosed streaming code fences so large code outputs render
 * smoothly inside glassmorphic CodeBlockCards in real time while generating.
 */
object MarkdownCodeParser {
    private val CLOSED_FENCE_REGEX = Regex("```([a-zA-Z0-9_+#./-]*)\\s*\\r?\\n([\\s\\S]*?)```")
    private val OPEN_FENCE_REGEX = Regex("```([a-zA-Z0-9_+#./-]*)\\s*\\r?\\n([\\s\\S]*)$")

    fun parseSegments(raw: String): List<MessageSegment> {
        if (raw.isBlank()) return emptyList()

        val segments = mutableListOf<MessageSegment>()
        var cursor = 0

        for (match in CLOSED_FENCE_REGEX.findAll(raw)) {
            if (match.range.first > cursor) {
                val prose = raw.substring(cursor, match.range.first).trim()
                if (prose.isNotEmpty()) {
                    segments.add(MessageSegment.Text(prose))
                }
            }
            val lang = match.groupValues[1].ifBlank { "code" }
            val code = match.groupValues[2].trimEnd()
            if (code.isNotBlank()) {
                segments.add(MessageSegment.Code(CodeBlock(language = lang, code = code)))
            }
            cursor = match.range.last + 1
        }

        if (cursor < raw.length) {
            val tail = raw.substring(cursor)
            val openMatch = OPEN_FENCE_REGEX.find(tail)
            if (openMatch != null) {
                if (openMatch.range.first > 0) {
                    val prose = tail.substring(0, openMatch.range.first).trim()
                    if (prose.isNotEmpty()) {
                        segments.add(MessageSegment.Text(prose))
                    }
                }
                val lang = openMatch.groupValues[1].ifBlank { "code" }
                val code = openMatch.groupValues[2].trimEnd()
                if (code.isNotBlank()) {
                    segments.add(MessageSegment.Code(CodeBlock(language = lang, code = code)))
                }
            } else {
                val prose = tail.trim()
                if (prose.isNotEmpty()) {
                    segments.add(MessageSegment.Text(prose))
                }
            }
        }

        return if (segments.isEmpty()) {
            listOf(MessageSegment.Text(raw.trim()))
        } else {
            segments
        }
    }

    fun extractCodeBlocks(raw: String): List<CodeBlock> =
        parseSegments(raw).filterIsInstance<MessageSegment.Code>().map { it.block }

    fun hasUnclosedCodeFence(raw: String): Boolean {
        var count = 0
        var idx = raw.indexOf("```")
        while (idx >= 0) {
            count++
            idx = raw.indexOf("```", idx + 3)
        }
        return count % 2 != 0
    }
}
