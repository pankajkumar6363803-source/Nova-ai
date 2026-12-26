package com.example.util

import com.example.data.model.CodeBlock

sealed interface MessageSegment {
    data class Text(val content: String) : MessageSegment
    data class Code(val block: CodeBlock) : MessageSegment
}

/**
 * Splits markdown responses into clean prose and fenced code block segments
 * so the UI can render crisp glassmorphic syntax-tinted code cards with copy/save actions.
 */
object MarkdownCodeParser {
    private val CODE_FENCE_REGEX = Regex("```([a-zA-Z0-9_+#.-]*)\\s*\\n([\\s\\S]*?)```")

    fun parseSegments(raw: String): List<MessageSegment> {
        val segments = mutableListOf<MessageSegment>()
        var cursor = 0
        for (match in CODE_FENCE_REGEX.findAll(raw)) {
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
            val tail = raw.substring(cursor).trim()
            if (tail.isNotEmpty()) {
                segments.add(MessageSegment.Text(tail))
            }
        }
        return if (segments.isEmpty() && raw.isNotBlank()) {
            listOf(MessageSegment.Text(raw.trim()))
        } else {
            segments
        }
    }

    fun extractCodeBlocks(raw: String): List<CodeBlock> =
        parseSegments(raw).filterIsInstance<MessageSegment.Code>().map { it.block }
}
