package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CodeSnippetEntity
import com.example.data.model.AiStreamState
import com.example.data.model.CodeBlock
import com.example.data.model.CodingMode
import com.example.ui.components.CodeBlockCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ErrorNeon
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalNeonAccent
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.util.MarkdownCodeParser
import com.example.util.MessageSegment

private val CODE_LANGUAGES = listOf(
    "Kotlin", "Jetpack Compose", "Python", "JavaScript", "TypeScript",
    "HTML/CSS", "React", "Java", "C++", "C#", "Dart/Flutter",
    "Go", "Rust", "PHP", "SQL", "Bash", "Auto"
)

@Composable
fun CodeStudioScreen(
    assistantName: String,
    codeState: AiStreamState,
    lastResult: String,
    savedSnippets: List<CodeSnippetEntity>,
    onGenerateCode: (prompt: String, language: String, mode: CodingMode, deepThinking: Boolean) -> Unit,
    onContinueCode: () -> Unit = {},
    onRetryCode: () -> Unit = {},
    onStopCode: () -> Unit = {},
    onVoiceToCode: ((String) -> Unit) -> Unit,
    onCopyCode: (String, String) -> Unit,
    onShareCode: (String, String) -> Unit,
    onSaveSnippet: (title: String, language: String, code: String, prompt: String) -> Unit,
    onDeleteSnippet: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalNeonAccent.current
    val clipboard = LocalClipboardManager.current
    var promptText by remember { mutableStateOf("") }
    var selectedLang by remember { mutableStateOf("Kotlin") }
    var selectedMode by remember { mutableStateOf(CodingMode.GENERATE) }
    var deepThinking by remember { mutableStateOf(false) }

    val parsedSegments = remember(lastResult) {
        MarkdownCodeParser.parseSegments(lastResult)
    }
    val codeBlocks = remember(parsedSegments) {
        parsedSegments.filterIsInstance<MessageSegment.Code>().map { it.block }
    }
    val isBusy = codeState is AiStreamState.Loading || codeState is AiStreamState.Streaming
    val promptScrollState = rememberScrollState()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                Text(
                    text = "Code Studio",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = "$assistantName full-project coding engine · Long prompts, auto-continue & fix",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Mode Pills + Deep/Fast Toggle
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassPill(
                    selected = deepThinking,
                    accentColor = NeonAmber,
                    onClick = { deepThinking = !deepThinking },
                    modifier = Modifier.testTag("toggle_deep_coding_pill")
                ) {
                    Icon(
                        imageVector = if (deepThinking) Icons.Rounded.Psychology else Icons.Rounded.Speed,
                        contentDescription = stringResource(R.string.cd_toggle_deep_mode),
                        tint = if (deepThinking) NeonAmber else NeonEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (deepThinking) "Deep" else "Fast",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (deepThinking) NeonAmber else NeonEmerald
                    )
                }

                CodingMode.entries.forEach { mode ->
                    GlassPill(
                        selected = selectedMode == mode,
                        accentColor = accent.secondary,
                        onClick = { selectedMode = mode }
                    ) {
                        val icon = when (mode) {
                            CodingMode.GENERATE -> Icons.Rounded.AutoAwesome
                            CodingMode.DEBUG -> Icons.Rounded.BugReport
                            CodingMode.OPTIMIZE -> Icons.Rounded.Speed
                            else -> Icons.Rounded.Code
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selectedMode == mode) accent.secondary else TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selectedMode == mode) TextPrimary else TextSecondary
                        )
                    }
                }
            }
        }

        // Language Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CODE_LANGUAGES.forEach { lang ->
                    GlassPill(
                        selected = selectedLang == lang,
                        accentColor = accent.primary,
                        onClick = { selectedLang = lang }
                    ) {
                        Text(
                            text = lang,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selectedLang == lang) accent.primary else TextSecondary
                        )
                    }
                }
            }
        }

        // Expandable Scrollable Prompt Input Card (Built for Massive Prompts)
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                highlighted = isBusy
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 128.dp, max = 260.dp)
                            .verticalScroll(promptScrollState)
                    ) {
                        if (promptText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.hint_code_prompt),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextTertiary
                            )
                        }
                        BasicTextField(
                            value = promptText,
                            onValueChange = { promptText = it },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = TextPrimary,
                                fontFamily = JetBrainsMonoFamily
                            ),
                            cursorBrush = SolidColor(accent.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp)
                                .testTag("code_prompt_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${promptText.length} chars · ${if (deepThinking) "Deep check" else "Fast build"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary
                        )
                        if (promptText.isNotEmpty()) {
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { promptText = "" }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("clear_code_prompt_button")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassPill(
                            onClick = {
                                onVoiceToCode { recognized ->
                                    promptText = if (promptText.isBlank()) recognized
                                    else "$promptText $recognized"
                                }
                            },
                            modifier = Modifier.testTag("voice_to_code_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = stringResource(R.string.cd_mic_button),
                                tint = NeonEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Dictate",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                        }

                        GlassPill(
                            onClick = {
                                val pasted = clipboard.getText()?.text.orEmpty()
                                if (pasted.isNotBlank()) {
                                    promptText = if (promptText.isBlank()) pasted
                                    else "$promptText\n\n$pasted"
                                }
                            },
                            modifier = Modifier.testTag("paste_code_prompt_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = stringResource(R.string.cd_paste_prompt),
                                tint = accent.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.action_paste),
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                        }

                        if (isBusy) {
                            GlassPill(
                                selected = true,
                                accentColor = ErrorNeon,
                                onClick = onStopCode,
                                modifier = Modifier.testTag("stop_code_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.cd_stop_voice),
                                    tint = ErrorNeon,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Stop",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ErrorNeon
                                )
                            }
                        } else {
                            val canRun = promptText.isNotBlank()
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (canRun) Brush.linearGradient(listOf(accent.primary, accent.secondary))
                                        else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.1f), Color.White.copy(alpha = 0.05f)))
                                    )
                                    .clickable(enabled = canRun) {
                                        onGenerateCode(promptText, selectedLang, selectedMode, deepThinking)
                                    }
                                    .padding(horizontal = 20.dp, vertical = 12.dp)
                                    .testTag("run_code_ai_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (canRun) ObsidianDeep else TextTertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${selectedMode.label} Code",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (canRun) ObsidianDeep else TextTertiary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Loading indicator when awaiting first streamed token
        if (codeState is AiStreamState.Loading) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    highlighted = true,
                    contentPadding = 14.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = accent.primary
                        )
                        Text(
                            text = if (deepThinking) "Deep analyzing full prompt & checking edge cases…"
                            else "Building complete copy-ready code…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        // Error state with Retry & Continue
        if (codeState is AiStreamState.Error) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    accentBorder = ErrorNeon
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = codeState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ErrorNeon
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (lastResult.isNotBlank()) {
                                GlassPill(
                                    accentColor = NeonEmerald,
                                    onClick = onContinueCode,
                                    modifier = Modifier.testTag("error_continue_code_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = stringResource(R.string.cd_continue_code),
                                        tint = NeonEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.action_continue),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NeonEmerald
                                    )
                                }
                            }
                            GlassPill(
                                accentColor = accent.primary,
                                onClick = onRetryCode,
                                modifier = Modifier.testTag("retry_code_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.cd_retry_command),
                                    tint = accent.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_retry),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Output Section + Power Actions (Continue / Copy All / Fix Errors)
        if (parsedSegments.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionHeader(
                        title = if (codeState is AiStreamState.Streaming) "Streaming Output" else "Generated Output"
                    )
                    if (!isBusy) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassPill(
                                accentColor = NeonEmerald,
                                onClick = onContinueCode,
                                modifier = Modifier.testTag("continue_code_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_continue_code),
                                    tint = NeonEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_continue),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonEmerald
                                )
                            }
                            if (codeBlocks.isNotEmpty()) {
                                GlassPill(
                                    accentColor = accent.primary,
                                    onClick = {
                                        val all = codeBlocks.joinToString("\n\n") { block ->
                                            "// === ${block.language.uppercase()} ===\n${block.code}"
                                        }
                                        onCopyCode("all_code", all)
                                    },
                                    modifier = Modifier.testTag("copy_all_code_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = stringResource(R.string.cd_copy_all_code),
                                        tint = accent.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.action_copy_all),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent.primary
                                    )
                                }
                                GlassPill(
                                    accentColor = NeonAmber,
                                    onClick = {
                                        val all = codeBlocks.joinToString("\n\n") { it.code }
                                        selectedMode = CodingMode.DEBUG
                                        onGenerateCode(
                                            "Audit this code strictly for any compile/runtime errors, missing imports, null-safety issues, or edge cases and output the complete fixed version:\n\n$all",
                                            selectedLang,
                                            CodingMode.DEBUG,
                                            true
                                        )
                                    },
                                    modifier = Modifier.testTag("audit_fix_code_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BugReport,
                                        contentDescription = stringResource(R.string.cd_fix_errors),
                                        tint = NeonAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.action_fix_errors),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NeonAmber
                                    )
                                }
                            }
                        }
                    }
                }
            }
            items(parsedSegments.size) { index ->
                val seg = parsedSegments[index]
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                ) {
                    when (seg) {
                        is MessageSegment.Text -> {
                            GlassCard(contentPadding = 14.dp, shape = RoundedCornerShape(18.dp)) {
                                Text(
                                    text = seg.content,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                            }
                        }

                        is MessageSegment.Code -> {
                            CodeBlockCard(
                                block = seg.block,
                                onCopy = { onCopyCode(seg.block.language, seg.block.code) },
                                onShare = { onShareCode(seg.block.language, seg.block.code) },
                                onSave = {
                                    onSaveSnippet(
                                        promptText.take(36).ifBlank { "$selectedLang ${selectedMode.label}" },
                                        seg.block.language,
                                        seg.block.code,
                                        promptText
                                    )
                                }
                            )
                        }
                    }
                }
            }
        } else if (codeState is AiStreamState.Idle) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Try a big or quick coding prompt",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        val starters = listOf(
                            "Build a complete multi-file Jetpack Compose notes app with search, dark theme & state management",
                            "Write a complete Python FastAPI + SQLite REST backend with auth, validation & error handling",
                            "Create a modern responsive portfolio website in HTML/CSS/JS with animations & contact form"
                        )
                        starters.forEach { sample ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                                    .clickable { promptText = sample }
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = sample,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Saved Code Vault
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = null,
                    tint = accent.primary,
                    modifier = Modifier.size(16.dp)
                )
                SectionHeader(title = "Code Vault (${savedSnippets.size})")
            }
        }

        if (savedSnippets.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    contentPadding = 14.dp
                ) {
                    Text(
                        text = "Tap the bookmark icon on any generated code block to keep it in your local Code Vault.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(savedSnippets, key = { it.id }) { snippet ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = snippet.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onDeleteSnippet(snippet.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.cd_delete_item),
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    CodeBlockCard(
                        block = CodeBlock(language = snippet.language, code = snippet.code),
                        onCopy = { onCopyCode(snippet.language, snippet.code) },
                        onShare = { onShareCode(snippet.language, snippet.code) }
                    )
                }
            }
        }
    }
}
