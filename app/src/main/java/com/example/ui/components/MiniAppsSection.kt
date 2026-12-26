package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MiniAppEntity
import com.example.ui.theme.LocalNeonAccent
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun MiniAppsSection(
    miniApps: List<MiniAppEntity>,
    onUpsertMiniApp: (MiniAppEntity) -> Unit,
    onDeleteMiniApp: (Long) -> Unit,
    onRunCommand: (String) -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val accent = LocalNeonAccent.current
    var showCreateDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SectionHeader(title = "Autonomous Mini-Apps (${miniApps.size})")
            GlassPill(
                selected = true,
                accentColor = NeonEmerald,
                onClick = { showCreateDialog = true },
                modifier = Modifier.testTag("add_mini_app_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Create Mini-App",
                    tint = NeonEmerald,
                    modifier = Modifier.size(16.dp)
                )
                Text("New Mini-App", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
            }
        }

        if (miniApps.isEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = 14.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Chat me bolein “Mere liye ek water tracker mini-app banao” ya “Daily gym checklist mini-app banao” — main khud bana kar yahan live chala dunga.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            miniApps.forEach { app ->
                MiniAppCard(
                    app = app,
                    onUpsert = onUpsertMiniApp,
                    onDelete = { onDeleteMiniApp(app.id) },
                    onRunCommand = onRunCommand,
                    onCopyText = onCopyText
                )
            }
        }
    }

    if (showCreateDialog) {
        CreateMiniAppDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { created ->
                onUpsertMiniApp(created)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun MiniAppCard(
    app: MiniAppEntity,
    onUpsert: (MiniAppEntity) -> Unit,
    onDelete: () -> Unit,
    onRunCommand: (String) -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val accent = LocalNeonAccent.current
    val state = remember(app.id, app.stateJson) {
        runCatching { JSONObject(app.stateJson) }.getOrElse { JSONObject() }
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mini_app_card_${app.id}"),
        accentBorder = NeonEmerald.copy(alpha = 0.65f),
        contentPadding = 14.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when (app.kind) {
                            "counter" -> "Interactive Counter"
                            "checklist" -> "Persistent Checklist"
                            "live_widget" -> "1-Tap Live Widget"
                            else -> "Sticky Note"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_mini_app_${app.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.cd_delete_mini_app),
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            when (app.kind) {
                "counter" -> {
                    val count = state.optInt("count", 0)
                    val target = state.optInt("target", 8).coerceAtLeast(1)
                    val unit = state.optString("unit", "times").ifBlank { "times" }
                    val progress = (count.toFloat() / target.toFloat()).coerceIn(0f, 1f)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "$count / $target $unit",
                            style = MaterialTheme.typography.headlineSmall,
                            color = accent.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassPill(
                                onClick = {
                                    val updated = JSONObject(state.toString()).put("count", (count - 1).coerceAtLeast(0))
                                    onUpsert(app.copy(stateJson = updated.toString()))
                                }
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease", tint = TextPrimary, modifier = Modifier.size(16.dp))
                            }
                            GlassPill(
                                selected = true,
                                accentColor = NeonEmerald,
                                onClick = {
                                    val updated = JSONObject(state.toString()).put("count", count + 1)
                                    onUpsert(app.copy(stateJson = updated.toString()))
                                }
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase", tint = NeonEmerald, modifier = Modifier.size(16.dp))
                            }
                            GlassPill(
                                onClick = {
                                    val updated = JSONObject(state.toString()).put("count", 0)
                                    onUpsert(app.copy(stateJson = updated.toString()))
                                }
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Reset counter", tint = TextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = NeonEmerald,
                        trackColor = Color.White.copy(alpha = 0.12f)
                    )
                }

                "checklist" -> {
                    val itemsArr = state.optJSONArray("items") ?: JSONArray()
                    var newItemDraft by remember(app.id) { mutableStateOf("") }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (i in 0 until itemsArr.length()) {
                            val itemObj = itemsArr.optJSONObject(i) ?: continue
                            val label = itemObj.optString("text", "")
                            val done = itemObj.optBoolean("done", false)
                            if (label.isBlank()) continue
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = if (done) 0.04f else 0.08f))
                                    .clickable {
                                        val nextArr = JSONArray(itemsArr.toString())
                                        nextArr.getJSONObject(i).put("done", !done)
                                        val nextState = JSONObject(state.toString()).put("items", nextArr)
                                        onUpsert(app.copy(stateJson = nextState.toString()))
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (done) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                    contentDescription = if (done) "Completed" else "Pending",
                                    tint = if (done) NeonEmerald else accent.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (done) TextSecondary else TextPrimary,
                                    textDecoration = if (done) TextDecoration.LineThrough else null,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newItemDraft,
                                onValueChange = { newItemDraft = it },
                                placeholder = { Text("Add checklist item…") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = accent.primary,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val clean = newItemDraft.trim()
                                    if (clean.isNotEmpty()) {
                                        val nextArr = JSONArray(itemsArr.toString())
                                        nextArr.put(JSONObject().put("text", clean).put("done", false))
                                        val nextState = JSONObject(state.toString()).put("items", nextArr)
                                        onUpsert(app.copy(stateJson = nextState.toString()))
                                        newItemDraft = ""
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add task", tint = NeonEmerald)
                            }
                        }
                    }
                }

                "live_widget" -> {
                    val command = state.optString("command", app.title).ifBlank { app.title }
                    val subtitle = state.optString("subtitle", "1-Tap Live Run")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = command,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        GlassPill(
                            selected = true,
                            accentColor = accent.primary,
                            onClick = { onRunCommand(command) }
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Run Live", tint = accent.primary, modifier = Modifier.size(16.dp))
                            Text("Run Now", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                    }
                }

                else -> {
                    val textBody = state.optString("text", "")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = textBody.ifBlank { "(Empty note)" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            GlassPill(onClick = { onCopyText(app.title, textBody) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy note", tint = accent.primary, modifier = Modifier.size(14.dp))
                                Text("Copy", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateMiniAppDialog(
    onDismiss: () -> Unit,
    onCreate: (MiniAppEntity) -> Unit
) {
    val accent = LocalNeonAccent.current
    var title by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("counter") }
    var extraInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("New Self-Built Mini-App", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("counter" to "Counter", "checklist" to "Checklist", "live_widget" to "Widget", "note" to "Note").forEach { (id, label) ->
                        val active = kind == id
                        GlassPill(
                            selected = active,
                            onClick = { kind = id }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) TextPrimary else TextSecondary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (e.g. Water Tracker)") },
                    singleLine = true
                )

                OutlinedTextField(
                    value = extraInput,
                    onValueChange = { extraInput = it },
                    label = {
                        Text(
                            when (kind) {
                                "counter" -> "Target number (e.g. 8)"
                                "checklist" -> "Items separated by comma"
                                "live_widget" -> "Command to run (e.g. weather delhi)"
                                else -> "Note text"
                            }
                        )
                    },
                    singleLine = kind != "note"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    if (cleanTitle.isEmpty()) return@Button
                    val obj = JSONObject()
                    when (kind) {
                        "counter" -> {
                            obj.put("count", 0)
                            obj.put("target", extraInput.trim().toIntOrNull()?.coerceAtLeast(1) ?: 8)
                            obj.put("unit", "done")
                        }
                        "checklist" -> {
                            val arr = JSONArray()
                            extraInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                                arr.put(JSONObject().put("text", it).put("done", false))
                            }
                            if (arr.length() == 0) {
                                arr.put(JSONObject().put("text", "First task").put("done", false))
                            }
                            obj.put("items", arr)
                        }
                        "live_widget" -> {
                            obj.put("command", extraInput.trim().ifBlank { cleanTitle })
                            obj.put("subtitle", "1-Tap Live Widget")
                        }
                        else -> {
                            obj.put("text", extraInput.trim())
                        }
                    }
                    onCreate(MiniAppEntity(title = cleanTitle.take(50), kind = kind, stateJson = obj.toString()))
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent.primary, contentColor = ObsidianDeep)
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
