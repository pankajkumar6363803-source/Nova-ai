package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CodeBlock
import com.example.ui.theme.CodeComment
import com.example.ui.theme.CodeKeyword
import com.example.ui.theme.CodeNumber
import com.example.ui.theme.CodeString
import com.example.ui.theme.CodeSurface
import com.example.ui.theme.CodeType
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalNeonAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CodeBlockCard(
    block: CodeBlock,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSave: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accent = LocalNeonAccent.current
    val lineCount = remember(block.code) { block.code.count { it == '\n' } + 1 }
    val highlighted = remember(block.code) {
        if (block.code.length <= 20_000) highlightCode(block.code)
        else AnnotatedString(block.code)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CodeSurface.copy(alpha = 0.92f))
            .border(
                width = 1.dp,
                color = accent.primary.copy(alpha = 0.35f),
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White.copy(alpha = 0.05f))
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Code,
                    contentDescription = null,
                    tint = accent.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${block.language.uppercase()} · $lineCount lines",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent.primary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onSave != null) {
                    IconButton(onClick = onSave) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = stringResource(R.string.cd_save_code),
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.cd_share_code),
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_code),
                        tint = accent.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        SelectionContainer {
            Text(
                text = highlighted,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = TextPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            )
        }
    }
}

private val KEYWORD_REGEX = Regex(
    "\\b(fun|val|var|class|object|interface|data|sealed|enum|return|if|else|when|for|while|do|try|catch|finally|import|package|suspend|override|private|public|internal|protected|def|async|await|const|let|function|export|from|new|true|false|null|None|True|False|SELECT|FROM|WHERE|INSERT|UPDATE|DELETE|JOIN|CREATE|TABLE|int|float|double|string|String|Boolean|Int|Long|Unit|void|static|final)\\b"
)
private val STRING_REGEX = Regex("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'")
private val NUMBER_REGEX = Regex("\\b\\d+(?:\\.\\d+)?\\b")
private val COMMENT_REGEX = Regex("(//[^\\n]*|#[^\\n]*)")
private val TYPE_REGEX = Regex("\\b[A-Z][a-zA-Z0-9_]*\\b")

private fun highlightCode(code: String): AnnotatedString = buildAnnotatedString {
    append(code)
    TYPE_REGEX.findAll(code).forEach {
        addStyle(SpanStyle(color = CodeType), it.range.first, it.range.last + 1)
    }
    NUMBER_REGEX.findAll(code).forEach {
        addStyle(SpanStyle(color = CodeNumber), it.range.first, it.range.last + 1)
    }
    KEYWORD_REGEX.findAll(code).forEach {
        addStyle(SpanStyle(color = CodeKeyword), it.range.first, it.range.last + 1)
    }
    STRING_REGEX.findAll(code).forEach {
        addStyle(SpanStyle(color = CodeString), it.range.first, it.range.last + 1)
    }
    COMMENT_REGEX.findAll(code).forEach {
        addStyle(SpanStyle(color = CodeComment), it.range.first, it.range.last + 1)
    }
}
