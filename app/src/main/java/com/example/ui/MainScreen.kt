package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AppTab
import com.example.ui.components.AnimatedCosmicBackground
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.CodeStudioScreen
import com.example.ui.screens.ControlDeckScreen
import com.example.ui.screens.CustomizeScreen
import com.example.ui.theme.LocalNeonAccent
import com.example.ui.theme.NovaTheme
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private data class NavItem(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_ITEMS = listOf(
    NavItem(AppTab.ASSISTANT, R.string.nav_assistant, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_assistant"),
    NavItem(AppTab.CODE_STUDIO, R.string.nav_studio, Icons.Rounded.Code, Icons.Outlined.Code, "nav_code"),
    NavItem(AppTab.CONTROL, R.string.nav_actions, Icons.Rounded.DashboardCustomize, Icons.Outlined.DashboardCustomize, "nav_control"),
    NavItem(AppTab.CUSTOMIZE, R.string.nav_customize, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_customize")
)

@Composable
fun MainScreen(
    viewModel: NovaViewModel,
    autoStartVoice: Boolean,
    onAutoStartVoiceConsumed: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val avatarState by viewModel.avatarState.collectAsStateWithLifecycle()
    val audioAmplitude by viewModel.audioAmplitude.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val codeState by viewModel.codeState.collectAsStateWithLifecycle()
    val lastCodeResult by viewModel.lastCodeResult.collectAsStateWithLifecycle()
    val savedSnippets by viewModel.savedSnippets.collectAsStateWithLifecycle()
    val quickCommands by viewModel.quickCommands.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val lastActionBanner by viewModel.lastActionBanner.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val isRecordingVoice by viewModel.isRecordingVoice.collectAsStateWithLifecycle()
    val customVoiceStatus by viewModel.customVoiceStatus.collectAsStateWithLifecycle()
    val customAiTestStatus by viewModel.customAiTestStatus.collectAsStateWithLifecycle()
    val isTestingCustomAi by viewModel.isTestingCustomAi.collectAsStateWithLifecycle()
    val diagnosticsStatus by viewModel.diagnosticsStatus.collectAsStateWithLifecycle()
    val isRunningDiagnostics by viewModel.isRunningDiagnostics.collectAsStateWithLifecycle()
    val networkLabel by viewModel.networkLabel.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val miniApps by viewModel.miniApps.collectAsStateWithLifecycle()
    val lastCrashInfo by viewModel.lastCrashInfo.collectAsStateWithLifecycle()
    val recentIssues by viewModel.recentIssues.collectAsStateWithLifecycle()
    val autoHealReport by viewModel.autoHealReport.collectAsStateWithLifecycle()
    val isAutoHealing by viewModel.isAutoHealing.collectAsStateWithLifecycle()
    val githubRepoSlug by viewModel.githubRepoSlug.collectAsStateWithLifecycle()
    val otaRelease by viewModel.otaRelease.collectAsStateWithLifecycle()
    val otaError by viewModel.otaError.collectAsStateWithLifecycle()
    val isCheckingOta by viewModel.isCheckingOta.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    // Zero-permission SAF file picker for attaching any file up to 200 MB
    val attachmentPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onAttachmentPicked(uri)
        }
    }

    // Zero-permission SAF audio file picker for custom voice clip
    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            var displayName = "Custom Audio"
            try {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = c.getString(idx) ?: displayName
                    }
                }
            } catch (_: Exception) {
            }
            viewModel.onCustomAudioPicked(uri.toString(), displayName)
        }
    }

    val recordVoicePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.toggleRecordMyVoice()
    }

    // Runtime permission launchers
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceCommand()
        } else {
            viewModel.dismissToast()
        }
    }

    val bgPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micOk) {
            viewModel.setBackgroundServiceEnabled(true)
        }
    }

    fun requestVoiceOrStart() {
        if (settings.hapticFeedback) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.startVoiceCommand()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun toggleBackgroundService(enable: Boolean) {
        if (!enable) {
            viewModel.setBackgroundServiceEnabled(false)
            return
        }
        val required = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (required.isEmpty()) {
            viewModel.setBackgroundServiceEnabled(true)
        } else {
            bgPermissionLauncher.launch(required.toTypedArray())
        }
    }

    LaunchedEffect(autoStartVoice) {
        if (autoStartVoice) {
            viewModel.selectTab(AppTab.ASSISTANT)
            requestVoiceOrStart()
            onAutoStartVoiceConsumed()
        }
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissToast()
        }
    }

    // Back button returns to main Assistant tab from sub-tabs
    BackHandler(enabled = selectedTab != AppTab.ASSISTANT) {
        viewModel.selectTab(AppTab.ASSISTANT)
    }

    NovaTheme(accent = settings.neonAccent) {
        AnimatedCosmicBackground {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .imePadding()
            ) {
                val isWide = maxWidth >= 600.dp

                val contentBlock: @Composable (Modifier) -> Unit = { mod ->
                    when (selectedTab) {
                        AppTab.ASSISTANT -> AssistantScreen(
                            settings = settings,
                            avatarState = avatarState,
                            audioAmplitude = audioAmplitude,
                            partialTranscript = partialTranscript,
                            messages = messages,
                            aiState = aiState,
                            lastActionBanner = lastActionBanner,
                            onVoiceTap = ::requestVoiceOrStart,
                            onStopVoice = viewModel::stopVoice,
                            onSendCommand = viewModel::sendAssistantCommand,
                            onOpenCodeStudio = { viewModel.selectTab(AppTab.CODE_STUDIO) },
                            onClearChat = viewModel::clearChatHistory,
                            onToggleBackground = { toggleBackgroundService(!settings.backgroundServiceEnabled) },
                            onCopyCode = viewModel::copyText,
                            onShareCode = viewModel::shareText,
                            onSaveCode = { title, lang, code ->
                                viewModel.saveCodeSnippet(title, lang, code)
                            },
                            onDismissAction = viewModel::dismissActionBanner,
                            networkLabel = networkLabel,
                            pendingAttachment = pendingAttachment,
                            onPickAttachment = { attachmentPickerLauncher.launch(arrayOf("*/*")) },
                            onClearAttachment = viewModel::clearPendingAttachment,
                            onRetryLast = viewModel::retryLastCommand,
                            onCancelReply = viewModel::cancelActiveReply,
                            modifier = mod
                        )

                        AppTab.CODE_STUDIO -> CodeStudioScreen(
                            assistantName = settings.assistantName,
                            codeState = codeState,
                            lastResult = lastCodeResult,
                            savedSnippets = savedSnippets,
                            onGenerateCode = viewModel::runCodingStudio,
                            onContinueCode = viewModel::continueCodingStudio,
                            onRetryCode = viewModel::retryCodingStudio,
                            onStopCode = viewModel::stopCodingStudio,
                            onVoiceToCode = { cb ->
                                val ok = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (ok) viewModel.startVoiceToCode(cb)
                                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onCopyCode = viewModel::copyText,
                            onShareCode = viewModel::shareText,
                            onSaveSnippet = viewModel::saveCodeSnippet,
                            onDeleteSnippet = viewModel::deleteSnippet,
                            modifier = mod
                        )

                        AppTab.CONTROL -> ControlDeckScreen(
                            assistantName = settings.assistantName,
                            telemetry = telemetry,
                            quickCommands = quickCommands,
                            onRefreshTelemetry = viewModel::refreshTelemetry,
                            onToggleFlashlight = viewModel::toggleFlashlight,
                            onSetVolume = viewModel::setVolumePercent,
                            onOpenApp = viewModel::openApp,
                            onOpenSettings = viewModel::openSettings,
                            onDial = viewModel::dial,
                            onSearchWeb = viewModel::searchWeb,
                            onSetAlarm = viewModel::setQuickAlarm,
                            onSetTimer = viewModel::setQuickTimer,
                            onRunShortcut = { phrase ->
                                viewModel.selectTab(AppTab.ASSISTANT)
                                viewModel.sendAssistantCommand(phrase)
                            },
                            onAddShortcut = viewModel::addQuickCommand,
                            onDeleteShortcut = viewModel::deleteQuickCommand,
                            onCopyText = viewModel::copyText,
                            miniApps = miniApps,
                            onUpsertMiniApp = viewModel::upsertMiniApp,
                            onDeleteMiniApp = viewModel::deleteMiniApp,
                            modifier = mod
                        )

                        AppTab.CUSTOMIZE -> CustomizeScreen(
                            settings = settings,
                            avatarState = avatarState,
                            audioAmplitude = audioAmplitude,
                            availableVoices = availableVoices,
                            isRecordingVoice = isRecordingVoice,
                            customVoiceStatus = customVoiceStatus,
                            onUpdateSettings = viewModel::updateSettings,
                            onApplyVoicePreset = viewModel::applyVoicePreset,
                            onApplyCustomVoiceLink = viewModel::applyCustomVoiceLink,
                            onPickAudioFile = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                            onToggleRecordVoice = {
                                val ok = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (ok) viewModel.toggleRecordMyVoice()
                                else recordVoicePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onPreviewClip = viewModel::previewCustomVoiceClip,
                            onClearCustomVoice = viewModel::clearCustomVoice,
                            onToggleBackgroundService = ::toggleBackgroundService,
                            onTestVoice = viewModel::speakTestGreeting,
                            customAiStatus = customAiTestStatus,
                            isTestingCustomAi = isTestingCustomAi,
                            onSaveCustomAiEndpoint = viewModel::applyCustomAiEndpoint,
                            onTestCustomAiEndpoint = viewModel::testCustomAiEndpoint,
                            onClearCustomAiEndpoint = viewModel::clearCustomAiEndpoint,
                            diagnosticsStatus = diagnosticsStatus,
                            isRunningDiagnostics = isRunningDiagnostics,
                            onRunDiagnostics = viewModel::runSpeedDiagnostics,
                            lastCrash = lastCrashInfo,
                            recentIssues = recentIssues,
                            autoHealReport = autoHealReport,
                            isAutoHealing = isAutoHealing,
                            githubRepoSlug = githubRepoSlug,
                            otaRelease = otaRelease,
                            otaError = otaError,
                            isCheckingOta = isCheckingOta,
                            onRunAutoHeal = { viewModel.runAutoHeal(replyInChat = false) },
                            onDiagnoseCrashInStudio = viewModel::diagnoseCrashInCodeStudio,
                            onDismissCrash = viewModel::dismissRecordedCrash,
                            onClearIssues = viewModel::clearRecentIssues,
                            onCheckOtaUpgrade = { slug -> viewModel.checkOtaUpgrade(slug, replyInChat = false) },
                            onOpenOtaUrl = viewModel::openOtaDownloadUrl,
                            modifier = mod
                        )
                    }
                }

                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        GlassNavigationRail(
                            selectedTab = selectedTab,
                            onSelectTab = viewModel::selectTab
                        )
                        contentBlock(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        contentBlock(Modifier.weight(1f).fillMaxWidth())
                        GlassBottomBar(
                            selectedTab = selectedTab,
                            onSelectTab = viewModel::selectTab
                        )
                    }
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 60.dp, start = 16.dp, end = 16.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ObsidianSurface.copy(alpha = 0.95f),
                        contentColor = TextPrimary,
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassBottomBar(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val accent = LocalNeonAccent.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xCC0A1124),
                            Color(0xB80E1832)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            accent.primary.copy(alpha = 0.25f),
                            Color.White.copy(alpha = 0.14f)
                        )
                    ),
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NAV_ITEMS.forEach { item ->
                val active = selectedTab == item.tab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (active) accent.primary.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable { onSelectTab(item.tab) }
                        .padding(vertical = 8.dp)
                        .testTag(item.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = if (active) item.selectedIcon else item.unselectedIcon,
                        contentDescription = stringResource(item.labelRes),
                        tint = if (active) accent.primary else TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(item.labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) accent.primary else TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassNavigationRail(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val accent = LocalNeonAccent.current
    Column(
        modifier = Modifier
            .width(84.dp)
            .fillMaxHeight()
            .padding(10.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xAA0A1124))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(28.dp))
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        NAV_ITEMS.forEach { item ->
            val active = selectedTab == item.tab
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (active) accent.primary.copy(alpha = 0.2f) else Color.Transparent)
                    .clickable { onSelectTab(item.tab) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag(item.testTag),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (active) item.selectedIcon else item.unselectedIcon,
                    contentDescription = stringResource(item.labelRes),
                    tint = if (active) accent.primary else TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = stringResource(item.labelRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) accent.primary else TextSecondary
                )
            }
        }
    }
}
