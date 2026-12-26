package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.files.AttachmentKind
import com.example.data.files.PendingAttachment
import com.example.data.local.ChatMessageEntity
import com.example.data.model.AiStreamState
import com.example.data.model.AssistantSettings
import com.example.data.model.AvatarState
import com.example.data.model.DeviceActionResult
import com.example.ui.components.CodeBlockCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.HologramAvatar
import com.example.ui.components.NeonPulseDot
import com.example.ui.theme.ErrorNeon
import com.example.ui.theme.LocalNeonAccent
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.util.MarkdownCodeParser
import com.example.util.MessageSegment

private data class QuickChip(val label: String, val icon: ImageVector, val prompt: String)

@Composable
fun AssistantScreen(
    settings: AssistantSettings,
    avatarState: AvatarState,
    audioAmplitude: Float,
    partialTranscript: String,
    messages: List<ChatMessageEntity>,
    aiState: AiStreamState,
    lastActionBanner: DeviceActionResult?,
    onVoiceTap: () -> Unit,
    onStopVoice: () -> Unit,
    onSendCommand: (String) -> Unit,
    onOpenCodeStudio: () -> Unit,
    onClearChat: () -> Unit,
    onToggleBackground: () -> Unit,
    onCopyCode: (String, String) -> Unit,
    onShareCode: (String, String) -> Unit,
    onSaveCode: (String, String, String) -> Unit,
    onDismissAction: () -> Unit,
    networkLabel: String? = null,
    pendingAttachment: PendingAttachment? = null,
    onPickAttachment: () -> Unit = {},
    onClearAttachment: () -> Unit = {},
    onRetryLast: () -> Unit = {},
    onCancelReply: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = LocalNeonAccent.current
    var commandText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val quickChips = remember {
        listOf(
            QuickChip("Torch On", Icons.Rounded.FlashlightOn, "Torch on karo"),
            QuickChip("Battery", Icons.Rounded.BatteryChargingFull, "Battery kitni hai"),
            QuickChip("Camera", Icons.Rounded.CameraAlt, "Open camera"),
            QuickChip("YouTube", Icons.Rounded.PlayArrow, "Open YouTube"),
            QuickChip("Alarm 7AM", Icons.Rounded.Alarm, "Set alarm 7:00 am"),
            QuickChip("Wi-Fi", Icons.Rounded.Wifi, "Open wifi settings")
        )
    }

    LaunchedEffect(messages.size, aiState) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Futuristic Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = settings.assistantName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val dotColor = when (avatarState) {
                        AvatarState.LISTENING -> NeonEmerald
                        AvatarState.THINKING -> accent.secondary
                        AvatarState.EXECUTING -> NeonAmber
                        else -> accent.primary
                    }
                    NeonPulseDot(
                        color = dotColor,
                        active = avatarState != AvatarState.IDLE
                    )
                    Text(
                        text = "${avatarState.label} · ${settings.languageMode.displayName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    if (!networkLabel.isNullOrBlank()) {
                        val netColor = if (networkLabel.equals("Offline", ignoreCase = true)) ErrorNeon else NeonAmber
                        Text(
                            text = "· $networkLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = netColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassPill(
                    selected = settings.backgroundServiceEnabled,
                    accentColor = if (settings.backgroundServiceEnabled) NeonEmerald else accent.primary,
                    onClick = onToggleBackground,
                    modifier = Modifier.testTag("toggle_bg_service_pill")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = stringResource(R.string.cd_toggle_service),
                        tint = if (settings.backgroundServiceEnabled) NeonEmerald else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (settings.backgroundServiceEnabled) "BG ON" else "BG",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.backgroundServiceEnabled) NeonEmerald else TextSecondary
                    )
                }

                if (messages.isNotEmpty()) {
                    IconButton(
                        onClick = onClearChat,
                        modifier = Modifier.testTag("clear_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = stringResource(R.string.cd_clear_chat),
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Scrollable Core + Conversation Stream
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            state = listState,
            reverseLayout = true,
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Live AI Streaming / Loading indicator (appears at bottom because reverseLayout=true)
            when (aiState) {
                is AiStreamState.Loading -> {
                    item(key = "ai_loading") {
                        var elapsedTenths by remember { mutableStateOf(0) }
                        LaunchedEffect(Unit) {
                            while (true) {
                                kotlinx.coroutines.delay(100L)
                                elapsedTenths++
                            }
                        }
                        val elapsedLabel = String.format(java.util.Locale.US, "%.1fs", elapsedTenths / 10.0)
                        val stageText = when {
                            elapsedTenths < 30 -> "Fast reply la raha hoon…"
                            elapsedTenths < 120 -> "Cloud se connect ho raha hai…"
                            else -> "Backup model / fast mode try kar raha hai…"
                        }
                        GlassCard(
                            highlighted = true,
                            contentPadding = 14.dp,
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = accent.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${settings.assistantName} · $elapsedLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent.primary
                                    )
                                    Text(
                                        text = stageText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary
                                    )
                                }
                                GlassPill(
                                    selected = false,
                                    accentColor = ErrorNeon,
                                    onClick = onCancelReply,
                                    modifier = Modifier.testTag("cancel_active_reply_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = stringResource(R.string.cd_stop_voice),
                                        tint = ErrorNeon,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Stop",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ErrorNeon
                                    )
                                }
                            }
                        }
                    }
                }

                is AiStreamState.Streaming -> {
                    item(key = "ai_streaming") {
                        AssistantBubble(
                            assistantName = settings.assistantName,
                            content = aiState.text,
                            actionTag = null,
                            actionSuccess = null,
                            isError = false,
                            onCopyCode = onCopyCode,
                            onShareCode = onShareCode,
                            onSaveCode = onSaveCode
                        )
                    }
                }

                else -> Unit
            }

            // Recent conversation messages (newest first because reverseLayout=true)
            items(items = messages.asReversed(), key = { it.id }) { msg ->
                if (msg.role == "user") {
                    UserBubble(content = msg.content)
                } else {
                    AssistantBubble(
                        assistantName = settings.assistantName,
                        content = msg.content,
                        actionTag = msg.actionTag,
                        actionSuccess = msg.actionSuccess,
                        isError = msg.isError,
                        onCopyCode = onCopyCode,
                        onShareCode = onShareCode,
                        onSaveCode = onSaveCode,
                        onRetry = if (msg.isError) onRetryLast else null
                    )
                }
            }

            // Action Execution Feedback Banner
            if (lastActionBanner != null) {
                item(key = "action_banner") {
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn() + slideInVertically(),
                        exit = fadeOut()
                    ) {
                        GlassCard(
                            onClick = onDismissAction,
                            accentBorder = if (lastActionBanner.success) NeonEmerald else ErrorNeon,
                            contentPadding = 12.dp,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (lastActionBanner.success) Icons.Rounded.CheckCircle
                                    else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (lastActionBanner.success) NeonEmerald else ErrorNeon,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = lastActionBanner.summary,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Quick Action Chips Row
            item(key = "quick_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassPill(
                        selected = false,
                        accentColor = accent.secondary,
                        onClick = onOpenCodeStudio,
                        modifier = Modifier.testTag("quick_code_studio_chip")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = null,
                            tint = accent.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Code",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                    }
                    quickChips.forEach { chip ->
                        GlassPill(
                            onClick = { onSendCommand(chip.prompt) }
                        ) {
                            Icon(
                                imageVector = chip.icon,
                                contentDescription = null,
                                tint = accent.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = chip.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            // Centerpiece Live 3D Hologram Avatar
            item(key = "hologram_core") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = if (messages.isEmpty()) 20.dp else 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val avatarSize = if (messages.isEmpty()) 250.dp else 178.dp
                    HologramAvatar(
                        state = avatarState,
                        style = settings.hologramStyle,
                        audioAmplitude = audioAmplitude,
                        onClick = {
                            if (avatarState == AvatarState.LISTENING || avatarState == AvatarState.SPEAKING) {
                                onStopVoice()
                            } else {
                                onVoiceTap()
                            }
                        },
                        modifier = Modifier
                            .size(avatarSize)
                            .testTag("hologram_avatar_button")
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = when {
                            avatarState == AvatarState.LISTENING && partialTranscript.isNotBlank() ->
                                "“$partialTranscript”"
                            avatarState == AvatarState.LISTENING ->
                                "Listening… speak your command"
                            avatarState == AvatarState.SPEAKING ->
                                "${settings.assistantName} is speaking · Tap to stop"
                            avatarState == AvatarState.THINKING ->
                                "Processing your request…"
                            messages.isEmpty() ->
                                "Tap hologram to speak or say “${settings.assistantName} …”"
                            else ->
                                "Tap hologram for voice command"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (avatarState == AvatarState.LISTENING) NeonEmerald else TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Pending 200 MB file attachment chip
        AnimatedVisibility(
            visible = pendingAttachment != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut()
        ) {
            pendingAttachment?.let { file ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .padding(top = 6.dp),
                    shape = RoundedCornerShape(18.dp),
                    accentBorder = accent.primary.copy(alpha = 0.65f),
                    contentPadding = 10.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val fileIcon = when (file.kind) {
                            AttachmentKind.IMAGE -> Icons.Rounded.Image
                            AttachmentKind.PDF -> Icons.Rounded.PictureAsPdf
                            AttachmentKind.AUDIO -> Icons.Rounded.AudioFile
                            AttachmentKind.VIDEO -> Icons.Rounded.VideoFile
                            AttachmentKind.TEXT_CODE -> Icons.Rounded.Description
                            AttachmentKind.ARCHIVE -> Icons.Rounded.FolderZip
                            AttachmentKind.BINARY -> Icons.Rounded.InsertDriveFile
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(accent.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = fileIcon,
                                contentDescription = null,
                                tint = accent.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${file.kind.label} · ${file.sizeLabel} (max 200 MB)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onClearAttachment,
                            modifier = Modifier.testTag("remove_attachment_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_remove_attachment),
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Frosted Bottom Command Bar
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(top = 6.dp, bottom = 10.dp),
            shape = RoundedCornerShape(28.dp),
            contentPadding = 6.dp,
            highlighted = avatarState == AvatarState.LISTENING
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val micActive = avatarState == AvatarState.LISTENING || avatarState == AvatarState.SPEAKING
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (micActive) {
                                Brush.linearGradient(listOf(NeonEmerald, accent.primary))
                            } else {
                                Brush.linearGradient(
                                    listOf(
                                        accent.primary.copy(alpha = 0.25f),
                                        accent.secondary.copy(alpha = 0.25f)
                                    )
                                )
                            }
                        )
                        .border(
                            1.dp,
                            if (micActive) Color.White.copy(alpha = 0.6f) else accent.primary.copy(alpha = 0.5f),
                            CircleShape
                        )
                        .clickable {
                            if (micActive) onStopVoice() else onVoiceTap()
                        }
                        .testTag("mic_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            avatarState == AvatarState.SPEAKING -> Icons.Rounded.Stop
                            avatarState == AvatarState.LISTENING -> Icons.Rounded.GraphicEq
                            else -> Icons.Rounded.Mic
                        },
                        contentDescription = stringResource(
                            if (micActive) R.string.cd_stop_voice else R.string.cd_mic_button
                        ),
                        tint = if (micActive) ObsidianDeep else accent.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(
                    onClick = onPickAttachment,
                    modifier = Modifier.testTag("attach_file_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = stringResource(R.string.cd_attach_file),
                        tint = if (pendingAttachment != null) accent.primary else TextSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (commandText.isEmpty()) {
                        Text(
                            text = if (pendingAttachment != null) "Ask about this file…" else stringResource(R.string.hint_command),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = commandText,
                        onValueChange = { commandText = it },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                        cursorBrush = SolidColor(accent.primary),
                        singleLine = false,
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (commandText.isNotBlank() || pendingAttachment != null) {
                                    onSendCommand(commandText)
                                    commandText = ""
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("command_input")
                    )
                }

                val canSend = commandText.isNotBlank() || pendingAttachment != null
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (canSend) Brush.linearGradient(listOf(accent.primary, accent.secondary))
                            else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.04f)))
                        )
                        .clickable(enabled = canSend) {
                            onSendCommand(commandText)
                            commandText = ""
                        }
                        .testTag("send_command_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_command),
                        tint = if (canSend) ObsidianDeep else TextTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun UserBubble(content: String) {
    val accent = LocalNeonAccent.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        GlassCard(
            modifier = Modifier.widthIn(max = 320.dp),
            shape = RoundedCornerShape(20.dp, 6.dp, 20.dp, 20.dp),
            highlighted = true,
            accentBorder = accent.primary,
            contentPadding = 12.dp
        ) {
            Text(
                text = content,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
        }
    }
}

@Composable
private fun AssistantBubble(
    assistantName: String,
    content: String,
    actionTag: String?,
    actionSuccess: Boolean?,
    isError: Boolean,
    onCopyCode: (String, String) -> Unit,
    onShareCode: (String, String) -> Unit,
    onSaveCode: (String, String, String) -> Unit,
    onRetry: (() -> Unit)? = null
) {
    val accent = LocalNeonAccent.current
    val segments = remember(content) { MarkdownCodeParser.parseSegments(content) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(0.95f),
            shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp),
            accentBorder = if (isError) ErrorNeon else null,
            contentPadding = 14.dp
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = assistantName.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isError) ErrorNeon else accent.primary
                    )
                    if (!actionTag.isNullOrBlank()) {
                        val badgeColor = if (actionSuccess == false) ErrorNeon else NeonEmerald
                        Text(
                            text = "• $actionTag",
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                segments.forEach { seg ->
                    when (seg) {
                        is MessageSegment.Text -> {
                            Text(
                                text = seg.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isError) ErrorNeon else TextPrimary
                            )
                        }

                        is MessageSegment.Code -> {
                            CodeBlockCard(
                                block = seg.block,
                                onCopy = { onCopyCode(seg.block.language, seg.block.code) },
                                onShare = { onShareCode(seg.block.language, seg.block.code) },
                                onSave = {
                                    onSaveCode(
                                        "$assistantName ${seg.block.language}",
                                        seg.block.language,
                                        seg.block.code
                                    )
                                }
                            )
                        }
                    }
                }

                if (isError && onRetry != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        GlassPill(
                            selected = false,
                            accentColor = accent.primary,
                            onClick = onRetry,
                            modifier = Modifier.testTag("retry_last_command_button")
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
}
