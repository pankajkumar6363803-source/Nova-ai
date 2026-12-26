package com.example.ui.screens

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.CurrencyBitcoin
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.PinDrop
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.example.R
import com.example.data.api.ServiceCatalog
import com.example.data.api.ServiceCategory
import com.example.data.api.ServiceEntry
import com.example.data.local.MiniAppEntity
import com.example.data.local.QuickCommandEntity
import com.example.data.model.DeviceTelemetry
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.MiniAppsSection
import com.example.ui.components.QuickToolsPanel
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalNeonAccent
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private data class LaunchTile(
    val label: String,
    val icon: ImageVector,
    val action: () -> Unit
)

@Composable
fun ControlDeckScreen(
    assistantName: String,
    telemetry: DeviceTelemetry,
    quickCommands: List<QuickCommandEntity>,
    onRefreshTelemetry: () -> Unit,
    onToggleFlashlight: () -> Unit,
    onSetVolume: (Int) -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenSettings: (String, String) -> Unit,
    onDial: (String) -> Unit,
    onSearchWeb: (String) -> Unit,
    onSetAlarm: (Int, Int, String) -> Unit,
    onSetTimer: (Int, String) -> Unit,
    onRunShortcut: (String) -> Unit,
    onAddShortcut: (String, String) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    onCopyText: (String, String) -> Unit,
    miniApps: List<MiniAppEntity> = emptyList(),
    onUpsertMiniApp: (MiniAppEntity) -> Unit = {},
    onDeleteMiniApp: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = LocalNeonAccent.current
    var showQuickTools by remember { mutableStateOf(false) }
    var showShortcutDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showDialDialog by remember { mutableStateOf(false) }
    var activeServicePrompt by remember { mutableStateOf<ServiceEntry?>(null) }
    var selectedCategory by remember { mutableStateOf(ServiceCategory.ALL) }
    var serviceSearch by remember { mutableStateOf("") }

    val filteredServices = remember(selectedCategory, serviceSearch) {
        val query = serviceSearch.trim().lowercase()
        ServiceCatalog.allServices.filter { svc ->
            (selectedCategory == ServiceCategory.ALL || svc.category == selectedCategory) &&
                (query.isEmpty() || svc.label.lowercase().contains(query))
        }
    }

    val volumePct = if (telemetry.maxVolume > 0) {
        (telemetry.mediaVolume * 100f) / telemetry.maxVolume
    } else 50f
    var sliderVol by remember(telemetry.mediaVolume) { mutableFloatStateOf(volumePct) }

    val appTiles = remember {
        listOf(
            LaunchTile("YouTube", Icons.Rounded.PlayCircle) { onOpenApp("youtube") },
            LaunchTile("Chrome", Icons.Rounded.Public) { onOpenApp("chrome") },
            LaunchTile("Maps", Icons.Rounded.Map) { onOpenApp("maps") },
            LaunchTile("Camera", Icons.Rounded.CameraAlt) { onOpenApp("camera") },
            LaunchTile("WhatsApp", Icons.Rounded.Chat) { onOpenApp("whatsapp") },
            LaunchTile("Calc", Icons.Rounded.Calculate) { onOpenApp("calculator") },
            LaunchTile("Play Store", Icons.Rounded.Shop) { onOpenApp("playstore") },
            LaunchTile("Wi-Fi", Icons.Rounded.Wifi) { onOpenSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi") },
            LaunchTile("Bluetooth", Icons.Rounded.Bluetooth) { onOpenSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth") },
            LaunchTile("Display", Icons.Rounded.BrightnessMedium) { onOpenSettings(Settings.ACTION_DISPLAY_SETTINGS, "Display") },
            LaunchTile("Sound", Icons.AutoMirrored.Rounded.VolumeUp) { onOpenSettings(Settings.ACTION_SOUND_SETTINGS, "Sound") },
            LaunchTile("Settings", Icons.Rounded.Settings) { onOpenSettings(Settings.ACTION_SETTINGS, "Settings") }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Control Deck",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Live Android actions & custom voice shortcuts",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(onClick = onRefreshTelemetry) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh status",
                        tint = accent.primary
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassPill(
                    selected = !showQuickTools,
                    onClick = { showQuickTools = false },
                    modifier = Modifier.testTag("toggle_controls_tab")
                ) {
                    Text(
                        text = "Controls & APIs (${ServiceCatalog.allServices.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (!showQuickTools) TextPrimary else TextSecondary
                    )
                }
                GlassPill(
                    selected = showQuickTools,
                    accentColor = NeonEmerald,
                    onClick = { showQuickTools = true },
                    modifier = Modifier.testTag("toggle_quick_tools_tab")
                ) {
                    Text(
                        text = "Quick Tools",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (showQuickTools) TextPrimary else TextSecondary
                    )
                }
            }
        }

        if (showQuickTools) {
            item {
                QuickToolsPanel(onCopy = onCopyText)
            }
        } else {

        // Live Telemetry & Torch Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassCard(
                    modifier = Modifier.weight(1f),
                    accentBorder = if (telemetry.isCharging) NeonEmerald else null
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = if (telemetry.isCharging) NeonEmerald else accent.primary,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = "${telemetry.batteryPercent}%",
                            style = MaterialTheme.typography.displaySmall,
                            color = TextPrimary
                        )
                        Text(
                            text = if (telemetry.isCharging) "Charging now" else "Battery level",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                GlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("control_torch_card"),
                    highlighted = telemetry.flashlightOn,
                    accentBorder = if (telemetry.flashlightOn) NeonAmber else null,
                    onClick = onToggleFlashlight
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = if (telemetry.flashlightOn) Icons.Rounded.FlashlightOn
                            else Icons.Rounded.FlashlightOff,
                            contentDescription = null,
                            tint = if (telemetry.flashlightOn) NeonAmber else TextSecondary,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = if (telemetry.flashlightOn) "ON" else "OFF",
                            style = MaterialTheme.typography.displaySmall,
                            color = if (telemetry.flashlightOn) NeonAmber else TextPrimary
                        )
                        Text(
                            text = "Tap to toggle torch",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Media Volume Card
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (sliderVol <= 1f) Icons.AutoMirrored.Rounded.VolumeOff
                                else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = accent.primary
                            )
                            Text(
                                text = "Media Volume",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = "${sliderVol.toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent.primary
                        )
                    }
                    Slider(
                        value = sliderVol,
                        onValueChange = { sliderVol = it },
                        onValueChangeFinished = { onSetVolume(sliderVol.toInt()) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = accent.primary,
                            activeTrackColor = accent.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassPill(onClick = { sliderVol = 0f; onSetVolume(0) }) {
                            Text("Mute", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                        GlassPill(onClick = { sliderVol = 50f; onSetVolume(50) }) {
                            Text("50%", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                        GlassPill(onClick = { sliderVol = 100f; onSetVolume(100) }) {
                            Text("Max", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                    }
                }
            }
        }

        // Instant Action Launchers
        item {
            SectionHeader(
                title = "Instant Actions",
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassCard(
                    modifier = Modifier.weight(1f),
                    contentPadding = 12.dp,
                    onClick = { showDialDialog = true }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Call, null, tint = NeonEmerald)
                        Spacer(Modifier.height(4.dp))
                        Text("Dial", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                }
                GlassCard(
                    modifier = Modifier.weight(1f),
                    contentPadding = 12.dp,
                    onClick = { showSearchDialog = true }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = accent.primary)
                        Spacer(Modifier.height(4.dp))
                        Text("Search", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                }
                GlassCard(
                    modifier = Modifier.weight(1f),
                    contentPadding = 12.dp,
                    onClick = { onSetAlarm(7, 0, "$assistantName Alarm") }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Alarm, null, tint = NeonAmber)
                        Spacer(Modifier.height(4.dp))
                        Text("7AM", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                }
                GlassCard(
                    modifier = Modifier.weight(1f),
                    contentPadding = 12.dp,
                    onClick = { onSetTimer(300, "$assistantName Timer") }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Timer, null, tint = accent.secondary)
                        Spacer(Modifier.height(4.dp))
                        Text("5m", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                }
            }
        }

        // Apps & System Panels Grid (4 columns x 3 rows)
        item {
            SectionHeader(
                title = "Apps & System Panels",
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                appTiles.chunked(4).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { tile ->
                            GlassCard(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(18.dp),
                                contentPadding = 10.dp,
                                onClick = tile.action
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(accent.primary.copy(alpha = 0.14f))
                                            .border(1.dp, accent.primary.copy(alpha = 0.35f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = tile.icon,
                                            contentDescription = tile.label,
                                            tint = accent.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Text(
                                        text = tile.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextPrimary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Free Data Services Hub (65 real no-key APIs)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionHeader(title = "Live Free Services (${filteredServices.size} / ${ServiceCatalog.allServices.size} APIs)")

                OutlinedTextField(
                    value = serviceSearch,
                    onValueChange = { serviceSearch = it },
                    placeholder = { Text("Search ${ServiceCatalog.allServices.size} live APIs (weather, dns, anime…)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = accent.primary) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("service_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ServiceCategory.entries.forEach { cat ->
                        val active = selectedCategory == cat
                        GlassPill(
                            selected = active,
                            accentColor = NeonEmerald,
                            onClick = { selectedCategory = cat }
                        ) {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) TextPrimary else TextSecondary
                            )
                        }
                    }
                }

                filteredServices.chunked(3).forEach { rowServices ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowServices.forEach { svc ->
                            GlassCard(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = 10.dp,
                                onClick = {
                                    when {
                                        svc.runKey != null && svc.dialogHint == null ->
                                            onRunShortcut("svc:${svc.runKey}")
                                        svc.directPrompt != null ->
                                            onRunShortcut(svc.directPrompt)
                                        else ->
                                            activeServicePrompt = svc
                                    }
                                }
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = svc.icon,
                                        contentDescription = svc.label,
                                        tint = NeonEmerald,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = svc.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextPrimary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        repeat(3 - rowServices.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Autonomous Self-Built Mini-Apps (Trackers, Checklists, Live Widgets, Notes)
        item {
            MiniAppsSection(
                miniApps = miniApps,
                onUpsertMiniApp = onUpsertMiniApp,
                onDeleteMiniApp = onDeleteMiniApp,
                onRunCommand = onRunShortcut,
                onCopyText = onCopyText
            )
        }

        // Custom Voice Shortcuts
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SectionHeader(title = "Custom Voice Shortcuts")
                GlassPill(
                    selected = true,
                    onClick = { showShortcutDialog = true },
                    modifier = Modifier.testTag("add_shortcut_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.cd_add_shortcut),
                        tint = accent.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Add", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                }
            }
        }

        if (quickCommands.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    contentPadding = 14.dp
                ) {
                    Text(
                        text = "Create phrases like “night mode” → “torch off” or “study time” → “set timer 25 min” for instant one-word execution.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(quickCommands, key = { it.id }) { cmd ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    contentPadding = 12.dp,
                    onClick = { onRunShortcut(cmd.triggerPhrase) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "“${cmd.triggerPhrase}”",
                                style = MaterialTheme.typography.titleMedium,
                                color = accent.primary
                            )
                            Text(
                                text = "→ ${cmd.actionInstruction}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        IconButton(onClick = { onDeleteShortcut(cmd.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.cd_delete_item),
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showShortcutDialog) {
        var phrase by remember { mutableStateOf("") }
        var action by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showShortcutDialog = false },
            containerColor = ObsidianSurface,
            title = { Text("New Voice Shortcut", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = phrase,
                        onValueChange = { phrase = it },
                        label = { Text("Say phrase (e.g. night mode)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = action,
                        onValueChange = { action = it },
                        label = { Text("Run command (e.g. torch off)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (phrase.isNotBlank() && action.isNotBlank()) {
                            onAddShortcut(phrase, action)
                            showShortcutDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent.primary, contentColor = ObsidianDeep)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showShortcutDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDialDialog) {
        var number by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDialDialog = false },
            containerColor = ObsidianSurface,
            title = { Text("Quick Dial", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text("Phone number") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDial(number)
                        showDialDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent.primary, contentColor = ObsidianDeep)
                ) { Text("Open Dialer") }
            },
            dismissButton = {
                TextButton(onClick = { showDialDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSearchDialog) {
        var query by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            containerColor = ObsidianSurface,
            title = { Text("Web Search", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search query") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (query.isNotBlank()) {
                            onSearchWeb(query)
                            showSearchDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent.primary, contentColor = ObsidianDeep)
                ) { Text("Search") }
            },
            dismissButton = {
                TextButton(onClick = { showSearchDialog = false }) { Text("Cancel") }
            }
        )
    }

    activeServicePrompt?.let { svc ->
        var input by remember(svc) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { activeServicePrompt = null },
            containerColor = ObsidianSurface,
            title = { Text(svc.label, color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(svc.dialogHint ?: "Enter value") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (input.isNotBlank()) {
                            val command = if (svc.runKey != null) {
                                "svc:${svc.runKey} ${input.trim()}"
                            } else {
                                "${svc.commandPrefix}${input.trim()}"
                            }
                            onRunShortcut(command)
                            activeServicePrompt = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent.primary, contentColor = ObsidianDeep)
                ) { Text("Run Live") }
            },
            dismissButton = {
                TextButton(onClick = { activeServicePrompt = null }) { Text("Cancel") }
            }
        )
    }
}
